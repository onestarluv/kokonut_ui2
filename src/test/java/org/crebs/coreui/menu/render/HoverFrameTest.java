package org.crebs.coreui.menu.render;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HoverFrameTest {
    private static final int[] LENGTHS = {1, 2, 4, 8, 16, 32, 64, 128, 254};

    /** Decodes the frame pieces back to the canvas pixels they paint (colour index per pixel, later wins). */
    private static int[][] paint(Component frame, int w, int h) {
        int[][] canvas = new int[h + 4][w + 4];
        for (Component piece : frame.children()) {
            if (piece.shadowColor() == null) continue;
            int argb = piece.shadowColor().value();
            assertEquals(247, argb >>> 24);
            int x = (argb >> 16 & 255) | (argb & 1) << 8, y = (argb >> 8 & 255) | (argb >> 7 & 1) << 8;
            int index = ((TextComponent) piece).content().charAt(0) - 0xE000;
            int color = index / 18, vertical = index / 9 % 2, length = LENGTHS[index % 9];
            for (int i = 0; i < length; i++) {
                int px = x + 1 + (vertical == 1 ? 0 : i), py = y + 1 + (vertical == 1 ? i : 0);
                canvas[py][px] = color + 1;
            }
        }
        return canvas;
    }

    @Test
    void frameIsWhiteOutlineWithDarkLineInside() {
        for (int[] size : new int[][]{{480, 33}, {24, 20}, {37, 300}, {2, 2}, {3, 3}, {255, 9}}) {
            int w = size[0], h = size[1];
            int[][] canvas = paint(HoverFrame.frame(1, 1, w, h, 40), w, h);
            for (int y = 1; y <= h; y++) {
                for (int x = 1; x <= w; x++) {
                    boolean edge = x == 1 || y == 1 || x == w || y == h;
                    boolean inner = !edge && (x == 2 || y == 2 || x == w - 1 || y == h - 1);
                    int expected = edge ? 1 : inner ? 2 : 0;
                    assertEquals(expected, canvas[y][x], w + "x" + h + " at " + x + "," + y);
                }
            }
            for (int x = 0; x < w + 4; x++) assertEquals(0, canvas[0][x] + canvas[h + 1][x], "outside " + w + "x" + h);
        }
    }

    @Test
    void frameTakesNoRoomAndStaysSmall() {
        Component frame = HoverFrame.frame(0, 300, 470, 33, 36);
        // Every piece is followed by its own step back (U+E100 + piece), a space in the same font.
        for (Component piece : frame.children()) {
            String text = ((TextComponent) piece).content();
            assertEquals(2, text.length());
            assertEquals(text.charAt(0) + 0x100, text.charAt(1));
        }
        int json = GsonComponentSerializer.gson().serialize(frame).length();
        assertTrue(json < 1600, "frame json " + json);
    }

    @Test
    void textTooltipsSplitIntoLinesKeepingStyle() {
        Component text = Component.text("첫 줄\n둘째 ", NamedTextColor.GOLD).append(Component.text("줄"))
                .append(Component.newline()).append(Component.text("셋째", NamedTextColor.GRAY));
        List<Component> lines = HoverFrame.lines(text);
        List<String> plain = new ArrayList<>();
        for (Component line : lines) plain.add(PlainTextComponentSerializer.plainText().serialize(line));
        assertEquals(List.of("첫 줄", "둘째 줄", "셋째"), plain);
        assertEquals(NamedTextColor.GOLD, lines.get(1).children().get(1).color());
        assertEquals(NamedTextColor.GRAY, lines.get(2).children().getFirst().color());
    }
}
