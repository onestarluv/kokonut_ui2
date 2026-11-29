package org.crebs.coreui.menu.shipping;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.shipping.ShippingMenu.Stack;
import org.crebs.coreui.menu.shipping.ShippingMenu.View;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the shipping bin screen, built offline with stand-in glyphs. */
class ShippingMenuTest {
    /** Item icons only have the font provider for offset 2, like the real pack. */
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) {
            String id = (String) key;
            boolean single = id.startsWith("item/") || id.startsWith("nexo/");
            return new Glyph(id, 16, 16, 8, 16, single ? 1 << 2 : Glyph.ALL_OFFSETS);
        }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(ShippingMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);

    private static final class Log implements ShippingMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void ship(Player p, int slot) { calls.add("ship " + slot); }
        public void takeBack(Player p) { calls.add("back"); }
    }

    private static View view(Stack last) {
        Stack[] inv = new Stack[ShippingMenu.STORAGE];
        inv[0] = new Stack("nexo/onion", 64, Component.text("양파"), "$192");      // hotbar, first slot
        inv[9] = new Stack("item/wheat", 32, Component.text("밀"), "$96");         // first row, first slot
        inv[35] = new Stack("item/diamond_sword", 1, Component.text("다이아몬드 검"), null); // cannot be sold
        return new View(inv, last, 252_000, "$1,234", "$23,321", "5분");
    }

    private static boolean click(CoreMenu menu, int x, int y) {
        for (var element : menu.getElements()) {
            if (!(element instanceof HotspotElement spot)) continue;
            var b = spot.properties().bounds();
            if (x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height()) {
                spot.onClick().accept(PLAYER);
                return true;
            }
        }
        return false;
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    @Test
    void clickingAStackShipsThatSlot() {
        Log log = new Log();
        CoreMenu menu = ShippingMenu.build(GLYPHS, view(null), log);
        // Sellable stacks only, packed: onion (slot 0), then wheat (slot 9); the sword is not listed.
        click(menu, ShippingMenu.GRID_X + 9, ShippingMenu.GRID_Y + 9);
        click(menu, ShippingMenu.GRID_X + 18 + 9, ShippingMenu.GRID_Y + 9);
        assertFalse(click(menu, ShippingMenu.GRID_X + 2 * 18 + 9, ShippingMenu.GRID_Y + 9));
        assertEquals(List.of("ship 0", "ship 9"), log.calls);
        assertFalse(menu.getElements().stream().anyMatch(e -> e instanceof GlyphElement glyph
                && glyph.glyph().id().equals("item/diamond_sword")));
    }

    @Test
    void lastStackIsTakenBack() {
        Log log = new Log();
        CoreMenu menu = ShippingMenu.build(GLYPHS, view(new Stack("nexo/onion", 64, Component.text("양파"), "$192")), log);
        click(menu, ShippingMenu.LAST_X + 9, ShippingMenu.LAST_Y + 9);
        assertEquals(List.of("back"), log.calls);
        assertTrue(texts(menu).contains("4:12"));
    }

    @Test
    void showsMoneyAndEmptyLast() {
        CoreMenu menu = ShippingMenu.build(GLYPHS, view(null), new Log());
        List<String> texts = texts(menu);
        // Besides the stack counts, nothing else on an empty bin with sellable items.
        assertEquals(List.of("판매 상자", "$1,234"), texts.stream().filter(t -> !t.matches("\\d+")).toList());
        Log log = new Log();
        click(ShippingMenu.build(GLYPHS, view(null), log), ShippingMenu.LAST_X + 9, ShippingMenu.LAST_Y + 9);
        assertEquals(List.of(), log.calls);
    }

    @Test
    void clockCountsDown() {
        assertEquals("4:12", ShippingMenu.clock(251_500));
        assertEquals("5:00", ShippingMenu.clock(300_000));
        assertEquals("0:00", ShippingMenu.clock(-1));
    }

    @Test
    void saysSoWhenNothingSells() {
        Stack[] inv = new Stack[ShippingMenu.STORAGE];
        inv[3] = new Stack("item/diamond_sword", 1, Component.text("다이아몬드 검"), null);
        CoreMenu menu = ShippingMenu.build(GLYPHS, new View(inv, null, 0, "$0", "$0", "5분"), new Log());
        assertTrue(texts(menu).contains("팔 수 있는 아이템이 없습니다"));
    }

    @Test
    void iconsSitOnTheirFontOffset() {
        CoreMenu menu = ShippingMenu.build(GLYPHS, view(new Stack("item/wheat", 1, Component.text("밀"), "$3")), new Log());
        for (var e : menu.getElements()) {
            if (!(e instanceof GlyphElement glyph)) continue;
            String id = glyph.glyph().id();
            if (id.startsWith("item/") || id.startsWith("nexo/")) {
                assertEquals(2, Math.floorMod(e.properties().bounds().y(), 9), id + " at y " + e.properties().bounds().y());
            }
        }
    }
}
