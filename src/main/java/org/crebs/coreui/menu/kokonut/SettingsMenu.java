package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.style.ThemeColour;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * 메인 메뉴 → 설정. 공통 모양 ({@link Skin}) 의 한 장 화면에 설정 줄 목록: 아이콘 · 이름 · 설명 · 오른쪽 켜짐/꺼짐.
 * 스위치 그림은 없고 줄 자체가 켜진다: 켜진 줄은 목록에서 고른 줄처럼 밝고 ({@code menu/ui/setting_on_0|1}), 꺼진 줄은 어둡고
 * 아이콘과 이름도 흐리다. 줄 어디를 눌러도 바로 바뀐다. 값은 {@link PlayerSettings}. {@link #ROWS_PER_PAGE} 줄을 넘으면
 * 다음 쪽에 이어 그리고 위에 "&lt; 1/2 &gt;" 쪽 넘김을 둔다.
 * <p>
 * "자세히" 버튼이 있는 줄은 여러 항목을 묶은 것: 저사양 모드 ({@link #buildLow}), 체력바·숙련도 ({@link Group}, 줄은 전체
 * 켜기/끄기), 작업 블록 시각 효과 (kokonut_ineteraction 의 {@link VisualEffects}, {@link #buildVisual}, 두 칸 x 여섯 줄씩 넘김).
 * <p>
 * 바탕 그림의 이음매 (y 256) 를 걸치는 것은 없어야 한다 ({@code tools/MenuPreview.java} 가 알려 준다).
 */
public final class SettingsMenu {
    static final String ID = "kokonut-settings";
    private static final int ROW_X = 14, ROW_W = 428, ROW_H = 30, ROW_STEP = 36;
    /** 줄 오른쪽 끝 켜짐/꺼짐 글자 자리. */
    private static final int STATE_W = 46;
    /** 꺼진 줄의 아이콘에 곱하는 색. */
    private static final TextColor UNLIT = TextColor.color(0x7A7A7A);
    /** 첫 줄 y 와 한 쪽의 줄 수 (58 .. 202, 끝 232). 줄 y 는 9 로 나눈 나머지가 4 (아이콘 y+7 이 바닐라 아이템 글리프 자리). */
    private static final int LIST_Y = 58, ROWS_PER_PAGE = 5;
    /** 설정 쪽 넘김 버튼 y: 머리말 오른쪽 (첫 줄 58 위). */
    private static final int NAV_SETTINGS_Y = 33;
    /**
     * 시각 효과 쪽: 칸 212x24 두 줄(x 14 · 230). 칸 y 는 9 로 나눈 나머지가 7 (아이콘 y+4 가 바닐라 아이템 글리프가
     * 그려지는 나머지 2 자리).
     */
    private static final int[] CELL_Y = {70, 97, 124, 151, 178, 205};
    private static final int CELL_W = 212, CELL_H = 24, PER_PAGE = CELL_Y.length * 2, NAV_Y = 258;
    /** {@link Actions#page} 값: 저사양 모드 "자세히" 쪽. 줄 y 는 설정 쪽처럼 9 로 나눈 나머지가 4. */
    static final int LOW_PAGE = 1000;
    private static final int LOW_Y = 67;
    static final List<Setting> LOW = List.of(Setting.LOW_BIRDS, Setting.LOW_NPC, Setting.LOW_MENU, Setting.LOW_CHEST);
    /** 한 줄로 묶어 보여주는 항목들. 줄은 첫 항목 자리에 나오고 "자세히" 쪽은 {@link #page}. */
    enum Group {
        HEALTH_BAR("체력바", "보거나 때릴 때 머리 위에 체력바를 보여줍니다.", "menu/icon/hpbar",
                List.of(Setting.MOB_HEALTH_BAR, Setting.PLAYER_HEALTH_BAR)),
        SKILL("숙련도", "숙련도 경험치를 얻을 때 나오는 표시와 소리입니다.", "menu/icon/skill_xp",
                List.of(Setting.SKILL_XP_HUD, Setting.SKILL_XP_SOUND));

        final String label, description, icon;
        final List<Setting> settings;

        Group(String label, String description, String icon, List<Setting> settings) {
            this.label = label;
            this.description = description;
            this.icon = icon;
            this.settings = settings;
        }

        /** {@link Actions#page} 값. */
        int page() { return LOW_PAGE + 1 + ordinal(); }

        static @Nullable Group of(Setting setting) {
            for (Group group : values()) if (group.settings.contains(setting)) return group;
            return null;
        }

        static @Nullable Group at(int page) {
            for (Group group : values()) if (group.page() == page) return group;
            return null;
        }
    }

    /** 설정 줄 순서. 끝에는 시각 효과 줄 ({@code null}). 저사양 모드는 느린 사람이 바로 찾게 맨 위. */
    static List<@Nullable Setting> rows(boolean visual) {
        List<@Nullable Setting> out = new ArrayList<>();
        out.add(Setting.LOW_SPEC);
        for (Setting s : Setting.values()) {
            Group group = Group.of(s);
            if (s != Setting.LOW_SPEC && !LOW.contains(s) && (group == null || group.settings.getFirst() == s)) out.add(s);
        }
        if (visual) out.add(null);
        return out;
    }

    static final String VISUAL_ICON = "menu/icon/visual";

    private SettingsMenu() {
    }

    /** 줄 왼쪽에 그릴 16 px 아이콘 글리프. */
    static String icon(Setting setting) {
        return switch (setting) {
            case SELL_PRICE -> "menu/icon/silver";
            case SCREEN_WARNING -> "menu/icon/setting";
            case MOB_HEALTH_BAR -> "menu/icon/hpbar";
            case PLAYER_HEALTH_BAR -> "menu/icon/hpbar_player";
            case LOW_SPEC -> "item/feather";
            case LOW_BIRDS -> "menu/icon/butterfly";
            case LOW_NPC -> "menu/icon/npc";
            case LOW_MENU -> "item/book";
            case LOW_CHEST -> "item/barrel";
            case SKILL_XP_HUD -> "menu/icon/skill_xp";
            case SKILL_XP_SOUND -> "menu/icon/skill_sound";
            case LEAP_ANIMATION -> "menu/icon/leap";
            case SKILL_HUD -> "menu/icon/quest";
        };
    }

    /** 시각 효과 줄·쪽에 그릴 값. {@code on}: 항목별 켜짐 (entries 와 같은 순서). */
    record Visual(List<VisualEffects.Entry> entries, List<Boolean> on, boolean anyOn) {}

    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Field.ONE) || !g.containsKey("menu/ui/setting_on_0") || !g.containsKey("menu/ui/setting_row_0")
                || !g.containsKey("menu/ui/setting_cell") || !g.containsKey(VISUAL_ICON) || !g.containsKey("menu/icon/setting")) return false;
        for (Setting s : Setting.values()) if (!g.containsKey(icon(s))) return false;
        show(coreUi, player, -1);
        return true;
    }

    /** {@code page} -1, -2 .. = 설정 1, 2 .. 쪽 ({@link #settingsPage}), 0.. = 시각 효과 쪽. */
    private static void show(CoreUi coreUi, Player player, int page) {
        if (!player.isOnline()) return;
        Visual visual = visual(player);
        Actions act = new Actions() {
            public void toggle(Player p, Setting s, int from) {
                boolean on = !PlayerSettings.on(p.getUniqueId(), s);
                PlayerSettings.set(p.getUniqueId(), s, on);
                click(p, on);
                if (s == Setting.SELL_PRICE) SellPriceLore.refresh(p);
                show(coreUi, p, from);
            }
            public void groupAll(Player p, Group group, int from) {
                boolean on = group.settings.stream().noneMatch(s -> PlayerSettings.on(p.getUniqueId(), s));
                for (Setting s : group.settings) PlayerSettings.set(p.getUniqueId(), s, on);
                click(p, on);
                show(coreUi, p, from);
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
        if (page == LOW_PAGE) coreUi.open(player, buildLow(g, on, visual != null, act));
        else if (Group.at(page) != null) coreUi.open(player, buildGroup(g, Group.at(page), on, visual != null, act));
        else coreUi.open(player, page < 0 || visual == null
                ? build(g, on, visual, page < 0 ? -1 - page : 0, act) : buildVisual(g, visual, page, act));
    }

    /** 설정 {@code index} 번째 쪽 (0부터) 을 {@link Actions#page} 값으로. */
    static int settingsPage(int index) {
        return -1 - index;
    }

    /** 설정 쪽 수. */
    static int settingsPages(@Nullable Visual visual) {
        return (rows(visual != null).size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE;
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
        /** {@code from}: 다시 그릴 설정 쪽 ({@link #settingsPage}). */
        void toggle(Player p, Setting setting, int from);
        /** 묶은 항목 전체 켜기/끄기. */
        void groupAll(Player p, Group group, int from);
        /** 시각 효과 전체 켜기/끄기; {@code from} 은 다시 그릴 쪽 (-1 = 첫 쪽). */
        void visualAll(Player p, int from);
        /** 시각 효과 {@code index} 번 항목 켜기/끄기. */
        void visualOne(Player p, int index, int from);
        /** -1, -2 .. = 설정 쪽 ({@link #settingsPage}), 0.. = 시각 효과 쪽, {@link #LOW_PAGE} = 저사양 모드 쪽, {@link Group#page} = 묶은 항목 쪽. */
        void page(Player p, int page);
        void main(Player p);
        void close(Player p);
    }

    /** 바탕 · 제목 줄 · 닫기 (두 쪽 공통). 제목 줄: 설정, 시각 효과 (있을 때), 메인 메뉴로. */
    private static Canvas frame(Map<String, Glyph> g, boolean visual, boolean visualOpen, Actions act) {
        Canvas c = new Canvas(g);
        Skin.field(c.b, g, Field.ONE);
        List<Tab> tabs = new ArrayList<>();
        tabs.add(visualOpen ? new Tab("설정", p -> act.page(p, -1)) : Tab.open("설정"));
        if (visual) tabs.add(visualOpen ? Tab.open("시각 효과") : new Tab("시각 효과", p -> act.page(p, 0)));
        tabs.add(new Tab("메인 메뉴", act::main));
        Skin.tabs(c.b, g, ROW_X, tabs);
        Skin.close(c.b, g, ROW_X + ROW_W, act::close);
        return c;
    }

    /** 설정 첫 쪽 (미리보기 호환). */
    static CoreMenu build(Map<String, Glyph> g, Predicate<Setting> on, @Nullable Visual visual, Actions act) {
        return build(g, on, visual, 0, act);
    }

    /**
     * 설정 {@code index} 번째 쪽 (0부터). {@code on}: 지금 켜져 있는지 (미리보기는 Player 없이 그린다).
     * {@code visual} null = 시각 효과 줄 없음. {@link #ROWS_PER_PAGE} 줄까지 그리고 넘친 줄은 다음 쪽에,
     * 쪽이 둘 이상이면 위에 쪽 넘김.
     */
    static CoreMenu build(Map<String, Glyph> g, Predicate<Setting> on, @Nullable Visual visual, int index, Actions act) {
        Canvas c = frame(g, visual != null, false, act);
        int pages = settingsPages(visual);
        int at = Math.clamp(index, 0, pages - 1);
        int self = settingsPage(at);
        List<@Nullable Setting> rows = rows(visual != null);
        int from = at * ROWS_PER_PAGE, y = LIST_Y;
        for (Setting s : rows.subList(from, Math.min(rows.size(), from + ROWS_PER_PAGE))) {
            Group group = s == null ? null : Group.of(s);
            if (s == null) {
                row(c, VISUAL_ICON, "작업 블록 시각 효과", "모루·제작대 같은 작업 블록 위에 보이는 효과입니다.", visual.anyOn(), y);
                details(c, y, p -> act.page(p, 0), p -> act.visualAll(p, self));
            } else if (group != null) {
                row(c, group.icon, group.label, group.description, group.settings.stream().anyMatch(on), y);
                details(c, y, p -> act.page(p, group.page()), p -> act.groupAll(p, group, self));
            } else {
                row(c, icon(s), s.label, s.description, on.test(s), y);
                if (s == Setting.LOW_SPEC) details(c, y, p -> act.page(p, LOW_PAGE), p -> act.toggle(p, s, self));
                else c.click(ROW_X, y, ROW_W, ROW_H, p -> act.toggle(p, s, self));
            }
            y += ROW_STEP;
        }
        if (pages > 1) {
            // 쪽 넘김: 머리말 오른쪽 "< 1/2 >" (시각 효과 쪽 아래 넘김과 같은 모양)
            int right = ROW_X + ROW_W - 2;
            c.button("paper", 20, ">", right - 20, NAV_SETTINGS_Y, INK, at + 1 < pages ? p -> act.page(p, settingsPage(at + 1)) : null);
            c.centered((at + 1) + "/" + pages, right - 20 - 32, 32, NAV_SETTINGS_Y + 6, INK);
            c.button("paper", 20, "<", right - 20 - 32 - 20, NAV_SETTINGS_Y, INK, at > 0 ? p -> act.page(p, settingsPage(at - 1)) : null);
        }
        return c.b.build();
    }

    /** "자세히" 버튼 (항목별 쪽) 은 켜짐 글자 왼쪽, 줄의 나머지는 다른 줄처럼 켜기/끄기 (전체). */
    private static void details(Canvas c, int y, Consumer<Player> more, Consumer<Player> toggle) {
        int bx = ROW_X + ROW_W - STATE_W - 36, end = bx + 36;
        int[] whole = {ROW_X, y, ROW_W, ROW_H};
        c.button("paper", 36, "자세히", bx, y + 5, INK, more);
        c.click(ROW_X, y, bx - ROW_X, ROW_H, toggle, whole);
        c.click(end, y, ROW_X + ROW_W - end, ROW_H, toggle, whole);
    }

    /** 묶은 항목 쪽: 머리말 + 전체 켜기/끄기, 항목 줄, 돌아가기. */
    static CoreMenu buildGroup(Map<String, Glyph> g, Group group, Predicate<Setting> on, boolean visual, Actions act) {
        Canvas c = frame(g, visual, false, act);
        c.text(group.label, 16, 38, INK);
        c.button("paper", 52, group.settings.stream().anyMatch(on) ? "모두 끄기" : "모두 켜기", ROW_X + ROW_W - 52, 32, INK, p -> act.groupAll(p, group, group.page()));
        int y = LOW_Y;
        for (Setting s : group.settings) {
            row(c, icon(s), s.label, s.description, on.test(s), y);
            c.click(ROW_X, y, ROW_W, ROW_H, p -> act.toggle(p, s, group.page()));
            y += ROW_STEP;
        }
        c.button("paper", 52, "돌아가기", ROW_X + 2, NAV_Y, INK, p -> act.page(p, -1));
        return c.b.build();
    }

    /** 저사양 모드 쪽: 머리말 + 모드 켜기/끄기, 세부 항목 줄, 돌아가기. 모드가 꺼져 있으면 항목은 흐리고 눌리지 않는다. */
    static CoreMenu buildLow(Map<String, Glyph> g, Predicate<Setting> on, boolean visual, Actions act) {
        Canvas c = frame(g, visual, false, act);
        boolean mode = on.test(Setting.LOW_SPEC);
        c.text(Setting.LOW_SPEC.label, 16, 38, INK);
        c.button("paper", 52, mode ? "모드 끄기" : "모드 켜기", ROW_X + ROW_W - 52, 32, INK, p -> act.toggle(p, Setting.LOW_SPEC, LOW_PAGE));
        int y = LOW_Y;
        for (Setting s : LOW) {
            row(c, icon(s), s.label, s.description, mode && on.test(s), y);
            if (mode) c.click(ROW_X, y, ROW_W, ROW_H, p -> act.toggle(p, s, LOW_PAGE));
            y += ROW_STEP;
        }
        c.button("paper", 52, "돌아가기", ROW_X + 2, NAV_Y, INK, p -> act.page(p, -1));
        return c.b.build();
    }

    /** 설정 한 줄 그림: 켜진 줄은 밝은 바탕, 꺼진 줄은 어두운 바탕에 흐린 아이콘과 이름. 오른쪽 끝에 켜짐/꺼짐. */
    private static void row(Canvas c, String icon, String label, String description, boolean on, int y) {
        String back = on ? "menu/ui/setting_on_" : "menu/ui/setting_row_";
        c.image(back + 0, ROW_X, y);
        c.image(back + 1, ROW_X + ROW_W / 2, y);
        c.image(icon, ROW_X + 8, y + 7, on ? null : UNLIT);
        c.text(label, ROW_X + 32, y + 5, on ? INK : DIM);
        c.text(description, ROW_X + 32, y + 17, on ? BODY : DIM);
        c.right(on ? "켜짐" : "꺼짐", ROW_X + ROW_W - 10, y + 11, on ? INK : DIM);
    }

    /** 시각 효과 쪽: 머리말 + 전체 켜기/끄기, 항목 칸 (두 칸 x 여섯 줄, 켜진 칸이 밝다), 아래에 돌아가기 · 쪽 넘김. */
    static CoreMenu buildVisual(Map<String, Glyph> g, Visual v, int page, Actions act) {
        Canvas c = frame(g, true, true, act);
        int pages = Math.max(1, (v.entries().size() + PER_PAGE - 1) / PER_PAGE);
        int at = Math.clamp(page, 0, pages - 1);
        c.text("작업 블록 시각 효과", 16, 38, INK);
        c.button("paper", 52, v.anyOn() ? "모두 끄기" : "모두 켜기", ROW_X + ROW_W - 52, 32, INK, p -> act.visualAll(p, at));

        for (int i = 0; i < PER_PAGE; i++) {
            int index = at * PER_PAGE + i;
            if (index >= v.entries().size()) break;
            VisualEffects.Entry e = v.entries().get(index);
            boolean on = v.on().get(index);
            int x = i % 2 == 0 ? ROW_X : ROW_X + ROW_W - CELL_W, y = CELL_Y[i / 2];
            c.image(on ? "menu/ui/setting_cell_on" : "menu/ui/setting_cell", x, y);
            c.item(e.icon(), x + 6, y + 4, on ? null : UNLIT);
            c.fitted(e.name(), x + 28, y + 8, CELL_W - 28 - 38, on ? INK : DIM);
            c.right(on ? "켜짐" : "꺼짐", x + CELL_W - 8, y + 8, on ? INK : DIM);
            c.click(x, y, CELL_W, CELL_H, p -> act.visualOne(p, index, at));
        }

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
                .theme(ThemeColour.DARK).noBackground().size(WIDTH, HEIGHT);
        int ids;

        Canvas(Map<String, Glyph> g) {
            this.g = g;
        }

        void image(String id, int x, int y) {
            image(id, x, y, null);
        }

        void image(String id, int x, int y, @Nullable TextColor tint) {
            var image = b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y);
            if (tint != null) image.tint(tint);
            image.add();
        }

        /** 바닐라 아이템 아이콘 ({@code item/<key>}, 나머지 2 자리만), 없으면 "?" 아이콘. */
        void item(String key, int x, int y, @Nullable TextColor tint) {
            Glyph icon = g.get("item/" + key);
            if (icon != null && !icon.supportsOffset(Math.floorMod(y, 9))) icon = null;
            image(icon == null ? "menu/ui/unknown_item" : icon.id(), x, y, tint);
        }

        void click(int x, int y, int w, int h, Consumer<Player> onClick) {
            click(x, y, w, h, onClick, null);
        }

        /**
         * {@code frame} = {x, y, w, h}: 마우스 올림 테두리를 그릴 자리 (null 이면 누르는 칸 전체).
         * 툴팁 문구는 달지 않는다: 마우스 올림 테두리만으로 누르는 곳임을 알 수 있다 ("눌러서 끄기" 같은 안내 불필요).
         */
        void click(int x, int y, int w, int h, Consumer<Player> onClick, int[] frame) {
            var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick);
            if (frame != null) spot.frame(frame[0], frame[1], frame[2], frame[3]);
            spot.add();
        }

        void text(String value, int x, int y, TextColor color) {
            Component text = Component.text(value, color);
            b.label("txt" + ids++, text).position(x, y)
                    .size(Math.max(1, Math.min(TextWidths.width(text), WIDTH - x)), 9).add();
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
            centered(label, x, width, y + 6, onClick == null ? DIM : Skin.on(kind, color));
            if (onClick != null) click(x, y, width, 20, onClick, new int[]{x, y, width, 20});
        }
    }
}
