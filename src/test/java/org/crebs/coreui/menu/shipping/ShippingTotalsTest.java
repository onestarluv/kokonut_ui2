package org.crebs.coreui.menu.shipping;

import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The text over a shipping bin ("$23,321") and the screen's countdown. */
class ShippingTotalsTest {
    private static ShippingEntry entry(long id, Currency currency, double total, long sellAt) {
        return new ShippingEntry(id, "world;0;64;0", UUID.randomUUID(), "AA==", "양파", 64, currency, total, 0, sellAt);
    }

    @Test
    void silverShowsAsDollarsRoundedDown() {
        assertEquals("$23,321", ShippingTotals.dollars(23321.99));
        assertEquals("$0", ShippingTotals.dollars(0));
        assertEquals("$1,000,000", ShippingTotals.dollars(1_000_000));
    }

    @Test
    void displaySumsSilverAndListsGoldApart() {
        ShippingTotals totals = ShippingTotals.of(List.of(entry(1, Currency.SILVER, 23000.5, 0),
                entry(2, Currency.SILVER, 321.5, 0), entry(3, Currency.GOLD, 5, 0)));
        assertEquals(List.of("$23,322", "₩5"), totals.displayLines());
        assertEquals("$23,322 · ₩5", totals.text());
        assertEquals("$23,322 · ₩5", totals.compact());
    }

    @Test
    void goldOnlyHasNoDollarLine() {
        ShippingTotals totals = ShippingTotals.of(List.of(entry(1, Currency.GOLD, 10, 0)));
        assertEquals(List.of("₩10"), totals.displayLines());
    }

    @Test
    void moneySignsAndDecimals() {
        assertEquals("$192.5", ShippingTotals.money(Currency.SILVER, 192.5));
        assertEquals("$1,000", ShippingTotals.money(Currency.SILVER, 1000));
        assertEquals("₩200", ShippingTotals.money(Currency.GOLD, 200));
        assertEquals("3 코코넛", ShippingTotals.money(Currency.KOKONUT, 3));
        assertEquals("$0", ShippingTotals.of(List.of()).text());
    }

    @Test
    void displayIsWhite() {
        var text = ShippingBins.displayText(251_500, ShippingTotals.of(List.of(entry(1, Currency.SILVER, 100, 0), entry(2, Currency.GOLD, 200, 0))));
        assertEquals("4:12\n$100\n₩200", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(text));
        text.children().forEach(child -> {
            if (child.color() != null) assertEquals(0xFFFFFF, child.color().value());
        });
    }

    @Test
    void coinSignsStayWhite() {
        var grey = net.kyori.adventure.text.format.TextColor.color(0x404040);
        var parts = ShippingTotals.coins("$1,234 · ₩5", grey).children();
        assertEquals(List.of("$", "1,234 · ", "₩", "5"), parts.stream()
                .map(c -> ((net.kyori.adventure.text.TextComponent) c).content()).toList());
        assertEquals(0xFFFFFF, parts.get(0).color().value());
        assertEquals(0x404040, parts.get(1).color().value());
        assertEquals(0xFFFFFF, parts.get(2).color().value());
        assertNull(ShippingTotals.coins("(+3", null).children().getFirst().color());
    }

    @Test
    void salesHappenOnTheFiveMinuteMarks() {
        long five = 300_000, sixOClock = 1_796_072_400_000L;   // 2026-12-01 06:00 KST
        assertEquals(0, sixOClock % five);
        assertEquals(sixOClock + five, ShippingBins.nextSale(sixOClock, five));            // exactly 6:00 -> 6:05
        assertEquals(sixOClock + five, ShippingBins.nextSale(sixOClock + 1, five));        // just after 6:00 -> 6:05
        assertEquals(sixOClock + five, ShippingBins.nextSale(sixOClock + 299_999, five));  // 6:04:59.999 -> 6:05
        assertEquals(sixOClock + 2 * five, ShippingBins.nextSale(sixOClock + five, five)); // 6:05 -> 6:10
    }

    @Test
    void dueAtSellTime() {
        ShippingEntry e = entry(1, Currency.SILVER, 1, 300_000);
        assertFalse(e.due(299_999));
        assertTrue(e.due(300_000));
    }

    @Test
    void countdownText() {
        assertEquals("5분", ShippingMenu.left(300_000));
        assertEquals("1분 1초", ShippingMenu.left(61_000));
        assertEquals("4분 12초", ShippingMenu.left(251_500));
        assertEquals("1초", ShippingMenu.left(1));
        assertEquals("0초", ShippingMenu.left(-5));
    }

    @Test
    void summaryNamesFirstStack() {
        assertEquals("양파 64개", ShippingBins.summary(List.of(entry(1, Currency.SILVER, 1, 0))));
        assertEquals("양파 64개 외 2건", ShippingBins.summary(List.of(entry(1, Currency.SILVER, 1, 0),
                entry(2, Currency.SILVER, 1, 0), entry(3, Currency.SILVER, 1, 0))));
    }
}
