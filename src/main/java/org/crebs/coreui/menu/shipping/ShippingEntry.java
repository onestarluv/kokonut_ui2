package org.crebs.coreui.menu.shipping;

import org.crebs.coreui.menu.shop.ShopCatalog.Currency;

import java.util.Objects;
import java.util.UUID;

/**
 * One stack put into a shipping bin: who put it in, the item ({@link org.bukkit.inventory.ItemStack#serializeAsBytes}
 * as Base64), what it pays and when it sells. {@code total} is fixed when the stack goes in, so changing
 * {@code shops.yml} later does not change what is already shipped.
 */
public record ShippingEntry(long id, String bin, UUID owner, String item, String name, int amount,
                            Currency currency, double total, long shippedAt, long sellAt) {
    public ShippingEntry {
        Objects.requireNonNull(bin, "bin");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(currency, "currency");
        if (amount < 1) throw new IllegalArgumentException("amount " + amount);
    }

    public boolean due(long now) {
        return sellAt <= now;
    }

    /** Silver keeps two decimals, gold and kokonut are whole (same rounding as the shops). */
    public static double round(Currency currency, double raw) {
        return currency.whole() ? Math.round(raw) : Math.round(raw * 100) / 100.0;
    }
}
