package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.crebs.coreui.menu.Backdrop;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.kokonut.EquipmentMenu.*;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class EquipmentMenuTest {
    private static final List<Stat> TWO = List.of(new Stat("최대 체력", "+4", ""), new Stat("체력 회복", "-1", ""));

    private static Item item(String icon, String name, Stat... stats) { return new Item(icon, null, name, List.of(stats), null); }

    private static View view(Page page, Slot chosen, List<Item> owned, boolean wearing, int list) {
        Map<Slot, Item> worn = new EnumMap<>(Slot.class);
        worn.put(Slot.CHEST, item("item/diamond_chestplate", "아주 아주 이름이 긴 다이아몬드 흉갑"));
        worn.put(Slot.BACK_LOOK, item("nexo/backpack_explorer", "탐험가 가방"));
        worn.put(Slot.RING_1, item("item/diamond", "비취 반지"));
        List<Stat> stats = new ArrayList<>();
        for (int i = 0; i < 13; i++) stats.add(new Stat("치명타 확률", "100%", i == 6 ? "-10%" : i % 2 == 0 ? "+15%" : ""));
        return new View(page, chosen, worn, EnumSet.of(Slot.LEGS_LOOK), EnumSet.of(Slot.LEFT_LOOK), owned, wearing, list, stats);
    }

    private static List<Item> many(int count) {
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < count; i++) items.add(item("item/diamond", "아주 아주 아주 아주 아주 이름이 긴 물건 " + i, TWO.get(0), TWO.get(1), TWO.get(0), TWO.get(0)));
        return items;
    }

    private static final class Log implements Actions {
        final List<String> calls = new ArrayList<>();
        public void page(Player p, Page page) { calls.add("page " + page); }
        public void choose(Player p, Slot slot) { calls.add("choose " + slot); }
        public void check(Player p, Slot slot) { calls.add("check " + slot); }
        public void wear(Player p, int index) { calls.add("wear " + index); }
        public void takeOff(Player p) { calls.add("takeOff"); }
        public void list(Player p, int list) { calls.add("list " + list); }
        public void close(Player p) { calls.add("close"); }
    }

    private static List<String> clicks(View view) {
        Log log = new Log();
        for (var e : EquipmentMenu.build(Frames.ALL, view, log).getElements()) if (e instanceof HotspotElement spot) spot.onClick().accept(Frames.PLAYER);
        return log.calls;
    }

    private static int tab(CoreMenu menu, String name) {
        return Frames.labels(menu).stream().filter(l -> Frames.text(l).equals(name) && l.bounds().y() < 20).findFirst().orElseThrow().bounds().x();
    }

    @Test
    void everySlotCheckAndRowCanBeClicked() {
        List<String> gear = clicks(view(Page.GEAR, Slot.BACK_LOOK, many(3), true, 0));
        for (Slot slot : Slot.values()) assertEquals(slot.page == Page.GEAR, gear.contains("choose " + slot), slot.name());
        for (Slot slot : Slot.values()) assertEquals(slot.look && slot != Slot.LEFT_LOOK && slot != Slot.RIGHT_LOOK, gear.contains("check " + slot), "a locked slot and an empty hand have no check: " + slot);
        assertTrue(gear.containsAll(List.of("page ACCESSORY", "close", "wear 1", "wear 2", "takeOff")));
        assertFalse(gear.contains("wear 0"), "it is worn already");
        List<String> second = clicks(view(Page.ACCESSORY, Slot.RING_1, many(7), false, 1));
        assertTrue(second.containsAll(List.of("page GEAR", "wear 5", "wear 6", "list 0")));
        assertFalse(second.contains("wear 4") || second.contains("takeOff") || second.contains("list 2"));
    }

    /** The names in the title line keep their places whichever is open. */
    @Test
    void theTabsNeverMove() {
        CoreMenu a = EquipmentMenu.build(Frames.ALL, view(Page.GEAR, Slot.HEAD, List.of(), false, 0), new Log());
        CoreMenu b = EquipmentMenu.build(Frames.ALL, view(Page.ACCESSORY, null, List.of(), false, 0), new Log());
        for (String name : List.of("장비", "장신구")) assertEquals(tab(a, name), tab(b, name));
    }

    @Test
    void statsShowOnlyWhileNoAccessoryIsChosen() {
        assertTrue(Frames.texts(EquipmentMenu.build(Frames.ALL, view(Page.ACCESSORY, null, List.of(), false, 0), new Log())).contains("스탯"));
        var texts = Frames.texts(EquipmentMenu.build(Frames.ALL, view(Page.ACCESSORY, Slot.RING_3, many(2), false, 0), new Log()));
        assertTrue(texts.containsAll(List.of("반지 3", "2개", "최대 체력 +4", "체력 회복 -1")) && !texts.contains("스탯"));
    }

    @Test
    void vanillaNamesAreKorean() {
        assertEquals("겉날개", AccessoryBridge.name(Component.translatable("item.minecraft.elytra"), "elytra"));
        assertEquals("탐험가 가방", AccessoryBridge.name(Component.text("탐험가 가방"), "leather_chestplate"));
    }

    /** With the real pack's pictures: each has a font for its height, texts do not overlap, nothing crosses the seam. */
    @Test
    void everythingSitsWhereItCanBeDrawn() throws Exception {
        var packs = List.of("bundled-glyphs", "bundled-armor-items", "bundled-vanilla-items").stream()
                .map(n -> YamlConfiguration.loadConfiguration(new File("src/main/resources/" + n + ".yml"))).toList();
        for (View v : List.of(view(Page.GEAR, Slot.BACK_LOOK, many(20), true, 0), view(Page.GEAR, Slot.CHEST, many(20), false, 1),
                view(Page.ACCESSORY, null, List.of(), false, 0), view(Page.ACCESSORY, Slot.RING_1, many(12), true, 0))) {
            CoreMenu menu = EquipmentMenu.build(Frames.glyphs(EquipmentMenuTest::real), v, new Log());
            Backdrop.assertSolid(menu);
            var labels = Frames.labels(menu);
            for (var e : labels) {
                var b = e.bounds();
                assertNotEquals(8, b.y() % 9, "clipped: " + Frames.text(e));
                assertTrue(b.x() + b.width() <= 16 + 468, "leaves the page: " + Frames.text(e));
                for (var other : labels) {
                    var o = other.bounds();
                    if (e != other && Math.abs(b.y() - o.y()) < 8) assertTrue(b.x() + b.width() <= o.x() || o.x() + o.width() <= b.x(), Frames.text(e) + " / " + Frames.text(other));
                }
            }
            for (GlyphElement image : Frames.images(menu)) {
                String id = image.glyph().id();
                var entry = packs.stream().map(y -> y.getConfigurationSection((y.contains("vanilla") ? "vanilla." : "glyphs.") + id)).filter(Objects::nonNull).findFirst()
                        .orElseThrow(() -> new AssertionError(id + " is not registered"));
                int y = image.bounds().y();
                assertTrue(!entry.contains("offsets") || entry.getIntegerList("offsets").contains(y % 9), id + " at y " + y);
                if (!id.startsWith("skin/gear")) assertTrue(y + image.glyph().height() <= 256 || y >= 256, id + " crosses the seam");
            }
        }
    }

    private static org.crebs.coreui.glyph.Glyph real(String id) {
        File png = new File("src/main/resources/bundled-glyphs/" + id + ".png");
        try {
            if (!png.isFile()) return new org.crebs.coreui.glyph.Glyph(id, 16, 16, 8, 17);
            var image = javax.imageio.ImageIO.read(png);
            return new org.crebs.coreui.glyph.Glyph(id, image.getWidth(), image.getHeight(), 8, image.getWidth() + 1);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
