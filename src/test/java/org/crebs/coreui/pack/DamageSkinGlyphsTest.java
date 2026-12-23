package org.crebs.coreui.pack;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;

class DamageSkinGlyphsTest {
    @Test
    void cutsTenCellsTrimmedToTheirVisibleColumns() throws Exception {
        // 10 cells of 32x32; digit n is a bar of n + 2 opaque columns starting at x = 4. Cell 7 is empty.
        BufferedImage strip = new BufferedImage(320, 32, BufferedImage.TYPE_INT_ARGB);
        for (int n = 0; n < 10; n++) {
            if (n == 7) continue;
            for (int x = 0; x < n + 2; x++) for (int y = 0; y < 32; y++) strip.setRGB(n * 32 + 4 + x, y, 0xFFFFFFFF);
        }
        var all = DamageSkinGlyphs.digits("breeze", strip);
        var entries = all.stream().filter(e -> e.id().startsWith("damage/digit/")).toList();
        assertEquals(9, entries.size());
        var three = entries.get(3);
        assertEquals("damage/digit/breeze/3", three.id());
        assertEquals(16, three.height());
        assertEquals(Math.round(5 * 16 / 32f), three.width());
        BufferedImage png = ImageIO.read(new ByteArrayInputStream(three.png()));
        assertEquals(5, png.getWidth());
        assertEquals(32, png.getHeight());
        assertFalse(all.stream().anyMatch(e -> e.id().endsWith("/7")));

        // The one that pops up in the preview: the same columns in a border whose corners tell the text shader its size.
        var pop = all.stream().filter(e -> e.id().equals("damage/pop/breeze/3")).findFirst().orElseThrow();
        assertEquals(7, pop.width());
        assertEquals(34, pop.height());
        png = ImageIO.read(new ByteArrayInputStream(pop.png()));
        for (int corner = 0; corner < 4; corner++)
            assertEquals(1 << 24 | 248 << 16 | 6 << 8 | 33, png.getRGB((corner & 1) * 6, (corner >> 1) * 33), "the marks keep their colour");
        assertEquals(0xFFFFFFFF, png.getRGB(1, 1));
        assertEquals(0, png.getRGB(3, 0));
    }
}
