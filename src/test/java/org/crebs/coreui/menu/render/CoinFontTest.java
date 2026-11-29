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
            String json = TextWidths.fontJson(offset);
            int silver = json.indexOf("kokonut:font/silver.png"), gold = json.indexOf("kokonut:font/gold.png");
            int ttf = json.indexOf("galmuri11.ttf");
            assertTrue(silver >= 0 && gold >= 0 && silver < ttf && gold < ttf, json);
            assertTrue(json.contains("\"ascent\":" + (8 - offset)), json);
        }
    }
}
