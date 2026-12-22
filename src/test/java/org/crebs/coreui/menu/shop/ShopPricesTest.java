package org.crebs.coreui.menu.shop;

import org.bukkit.configuration.file.YamlConfiguration;
import org.crebs.coreui.menu.shop.ShopCatalog.Goods;
import org.crebs.coreui.menu.shop.ShopCatalog.Product;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The bundled shops.yml price sheet (Sunlit Valley 위키 기본가, 2026-11-29): one buy shop and the shipping bin price lists. */
class ShopPricesTest {
    private static YamlConfiguration bundled() {
        var in = ShopPricesTest.class.getResourceAsStream("/shops.yml");
        assertNotNull(in, "shops.yml on the test classpath");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private static Product product(ShopCatalog shop, String key) {
        return shop.products().stream().filter(p -> p.goods().key().equals(key)).findFirst().orElseThrow(() -> new AssertionError(key));
    }

    @Test
    void bundledSheetLoadsWithoutWarnings() {
        List<String> warnings = new ArrayList<>();
        Map<String, ShopCatalog> shops = ShopCatalog.loadAll(bundled(), warnings::add, item -> true);
        assertEquals(List.of(), warnings);
        assertEquals(List.of("silver", "farm", "ranch", "mine", "fish", "cooking"), List.copyOf(shops.keySet()));
        // The only buy shop is the silver shop: the four fruit saplings (500 silver) and the nine vanilla ones (100 silver).
        assertTrue(shops.values().stream().allMatch(s -> (s.mode() == ShopCatalog.Mode.BUY) == s.id().equals("silver")));
        ShopCatalog silver = shops.get("silver");
        assertEquals(List.of("peach_sapling", "orange_sapling", "lemon_sapling", "kiwi_sapling",
                        "oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling",
                        "dark_oak_sapling", "cherry_sapling", "pale_oak_sapling", "mangrove_propagule"),
                silver.products().stream().map(p -> p.goods().key()).toList());
        for (var p : silver.products()) {
            boolean vanilla = p.goods().kind() == Goods.Kind.VANILLA;
            assertTrue(vanilla || p.goods().kind() == Goods.Kind.NEXO);
            assertEquals(vanilla ? 100 : 500, p.price());
            assertEquals(ShopCatalog.Currency.SILVER, p.currency());
            assertEquals(2, p.description().size());
        }
    }

    @Test
    void pricesFollowTheSheet() {
        Map<String, ShopCatalog> shops = ShopCatalog.loadAll(bundled(), w -> {}, item -> true);
        ShopCatalog farm = shops.get("farm"), ranch = shops.get("ranch"), mine = shops.get("mine"), fish = shops.get("fish");
        ShopCatalog cooking = shops.get("cooking");
        assertEquals(40, product(farm, "wheat").price());
        assertEquals(20, product(farm, "carrot").price());
        assertEquals(Goods.Kind.NEXO, product(farm, "onion").goods().kind());
        for (String fruit : List.of("peach", "orange", "lemon", "kiwi")) assertEquals(100, product(farm, fruit).price(), fruit);
        assertEquals(160, product(ranch, "beef").price());
        assertEquals(0, ranch.products().stream().filter(p -> p.goods().key().endsWith("_wool")).count());
        assertEquals(60, product(mine, "iron_ingot").price());
        // Blocks are exactly nine times their material (기획서 5.2).
        String[][] blocks = {{"coal", "coal_block"}, {"iron_ingot", "iron_block"}, {"copper_ingot", "copper_block"},
                {"gold_ingot", "gold_block"}, {"redstone", "redstone_block"}, {"lapis_lazuli", "lapis_block"}, {"diamond", "diamond_block"}};
        for (String[] b : blocks) assertEquals(product(mine, b[0]).price() * 9, product(mine, b[1]).price(), 1e-9, b[1]);
        assertEquals(ShopCatalog.Currency.GOLD, product(fish, "mystic").currency());
        assertEquals(6000, product(fish, "legendary").price());
        assertEquals(190, product(cooking, "cook_hamburger").price());
        assertEquals(Goods.Kind.NEXO, product(cooking, "cook_noir_wine").goods().kind());
    }

    @Test
    void buyShopsRejectFish() {
        var yaml = new YamlConfiguration();
        yaml.set("shops.x.mode", "buy");
        yaml.set("shops.x.products", List.of(Map.of("fish", "common", "price", 1, "currency", "silver"),
                Map.of("fish", "huge", "price", 1, "currency", "silver")));
        List<String> warnings = new ArrayList<>();
        assertTrue(ShopCatalog.loadAll(yaml, warnings::add, i -> true).get("x").products().isEmpty());
        assertEquals(2, warnings.size());
    }
}
