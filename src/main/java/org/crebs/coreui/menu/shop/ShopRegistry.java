package org.crebs.coreui.menu.shop;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Shops and sell price lists from {@code plugins/Kokonut_UI/shops.yml}; loaded on enable and on {@code /coreui reload}. Main thread only. */
public final class ShopRegistry {
    private static Map<String, ShopCatalog> shops = Map.of();

    private ShopRegistry() {
    }

    public static void load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "shops.yml");
        if (!file.exists()) plugin.saveResource("shops.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        shops = java.util.Collections.unmodifiableMap(ShopCatalog.loadAll(yaml, problem -> plugin.getLogger().warning("shops.yml: " + problem)));
        ShopGoods.reset();
        SellPrices.rebuild(shops.values());
        plugin.getLogger().info("Loaded " + shops.size() + " shop(s) and price list(s) from shops.yml");
    }

    /** The shop players can open; empty for unknown ids and for sell price lists ({@link ShopCatalog.Mode#SELL}). */
    public static Optional<ShopCatalog> get(String id) {
        return Optional.ofNullable(shops.get(id)).filter(shop -> shop.mode() == ShopCatalog.Mode.BUY);
    }

    /** Whether {@code id} is a sell price list: not a shop, only what the shipping bin pays. */
    public static boolean isPriceList(String id) {
        ShopCatalog shop = shops.get(id);
        return shop != null && shop.mode() == ShopCatalog.Mode.SELL;
    }

    /** Ids of the shops players can open. */
    public static List<String> ids() {
        return shops.values().stream().filter(shop -> shop.mode() == ShopCatalog.Mode.BUY).map(ShopCatalog::id).toList();
    }
}
