package org.crebs.coreui.menu.shop;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.crebs.coreui.menu.shop.ShopCatalog.Mode;
import org.crebs.coreui.menu.shop.ShopCatalog.Product;

import java.util.HashMap;
import java.util.Map;

/**
 * What an item sells for in the shipping bin: the {@code mode: sell} price lists of shops.yml, looked up from tables built once per {@link ShopRegistry#load} (so the
 * packet thread never walks the shop lists). When several lists have the same item the highest base price wins.
 * {@link #find} is safe on any thread: the tables are immutable and swapped in one write.
 */
public final class SellPrices {
    public record Price(Product product) {}

    private record Tables(Map<Material, Price> vanilla, Map<String, Price> nexo, Map<String, Price> fish) {}

    private static volatile Tables tables = new Tables(Map.of(), Map.of(), Map.of());

    private SellPrices() {
    }

    static void rebuild(Iterable<ShopCatalog> shops) {
        Map<Material, Price> vanilla = new HashMap<>();
        Map<String, Price> nexo = new HashMap<>(), fish = new HashMap<>();
        for (ShopCatalog shop : shops) {
            if (shop.mode() != Mode.SELL) continue;
            for (Product product : shop.products()) {
                Price price = new Price(product);
                switch (product.goods().kind()) {
                    case VANILLA -> {
                        Material type = product.material();
                        if (type != null) vanilla.merge(type, price, SellPrices::higher);
                    }
                    case NEXO -> nexo.merge(product.goods().key(), price, SellPrices::higher);
                    case FISH -> fish.merge(product.goods().key(), price, SellPrices::higher);
                }
            }
        }
        tables = new Tables(Map.copyOf(vanilla), Map.copyOf(nexo), Map.copyOf(fish));
    }

    private static Price higher(Price a, Price b) {
        return b.product().price() > a.product().price() ? b : a;
    }

    public static boolean isEmpty() {
        Tables t = tables;
        return t.vanilla().isEmpty() && t.nexo().isEmpty() && t.fish().isEmpty();
    }

    /** The sell price of any fish of {@code grade} ("common" … "mystic"), or null when no price list has it. Any thread. */
    public static Price fish(String grade) {
        return tables.fish().get(grade);
    }

    /** The sell price of {@code stack} (same matching rules as {@link ShopGoods#matches}), or null. Any thread. */
    public static Price find(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        Tables t = tables;
        Price plain = t.vanilla().get(stack.getType());
        if (plain != null && stack.isSimilar(new ItemStack(stack.getType()))) return plain;
        if (!stack.hasItemMeta()) return null;
        if (!t.fish().isEmpty()) {
            String grade = ShopGoods.fishGrade(stack);
            if (grade != null) return t.fish().get(grade);
        }
        if (!t.nexo().isEmpty()) {
            String id = ShopGoods.nexoIdOf(stack);
            // A liquor bottle in use has durability damage; only a full one sells, or nine drinks would be free.
            if (id != null) return stack.getItemMeta() instanceof Damageable used && used.hasDamage() ? null : t.nexo().get(id);
        }
        return null;
    }
}
