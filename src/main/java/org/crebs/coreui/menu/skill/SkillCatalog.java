package org.crebs.coreui.menu.skill;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sample data of the skill tree prototype ({@link SkillMenu}): one skill (채광) with its tech tree, level rewards,
 * passive bonuses, XP table and a few statistics. There is no skill system behind it yet; a real one would supply
 * the same records.
 * <p>
 * Follows the 숙련도 plan ({@code plan/기획/skillpoint.md}): level 100, the cumulative XP curve
 * {@link #xpToReach}, promotion quests at 25 · 50 · 75 · 100, 채광 covering 보석 세공, the 채광 VIP lounge at
 * Lv. 50. The plan leaves the tree itself, the point rate and the rewards open, so those stay samples; nodes avoid
 * the effects of the pickaxe enchantments ({@code plan/기획/mine.md}: 행운, 추출, 광맥, 굴착).
 */
final class SkillCatalog {
    /** Requirement id of nodes that hang directly from the root (the skill itself, top of the tree). */
    static final String HUB = "hub";

    enum Branch {
        DIG("채굴"), GEM("세공"), SUPPORT("보조");

        final String label;

        Branch(String label) { this.label = label; }
    }

    /**
     * One node of the tree. {@code row} and {@code h} place it on {@link SkillMenu}'s grid (rows top to bottom,
     * columns in half steps); {@code icon} is a vanilla item key. {@code requires} lists node ids or {@link #HUB};
     * every one of them must be learned first. {@code level} is the skill level needed.
     */
    record Node(String id, String name, String icon, Branch branch, int tier, int row, int h, int cost, int level,
                List<String> requires, String description, String effect) {
    }

    record LevelReward(int level, String icon, String title, String reward) {
    }

    /** Passive bonus that grows with the skill level: {@code perLevel} percent per level. */
    record Bonus(String name, double perLevel) {
    }

    record XpSource(String icon, String name, int xp) {
    }

    record Stat(String label, String value) {
    }

    /** {@code promotions}: levels where growth stops until that level's promotion quest is done. */
    record Skill(String id, String name, String icon, int maxLevel, int levelsPerPoint, List<Integer> promotions,
                 List<Node> nodes, List<LevelReward> rewards, List<Bonus> bonuses, List<XpSource> sources,
                 List<Stat> stats) {
        Node node(String id) {
            if (id == null) return null;
            for (Node n : nodes) if (n.id().equals(id)) return n;
            return null;
        }

        /** Nodes that list {@code parent} as a requirement. */
        List<Node> children(Node parent) {
            return nodes.stream().filter(n -> n.requires().contains(parent.id())).toList();
        }

        /** Total cost of the nodes of each branch, in declaration order. */
        Map<Branch, Integer> branchCost() {
            Map<Branch, Integer> out = new LinkedHashMap<>();
            for (Branch b : Branch.values()) out.put(b, 0);
            for (Node n : nodes) out.merge(n.branch(), n.cost(), Integer::sum);
            return out;
        }
    }

    /** Total XP from level 0 to {@code level}: {@code round(2,000 L + 144 L² + 3.36 L³)}, 5,000,000 at 100. */
    static long xpToReach(int level) {
        return Math.round(2000.0 * level + 144.0 * level * level + 3.36 * level * level * level);
    }

    /** XP from {@code level} to the next one. */
    static long xpToNext(int level) {
        return xpToReach(level + 1) - xpToReach(level);
    }

    private static Node node(String id, String name, String icon, Branch branch, int tier, int row, int h, int cost,
                             int level, List<String> requires, String description, String effect) {
        return new Node(id, name, icon, branch, tier, row, h, cost, level, requires, description, effect);
    }

    /**
     * 채광, drawn top-down from the skill at the top (row 0) on a 7-column grid (h = 2 × column):
     * <pre>
     *            gemsense       whet          arm
     * steady           thrift   lamp   survey focus      stamina
     * grain            trader          hawkeye deepbreath insight
     * master  recut    rare            ladder delver     pack
     * mythic                                             undying
     * </pre>
     * 세공 on the left, 보조 down the middle, 채굴 on the right. Every node has one parent, so a split is a bracket.
     */
    static final Skill MINING = new Skill("mining", "채광", "diamond_pickaxe", 100, 5, List.of(25, 50, 75, 100), List.of(
            // 세공 (columns 0~2): 보석 원석과 보석 세공(plan/기획/gemcutting.md)
            node("gemsense", "보석 감별", "amethyst_shard", Branch.GEM, 1, 1, 2, 1, 1, List.of(HUB),
                    "보석 광물의 원석을 알아봅니다. 원석을 녹이는 시간이 짧아집니다.", "보석 원석 제련 시간 -30%"),
            node("steady", "안정된 손", "brush", Branch.GEM, 2, 2, 0, 1, 20, List.of("gemsense"),
                    "손이 떨리지 않아 첫 세공부터 잘 다듬습니다.", "세공 시작 성공률 75% → 80%"),
            node("thrift", "알뜰한 세공", "gold_nugget", Branch.GEM, 2, 2, 4, 1, 20, List.of("gemsense"),
                    "도구를 아껴 써서 세공 비용이 줄어듭니다.", "세공 비용 5골드 → 4골드"),
            node("grain", "결 읽기", "prismarine_crystals", Branch.GEM, 3, 3, 0, 1, 40, List.of("steady"),
                    "보석의 결을 읽어 결함을 건드리지 않고 지나갑니다.", "결함 시도 성공률 -10%p"),
            node("trader", "보석 상인", "emerald", Branch.GEM, 3, 3, 4, 1, 40, List.of("thrift"),
                    "보석 값을 잘 알아 세공한 보석을 더 비싸게 팝니다.", "세공 보석 판매가 +10%"),
            node("master", "명장의 손길", "diamond", Branch.GEM, 4, 4, 0, 1, 60, List.of("grain"),
                    "마무리 손질로 보석의 빛을 한 번 더 살립니다.", "세공 최종 점수 +1 (최대 20점)"),
            node("recut", "다시 다듬기", "shears", Branch.GEM, 4, 4, 2, 1, 60, List.of("trader"),
                    "마음에 들지 않는 보석을 한 번 더 깎아 봅니다.", "커먼 결과를 하루 1회 무료로 재세공"),
            node("rare", "희귀 원석", "echo_shard", Branch.GEM, 4, 4, 4, 2, 60, List.of("trader"),
                    "깊은 곳에서 귀한 보석의 원석을 더 자주 찾습니다.", "오팔·엔더라이트 원석 출현 확률 +10%"),
            node("mythic", "신화의 세공", "nether_star", Branch.GEM, 5, 5, 0, 2, 80, List.of("master"),
                    "전설로 남을 보석을 빚어냅니다. 미스틱 등급이 조금 더 쉬워집니다.", "미스틱 기준 점수 17점 → 16점"),
            // 보조 (column 3)
            node("whet", "숫돌질", "flint", Branch.SUPPORT, 1, 1, 6, 1, 1, List.of(HUB),
                    "틈틈이 날을 세워 곡괭이를 오래 씁니다.", "곡괭이 내구도 소모 -15%"),
            node("lamp", "광부의 등불", "lantern", Branch.SUPPORT, 2, 2, 6, 1, 20, List.of("whet"),
                    "어두운 갱도에 익숙해져 빛이 없어도 손이 느려지지 않습니다.", "어둠 속 채굴 속도 감소 없음"),
            // 채굴 (columns 4~6): 야생 채광과 에고 광산(plan/기획/mine.md)
            node("arm", "강인한 팔", "golden_pickaxe", Branch.DIG, 1, 1, 10, 1, 1, List.of(HUB),
                    "곡괭이질에 힘이 붙어 돌과 광석을 더 빨리 캡니다. 효율 각인과 따로 적용됩니다.", "채굴 속도 +5%"),
            node("survey", "광맥 탐지", "compass", Branch.DIG, 2, 2, 8, 1, 20, List.of("arm"),
                    "웅크린 채 곡괭이를 들면 가장 가까운 재료 광물의 방향을 느낍니다.", "탐지 범위 24칸 · 재사용 대기 60초"),
            node("focus", "집중 채굴", "blaze_powder", Branch.DIG, 2, 2, 10, 1, 20, List.of("arm"),
                    "같은 광석을 이어서 캘수록 손이 빨라집니다. 다른 블록을 캐면 초기화됩니다.", "연속 채굴마다 속도 +2% (최대 10회)"),
            node("stamina", "지구력", "golden_apple", Branch.DIG, 2, 2, 12, 1, 20, List.of("arm"),
                    "오래 일해도 쉽게 지치지 않습니다.", "채굴 중 허기 소모 -20%"),
            node("hawkeye", "매의 눈", "spyglass", Branch.DIG, 3, 3, 8, 1, 40, List.of("survey"),
                    "광석을 캐면 주변에 숨은 같은 광석의 윤곽이 잠시 보입니다.", "반경 6칸 · 3초 동안 표시"),
            node("deepbreath", "깊은 숨", "heart_of_the_sea", Branch.DIG, 3, 3, 10, 1, 40, List.of("focus"),
                    "에고 광산 깊은 층의 무거운 공기에도 곡괭이가 덜 무뎌집니다.", "에고 광산 층별 채굴 속도 감소 -30%"),
            node("insight", "숙련의 깨달음", "experience_bottle", Branch.DIG, 3, 3, 12, 1, 40, List.of("stamina"),
                    "일하면서 배웁니다. 광석을 캘 때 경험 구슬이 더 나옵니다.", "광석 경험 구슬 +25%"),
            node("ladder", "길잡이", "ladder", Branch.DIG, 4, 4, 8, 1, 60, List.of("hawkeye"),
                    "에고 광산에서 아래층으로 가는 사다리를 더 잘 찾아냅니다.", "사다리 등장 확률 +20%"),
            node("delver", "심층 광부", "iron_chestplate", Branch.DIG, 4, 4, 10, 2, 60, List.of("deepbreath"),
                    "깊은 층의 몹에게도 쉽게 밀리지 않습니다.", "에고 광산 몹에게 받는 피해 -10%"),
            node("pack", "넉넉한 배낭", "bundle", Branch.DIG, 4, 4, 12, 1, 60, List.of("insight"),
                    "짐 싸는 요령이 생겨 캔 광물이 바로 가방에 들어옵니다.", "캔 광물 자동 획득"),
            node("undying", "불굴의 광부", "totem_of_undying", Branch.DIG, 5, 5, 12, 2, 80, List.of("pack"),
                    "갱도에서 쓰러질 만큼 다쳐도 한 번은 버텨 냅니다.", "지하에서 치명상 1회 방어 · 대기 10분")),
            List.of(new LevelReward(10, "iron_pickaxe", "Lv. 10 달성", "견습 광부의 곡괭이"),
                    new LevelReward(20, "gold_ingot", "Lv. 20 달성", "골드 2,000"),
                    new LevelReward(40, "enchanted_book", "Lv. 40 달성", "행운 II 각인서"),
                    new LevelReward(50, "diamond", "Lv. 50 달성", "채광 VIP 라운지 입장"),
                    new LevelReward(100, "netherite_pickaxe", "Lv. 100 달성", "칭호 「광맥의 주인」")),
            List.of(new Bonus("채굴 속도", 0.2), new Bonus("채광 경험치", 0.1), new Bonus("광물 판매가", 0.1)),
            List.of(new XpSource("coal", "석탄", 5), new XpSource("raw_copper", "구리 원석", 6),
                    new XpSource("raw_iron", "철 원석", 10), new XpSource("redstone", "레드스톤", 12),
                    new XpSource("raw_gold", "금 원석", 14), new XpSource("lapis_lazuli", "청금석", 16),
                    new XpSource("diamond", "다이아몬드", 40), new XpSource("emerald", "에메랄드", 50)),
            List.of(new Stat("누적 경험치", "745,293 XP"), new Stat("서버 순위 (누적 경험치)", "17위")));

    private SkillCatalog() {
    }
}
