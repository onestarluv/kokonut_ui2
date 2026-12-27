package org.crebs.coreui.menu.trade;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the trade screens show of one player (plan/기획/trade.md): the ships with their goods, the reroll and the three
 * upgrades. Display data only; whoever fills it decides, and every action is checked again where it is carried out.
 *
 * @param ships            every ship in order, also the locked ones
 * @param rerollLeft       seconds until the next reroll, 0 = now
 * @param slots            bought levels of 목록 칸 확장, 대기 시간 단축 and 요구 수량 감소
 */
public record TradeBoard(List<Ship> ships, long rerollLeft, int slots, int speed, int amount) {
    public static final int GOODS = 4, REROLL_COST = 20_000, REWARD_GOLD = 3;
    /** Goods whose Nexo item shows a vanilla picture (Kokonut_Contents {@code artisan_crops.yml}, {@code livestock.yml}). */
    private static final Map<String, String> VANILLA = Map.ofEntries(Map.entry("artisan_crop_wheat", "wheat"), Map.entry("artisan_crop_carrot", "carrot"),
            Map.entry("artisan_crop_potato", "potato"), Map.entry("artisan_crop_beetroot", "beetroot"), Map.entry("artisan_egg", "egg"),
            Map.entry("artisan_red_mushroom", "red_mushroom"), Map.entry("artisan_goat_horn", "goat_horn"), Map.entry("artisan_wool", "white_wool"),
            Map.entry("artisan_rabbit_foot", "rabbit_foot"), Map.entry("artisan_turtle_egg", "turtle_egg"), Map.entry("artisan_sniffer_egg", "sniffer_egg"),
            Map.entry("artisan_froglight", "ochre_froglight"), Map.entry("mat_arcanium", "mat_arcanium"));
    /**
     * Icons drawn in the ship rows. Those rows stand at different heights and other item icons have one height only
     * (offsets), so the pack gives these every one. Fish icons have them all anyway.
     */
    public static final Set<String> ICONS = Stream.concat(VANILLA.keySet().stream(), Stream.of("tomato", "cabbage", "corn", "white_grape",
            "garnet", "topaz", "citrine", "peridot", "sapphire", "enderite", "artisan_crop_onion", "artisan_crop_tomato", "artisan_crop_cabbage",
            "artisan_crop_corn", "artisan_crop_rice", "artisan_crop_red_grape", "artisan_crop_white_grape", "artisan_crop_peach", "artisan_crop_orange",
            "artisan_crop_lemon", "artisan_milk_can", "artisan_truffle", "truffle_oil")).map(TradeBoard::icon).collect(Collectors.toUnmodifiableSet());

    /** Glyph id of a Nexo item's 16 px picture. */
    static String icon(String item) {
        if (item.startsWith("fish_")) return "dex/item/" + item;
        return VANILLA.containsKey(item) ? "item/" + VANILLA.get(item) : "nexo/" + item;
    }

    /** @param item Nexo item id */
    public static Goods goods(String item, String name, int amount, boolean placed) {
        String plain = name.startsWith("장인의 ") ? name.substring(4) : name.equals("아르카늄 조각") ? "아르카늄" : name;
        return new Goods(icon(item), plain, amount, placed, name.startsWith("장인의 "));
    }

    /**
     * @param icon    glyph id of the 16 px item picture
     * @param artisan only the artisan grade counts
     */
    public record Goods(String icon, String name, int amount, boolean placed, boolean artisan) {}

    public enum State {
        /** Collecting boxes. */
        OPEN,
        /** Departed; {@link Ship#left} counts down. */
        WAITING,
        /** The reward can be taken. */
        READY,
        LOCKED
    }

    /**
     * @param left seconds until the reward, of {@code total} (WAITING only)
     * @param gold the reward, with the village tech's bonus settled at departure
     */
    public record Ship(int number, State state, List<Goods> goods, long left, long total, int gold) {
        public Ship(int number, State state, List<Goods> goods, long left, long total) { this(number, state, goods, left, total, REWARD_GOLD); }
        public Ship { goods = List.copyOf(goods); }
        public static Ship locked(int number) { return new Ship(number, State.LOCKED, List.of(), 0, 0); }
        public int placed() { return (int) goods.stream().filter(Goods::placed).count(); }
    }

    public enum Upgrade {
        SLOTS("목록 칸 확장", "칸 열기", 100_000, 250_000, 500_000),
        WAIT("대기 시간 단축", "강화", 30_000, 50_000, 80_000, 120_000, 170_000),
        AMOUNT("요구 수량 감소", "강화", 75_000, 150_000, 300_000);

        public final String label, action;
        private final int[] costs;

        Upgrade(String label, String action, int... costs) {
            this.label = label;
            this.action = action;
            this.costs = costs;
        }

        public int max() { return costs.length; }

        /** Silver for the step from {@code level} to the next one. */
        public int cost(int level) { return costs[level]; }

        /** What {@code level} gives. */
        public String effect(int level) {
            return switch (this) {
                case SLOTS -> 2 + level + "칸";
                case WAIT -> 24 - level + "시간";
                case AMOUNT -> level * 10 + "%";
            };
        }
    }

    public TradeBoard { ships = List.copyOf(ships); }

    public int level(Upgrade upgrade) {
        return switch (upgrade) {
            case SLOTS -> slots;
            case WAIT -> speed;
            case AMOUNT -> amount;
        };
    }

    /** A box stands on a ship that has not departed: no reroll and no 요구 수량 감소 until it is taken back. */
    public boolean boxesOut() {
        return ships.stream().anyMatch(ship -> ship.state() == State.OPEN && ship.placed() > 0);
    }

    /** Why the lists cannot be rerolled, or null. {@code silver} is only the shown balance; negative = not known yet. */
    public String rerollBlocked(double silver) {
        if (ships.stream().noneMatch(ship -> ship.state() == State.OPEN)) return "바꿀 목록 없음";
        if (boxesOut()) return "박스 회수 필요";
        if (rerollLeft > 0) return time(rerollLeft);
        return silver >= 0 && silver < REROLL_COST ? "실버 부족" : null;
    }

    /** Why the next level cannot be bought, or null. At the last level always "최대". */
    public String upgradeBlocked(Upgrade upgrade, double silver) {
        int level = level(upgrade);
        if (level >= upgrade.max()) return "최대";
        if (upgrade == Upgrade.AMOUNT && boxesOut()) return "박스 회수 필요";
        return silver >= 0 && silver < upgrade.cost(level) ? "실버 부족" : null;
    }

    /** "18시간 42분", "42분"; the screen stands still, so it shows no seconds. Never 0분 while some time is left. */
    public static String time(long seconds) {
        long minutes = Math.ceilDiv(Math.max(0, seconds), 60L);
        return minutes >= 60 ? minutes / 60 + "시간 " + minutes % 60 + "분" : minutes + "분";
    }

    /** Example for tests and the preview tool: one ship being filled, one away, one back, two locked. */
    public static TradeBoard sample() {
        return new TradeBoard(List.of(
                new Ship(1, State.OPEN, List.of(goods("fish_common_05", "고등어", 28, true), goods("garnet", "가넷", 9, true),
                        goods("artisan_sniffer_egg", "장인의 스니퍼알", 3, false), goods("mat_arcanium", "아르카늄 조각", 28, false)), 0, 0),
                new Ship(2, State.WAITING, List.of(goods("cabbage", "양배추", 27, true), goods("fish_uncommon_05", "개복치", 14, true),
                        goods("artisan_crop_white_grape", "장인의 청포도", 7, true), goods("truffle_oil", "트러플 오일", 1, true)), 67_330, 22 * 3600),
                new Ship(3, State.READY, List.of(goods("tomato", "토마토", 27, true), goods("artisan_wool", "장인의 양털", 3, true),
                        goods("fish_rare_04", "네온테트라", 7, true), goods("corn", "옥수수", 27, true)), 0, 0),
                Ship.locked(4), Ship.locked(5)), 0, 1, 2, 1);
    }
}
