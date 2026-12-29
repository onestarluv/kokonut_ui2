package org.crebs.coreui.menu.dex;

import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.MenuElement;
import org.crebs.coreui.menu.dex.DexCatalog.*;
import org.crebs.coreui.menu.dex.ItemDexMenu.*;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Every item, category and view stays on the page: see the seam and text-line rules in {@link ItemDexMenu}. */
class ItemDexLayoutTest {
    private final Map<String, Glyph> glyphs = new HashMap<>() {
        @Override public Glyph get(Object key) {
            return computeIfAbsent((String) key, id -> {
                if (id.startsWith("dex/name/")) return id.contains("fish_") ? new Glyph(id, 116, 11, 8, 117) : null;
                if (id.startsWith("dex/portrait/")) return new Glyph(id, 64, 64, 8, 65);
                if (id.startsWith("dex/item/")) return new Glyph(id, 16, 16, 8, 17);
                try {
                    var image = ImageIO.read(new File("src/main/resources/bundled-glyphs/" + id + ".png"));
                    return new Glyph(id, image.getWidth(), image.getHeight(), 8, image.getWidth() + 1);
                } catch (Exception missing) {
                    throw new AssertionError("missing glyph " + id, missing);
                }
            });
        }
    };

    private void check(DexCatalog catalog, State state) {
        CoreMenu menu = ItemDexMenu.build(glyphs, catalog, state, NOOP);
        int margin = org.crebs.coreui.menu.style.Skin.MARGIN, head = org.crebs.coreui.menu.style.Skin.HEAD_ROOM;
        for (MenuElement e : menu.getElements()) {
            var b = e.bounds();
            String where = state + " " + e + " " + b;
            if (e instanceof LabelElement) {
                assertNotEquals(8, b.y() % 9, "clipped text: " + where);
                assertTrue(b.x() - margin + b.width() <= ItemDexMenu.GRID + ItemDexMenu.GRID_W + 1, "past the page: " + where);
                assertTrue(b.y() - head + 9 <= ItemDexMenu.BOTTOM, "below the page: " + where);
                if (state.view() == View.DEX && b.x() - margin < ItemDexMenu.GRID && e.toString().contains("content='판매가'"))
                    assertTrue(b.y() - head + 9 <= ItemDexMenu.RECENT_Y, "runs into 최근 등록: " + where);
            } else if (!(e instanceof GlyphElement)) continue;
            if (b.y() / 9 < (head + ItemDexMenu.SEAM) / 9)
                assertTrue(b.y() + b.height() <= head + ItemDexMenu.SEAM, "covered by the lower tile: " + where);
        }
    }

    private static final Actions NOOP = new Actions() {
        public void go(org.bukkit.entity.Player p, State next) { }
        public void search(org.bukkit.entity.Player p) { }
        public void close(org.bukkit.entity.Player p) { }
    };

    @Test void nothingStandsOnTheFade() throws Exception {
        State start = State.initial(DexCatalog.sample());
        for (View view : View.values()) org.crebs.coreui.menu.Backdrop.assertSolid(ItemDexMenu.build(glyphs, DexCatalog.sample(), start.view(view), NOOP));
    }

    @Test void everyEntryFits() {
        DexCatalog catalog = DexCatalog.sample();
        State start = State.initial(catalog);
        for (Category cat : catalog.categories()) {
            check(catalog, start.category(cat));
            check(catalog, start.category(cat).missing(true));
            check(catalog, start.category(cat).view(View.REWARD));
            for (Entry e : cat.entries()) check(catalog, start.open(cat, e));
        }
    }

    @Test void everyPageGlyphIsRegistered() throws Exception {
        String table = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/bundled-glyphs.yml"));
        everyEntryFits();
        glyphs.keySet().stream().filter(id -> id.startsWith("dex/ui/") || id.startsWith("menu/ui/"))
                .forEach(id -> assertTrue(table.contains("  " + id + ":"), "not in bundled-glyphs.yml: " + id));
    }

    @Test void searchFindsNamesAndInitialsButNotUndiscoveredItems() {
        DexCatalog catalog = DexCatalog.sample();
        State ore = State.initial(catalog);
        Category cat = catalog.category("ore");
        assertEquals(List.of("coal", "redstone"), ItemDexMenu.shown(cat, ore.search("ㅅㅌ")).stream().map(Entry::id).toList());
        assertEquals(cat.total(), ItemDexMenu.shown(cat, ore).size());
        assertTrue(ItemDexMenu.shown(cat, ore.missing(true)).stream().noneMatch(e -> e != null && e.found()));
        assertTrue(ItemDexMenu.shown(catalog.category("fish"), ore.search("???")).isEmpty());
        check(catalog, ore.search("ㅅㅌ"));
    }
}
