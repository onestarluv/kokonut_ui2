package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.nickname.ColorNickCatalog;
import kr.gomsv.kokonutCore.api.nickname.NickColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * Kokonut-Core nickname colors ({@link NickColor}: vanilla, hex and gradients), one of the 꾸미기 screens (see
 * {@link TitleMenu}). Ownership ({@code kokonut.colornick.<color>}), the saved selection and the chat messages stay in
 * Core's {@link ColorNickCatalog}; this class only draws. Only load it after confirming Kokonut-Core is enabled.
 *
 * Left: a swatch for every color there is, small for those the player does not own (they can still be tried on); right:
 * the player's character with the name in the chosen color ({@link DressingRoom}).
 */
public final class ColorNickMenu {
    static final String ID = "kokonut-colornick";
    /** Swatches in a row and on a page: 24 px each on a 29 px grid. */
    static final int COLUMNS = 7, CELLS = 49;
    private static final int LEFT = DressingRoom.LEFT, PAGE = DressingRoom.PAGE, TOP = DressingRoom.TOP, GRID_Y = 47, PITCH = 29;

    /**
     * The solid colors as a rainbow, one row of the list per line: red to brown, orange to green, mint to pale blue, blue to pink,
     * then white to black.
     */
    private static final List<String> RAINBOW = List.of(
            "fad3cf", "ffb1b1", "ff8b94", "red", "ff0000", "dark_red", "a75a02",
            "ff7200", "gold", "ffbb00", "fff2cc", "yellow", "eeffb1", "dark_green",
            "green", "9dffb4", "cfffe5", "dark_aqua", "aqua", "14ccff", "c8e1f7",
            "blue", "dark_blue", "8b08fb", "dark_purple", "de9bff", "light_purple", "ffe1ff",
            "white", "gray", "dark_gray", "black");
    /** The gradients by the color they start with, in the same order. */
    private static final List<String> GRADIENTS = List.of("gradient11", "gradient3", "gradient6", "gradient10", "gradient1", "gradient9",
            "gradient7", "gradient4", "gradient5", "gradient2", "gradient8");
    /** Every color in the order of the list; null = an empty cell, so that the gradients begin on a row of their own. */
    static final List<NickColor> GRID = grid();

    /** What one frame shows. {@code equipped} and {@code selected} may be null. */
    record View(String player, PlayerHeadObjectContents head, boolean ready, boolean busy,
                List<NickColor> owned, NickColor equipped, NickColor selected, int page, boolean skinTab, boolean rim) {
        int pages() {
            return ColorNickMenu.pages();
        }
    }

    /** Per-player screen state carried between frames. */
    private record State(int page, NickColor selected) { }

    interface Actions {
        void select(Player p, NickColor color);
        void page(Player p, int page);
        void equip(Player p, NickColor color);
        void unequip(Player p);
        void titles(Player p);
        void damageSkin(Player p);
        /** Turns the edge of dark names on or off. */
        void rim(Player p);
        void close(Player p);
    }

    private ColorNickMenu() {
    }

    /**
     * {@code /별명색} and the title screen's tab: false (Core's chest GUI) while the glyphs are not loaded.
     * {@code titleTab} opens the title screen.
     */
    public static boolean open(CoreUi coreUi, ColorNickCatalog catalog, Player player, Consumer<Player> titleTab) {
        var g = coreUi.getGlyphs().all();
        if (!DressingRoom.ready(g)) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
        show(coreUi, catalog, titleTab, player, new State(0, null));
        return true;
    }

    private static void show(CoreUi coreUi, ColorNickCatalog catalog, Consumer<Player> titleTab, Player player, State state) {
        if (!player.isOnline()) return;
        boolean ready = catalog.ready(player);
        List<NickColor> owned = ready ? catalog.owned(player) : List.of();
        NickColor equipped = catalog.equipped(player);
        int page = Math.clamp(state.page(), 0, pages() - 1);
        NickColor selected = pick(owned, state.selected(), equipped);
        View view = new View(TitleMenu.displayName(player), MainMenu.head(player),
                ready, catalog.busy(player), owned, equipped, selected, page, CoreViews.damageSkinAvailable(coreUi), DressingRoom.rim(player));
        State now = new State(page, selected);
        coreUi.open(player, build(coreUi.getGlyphs().all(), view, CoreViews.afterimageTab(coreUi), new Actions() {
            public void select(Player p, NickColor color) { show(coreUi, catalog, titleTab, p, new State(now.page(), color)); }
            public void page(Player p, int to) { show(coreUi, catalog, titleTab, p, new State(to, null)); }
            public void equip(Player p, NickColor color) { change(coreUi, catalog, titleTab, p, now, color); }
            public void unequip(Player p) { change(coreUi, catalog, titleTab, p, now, null); }
            public void titles(Player p) { titleTab.accept(p); }
            public void damageSkin(Player p) { CoreViews.openDamageSkins(coreUi, p); }
            public void rim(Player p) { DressingRoom.turnRim(p); show(coreUi, catalog, titleTab, p, now); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    private static int pages() {
        return Math.max(1, (GRID.size() + CELLS - 1) / CELLS);
    }

    /** Colors added to Core later come after the ones listed here. */
    private static List<NickColor> grid() {
        List<NickColor> grid = new java.util.ArrayList<>();
        for (List<String> order : List.of(RAINBOW, GRADIENTS)) {
            boolean gradients = order == GRADIENTS;
            while (grid.size() % COLUMNS != 0) grid.add(null);
            NickColor.ALL.stream().filter(color -> color.gradient() == gradients)
                    .sorted(java.util.Comparator.comparingInt(color -> order.contains(color.id()) ? order.indexOf(color.id()) : order.size())).forEach(grid::add);
        }
        return java.util.Collections.unmodifiableList(grid);
    }

    /** The color being tried on, else the equipped one, else the first the player owns. */
    static NickColor pick(List<NickColor> owned, NickColor wanted, NickColor equipped) {
        if (wanted != null) return wanted;
        return equipped != null ? equipped : GRID.stream().filter(color -> color != null && owned.contains(color)).findFirst().orElse(null);
    }

    /** Saves through Core (which sends the chat message), shows "처리 중" meanwhile and redraws when it finishes. */
    private static void change(CoreUi coreUi, ColorNickCatalog catalog, Consumer<Player> titleTab, Player player, State state, NickColor color) {
        if (catalog.busy(player)) return;
        catalog.equip(player, color, () -> {
            if (!player.isOnline()) return;
            if (java.util.Objects.equals(catalog.equipped(player), color)) player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
            else player.playSound(player, Sound.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.8f, 1f);
            if (TitleMenu.stillOpen(coreUi, player, ID)) show(coreUi, catalog, titleTab, player, state);
        });
        if (TitleMenu.stillOpen(coreUi, player, ID)) show(coreUi, catalog, titleTab, player, state);
    }

    /** One frame; pure apart from the callbacks, so tests and offline checks can build it with sample data. */
    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        return build(g, v, null, act);
    }

    /** {@code afterimageTab} opens the 잔상 screen; null = no tab. */
    static CoreMenu build(Map<String, Glyph> g, View v, Consumer<Player> afterimageTab, Actions act) {
        TitleMenu.Canvas c = new TitleMenu.Canvas(g, ID, "색 닉네임");
        c.rim = v.rim();
        TitleMenu.chrome(c, TitleMenu.Page.COLOR, act::titles, null, v.skinTab() ? act::damageSkin : null, afterimageTab, act::close);

        c.text("색상", LEFT, TOP, INK);
        c.right(v.owned().size() + " / " + NickColor.ALL.size() + "개", LEFT + PAGE, TOP, DIM);
        if (!v.ready()) c.centered("색상 정보를 불러오는 중입니다", LEFT, PAGE, 120, DIM);
        int from = v.page() * CELLS;
        for (int i = 0; v.ready() && i < CELLS && from + i < GRID.size(); i++) {
            NickColor color = GRID.get(from + i);
            if (color == null) continue;
            boolean owned = v.owned().contains(color);
            int x = LEFT + i % COLUMNS * PITCH, y = GRID_Y + i / COLUMNS * PITCH;
            if (color.equals(v.selected())) c.image("wear/cell_on", x - 2, y - 2);
            swatch(c, color, x, y, owned);
            if (color.equals(v.equipped())) c.image("wear/worn", x + 13, y + 13);
            c.click(x - 2, y - 2, PITCH - 1, PITCH - 1, p -> act.select(p, color), HoverEvent.showText(color.apply(color.label())
                    .append(Component.text(color.equals(v.equipped()) ? "\n장착 중" : owned ? "\n보유" : "\n미보유", DIM))));
        }
        DressingRoom.pager(c, v.page(), v.pages(), act::page);

        // The stage: the character under the name in the chosen color, the color's name on the ground, the buttons.
        NickColor s = v.selected();
        boolean wearing = v.ready() && !v.busy() && v.equipped() != null;
        DressingRoom.stand(c, v.head(), null, s == null ? Component.text(v.player(), INK) : s.apply(v.player()));
        DressingRoom.rimButton(c, act::rim);
        if (s == null) {
            DressingRoom.buttons(c, null, null, wearing ? act::unequip : null);
            return c.b.build();
        }
        c.centered(s.label(), DressingRoom.CENTRE - PAGE / 2, PAGE, 219, INK);
        boolean on = s.equals(v.equipped());
        if (!v.ready() || v.busy()) DressingRoom.buttons(c, v.ready() ? "처리 중" : "준비 중", null, null);
        else if (!on && !v.owned().contains(s)) DressingRoom.buttons(c, "미보유", null, wearing ? act::unequip : null);
        else DressingRoom.buttons(c, on ? null : "장착", on ? null : p -> act.equip(p, s), wearing ? act::unequip : null);
        return c.b.build();
    }

    /** The color as a 24 px square, a gradient in six steps; one the player does not own as a 12 px square in a faint cell. */
    private static void swatch(TitleMenu.Canvas c, NickColor color, int x, int y, boolean owned) {
        if (!owned) c.image("wear/cell", x, y);
        int steps = color.gradient() ? 6 : 1, inset = owned ? 0 : 6, step = (owned ? 24 : 12) / steps;
        String piece = "wear/swatch_" + step + (owned ? "" : "_small");
        for (int i = 0; i < steps; i++) c.tinted(piece, x + inset + i * step, y + inset, at(color.stops(), steps == 1 ? 0 : i / (steps - 1f)));
    }

    /** The color {@code t} (0 to 1) along a gradient with evenly spaced stops. */
    static TextColor at(List<TextColor> stops, float t) {
        if (stops.size() == 1) return stops.getFirst();
        float along = Math.clamp(t, 0f, 1f) * (stops.size() - 1);
        int i = Math.min((int) along, stops.size() - 2);
        return TextColor.lerp(along - i, stops.get(i), stops.get(i + 1));
    }
}
