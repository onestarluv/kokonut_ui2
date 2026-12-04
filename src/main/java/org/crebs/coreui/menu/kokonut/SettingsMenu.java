package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Section;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.ThemeColour;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 메인 메뉴 → 설정. 메인 메뉴와 같은 한 장 패널 (탭 "메인 메뉴 | 설정"), 구역마다 설정 줄: 아이콘 · 이름 · 설명 ·
 * 오른쪽 켜기/끄기 스위치 (그림은 CoreUi 토글 부품으로 만든 {@code menu/ui/switch_on|off}, {@code tools/settings_art.py}).
 * 줄 어디를 눌러도 바로 바뀐다. 값은 {@link PlayerSettings}.
 * <p>
 * "작업 블록 시각 효과" 줄은 kokonut_ineteraction 의 시각 효과 설정 ({@link VisualEffects}): 스위치는 전체 켜기/끄기,
 * 줄의 나머지를 누르면 항목별 스위치 쪽 ({@link #buildVisual}, 두 칸 x 여섯 줄씩 넘김) 이 열린다.
 * <p>
 * 패널 그림은 y 153 에서 위·아래 두 장으로 나뉘고, 아래 장은 위쪽 줄에서 시작한 글리프의 153 아래 부분을 덮는다.
 * 그래서 글자·줄은 153 을 걸치지 않게 놓는다 (위: ~152, 아래: 156~).
 */
public final class SettingsMenu {
    static final String ID = "kokonut-settings";
    private static final int PANEL_W = 456, PANEL_Y = 20, ROW_X = 14, ROW_W = 428, ROW_H = 30, ROW_STEP = 34;
    /**
     * 구역 제목 줄 y (패널 그림의 두 구분선 y 60 · 142 아래, 메인 메뉴의 "메뉴" 64 · "장비 · 동료" 156 자리), 구역마다
     * 첫 설정 줄은 제목 14 px 아래. 위 구역은 두 줄(78 · 112), 아래 구역은 세 줄(170 · 204 · 238, 패널 아래 끝 292).
     */
    private static final int[] SECTION_Y = {64, 156};
    private static final int ROW_BELOW_TITLE = 14;
    /**
     * 시각 효과 쪽: 칸 212x24 두 줄(x 14 · 229). 칸 y 는 9 로 나눈 나머지가 7 (아이콘 y+4 가 바닐라 아이템 글리프가
     * 그려지는 나머지 2 자리), 153 을 걸치지 않게 위 세 줄 · 아래 세 줄.
     */
    private static final int[] CELL_Y = {70, 97, 124, 160, 187, 214};
    private static final int CELL_W = 212, CELL_H = 24, PER_PAGE = CELL_Y.length * 2, NAV_Y = 246;
    private static final TextColor INK = TextColor.color(0x3B2A1A), DIM = TextColor.color(0x7A6446),
            GREEN = TextColor.color(0x3E7A22), WHITE = TextColor.color(0xFFFFFF);
    static final String VISUAL_ICON = "menu/icon/visual";

    private SettingsMenu() {
    }

    /** 줄 왼쪽에 그릴 16 px 아이콘 글리프. */
    static String icon(Setting setting) {
        return switch (setting) {
            case SELL_PRICE -> "menu/icon/silver";
            case SCREEN_WARNING -> "menu/icon/setting";
            case LEAP_ANIMATION -> "menu/icon/leap";
            case SKILL_HUD -> "menu/icon/quest";
        };
    }

    /** 시각 효과 줄·쪽에 그릴 값. {@code on}: 항목별 켜짐 (entries 와 같은 순서). */
    record Visual(List<VisualEffects.Entry> entries, List<Boolean> on, boolean anyOn) {}

    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!g.containsKey("menu/ui/panel_272_00") || !g.containsKey("menu/ui/switch_on") || !g.containsKey("menu/ui/setting_row_0")
                || !g.containsKey("menu/ui/setting_cell") || !g.containsKey("menu/ui/paper_3") || !g.containsKey(VISUAL_ICON)
                || !g.containsKey("menu/icon/setting") || !g.containsKey("menu/ui/tab_off")) return false;
        for (Setting s : Setting.values()) if (!g.containsKey(icon(s))) return false;
        show(coreUi, player, -1);
        return true;
    }

    /** {@code page} -1 = 설정 첫 쪽, 0.. = 시각 효과 쪽. */
    private static void show(CoreUi coreUi, Player player, int page) {
        if (!player.isOnline()) return;
        Visual visual = visual(player);
        Actions act = new Actions() {
            public void toggle(Player p, Setting s) {
                boolean on = !PlayerSettings.on(p.getUniqueId(), s);
                PlayerSettings.set(p.getUniqueId(), s, on);
                click(p, on);
                if (s == Setting.SELL_PRICE) SellPriceLore.refresh(p);
                show(coreUi, p, -1);
            }
            public void visualAll(Player p, int from) {
                Visual now = visual(p);
                if (now == null) return;
                VisualEffects.set(p, now.entries(), !now.anyOn(), "전체");
                click(p, !now.anyOn());
                show(coreUi, p, from);
            }
            public void visualOne(Player p, int index, int from) {
                Visual now = visual(p);
                if (now == null || index >= now.entries().size()) return;
                VisualEffects.Entry entry = now.entries().get(index);
                boolean on = !now.on().get(index);
                VisualEffects.set(p, List.of(entry), on, entry.name());
                click(p, on);
                show(coreUi, p, from);
            }
            public void page(Player p, int to) { show(coreUi, p, to); }
            public void main(Player p) {
                if (!MainMenu.open(coreUi, p)) coreUi.close(p);
            }
            public void close(Player p) { coreUi.close(p); }
        };
        var g = coreUi.getGlyphs().all();
        Predicate<Setting> on = s -> PlayerSettings.on(player.getUniqueId(), s);
        coreUi.open(player, page < 0 || visual == null ? build(g, on, visual, act) : buildVisual(g, visual, page, act));
    }

    private static void click(Player p, boolean on) {
        p.playSound(p, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.5f, on ? 1.2f : 0.9f);
    }

    /** 시각 효과 값, 플러그인이 없거나 권한이 없으면 null. */
    private static @Nullable Visual visual(Player player) {
        if (!VisualEffects.available(player)) return null;
        List<VisualEffects.Entry> entries = VisualEffects.entries();
        if (entries.isEmpty()) return null;
        List<Boolean> on = entries.stream().map(e -> VisualEffects.anyOn(player, List.of(e))).toList();
        return new Visual(entries, on, on.contains(true));
    }

    interface Actions {
        void toggle(Player p, Setting setting);
        /** 시각 효과 전체 켜기/끄기; {@code from} 은 다시 그릴 쪽 (-1 = 첫 쪽). */
        void visualAll(Player p, int from);
        /** 시각 효과 {@code index} 번 항목 켜기/끄기. */
        void visualOne(Player p, int index, int from);
        /** -1 = 설정 첫 쪽, 0.. = 시각 효과 쪽. */
        void page(Player p, int page);
        void main(Player p);
        void close(Player p);
    }

    /** 탭 · 닫기 · 패널 (두 쪽 공통). */
    private static Canvas frame(Map<String, Glyph> g, Actions act) {
        Canvas c = new Canvas(g);
        // 탭: 메인 메뉴 (빨강, 꺼짐) · 설정 (켜짐, 패널과 이어짐; 누르면 설정 첫 쪽), 닫기
        c.image("menu/ui/tab_off", 12, 0);
        c.image("menu/icon/ego", 16, 2);
        c.text("메인 메뉴", 34, 6, WHITE);
        c.click(12, 0, 88, 20, act::main, "메인 메뉴로");
        c.image("menu/ui/tab", 104, 0);
        c.image("menu/icon/setting", 108, 2);
        c.text("설정", 126, 6, WHITE);
        c.click(104, 0, 88, 20, p -> act.page(p, -1), null);
        c.image("dex/ui/close", PANEL_W - 24, 0);
        c.click(PANEL_W - 24, 0, 20, 20, act::close, null);
        c.image("menu/ui/panel_272_00", 0, PANEL_Y);
        c.image("menu/ui/panel_272_01", 228, PANEL_Y);
        c.image("menu/ui/panel_272_10", 0, 153);
        c.image("menu/ui/panel_272_11", 228, 153);
        c.image("menu/ui/tab_join", 105, PANEL_Y);
        return c;
    }

    /** 설정 첫 쪽. {@code on}: 지금 켜져 있는지 (미리보기는 Player 없이 그린다). {@code visual} null = 시각 효과 줄 없음. */
    static CoreMenu build(Map<String, Glyph> g, Predicate<Setting> on, @Nullable Visual visual, Actions act) {
        Canvas c = frame(g, act);
        // 머리말 (첫 구분선 위)
        c.text("내 설정", 16, 32, INK);
        c.text("누르면 바로 바뀌고, 모든 서버에 같이 저장됩니다.", 16, 44, DIM);

        // 구역: 표시 (첫 구분선 아래) · 효과 (둘째 구분선 아래)
        Section[] sections = Section.values();
        for (int k = 0; k < sections.length && k < SECTION_Y.length; k++) {
            Section section = sections[k];
            c.text(section.label, 16, SECTION_Y[k], DIM);
            int y = SECTION_Y[k] + ROW_BELOW_TITLE;
            for (Setting s : Setting.values()) {
                if (s.section != section) continue;
                boolean isOn = on.test(s);
                row(c, icon(s), s.label, s.description, isOn, y);
                c.click(ROW_X, y, ROW_W, ROW_H, p -> act.toggle(p, s), isOn ? "눌러서 끄기" : "눌러서 켜기", switchFrame(switchX(), y + 5));
                y += ROW_STEP;
            }
            if (section == Section.EFFECT && visual != null) {
                row(c, VISUAL_ICON, "작업 블록 시각 효과", "모루·제작대 같은 작업 블록 위에 보이는 효과입니다.", visual.anyOn(), y);
                // "자세히" 버튼 (항목별 쪽) 은 켜짐 글자 왼쪽, 그 오른쪽 (글자 · 스위치) 은 전체 켜기/끄기
                int sx = switchX(), bx = sx - 40 - 6 - 36;
                c.button("paper", 36, "자세히", bx, y + 5, INK, p -> act.page(p, 0));
                c.click(ROW_X, y, bx - ROW_X, ROW_H, p -> act.page(p, 0), "항목별 설정 열기", new int[]{bx, y + 5, 36, 20});
                c.click(sx - 40, y, ROW_X + ROW_W - (sx - 40), ROW_H, p -> act.visualAll(p, -1),
                        visual.anyOn() ? "눌러서 전부 끄기" : "눌러서 전부 켜기", switchFrame(sx, y + 5));
            }
        }
        c.centered("Shift+F → 설정 에서 언제든 바꿀 수 있습니다", 0, PANEL_W, 276, DIM);
        return c.b.build();
    }

    /** 마우스 올림 테두리는 줄 전체가 아니라 스위치 그림 (32x20, 위치 x, y) 둘레에만. */
    private static int[] switchFrame(int x, int y) {
        return new int[]{x - 2, y, 36, 20};
    }

    private static int switchX() {
        return ROW_X + ROW_W - 8 - 32;
    }

    /** 설정 한 줄 그림: 배경 · 아이콘 · 이름 · 설명 · 켜짐 글자 · 스위치. */
    private static void row(Canvas c, String icon, String label, String description, boolean on, int y) {
        c.image("menu/ui/setting_row_0", ROW_X, y);
        c.image("menu/ui/setting_row_1", ROW_X + ROW_W / 2, y);
        c.image(icon, ROW_X + 7, y + 7);
        c.text(label, ROW_X + 30, y + 5, INK);
        c.text(description, ROW_X + 30, y + 17, DIM);
        int sx = switchX();
        c.right(on ? "켜짐" : "꺼짐", sx - 6, y + 11, on ? GREEN : DIM);
        c.image(on ? "menu/ui/switch_on" : "menu/ui/switch_off", sx, y + 5);
    }

    /** 시각 효과 쪽: 머리말 + 전체 스위치, 항목 칸 (두 칸 x 여섯 줄), 아래에 돌아가기 · 쪽 넘김. */
    static CoreMenu buildVisual(Map<String, Glyph> g, Visual v, int page, Actions act) {
        Canvas c = frame(g, act);
        int pages = Math.max(1, (v.entries().size() + PER_PAGE - 1) / PER_PAGE);
        int at = Math.clamp(page, 0, pages - 1);
        c.text("작업 블록 시각 효과", 16, 32, INK);
        c.text("모루·제작대 같은 작업 블록 위에 보이는 효과를 골라요.", 16, 44, DIM);
        int sx = switchX();
        c.right(v.anyOn() ? "전체 켜짐" : "전체 꺼짐", sx - 6, 38, v.anyOn() ? GREEN : DIM);
        c.image(v.anyOn() ? "menu/ui/switch_on" : "menu/ui/switch_off", sx, 32);
        c.click(sx - 60, 30, ROW_X + ROW_W - (sx - 60), 24, p -> act.visualAll(p, at), v.anyOn() ? "눌러서 전부 끄기" : "눌러서 전부 켜기",
                switchFrame(sx, 32));

        for (int i = 0; i < PER_PAGE; i++) {
            int index = at * PER_PAGE + i;
            if (index >= v.entries().size()) break;
            VisualEffects.Entry e = v.entries().get(index);
            boolean on = v.on().get(index);
            int x = i % 2 == 0 ? ROW_X : ROW_X + ROW_W - CELL_W, y = CELL_Y[i / 2];
            c.image("menu/ui/setting_cell", x, y);
            c.item(e.icon(), x + 5, y + 4);
            c.fitted(e.name(), x + 26, y + 8, CELL_W - 26 - 44, INK);
            c.image(on ? "menu/ui/switch_on" : "menu/ui/switch_off", x + CELL_W - 6 - 32, y + 2);
            c.click(x, y, CELL_W, CELL_H, p -> act.visualOne(p, index, at), on ? "눌러서 끄기" : "눌러서 켜기",
                    switchFrame(x + CELL_W - 6 - 32, y + 2));
        }

        // 두 칸 사이 틈 (x 226~229) 으로 보이는 패널 구분선 (y 142) 을 덮는다
        c.image("menu/ui/paper_3", ROW_X + CELL_W, 142);
        c.image("menu/ui/paper_3", ROW_X + CELL_W + 1, 142);
        c.button("paper", 52, "돌아가기", ROW_X + 2, NAV_Y, INK, p -> act.page(p, -1));
        int right = ROW_X + ROW_W - 2;
        c.button("paper", 20, ">", right - 20, NAV_Y, INK, at + 1 < pages ? p -> act.page(p, at + 1) : null);
        c.centered((at + 1) + "/" + pages, right - 20 - 32, 32, NAV_Y + 6, INK);
        c.button("paper", 20, "<", right - 20 - 32 - 20, NAV_Y, INK, at > 0 ? p -> act.page(p, at - 1) : null);
        return c.b.build();
    }

    private static final class Canvas {
        final Map<String, Glyph> g;
        final CoreMenuBuilder b = CoreMenu.builder(ID).title(Component.text("설정"))
                .theme(ThemeColour.DARK).noBackground().size(MainMenu.WIDTH, MainMenu.HEIGHT);
        int ids;

        Canvas(Map<String, Glyph> g) {
            this.g = g;
        }

        void image(String id, int x, int y) {
            b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).add();
        }

        /** 바닐라 아이템 아이콘 ({@code item/<key>}, 나머지 2 자리만), 없으면 "?" 아이콘. */
        void item(String key, int x, int y) {
            Glyph icon = g.get("item/" + key);
            if (icon != null && !icon.supportsOffset(Math.floorMod(y, 9))) icon = null;
            image(icon == null ? "menu/ui/unknown_item" : icon.id(), x, y);
        }

        void click(int x, int y, int w, int h, Consumer<Player> onClick, String hover) {
            click(x, y, w, h, onClick, hover, null);
        }

        /** {@code frame} = {x, y, w, h}: 마우스 올림 테두리를 그릴 자리 (null 이면 누르는 칸 전체). */
        void click(int x, int y, int w, int h, Consumer<Player> onClick, String hover, int[] frame) {
            var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick);
            if (frame != null) spot.frame(frame[0], frame[1], frame[2], frame[3]);
            if (hover != null) spot.hover(HoverEvent.showText(Component.text(hover, WHITE)));
            spot.add();
        }

        void text(String value, int x, int y, TextColor color) {
            Component text = Component.text(value, color);
            b.label("txt" + ids++, text).position(x, y)
                    .size(Math.max(1, Math.min(TextWidths.width(text), MainMenu.WIDTH - x)), 9).add();
        }

        /** {@code max} px 를 넘으면 "…" 로 자른다. */
        void fitted(String value, int x, int y, int max, TextColor color) {
            text(TitleMenu.Canvas.cut(value, max), x, y, color);
        }

        void right(String value, int rightX, int y, TextColor color) {
            text(value, rightX - TextWidths.width(Component.text(value)), y, color);
        }

        void centered(String value, int x, int width, int y, TextColor color) {
            text(value, x + (width - TextWidths.width(Component.text(value))) / 2, y, color);
        }

        void button(String kind, int width, String label, int x, int y, TextColor color, Consumer<Player> onClick) {
            image("dex/ui/btn_" + kind + "_" + width, x, y);
            centered(label, x, width, y + 6, onClick == null ? DIM : color);
            if (onClick != null) click(x, y, width, 20, onClick, null, new int[]{x, y, width, 20});
        }
    }
}
