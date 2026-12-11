package org.crebs.coreui.menu.dex;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.crebs.coreui.menu.dex.DexCatalog.Category;
import org.crebs.coreui.menu.dex.DexCatalog.Entry;
import org.crebs.coreui.menu.dex.DexCatalog.Status;
import org.crebs.coreui.menu.render.TextWidths;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DexFishTest {
    /** Detail page (ItemDexMenu): values sit under their labels across the 200 px page. */
    private static final int VALUE_WIDTH = 200, PAGE = 200;

    @Test
    void listsEveryFishingSpeciesInCatalogueOrder() {
        Map<DexFish.Grade, Long> grades = DexFish.SPECIES.stream()
                .collect(Collectors.groupingBy(DexFish.Species::grade, Collectors.counting()));
        assertEquals(152, DexFish.SPECIES.size());
        assertEquals(Map.of(DexFish.Grade.COMMON, 44L, DexFish.Grade.UNCOMMON, 36L, DexFish.Grade.RARE, 28L,
                DexFish.Grade.EPIC, 21L, DexFish.Grade.LEGENDARY, 13L, DexFish.Grade.MYSTIC, 10L), grades);
        assertEquals("common_01", DexFish.SPECIES.getFirst().id());
        assertEquals(DexFish.Grade.MYSTIC, DexFish.SPECIES.getLast().grade());
    }

    @Test
    void everyFishHasBothDexIcons() throws IOException {
        String table = Files.readString(Path.of("src/main/resources/bundled-dex-fish.yml"));
        for (DexFish.Species s : DexFish.SPECIES) {
            assertTrue(table.contains("  dex/item/fish_" + s.id() + ":\n"), s.id());
            assertTrue(table.contains("  dex/portrait/fish_" + s.id() + ":\n"), s.id());
        }
    }

    @Test
    void textFitsTheDetailPage() {
        Category fish = DexFish.category();
        Function<String, Integer> w = text -> TextWidths.width(Component.text(text));
        int card = PAGE - 84;  // the header column right of the 76 px picture slot
        for (Entry e : fish.entries()) {
            assertTrue(w.apply(e.where()) <= VALUE_WIDTH, e.where());
            assertTrue(w.apply(e.how()) <= VALUE_WIDTH, e.how());
            for (String line : e.description()) assertTrue(w.apply(line) <= PAGE, line);
            assertTrue(TextWidths.width(Component.text(e.name()).decorate(TextDecoration.BOLD)) <= card, e.name());
            assertTrue(e.status() == Status.FOUND || e.description().size() == 1, e.id());
        }
    }

    @Test
    void sampleCountsMatchTheEntries() {
        Category fish = DexFish.category();
        assertEquals(152, fish.total());
        assertEquals(fish.entries().stream().filter(Entry::found).count(), fish.registered());
        assertTrue(fish.entries().stream().filter(e -> e.status() != Status.LOCKED).allMatch(e -> e.colour() >= 0));
        assertEquals(0x55FF55, fish.entries().stream().filter(e -> e.id().equals("uncommon_01")).findFirst().orElseThrow().colour());
        DexCatalog catalog = DexCatalog.sample();
        assertEquals(catalog.categories().stream().mapToInt(Category::total).sum(), catalog.total());
    }
}
