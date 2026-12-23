package org.crebs.coreui.menu.render;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** "$" and "₩" are silver and gold coins in every CoreUi label font, as in Nexo's default font. */
class CoinFontTest {
    @Test
    void coinsAdvanceNinePixels() {
        float digits = TextWidths.exactWidth(Component.text("100"));
        assertEquals(digits + 9, TextWidths.exactWidth(Component.text("$100")), 1e-4);
        assertEquals(digits + 9, TextWidths.exactWidth(Component.text("₩100")), 1e-4);
    }

    @Test
    void everyOffsetDrawsTheCoinsBeforeGalmuri() {
        for (int offset = 0; offset < 9; offset++) {
            String json = TextWidths.fontJson(offset, false);
            int silver = json.indexOf("kokonut:font/silver.png"), gold = json.indexOf("kokonut:font/gold.png");
            int ttf = json.indexOf("galmuri11.ttf");
            assertTrue(silver >= 0 && gold >= 0 && silver < ttf && gold < ttf, json);
            assertTrue(json.contains("\"ascent\":" + (8 - offset)), json);
        }
    }

    @Test
    void everyLabelCanBePaddedToAWholePixel() {
        for (String text : new String[]{"가", "a", "-", "·", "진행 중 - 3/5", "Lv.25 t", "=="}) {
            int width = Math.round(TextWidths.exactWidth(Component.text(text)) * TextWidths.SUBPIXELS);
            assertEquals(0, (width + TextWidths.padSixteenths(TextWidths.wholePixelPad(width))) % TextWidths.SUBPIXELS, text);
        }
        assertEquals(7.5f, TextWidths.exactWidth(Component.text("가")), 1e-4);
        String json = TextWidths.fontJson(0, false);
        assertTrue(json.indexOf("coreui:pad.ttf") < json.indexOf("galmuri11.ttf") && json.contains("7.5"), json);
    }
}
