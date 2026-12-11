package org.crebs.coreui.menu.dex;

import org.crebs.coreui.menu.dex.DexCatalog.Category;
import org.crebs.coreui.menu.dex.DexCatalog.Entry;
import org.crebs.coreui.menu.dex.DexCatalog.Milestone;
import org.crebs.coreui.menu.dex.DexCatalog.Status;
import org.crebs.coreui.menu.shipping.ShippingTotals;
import org.crebs.coreui.menu.shop.SellPrices;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The dex's 물고기 category: every Kokonut-Fishing species in catalogue order (grade, then number), read from
 * {@code dex/fish.tsv} (a copy of Kokonut_Fishing's fish.tsv made by tools/dex_fish.py, which also writes the icons
 * {@code dex/item/fish_<id>} and {@code dex/portrait/fish_<id>}).
 * <p>Names, grades, habitats, catch requirements and the sell price (the grade's price in shops.yml) are real. Which
 * species a player has registered is still sample data, like the rest of the dex: 커먼·언커먼 registered,
 * 레어·에픽 seen (silhouette, grade and habitats shown), 레전더리·미스틱 unknown ("?" slot, nothing shown).
 */
final class DexFish {
    /** Grades in catalogue order; {@code key} is the shops.yml fish key. */
    enum Grade {
        COMMON("커먼", "낚시", "흔히 낚이는 물고기."),
        UNCOMMON("언커먼", "낚시 · 감응 I 이상", "조금 드물게 낚이는 물고기."),
        RARE("레어", "낚시 · 감응 II 이상", "좀처럼 보기 힘든 물고기."),
        EPIC("에픽", "낚시 · 감응 III 이상", "낚으면 자랑할 만한 물고기."),
        LEGENDARY("레전더리", "낚시 · 감응 IV 이상", "전설로만 전해지던 물고기."),
        MYSTIC("미스틱", "감응 V · 예언의 파피루스", "예언 속에만 나오는 물고기.");

        final String label, how, flavor;

        Grade(String label, String how, String flavor) {
            this.label = label;
            this.how = how;
            this.flavor = flavor;
        }

        String key() { return name().toLowerCase(Locale.ROOT); }

    }

    /**
     * One species; {@code habitats} are fish.tsv keys, {@code vanilla} the vanilla item it is (cod …) or empty,
     * {@code colour} the Nexo item name colour (RGB).
     */
    record Species(String id, Grade grade, String name, List<String> habitats, String vanilla, int colour) {}

    private static final Map<String, String> HABITATS = Map.ofEntries(
            Map.entry("TEMPERATE", "온대"), Map.entry("TROPICAL", "열대"), Map.entry("COLD", "냉대"),
            Map.entry("POLAR", "한대"), Map.entry("UNDERGROUND", "지하"), Map.entry("RIVER", "강"),
            Map.entry("FOREST", "숲"), Map.entry("SKY", "하늘"), Map.entry("NETHER", "네더"),
            Map.entry("END", "엔더"), Map.entry("OVERWORLD_ALL", "오버월드 전역"));

    static final List<Species> SPECIES = load();

    private DexFish() {
    }

    static List<Species> load() {
        InputStream in = DexFish.class.getResourceAsStream("/dex/fish.tsv");
        if (in == null) return List.of();
        List<Species> out = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\t", -1);
                List<String> habitats = Arrays.stream(p[3].split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
                out.add(new Species(p[0], Grade.valueOf(p[1]), p[2], habitats, p.length > 4 ? p[4].strip() : "",
                        p.length > 5 && !p[5].isBlank() ? Integer.parseInt(p[5].strip(), 16) : 0xFFFFFF));
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return List.copyOf(out);
    }

    static Category category() {
        List<Entry> entries = new ArrayList<>();
        int registered = 0;
        for (int i = 0; i < SPECIES.size(); i++) {
            Species s = SPECIES.get(i);
            Entry entry = entry(s, i);
            if (entry.found()) registered++;
            entries.add(entry);
        }
        return new Category("fish", "물고기", "cod", "#4F80C0", SPECIES.size(), registered, List.copyOf(entries),
                milestones(registered, SPECIES.size()));
    }

    /** Sample status by grade (see the class comment); everything else comes from the catalogue. */
    static Entry entry(Species s, int index) {
        String icon = "fish_" + s.id();
        return switch (s.grade()) {
            case COMMON, UNCOMMON -> new Entry(s.id(), s.name(), icon, Status.FOUND, s.colour(), s.grade().label,
                    where(s), s.grade().how, sampleCount(s, index), description(s), sell(s.grade()),
                    s.id().equals("uncommon_01"));
            case RARE, EPIC -> new Entry(s.id(), s.name(), icon, Status.SEEN, s.colour(), s.grade().label,
                    where(s), s.grade().how, 0, List.of(hint(s.grade())), "", false);
            case LEGENDARY, MYSTIC -> new Entry(s.id(), "???", icon, Status.LOCKED, -1, "???",
                    "???", "???", 0, List.of("아직 아무도 낚은 적 없다고 한다"), "", false);
        };
    }

    static String where(Species s) {
        return String.join(" · ", s.habitats().stream().map(h -> HABITATS.getOrDefault(h, h)).toList());
    }

    /** The grade's flavour line, then where it takes special gear (or that it is a vanilla fish). */
    static List<String> description(Species s) {
        List<String> h = s.habitats();
        String note = !s.vanilla().isEmpty() ? "먹거나 구울 수 있는 바닐라 물고기."
                : h.contains("NETHER") ? "네더 용암 낚시(용암 저항)로 낚인다."
                : h.contains("END") ? "엔더 공허 낚시(공허 저항)로 낚인다."
                : h.contains("SKY") ? "하늘 낚시(천공)로도 낚인다."
                : null;
        return note == null ? List.of(s.grade().flavor) : List.of(s.grade().flavor, note);
    }

    static String hint(Grade grade) {
        return switch (grade) {
            case COMMON -> "어느 낚싯대로도 낚인다고 한다";
            case MYSTIC -> "예언의 파피루스가 필요하다고 한다";
            default -> grade.how.replace("낚시 · ", "") + " 낚싯대가 필요하다고 한다";
        };
    }

    /** The grade's sell price in shops.yml ("$240", "₩50"), or empty while the shops are not loaded. */
    static String sell(Grade grade) {
        SellPrices.Price price = SellPrices.fish(grade.key());
        return price == null ? "" : ShippingTotals.money(price.product().currency(), price.product().price());
    }

    private static int sampleCount(Species s, int index) {
        return s.grade() == Grade.COMMON ? 12 + index * 53 % 180 : 1 + index * 17 % 30;
    }

    private static List<Milestone> milestones(int registered, int total) {
        return DexCatalog.ladder("fish", registered, List.of(
                new DexCatalog.Step(1, "gold_nugget", "첫 등록", "50 코인"),
                new DexCatalog.Step(10, "paper", "10종 등록", "칭호 [초보 낚시꾼]"),
                new DexCatalog.Step(44, "gold_nugget", "44종 등록", "200 코인 · [물가의 기록자]"),
                new DexCatalog.Step(100, "bundle", "100종 등록", "낚시 가방 (+9칸)"),
                new DexCatalog.Step(total, "fish_mystic_01", total + "종 완성", "낚싯대 스킨 · [바다의 백과사전]")));
    }
}
