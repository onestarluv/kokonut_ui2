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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * kokonut_damage skins, one of the 꾸미기 screens (see {@link TitleMenu}). Ownership ({@code betterdamage.skin.<id>}) and
 * the selection stay in kokonut_damage ({@link DamageSkins}); this class only draws.
 *
 * Left: the owned skins, each as its own digits; right: the player's character striking a zombie, with the damage in the
 * chosen skin ({@link DressingRoom}). The digits ({@code damage/digit/<id>/<n>}, {@code damage/pop/<id>/<n>}) come from
 * the pack build (DamageSkinGlyphs).
 */
public final class DamageSkinMenu {
    static final String ID = "kokonut-damageskin";
    /** Tiles on a page, three in a row. */
    static final int CELLS = 12;
    private static final int LEFT = DressingRoom.LEFT, PAGE = DressingRoom.PAGE, TOP = DressingRoom.TOP;
    static final String PREVIEW = "123";

    /** One skin as drawn: kokonut_damage id (file name) and display name. */
    record Skin(String id, String name) {}

    /** What the screen needs from kokonut_damage. */
    interface Catalog {
        /** False while kokonut_damage is still loading the player's data. */
        boolean ready(Player player);
        List<Skin> owned(Player player);
        int total();
        /** Equipped skin id, or null. */
        String equipped(Player player);
        boolean equip(Player player, String id);
        void unequip(Player player);
    }

    /** What one frame shows. {@code equipped} and {@code selected} may be null. */
    record View(net.kyori.adventure.text.object.PlayerHeadObjectContents head, boolean ready, List<Skin> owned, int total, String equipped, Skin selected, int page, boolean colorTab) {
        int pages() {
            return Math.max(1, (owned.size() + CELLS - 1) / CELLS);
        }
    }

    private record State(int page, String selected) { }

    interface Actions {
        void select(Player p, Skin skin);
        void page(Player p, int page);
        void equip(Player p, Skin skin);
        void unequip(Player p);
        void titles(Player p);
        void colorNick(Player p);
        void close(Player p);
    }

    private DamageSkinMenu() {
    }

    /** False while the book glyphs are not loaded. {@code colorTab} may be null (no 색 닉네임 tab). */
    public static boolean open(CoreUi coreUi, Catalog catalog, Player player, Consumer<Player> titleTab, Consumer<Player> colorTab) {
        var g = coreUi.getGlyphs().all();
        if (!DressingRoom.ready(g)) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
        show(coreUi, catalog, titleTab, colorTab, player, new State(0, null));
        return true;
    }

    private static void show(CoreUi coreUi, Catalog catalog, Consumer<Player> titleTab, Consumer<Player> colorTab, Player player, State state) {
        if (!player.isOnline()) return;
        boolean ready = catalog.ready(player);
        List<Skin> owned = ready ? catalog.owned(player) : List.of();
        String equipped = catalog.equipped(player);
        int page = Math.clamp(state.page(), 0, Math.max(1, (owned.size() + CELLS - 1) / CELLS) - 1);
        Skin selected = pick(owned, page, state.selected(), equipped);
        View view = new View(MainMenu.head(player), ready, owned, catalog.total(), equipped, selected, page,
                colorTab != null);
        State now = new State(page, selected == null ? null : selected.id());
        coreUi.open(player, build(coreUi.getGlyphs().all(), view, CoreViews.afterimageTab(coreUi), new Actions() {
            public void select(Player p, Skin skin) { show(coreUi, catalog, titleTab, colorTab, p, new State(now.page(), skin.id())); }
            public void page(Player p, int to) { show(coreUi, catalog, titleTab, colorTab, p, new State(to, null)); }
            public void equip(Player p, Skin skin) {
                if (catalog.equip(p, skin.id())) {
                    p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
                    org.crebs.coreui.Messages.send(p, skin.name() + " 데미지 스킨을 장착했습니다.");
                } else {
                    p.playSound(p, Sound.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.8f, 1f);
                    org.crebs.coreui.Messages.send(p, "이 데미지 스킨을 장착할 수 없습니다.");
                }
                show(coreUi, catalog, titleTab, colorTab, p, now);
            }
            public void unequip(Player p) {
                catalog.unequip(p);
                p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 0.9f);
                org.crebs.coreui.Messages.send(p, "데미지 스킨을 해제했습니다.");
                show(coreUi, catalog, titleTab, colorTab, p, now);
            }
            public void titles(Player p) { titleTab.accept(p); }
            public void colorNick(Player p) { if (colorTab != null) colorTab.accept(p); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** The kept selection if still owned, else the equipped skin on this page, else the page's first one. */
    static Skin pick(List<Skin> owned, int page, String wanted, String equipped) {
        if (wanted != null) for (Skin s : owned) if (s.id().equals(wanted)) return s;
        List<Skin> rows = owned.subList(Math.min(owned.size(), page * CELLS), Math.min(owned.size(), (page + 1) * CELLS));
        if (equipped != null) for (Skin s : rows) if (s.id().equals(equipped)) return s;
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** One frame; pure apart from the callbacks, so tests can build it with sample data. */
    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        return build(g, v, null, act);
    }

    /** {@code afterimageTab} opens the 잔상 screen; null = no tab. */
    static CoreMenu build(Map<String, Glyph> g, View v, Consumer<Player> afterimageTab, Actions act) {
        TitleMenu.Canvas c = new TitleMenu.Canvas(g, ID, "데미지 스킨");
        TitleMenu.chrome(c, TitleMenu.Page.SKIN, act::titles, v.colorTab() ? act::colorNick : null, null, afterimageTab, act::close);

        c.text("보유 스킨", LEFT, TOP, INK);
        c.right(v.owned().size() + " / " + v.total() + "개", LEFT + PAGE, TOP, DIM);
        if (!v.ready()) c.centered("데미지 스킨 정보를 불러오는 중입니다", LEFT, PAGE, 120, DIM);
        else if (v.owned().isEmpty()) c.centered("보유한 데미지 스킨이 없습니다", LEFT, PAGE, 120, DIM);
        int from = v.page() * CELLS;
        for (int i = 0; i < CELLS && from + i < v.owned().size(); i++) {
            Skin skin = v.owned().get(from + i);
            int x = LEFT + i % 3 * 68, y = 47 + i / 3 * 52;
            boolean on = skin.id().equals(v.equipped());
            DressingRoom.tile(c, "64x48", x, y, v.selected() != null && v.selected().id().equals(skin.id()));
            int digits = digitsWidth(g, skin.id(), PREVIEW);
            if (digits > 0) digits(c, skin.id(), PREVIEW, x + 32 - digits / 2, y + 10);
            String name = TitleMenu.Canvas.cut(skin.name(), 60);
            c.centered(name, x, 64, y + 34, on ? GREEN : INK);
            if (on) c.image("wear/worn", x + 53, y + 2);
            c.click(x, y, 64, 48, p -> act.select(p, skin), HoverEvent.showText(Component.text(skin.name(), INK)
                    .append(Component.text(on ? "\n장착 중" : "\n보유", DIM))));
        }
        DressingRoom.pager(c, v.page(), v.pages(), act::page);

        // The stage: the blow with the chosen digits (the equipped or standard ones while nothing is chosen), the buttons.
        Skin s = v.selected();
        boolean wearing = v.ready() && v.equipped() != null;
        DressingRoom.strike(c, v.head(), s != null ? s.id() : v.equipped() != null ? v.equipped() : "default");
        if (s != null) c.centered(s.name(), DressingRoom.CENTRE - PAGE / 2, PAGE, 219, INK);
        boolean on = s != null && s.id().equals(v.equipped());
        if (!v.ready()) DressingRoom.buttons(c, "준비 중", null, null);
        else DressingRoom.buttons(c, s == null || on ? null : "장착", s == null || on ? null : p -> act.equip(p, s), wearing ? act::unequip : null);
        return c.b.build();
    }

    /** Width of {@code number} in the skin's digit glyphs; 0 when any digit is missing. */
    static int digitsWidth(Map<String, Glyph> g, String skin, String number) {
        int width = 0;
        for (char digit : number.toCharArray()) {
            Glyph glyph = g.get("damage/digit/" + skin + "/" + digit);
            if (glyph == null) return 0;
            width += glyph.width();
        }
        return width;
    }

    private static void digits(TitleMenu.Canvas c, String skin, String number, int x, int y) {
        for (char digit : number.toCharArray()) {
            String id = "damage/digit/" + skin + "/" + digit;
            c.image(id, x, y);
            x += Objects.requireNonNull(c.g.get(id)).width();
        }
    }
}
