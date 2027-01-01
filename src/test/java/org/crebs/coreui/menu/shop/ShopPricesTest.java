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

/** The bundled shops.yml price sheet (Sunlit Valley 위키 기본가, 2026-11-29): three buy shops and the shipping bin price lists. */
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
        assertEquals(List.of("silver", "liquor", "fishing", "farm", "ranch", "mine", "fish", "artisan", "cooking"), List.copyOf(shops.keySet()));
        // The buy shops are the liquor shop, the fishing shop and the silver shop: the four fruit saplings (500 silver) and the nine vanilla ones (100 silver).
        assertTrue(shops.values().stream().allMatch(s -> (s.mode() == ShopCatalog.Mode.BUY) == List.of("silver", "liquor", "fishing").contains(s.id())));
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
        // Every raw liquor ingredient and bar item without a recipe, for silver.
        assertEquals(List.of("coffee_extract", "cacao_extract", "sugarcane_molasses", "vodka_mash", "blue_agave", "barley_malt",
                "cocktail_shaker", "lime", "sugar_syrup", "fresh_cream"), shops.get("liquor").products().stream().map(p -> p.goods().key()).toList());
        assertEquals(Map.of("fishing_trap_bait", 3500.0, "fishing_bobber_uncommon", 500.0, "fishing_bobber_rare", 3000.0, "fishing_bobber_chef", 1000.0),
                shops.get("fishing").products().stream().collect(java.util.stream.Collectors.toMap(p -> p.goods().key(), Product::price)));
        for (var p : java.util.stream.Stream.of("liquor", "fishing").flatMap(s -> shops.get(s).products().stream()).toList()) {
            assertEquals(ShopCatalog.Currency.SILVER, p.currency());
            assertEquals(2, p.description().size());
        }
    }

    @Test
    void pricesFollowTheSheet() {
        Map<String, ShopCatalog> shops = ShopCatalog.loadAll(bundled(), w -> {}, item -> true);
        ShopCatalog farm = shops.get("farm"), ranch = shops.get("ranch"), mine = shops.get("mine"), fish = shops.get("fish");
        ShopCatalog cooking = shops.get("cooking");
        assertEquals(60, product(farm, "wheat").price());
        assertEquals(20, product(farm, "carrot").price());
        assertEquals(Goods.Kind.NEXO, product(farm, "onion").goods().kind());
        for (String fruit : List.of("peach", "orange", "lemon", "kiwi")) assertEquals(100, product(farm, fruit).price(), fruit);
        assertEquals(160, product(ranch, "beef").price());
        assertEquals(0, ranch.products().stream().filter(p -> p.goods().key().endsWith("_wool")).count());
        assertEquals(60, product(mine, "iron_ingot").price());
        assertEquals(1000, product(mine, "mat_solarium").price());
        assertEquals(900, product(mine, "enderite").price());
        // A geode sells for less than what crushing it gives on average (기획 mine-economy.md: 155, 260, 395, 525).
        Map<String, Integer> crushed = Map.of("geode", 155, "geode_old", 260, "geode_ancient", 395, "geode_primeval", 525);
        crushed.forEach((geode, value) -> assertTrue(product(mine, geode).price() < value, geode));
        // Blocks are exactly nine times their material (기획서 5.2).
        String[][] blocks = {{"coal", "coal_block"}, {"iron_ingot", "iron_block"}, {"copper_ingot", "copper_block"},
                {"gold_ingot", "gold_block"}, {"redstone", "redstone_block"}, {"lapis_lazuli", "lapis_block"}, {"diamond", "diamond_block"}};
        for (String[] b : blocks) assertEquals(product(mine, b[0]).price() * 9, product(mine, b[1]).price(), 1e-9, b[1]);
        assertEquals(ShopCatalog.Currency.GOLD, product(fish, "mystic").currency());
        assertEquals(12000, product(fish, "legendary").price());
        assertEquals(400, product(ranch, "rabbit_foot").price());
        assertEquals(1000, product(shops.get("artisan"), "cheese").price());
        assertEquals(470, product(cooking, "cook_hamburger").price());
        assertEquals(Goods.Kind.NEXO, product(cooking, "cook_noir_wine").goods().kind());
    }

    /** Liquor made only of shop goods earns a little over its materials: buying and selling must not beat playing. */
    @Test
    void shopLiquorEarnsLittle() {
        Map<String, ShopCatalog> shops = ShopCatalog.loadAll(bundled(), w -> {}, item -> true);
        ShopCatalog buy = shops.get("liquor"), sell = shops.get("artisan"), cooking = shops.get("cooking");
        Map<String, Integer> amounts = Map.of("coffee_extract", 2, "cacao_extract", 2, "sugarcane_molasses", 3, "vodka_mash", 3, "blue_agave", 3, "barley_malt", 4);
        Map<String, String> made = Map.of("coffee_extract", "coffee_liqueur", "cacao_extract", "cacao_liqueur", "sugarcane_molasses", "rum",
                "vodka_mash", "brew_vodka", "blue_agave", "tequila", "barley_malt", "whiskey");
        made.forEach((raw, liquor) -> {
            double gain = product(sell, liquor).price() - product(buy, raw).price() * amounts.get(raw);
            assertTrue(gain >= 100 && gain <= 200, liquor + " " + gain);
        });
        assertTrue(product(cooking, "lime_juice").price() <= product(buy, "lime").price());
        // Cutting a pie never makes it worth more.
        for (String pie : List.of("cook_apple_pie", "cook_sweet_berry_cheesecake", "cook_chocolate_pie"))
            assertTrue(product(cooking, pie + "_slice").price() * 4 <= product(cooking, pie).price(), pie);
        assertTrue(product(cooking, "cook_pumpkin_pie_slice").price() * 4 <= product(cooking, "pumpkin_pie").price());
        assertTrue(product(cooking, "cook_cake_slice").price() * 7 <= product(cooking, "cake").price());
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
