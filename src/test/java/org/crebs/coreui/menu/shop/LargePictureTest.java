package org.crebs.coreui.menu.shop;

import org.bukkit.configuration.file.YamlConfiguration;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.travel.TravelMenu;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** The large picture shares a text line with the first list row, so a wrong width moves that row and the title. */
class LargePictureTest {
    /** Advance of the 80 px picture as the client computes it: last visible column of the texture x 5 + 1. */
    private static final Map<String, Integer> MEASURED = Map.ofEntries(
            Map.entry("nexo/peach_sapling", 76), Map.entry("nexo/orange_sapling", 71), Map.entry("nexo/lemon_sapling", 61),
            Map.entry("nexo/kiwi_sapling", 71), Map.entry("item/oak_sapling", 76), Map.entry("item/spruce_sapling", 66),
            Map.entry("item/birch_sapling", 71), Map.entry("item/jungle_sapling", 61), Map.entry("item/acacia_sapling", 71),
            Map.entry("item/dark_oak_sapling", 76), Map.entry("item/cherry_sapling", 76), Map.entry("item/pale_oak_sapling", 71),
            Map.entry("item/mangrove_propagule", 56), Map.entry("item/oak_door", 66));

    private static Map<String, Glyph> icons() {
        Map<String, Glyph> icons = new HashMap<>();
        for (String table : List.of("bundled-nexo-items.yml", "bundled-vanilla-items.yml")) {
            var section = YamlConfiguration.loadConfiguration(new File("src/main/resources/" + table)).getConfigurationSection("vanilla");
            for (String id : section.getKeys(false)) icons.put(id, new Glyph(id, 16, 16, 8, section.getInt(id + ".advance", 17)));
        }
        return icons;
    }

    @Test
    void aLargePictureIsAsWideAsTheClientDrawsIt() {
        Map<String, Glyph> icons = icons();
        MEASURED.forEach((id, advance) -> {
            Glyph big = icons.get(id).large("big/" + id, 5, 8, 1);
            assertEquals(advance, big.advance(), id);
            assertEquals(80, big.width(), id);
            assertEquals(80, big.height(), id);
        });
    }

    @Test
    void everyPictureOnSaleHasItsWidthInTheTable() {
        var shops = ShopCatalog.loadAll(YamlConfiguration.loadConfiguration(new File("src/main/resources/shops.yml")), w -> { }, item -> true);
        var shown = new TreeSet<>(TravelMenu.pictures());
        shops.get("silver").products().forEach(p -> shown.add(ShopRegistry.picture(p)));
        for (String id : shown) assertTrue(icons().containsKey(id), id);
        assertTrue(shown.contains("nexo/lemon_sapling"), shown.toString());
    }
}
