package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.fail;

/** Reads and clicks menus built offline with stand-in glyphs. */
final class Frames {
    static final Player PLAYER = (Player) Proxy.newProxyInstance(Frames.class.getClassLoader(), new Class<?>[]{Player.class}, (proxy, method, args) -> null);
    /** Every glyph exists (16 px, all text-line offsets), as with a fully loaded pack. */
    static final Map<String, Glyph> ALL = glyphs(id -> new Glyph(id, 16, 16, 8, 16));

    private Frames() {
    }

    static Map<String, Glyph> glyphs(Function<String, Glyph> pack) {
        return new HashMap<>() {
            @Override public Glyph get(Object key) { return pack.apply((String) key); }
            @Override public boolean containsKey(Object key) { return get(key) != null; }
        };
    }

    static String text(LabelElement label) {
        return PlainTextComponentSerializer.plainText().serialize(label.properties().label());
    }

    static List<LabelElement> labels(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance).map(LabelElement.class::cast).toList();
    }

    static List<String> texts(CoreMenu menu) {
        return labels(menu).stream().map(Frames::text).toList();
    }

    static List<GlyphElement> images(CoreMenu menu) {
        return menu.getElements().stream().filter(GlyphElement.class::isInstance).map(GlyphElement.class::cast).toList();
    }

    /** What the client paints, in its order: by text line, on one line as built. */
    static List<String> painted(CoreMenu menu) {
        return menu.getElements().stream().filter(e -> !(e instanceof HotspotElement))
                .sorted(java.util.Comparator.comparingInt(e -> Math.floorDiv(e.bounds().y() + (e instanceof GlyphElement image ? image.glyph().ascent() - 8 : 0), 9)))
                .map(e -> e instanceof GlyphElement image ? image.glyph().id() : e instanceof LabelElement label ? text(label) : "body").toList();
    }

    /** Bodies stand on the ground and its shadows, so those are painted before any of them. */
    static void assertStandsOnTheGround(CoreMenu menu, String... bodies) {
        List<String> order = painted(menu);
        for (String body : bodies) {
            org.junit.jupiter.api.Assertions.assertTrue(order.contains(body), body + " is not on the page");
            for (String under : List.of("wear/ground", "wear/shadow"))
                org.junit.jupiter.api.Assertions.assertTrue(order.lastIndexOf(under) < order.indexOf(body) && order.contains(under), under + " is painted over " + body);
        }
    }

    static List<String> ids(CoreMenu menu) {
        return images(menu).stream().map(image -> image.glyph().id()).toList();
    }

    private static HotspotElement at(CoreMenu menu, String label) {
        for (LabelElement text : labels(menu)) {
            if (!text(text).equals(label)) continue;
            int x = text.bounds().x() + text.bounds().width() / 2, y = text.bounds().y() + 4;
            for (var element : menu.getElements()) {
                if (!(element instanceof HotspotElement spot)) continue;
                var b = spot.bounds();
                if (x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height()) return spot;
            }
        }
        return null;
    }

    static boolean clickable(CoreMenu menu, String label) {
        return at(menu, label) != null;
    }

    /** Clicks what the text lies on. */
    static void click(CoreMenu menu, String label) {
        HotspotElement spot = at(menu, label);
        if (spot == null) fail("nothing to click at '" + label + "' among " + texts(menu));
        spot.onClick().accept(PLAYER);
    }
}
