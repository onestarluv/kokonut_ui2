package org.crebs.coreui.menu.shipping;

import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Stopping the server in the middle of a sale neither loses a stack nor pays it twice. */
class OpenSalesTest {
    private static ShippingEntry entry(long id) {
        return new ShippingEntry(id, "world;0;64;0", new UUID(0, 1), "AA==", "양파", 64, Currency.SILVER, 100, 0, 0);
    }

    private final ShippingEntry first = entry(1), second = entry(2);
    private final OpenSales sales = new OpenSales();

    @Test
    void stopBeforePayingKeepsTheStacksAndBlocksThePayment() {
        sales.open(List.of(first, second));
        OpenSales.Left left = sales.close();
        assertEquals(List.of(first, second), left.unpaid());
        assertTrue(left.unknown().isEmpty());
        assertFalse(sales.paying(List.of(first, second)));
    }

    @Test
    void stopWhilePayingDoesNotKeepTheStack() {
        sales.open(List.of(first, second));
        assertTrue(sales.paying(List.of(first)));
        OpenSales.Left left = sales.close();
        assertEquals(List.of(second), left.unpaid());
        assertEquals(List.of(first), left.unknown());
        sales.failed(List.of(first)); // the late answer changes nothing any more
        assertTrue(sales.close().unpaid().isEmpty());
    }

    @Test
    void paidStacksAreGone() {
        sales.open(List.of(first));
        sales.paying(List.of(first));
        sales.paid(List.of(first));
        assertEquals(new OpenSales.Left(List.of(), List.of()), sales.close());
    }

    @Test
    void failedStacksGoBackExactlyOnce() {
        sales.open(List.of(first, second));
        sales.paying(List.of(first, second));
        sales.failed(List.of(first, second));
        assertEquals(List.of(first, second), sales.takeBack(List.of(first, second)));
        assertTrue(sales.close().unpaid().isEmpty());

        sales.open(List.of(first));
        sales.paying(List.of(first));
        sales.failed(List.of(first));
        assertEquals(List.of(first), sales.close().unpaid());
        assertTrue(sales.takeBack(List.of(first)).isEmpty());
    }
}
