package org.crebs.coreui.menu.emote;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.style.ThemeColour;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 감정표현 슬롯 편집 ({@code /감정표현 편집}, 휠의 "편집", 휠의 빈 칸). 왼쪽 = 내 휠 (칸을 눌러 고른다, 고른 칸은 하늘색 고리),
 * 오른쪽 = 감정표현 목록 (분류 탭·쪽 넘김, 누르면 고른 칸에 넣는다. 다른 칸에 이미 있으면 두 칸을 맞바꾼다).
 * 목록 칸에 마우스를 올리면 휠 가운데에 큰 실루엣과 이름이 뜬다 (휠과 같은 툴팁 글리프 방식, {@link EmoteMenu#hoverGlyph}).
 * <p>
 * 바꾼 칸은 바로 저장되고 {@code /감정표현} 휠에 바로 보인다. G 키 휠은 접속할 때 받은 것이라 다시 접속하거나 서버를
 * 옮기면 바뀐다 ({@link EmoteDialogSwap}).
 */
public final class EmoteEditMenu {
    static final String ID = "kokonut-emote-edit";
    static final int WIDTH = Skin.WIDTH, HEIGHT = Skin.HEIGHT, ROWS = (HEIGHT + 8) / 9;
    /** 툴팁 글리프의 x 는 480 폭 캔버스 기준이라, 그보다 좁은 메뉴는 가운데로 밀린 만큼 더한다. */
    private static final int CANVAS_LEFT = Math.max(0, 480 - WIDTH) / 2;
    /** 휠 자리 (메뉴 기준). */
    static final int WX = 13, WY = 46;
    /** 목록 칸: 왼쪽 위, 간격, 열·행 수. */
    static final int GX = 221, GY = 57, PITCH = 45, COLS = 5, GRID_ROWS = 4, PER_PAGE = COLS * GRID_ROWS;
    static final int TILE = 40, RING = 44;
    /** 분류 줄. */
    private static final int TAB_Y = 41;
    static final TextColor DIM = Skin.DIM, ACCENT = Skin.ACCENT, WHITE = Skin.INK;

    /** 화면 상태: 분류 (-1 = 전체), 쪽, 고른 칸. */
    record State(int category, int page, int slot) { }

    private EmoteEditMenu() {
    }

    public static void open(CoreUi coreUi, Player player, int slot) {
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        if (!EmoteMenu.ready(g) || !Skin.ready(g, Skin.Field.TWO)) {
            Messages.send(player, "감정표현 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
            return;
        }
        player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.4f, 1.4f);
        show(coreUi, player, new State(-1, 0, Math.clamp(slot, 0, EmoteSlots.SLOTS - 1)));
    }

    static List<EmoteCatalog.Emote> listed(Player player, int category) {
        String name = category < 0 || category >= EmoteCatalog.categories().size() ? null
                : EmoteCatalog.categories().get(category);
        return EmoteCatalog.all().stream()
                .filter(e -> name == null || e.category().equals(name))
                .filter(e -> EmoteCatalog.usable(player, e))
                .toList();
    }

    static void show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return;
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        String[] slots = EmoteSlots.get(player.getUniqueId());
        List<EmoteCatalog.Emote> list = listed(player, state.category());
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        State now = new State(state.category(), Math.clamp(state.page(), 0, pages - 1), state.slot());
        coreUi.open(player, build(coreUi, g, slots, list, pages, now));
    }

    static CoreMenu build(CoreUi coreUi, Map<String, Glyph> g, String[] slots, List<EmoteCatalog.Emote> list,
                          int pages, State state) {
        CoreMenuBuilder b = CoreMenu.builder(ID).title(Component.text("감정표현 편집")).theme(ThemeColour.DARK)
                .noBackground().size(WIDTH, HEIGHT);
        Skin.field(b, g, Skin.Field.TWO);
        Skin.tabs(b, 15, List.of(Skin.Tab.open("감정표현 편집"), new Skin.Tab("휠 열기", p -> EmoteMenu.open(coreUi, p))));
        Skin.close(b, g, 440, p -> coreUi.close(p));

        // 왼쪽: 내 휠
        b.glyph("wheel", g.get("emote/ui/wheel")).position(WX, WY).add();
        Glyph ring = g.get("emote/ui/ring");
        int sx = WX + EmoteMenu.slotX(state.slot()), sy = WY + EmoteMenu.slotY(state.slot());
        b.glyph("ring", ring).position(sx - RING / 2, sy - RING / 2).add();
        for (int i = 0; i < EmoteSlots.SLOTS; i++) {
            int cx = WX + EmoteMenu.slotX(i), cy = WY + EmoteMenu.slotY(i);
            EmoteCatalog.Emote e = EmoteMenu.emote(g, slots, i);
            Glyph icon = g.get(e == null ? "emote/ui/empty" : "emote/icon/" + e.glyphPath());
            b.glyph("slot" + i, icon).position(cx - icon.width() / 2, cy - icon.height() / 2).add();
            int slot = i;
            b.hotspot("pick" + i).position(cx - EmoteMenu.HIT / 2, cy - EmoteMenu.HIT / 2).size(EmoteMenu.HIT, EmoteMenu.HIT)
                    .onClick(p -> {
                        p.playSound(p, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.3f, 1.8f);
                        show(coreUi, p, new State(state.category(), state.page(), slot));
                    })
                    .hover(Component.text((i + 1) + "번 칸 · " + (e == null ? "비어 있음" : e.name()))).add();
        }
        EmoteCatalog.Emote selected = EmoteMenu.emote(g, slots, state.slot());
        int ccx = WX + EmoteMenu.CENTER, ccy = WY + EmoteMenu.CENTER;
        centered(b, "c1", (state.slot() + 1) + "번 칸", ccx, ccy - 16, ACCENT);
        centered(b, "c2", selected == null ? "비어 있음" : selected.name(), ccx, ccy - 4, selected == null ? DIM : WHITE);
        if (selected != null) {
            button(b, "clear", "[ 비우기 ]", ccx, ccy + 12, DIM, Component.text("이 칸을 비웁니다"), p -> {
                String[] now = EmoteSlots.get(p.getUniqueId());
                now[state.slot()] = null;
                EmoteSlots.set(p.getUniqueId(), now);
                p.playSound(p, Sound.ITEM_BUNDLE_REMOVE_ONE, SoundCategory.MASTER, 0.6f, 1f);
                show(coreUi, p, state);
            });
        }

        // 오른쪽: 분류 탭
        int tx = GX;
        List<String> categories = EmoteCatalog.categories();
        for (int c = -1; c < categories.size(); c++) {
            String name = c < 0 ? "전체" : categories.get(c);
            Component text = Component.text(name, c == state.category() ? WHITE : DIM);
            int w = TextWidths.width(text);
            b.label("cat" + c, text).position(tx, TAB_Y).size(Math.max(1, w), 9).add();
            int category = c;
            if (c == state.category()) {  // the accent line under it, from pieces of 64, 32 ... 1 px
                int x = tx, left = w;
                for (int piece = 64; piece >= 1; piece /= 2) for (; left >= piece; left -= piece, x += piece)
                    b.glyph("open" + x, Objects.requireNonNull(g.get("dex/ui/fill_" + piece))).position(x, TAB_Y + 11).add();
            }
            b.hotspot("cathit" + c).position(tx - 3, TAB_Y - 3).size(w + 6, 15)
                    .onClick(p -> {
                        p.playSound(p, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.3f, 1.6f);
                        show(coreUi, p, new State(category, 0, state.slot()));
                    }).add();
            tx += w + 12;
        }

        // 목록
        Glyph tile = g.get("emote/ui/tile"), tileOn = g.get("emote/ui/tile_on");
        List<EmoteCatalog.Emote> page = list.subList(Math.min(list.size(), state.page() * PER_PAGE),
                Math.min(list.size(), (state.page() + 1) * PER_PAGE));
        if (page.isEmpty()) {
            b.label("none", Component.text("감정표현이 없습니다", DIM)).position(GX, GY + 4).size(120, 9).add();
        }
        for (int i = 0; i < page.size(); i++) {
            EmoteCatalog.Emote e = page.get(i);
            int x = GX + (i % COLS) * PITCH, y = GY + (i / COLS) * PITCH;
            boolean equipped = indexOf(slots, e.id()) >= 0;
            b.glyph("tile" + i, equipped ? tileOn : tile).position(x, y).add();
            Glyph icon = g.get("emote/icon/" + e.glyphPath());
            if (icon != null) b.glyph("icon" + i, icon).position(x + (TILE - icon.width()) / 2, y + (TILE - icon.height()) / 2).add();
            b.hotspot("emote" + i).position(x, y).size(TILE, TILE)
                    .onClick(p -> assign(coreUi, p, state, e))
                    .hover(preview(g, e)).add();
        }

        // 쪽 넘김
        int py = GY + GRID_ROWS * PITCH + 1;
        int right = GX + (COLS - 1) * PITCH + TILE;
        if (state.page() > 0) {
            button(b, "prev", "◀ 이전", GX + 18, py, WHITE, null,
                    p -> show(coreUi, p, new State(state.category(), state.page() - 1, state.slot())));
        }
        if (state.page() < pages - 1) {
            button(b, "next", "다음 ▶", right - 18, py, WHITE, null,
                    p -> show(coreUi, p, new State(state.category(), state.page() + 1, state.slot())));
        }
        centered(b, "pages", (state.page() + 1) + " / " + pages, (GX + right) / 2, py, DIM);
        b.label("hint", Component.text("G키 휠은 다시 접속하면 바뀝니다", DIM)).position(GX, py + 16).size(right - GX, 9).add();
        return b.build();
    }

    /** 목록 칸 툴팁: 휠 가운데에 원판 + 큰 실루엣·이름. */
    private static HoverEventSource<?> preview(Map<String, Glyph> g, EmoteCatalog.Emote e) {
        Glyph big = g.get("emote/big/" + e.glyphPath());
        if (big == null) return Component.text(e.name());
        int cx = CANVAS_LEFT + WX + EmoteMenu.CENTER, cy = WY + EmoteMenu.CENTER;
        Component name = Component.empty()
                .append(EmoteMenu.hoverGlyph(g.get("emote/hover/disc"), cx - EmoteMenu.DISC / 2, cy - EmoteMenu.DISC / 2, ROWS))
                .append(EmoteMenu.hoverGlyph(big, cx - EmoteMenu.BIG_W / 2, cy - EmoteMenu.BIG_H / 2 - 2, ROWS));
        return EmoteMenu.hoverSource(name);
    }

    /** 고른 칸에 넣는다. 다른 칸에 이미 있으면 두 칸을 맞바꾼다. */
    private static void assign(CoreUi coreUi, Player p, State state, EmoteCatalog.Emote e) {
        if (!EmoteCatalog.usable(p, e)) return;
        String[] slots = EmoteSlots.get(p.getUniqueId());
        int existing = indexOf(slots, e.id());
        if (existing == state.slot()) {
            p.playSound(p, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.3f, 1.2f);
            return;
        }
        if (existing >= 0) slots[existing] = slots[state.slot()];
        slots[state.slot()] = e.id();
        EmoteSlots.set(p.getUniqueId(), slots);
        p.playSound(p, Sound.ITEM_BUNDLE_INSERT, SoundCategory.MASTER, 0.6f, 1.1f);
        show(coreUi, p, state);
    }

    static int indexOf(String[] slots, String id) {
        for (int i = 0; i < slots.length; i++) if (id.equals(slots[i])) return i;
        return -1;
    }

    private static void centered(CoreMenuBuilder b, String id, String value, int cx, int y, TextColor color) {
        Component text = Component.text(value, color);
        int w = TextWidths.width(text);
        b.label(id, text).position(cx - w / 2, y).size(Math.max(1, w), 9).add();
    }

    private static void button(CoreMenuBuilder b, String id, String value, int cx, int y, TextColor color,
                               Component hover, Consumer<Player> click) {
        Component text = Component.text(value, color);
        int w = TextWidths.width(text);
        b.label(id + "_label", text).position(cx - w / 2, y).size(Math.max(1, w), 9).add();
        var hotspot = b.hotspot(id).position(cx - w / 2 - 4, y - 3).size(w + 8, 15).onClick(click);
        if (hover != null) hotspot.hover(hover);
        hotspot.add();
    }
}
