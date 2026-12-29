package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * The equipment screen (main menu 장비): what the player wears on the left, what fits the chosen slot on the right.
 * Tab 장비 has a real slot and a look slot for each part of the body with a check: on, the look slot is seen
 * instead of the real one (nothing at all when it is empty); tab 장신구 has the
 * seven accessories and, while none is chosen, the stats. Pure drawing: the items and the moves are {@link AccessoryBridge}'s.
 *
 * <p>Item icons have one font provider, so every icon's top is at y % 9 == 2: rows are 27 px and cards 36 px apart.
 * Pictures: {@code tools/skin_art.py} equipment().</p>
 */
final class EquipmentMenu {
    static final String ID = "kokonut-equipment";
    static final int WIDTH = 480, ICON_Y = 65, ROW = 27, CARD = 36, ROWS = 7, CARDS = 5;
    private static final int LEFT = 16, GEAR = 57, LOOK = 160, CHECK = 234, WORN = 81, RIGHT = 272, END = 468, LIST = 264, HEAD_Y = 45;
    private static final TextColor NONE = TextColor.color(0x7E8A95);

    enum Page { GEAR("장비"), ACCESSORY("장신구");
        final String label;
        Page(String label) { this.label = label; }
    }

    /** Every slot of the screen; {@code row} is its row on its page, {@code id} the slot's name for {@link AccessoryBridge}. */
    enum Slot {
        HEAD(Page.GEAR, 0, false, "머리 장비", "head", "HEAD"), CHEST(Page.GEAR, 1, false, "몸 장비", "chest", "CHEST"),
        WINGS(Page.GEAR, 2, false, "등 장비", "wings", "elytra_1"), LEGS(Page.GEAR, 3, false, "다리 장비", "legs", "LEGS"),
        FEET(Page.GEAR, 4, false, "발 장비", "feet", "FEET"),
        HEAD_LOOK(Page.GEAR, 0, true, "머리 외형", "head", "costume_head"), CHEST_LOOK(Page.GEAR, 1, true, "몸 외형", "chest", "costume_chest"),
        BACK_LOOK(Page.GEAR, 2, true, "등 외형", "back", "costume_back"), LEGS_LOOK(Page.GEAR, 3, true, "다리 외형", "legs", "costume_legs"),
        FEET_LOOK(Page.GEAR, 4, true, "발 외형", "feet", "costume_feet"), RIGHT_LOOK(Page.GEAR, 5, true, "오른손 외형", "right", "costume_right"),
        LEFT_LOOK(Page.GEAR, 6, true, "왼손 외형", "left", "costume_left"),
        NECKLACE(Page.ACCESSORY, 0, false, "목걸이", "necklace", "necklace_1"), RING_1(Page.ACCESSORY, 1, false, "반지 1", "ring", "ring_1"),
        RING_2(Page.ACCESSORY, 2, false, "반지 2", "ring", "ring_2"), RING_3(Page.ACCESSORY, 3, false, "반지 3", "ring", "ring_3"),
        ARTIFACT_1(Page.ACCESSORY, 4, false, "아티팩트 1", "artifact", "artifact_1"), ARTIFACT_2(Page.ACCESSORY, 5, false, "아티팩트 2", "artifact", "artifact_2"),
        RUNE(Page.ACCESSORY, 6, false, "룬", "rune", "rune_1");

        final Page page;
        final int row;
        final boolean look;
        final String title, empty, id;

        Slot(Page page, int row, boolean look, String title, String empty, String id) {
            this.page = page;
            this.row = row;
            this.look = look;
            this.title = title;
            this.empty = empty;
            this.id = id;
        }

        /** One of the four real armour slots. */
        boolean armor() { return page == Page.GEAR && !look && this != WINGS; }
    }

    /** The rows of the 장비 page. */
    static final List<String> PARTS = List.of("머리", "몸", "등", "다리", "발", "오른손", "왼손");

    /** A drawn item: icon glyph, its tint (dyed leather) or null, name, stats of an accessory, and its tooltip. */
    record Item(String icon, @Nullable TextColor tint, String name, List<Stat> stats, @Nullable HoverEventSource<?> tooltip) {}

    /** {@code bonus} is what the accessories add, "" for nothing. */
    record Stat(String name, String value, String bonus) {}

    /**
     * {@code owned}: what fits {@code chosen}, the worn one first when {@code wearing}. {@code chosen} is null only on the
     * 장신구 page, which then shows {@code stats}.
     */
    record View(Page page, @Nullable Slot chosen, Map<Slot, Item> worn, Set<Slot> shown, Set<Slot> locked, List<Item> owned,
                boolean wearing, int list, List<Stat> stats) {
        int perList() { return page == Page.GEAR ? ROWS : CARDS; }
        int lists() { return Math.max(1, (owned.size() + perList() - 1) / perList()); }
    }

    interface Actions {
        void page(Player p, Page page);
        void choose(Player p, Slot slot);
        void check(Player p, Slot slot);
        /** {@code index} in {@link View#owned}. */
        void wear(Player p, int index);
        void takeOff(Player p);
        void list(Player p, int list);
        void close(Player p);
    }

    private EquipmentMenu() {
    }

    static boolean ready(Map<String, Glyph> g) {
        return Skin.ready(g, Skin.Field.GEAR) && g.containsKey("equip/cell_106") && g.containsKey("equip/empty_wings");
    }

    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        TitleMenu.Canvas c = new TitleMenu.Canvas(g, ID, "장비", WIDTH);
        Skin.field(c.b, g, Skin.Field.GEAR);
        Skin.tabs(c.b, g, LEFT, Arrays.stream(Page.values())
                .map(page -> page == v.page() ? Tab.open(page.label) : new Tab(page.label, p -> act.page(p, page))).toList());
        Skin.close(c.b, g, END, act::close);
        if (v.page() == Page.GEAR) gear(c, v, act);
        else for (Slot slot : Slot.values()) if (slot.page == Page.ACCESSORY) {
            int y = ICON_Y + slot.row * ROW;
            boolean on = slot == v.chosen();
            if (on) c.image("equip/row_236", 10, y - 5);
            c.text(slot.title, 20, y + 4, on ? INK : DIM);
            cell(c, v, slot, WORN, y, 138);
            c.click(10, y - 5, 236, 26, p -> act.choose(p, slot), tooltip(v, slot));
        }
        if (v.chosen() == null) stats(c, v.stats());
        else list(c, v, act);
        return c.b.build();
    }

    private static void gear(TitleMenu.Canvas c, View v, Actions act) {
        c.text("장비", GEAR, HEAD_Y, DIM);
        c.text("외형", LOOK, HEAD_Y, DIM);
        for (int row = 0; row < PARTS.size(); row++)
            c.text(PARTS.get(row), LEFT, ICON_Y + row * ROW + 4, v.chosen() != null && v.chosen().row == row ? INK : DIM);
        for (Slot slot : Slot.values()) {
            if (slot.page != Page.GEAR) continue;
            int x = slot.look ? LOOK : GEAR, y = ICON_Y + slot.row * ROW, width = slot.look ? 78 : 106;
            if (slot == v.chosen()) c.image("equip/cell_" + width, x - 6, y - 5);
            cell(c, v, slot, x, y, slot.look ? 49 : 77);
            c.click(x - 6, y - 5, width - 4, 26, p -> act.choose(p, slot), tooltip(v, slot));
            if (!slot.look) continue;
            if (v.locked().contains(slot)) c.image("equip/lock", CHECK, y);
            else if (slot != Slot.RIGHT_LOOK && slot != Slot.LEFT_LOOK || v.worn().containsKey(slot)) { // an empty hand has nothing to hide
                c.image(v.shown().contains(slot) ? "equip/check_on" : "equip/check_off", CHECK, y);
                c.click(CHECK, y, 16, 16, p -> act.check(p, slot), null);
            }
        }
    }

    /** A slot with what is in it, its icon at ({@code x}, {@code y}). */
    private static void cell(TitleMenu.Canvas c, View v, Slot slot, int x, int y, int width) {
        Item item = v.worn().get(slot);
        c.image(slot == v.chosen() ? "equip/slot_on" : "equip/slot", x - 1, y - 1);
        if (item == null) c.image("equip/empty_" + slot.empty, x, y);
        else icon(c, item, x, y);
        c.fitted(item == null ? "없음" : item.name(), x + 21, y + 4, width, item == null ? slot == v.chosen() ? DIM : NONE : INK);
    }

    private static void icon(TitleMenu.Canvas c, Item item, int x, int y) {
        if (item.tint() == null) c.image(item.icon(), x, y);
        else c.tinted(item.icon(), x, y, item.tint());
    }

    private static @Nullable HoverEventSource<?> tooltip(View v, Slot slot) {
        Item item = v.worn().get(slot);
        return item == null ? null : item.tooltip();
    }

    private static void stats(TitleMenu.Canvas c, List<Stat> stats) {
        c.text("스탯", RIGHT, HEAD_Y, INK);
        for (int i = 0; i < stats.size(); i++) {
            Stat stat = stats.get(i);
            int y = 63 + i * 15;
            c.text(stat.name(), RIGHT, y, DIM);
            c.right(stat.value(), 418, y, INK);
            if (!stat.bonus().isEmpty()) c.right(stat.bonus(), END, y, sign(stat.bonus()));
        }
    }

    private static TextColor sign(String value) {
        return value.startsWith("-") ? RED : GREEN;
    }

    private static void list(TitleMenu.Canvas c, View v, Actions act) {
        c.text(v.chosen().title, RIGHT, HEAD_Y, INK);
        c.right(v.owned().size() + "개", END, HEAD_Y, DIM);
        boolean cards = v.page() == Page.ACCESSORY;
        int from = v.list() * v.perList();
        for (int i = 0; i < v.perList() && from + i < v.owned().size(); i++) {
            int index = from + i, y = ICON_Y + i * (cards ? CARD : ROW), nameY = cards ? y - 1 : y + 4;
            Item item = v.owned().get(index);
            boolean worn = v.wearing() && index == 0;
            if (cards) c.image(worn ? "equip/card_on" : "equip/card", LIST, y - 8);
            else if (worn) c.image("skin/row_206_26", LIST, y - 5);
            c.image("equip/slot", 274, y - 1);
            icon(c, item, 275, y);
            int state = TextWidths.width(Component.text("착용 중"));
            c.fitted(item.name(), 300, nameY, (worn ? 460 - state : END) - 302, INK);
            if (worn) c.right("착용 중", 464, nameY, GREEN);
            if (cards) stats(c, item.stats(), y + 11);
            c.click(LIST, cards ? y - 8 : y - 5, 206, cards ? 33 : 26, p -> { if (!worn) act.wear(p, index); }, item.tooltip());
        }
        if (v.lists() > 1) {
            c.button("paper", 20, "<", RIGHT, DressingRoom.BUTTON_Y, INK, v.list() > 0 ? p -> act.list(p, v.list() - 1) : null);
            c.centered((v.list() + 1) + "/" + v.lists(), RIGHT + 20, 32, DressingRoom.BUTTON_Y + 6, INK);
            c.button("paper", 20, ">", RIGHT + 52, DressingRoom.BUTTON_Y, INK, v.list() + 1 < v.lists() ? p -> act.list(p, v.list() + 1) : null);
        }
        if (v.wearing()) c.button("paper", 52, "벗기", END - 52, DressingRoom.BUTTON_Y, INK, act::takeOff);
    }

    /** An accessory's stats in one line; what does not fit becomes "…" (the tooltip has all). */
    private static void stats(TitleMenu.Canvas c, List<Stat> stats, int y) {
        int x = 300, more = TextWidths.width(Component.text("…"));
        for (int i = 0; i < stats.size(); i++) {
            Stat stat = stats.get(i);
            String text = stat.name() + " " + stat.value();
            int width = TextWidths.width(Component.text(text));
            if (x + width > END - 4 - (i == stats.size() - 1 ? 0 : 9 + more)) {
                c.text("…", x, y, DIM);
                return;
            }
            c.text(text, x, y, sign(stat.value()));
            x += width + 9;
        }
    }
}
