package org.crebs.coreui.menu;

import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.MenuElement;

import javax.imageio.ImageIO;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The dark backdrop fades out round a screen; no text or picture may stand where it does. */
public final class Backdrop {
    private Backdrop() { }

    /** Everything stands where the backdrop is (all but a tenth) as dark as it gets 24 px further in, or 12 px up or down. */
    public static void assertSolid(CoreMenu menu) throws Exception {
        int w = menu.getWidth(), h = menu.getHeight();
        double[][] clear = new double[h][w];
        for (double[] row : clear) java.util.Arrays.fill(row, 1);
        List<MenuElement> tiles = new ArrayList<>();
        for (MenuElement e : menu.getElements()) {
            if (!(e instanceof GlyphElement tile) || !tile.glyph().id().matches("skin/(two|one|dex|tall|shop|gear)_.*|menu/bar/shade_.*|smithy/hud/shade_.*")) continue;
            tiles.add(e);
            var image = ImageIO.read(Path.of("src/main/resources/bundled-glyphs/" + tile.glyph().id() + ".png").toFile());
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++)
                clear[e.bounds().y() + y][e.bounds().x() + x] *= 1 - (image.getRGB(x, y) >>> 24) / 255.0;
        }
        assertFalse(tiles.isEmpty(), "no backdrop");
        for (MenuElement e : menu.getElements()) {
            if (tiles.contains(e) || e instanceof HotspotElement) continue;
            var b = e.bounds();
            for (int x : new int[]{b.x(), b.x() + b.width() - 1}) for (int y : new int[]{b.y(), b.y() + b.height() - 1}) {
                double dark = 1 - clear[y][x];
                // The middle of a screen may have a darker column, which is no fade at its edge.
                if (x < w / 4 || x >= w - w / 4) assertTrue(dark >= 0.9 * (1 - clear[y][x + 24 * Integer.signum(w / 2 - x)]), () -> "fades out beside it: " + e);
                assertTrue(dark >= 0.9 * (1 - clear[y + 12 * Integer.signum(h / 2 - y)][x]), () -> "fades out over or under it: " + e);
            }
        }
    }
}
