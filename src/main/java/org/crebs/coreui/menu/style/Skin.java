package org.crebs.coreui.menu.style;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.render.TextWidths;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The look every screen shares (chosen by the user with the shop and the main menu): no window, a dark field that fades
 * out over the game picture, white text, one light blue accent, square flat pieces. The pictures come from
 * {@code tools/skin_art.py} (field {@code skin/*}; buttons, slots, bars and rows keep their older ids).
 */
public final class Skin {
    /** Main text, longer text, labels, the accent, good and bad states, the player's own things, text on a white button. */
    public static final TextColor INK = TextColor.color(0xFFFFFF), WHITE = INK, BODY = TextColor.color(0xD8DFE5), DIM = TextColor.color(0xA9B4BE),
            ACCENT = TextColor.color(0x8FD3FF), GREEN = TextColor.color(0x9BE07A), RED = TextColor.color(0xFF8F86),
            GOLD = TextColor.color(0xF7D488), DARK = TextColor.color(0x14222E), SHADOW = TextColor.color(0x0A1118);

    /** Two-page and single-page screens: the size of the field and of the canvas. */
    public static final int WIDTH = 456, HEIGHT = 292;
    /** The field reaches this much further to each side and fades out there, so that nothing stands on the fade. */
    public static final int MARGIN = 16;
    /** Title line: top of the large text, of the small text beside it and of the 8 px close cross. */
    public static final int TITLE_Y = 9, SMALL_Y = 15, CLOSE_Y = 12;

    /**
     * A field and where its lower tiles start. A tile is painted over everything that starts on an earlier text line,
     * so nothing may cross a seam ({@code tools/MenuPreview.java} reports it).
     */
    public enum Field {
        /** Two pages, the left one darker (lists). */
        TWO("two", 256), ONE("one", 256),
        /** The item dex: its reward steps cross y 256. */
        DEX("dex", 234),
        /** The skill screen, 342 px high. */
        TALL("tall", 198),
        /** The shop, 480 px wide. */
        SHOP("shop", 256);

        private final String id;
        private final int[] seams;

        Field(String id, int... seams) {
            this.id = id;
            this.seams = seams;
        }

        public int[] seams() { return seams.clone(); }
    }

    /** A name in the title line; {@code onClick} null = the open screen, drawn large. */
    public record Tab(String label, Consumer<Player> onClick) {
        public static Tab open(String label) { return new Tab(label, null); }
    }

    private Skin() {
    }

    /** Whether this field's pictures are in the loaded pack. */
    public static boolean ready(Map<String, Glyph> g, Field field) {
        return g.containsKey("skin/" + field.id + "_0_0") && g.containsKey("menu/bar/close") && g.containsKey("dex/ui/btn_paper_20");
    }

    /** The dark field and the room it fades out in ({@link #MARGIN}); draw it before everything else. */
    public static void field(CoreMenuBuilder b, Map<String, Glyph> g, Field field) {
        for (int row = 0; row <= field.seams.length; row++) {
            int x = 0, y = row == 0 ? 0 : field.seams[row - 1];
            for (int col = 0; col < 2; col++) {
                Glyph tile = glyph(g, "skin/" + field.id + "_" + row + "_" + col);
                b.glyph("skin" + row + col, tile).position(x, y).add();
                x += tile.width();
            }
        }
        b.inset(MARGIN, 0);
    }

    /** Title line from {@code x}: the open screen large, the others small beside it; returns the right end. */
    public static int tabs(CoreMenuBuilder b, int x, List<Tab> tabs) {
        for (int i = 0; i < tabs.size(); i++) {
            Tab tab = tabs.get(i);
            boolean open = tab.onClick() == null;
            Component text = open ? TextWidths.big(tab.label(), INK) : Component.text(tab.label(), DIM);
            int width = TextWidths.width(text);
            b.label("tab" + i, text).position(x, open ? TITLE_Y : SMALL_Y).size(Math.max(1, width), 9).add();
            if (!open) b.hotspot("tabhit" + i).position(x - 5, 8).size(width + 10, 18).onClick(tab.onClick()).framed().add();
            x += width + 14;
        }
        return x - 14;
    }

    /** The close cross with its right end at {@code right}. */
    public static void close(CoreMenuBuilder b, Map<String, Glyph> g, int right, Consumer<Player> onClick) {
        b.glyph("close", glyph(g, "menu/bar/close")).position(right - 8, CLOSE_Y).add();
        b.hotspot("closehit").position(right - 14, CLOSE_Y - 6).size(20, 20).onClick(onClick).framed().add();
    }

    /** Behind the chosen row of a list on the left page: 20 px rows from {@code y}, content from {@code x} on. */
    public static void picked(CoreMenuBuilder b, Map<String, Glyph> g, String id, int x, int y) {
        b.glyph(id, glyph(g, "skin/row_206")).position(x - 6, y - 1).add();
    }

    /** Text colour on a button: the "green" (main) one is white, so its label is dark whatever the caller asked for. */
    public static TextColor on(String button, TextColor wanted) {
        return button.equals("green") ? DARK : wanted;
    }

    private static Glyph glyph(Map<String, Glyph> g, String id) {
        return Objects.requireNonNull(g.get(id), "missing glyph " + id);
    }
}
