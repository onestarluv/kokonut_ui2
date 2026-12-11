package org.crebs.coreui.menu.skill;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sample data of the skill tree prototype ({@link SkillMenu}): the five skills (농사 · 요리 · 낚시 · 채광 · 모험), each with
 * its tech tree, level rewards, passive bonuses, XP table and a few statistics. There is no skill system behind it
 * yet; a real one would supply the same records.
 * <p>
 * Follows the 숙련도 plan ({@code plan/기획/skillpoint.md}): level 100, the cumulative XP curve
 * {@link #xpToReach}, promotion quests at 25 · 50 · 75 · 100, 채광 covering 보석 세공, 모험 covering 사냥 · 구조물
 * 탐험 (전리품) · 채집, 농사 covering 과수 · 목축, 요리 covering 가공, a VIP lounge per skill at
 * Lv. 50, the plan's XP per fish grade. The plan leaves the trees, the point rate and the rewards open, so those stay
 * samples; nodes avoid the effects of the tool enchantments ({@code plan/기획/enchant.md}, {@code mine.md}).
 */
final class SkillCatalog {
    /** Requirement id of nodes that hang directly from the root (the skill itself, top of the tree). */
    static final String HUB = "hub";

    /** One of a skill's two branches; {@code label} is shown with the selected node. */
    record Branch(String label) {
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

    /** {@code xp}: one amount ("5") or a range ("12~18"), shown as "+5 XP". */
    record XpSource(String icon, String name, String xp) {
    }

    record Stat(String label, String value) {
    }

    /**
     * {@code promotions}: levels where growth stops until that level's promotion quest is done. {@code branches}:
     * left to right in the tree. {@code sourceUnit} heads the XP table ("광석 1개당"), {@code sourceNote} is the line
     * under it.
     */
    record Skill(String id, String name, String icon, int maxLevel, int levelsPerPoint, List<Integer> promotions,
                 List<Branch> branches, List<Node> nodes, List<LevelReward> rewards, List<Bonus> bonuses,
                 String sourceUnit, List<XpSource> sources, String sourceNote, List<Stat> stats) {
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
            for (Branch b : branches) out.put(b, 0);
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

    /** Node on {@code row} with one {@code parent}: its tier is the row, the level needed 1 on row 1 and 20 more per row below. */
    private static Node n(String id, String name, String icon, Branch branch, int row, int h, int cost, String parent,
                          String description, String effect) {
        return node(id, name, icon, branch, row, row, h, cost, row == 1 ? 1 : (row - 1) * 20, List.of(parent), description, effect);
    }

    private static List<LevelReward> rewards(String lv10Icon, String lv10, String lv40, String lv50Icon, String skill,
                                             String lv100Icon, String title) {
        return List.of(new LevelReward(10, lv10Icon, "Lv. 10 달성", lv10),
                new LevelReward(20, "gold_ingot", "Lv. 20 달성", "골드 2,000"),
                new LevelReward(40, "enchanted_book", "Lv. 40 달성", lv40),
                new LevelReward(50, lv50Icon, "Lv. 50 달성", skill + " VIP 라운지 입장"),
                new LevelReward(100, lv100Icon, "Lv. 100 달성", "칭호 「" + title + "」"));
    }

    private static final Branch GEM = new Branch("세공"), DIG = new Branch("채굴");
    private static final Branch HUNT = new Branch("사냥"), LOOT = new Branch("탐험");
    private static final Branch CATCH = new Branch("어획"), TRAP = new Branch("통발");
    private static final Branch FIELD = new Branch("경작"), RANCH = new Branch("목축");
    private static final Branch COOK = new Branch("조리"), CRAFT = new Branch("가공");

    /**
     * 채광, drawn top-down from the skill at the top (row 0) on a 7-column grid (h = 2 × column):
     * <pre>
     *            gemsense                     arm
     * steady           thrift          survey focus      stamina
     * grain            trader          hawkeye deepbreath insight
     * master  recut    rare            ladder delver     pack
     * mythic                           lamp              undying
     * </pre>
     * 세공 on the left, 채굴 on the right. Every node has one parent, so a split is a bracket.
     */
    static final Skill MINING = new Skill("mining", "채광", "diamond_pickaxe", 100, 5, List.of(25, 50, 75, 100),
            List.of(GEM, DIG), List.of(
            // 세공 (columns 0~2): 보석 원석과 보석 세공(plan/기획/gemcutting.md)
            node("gemsense", "보석 감별", "amethyst_shard", GEM, 1, 1, 2, 1, 1, List.of(HUB),
                    "보석 광물의 원석을 알아봅니다. 원석을 녹이는 시간이 짧아집니다.", "보석 원석 제련 시간 -30%"),
            node("steady", "안정된 손", "brush", GEM, 2, 2, 0, 1, 20, List.of("gemsense"),
                    "손이 떨리지 않아 첫 세공부터 잘 다듬습니다.", "세공 시작 성공률 75% → 80%"),
            node("thrift", "알뜰한 세공", "gold_nugget", GEM, 2, 2, 4, 1, 20, List.of("gemsense"),
                    "도구를 아껴 써서 세공 비용이 줄어듭니다.", "세공 비용 5골드 → 4골드"),
            node("grain", "결 읽기", "prismarine_crystals", GEM, 3, 3, 0, 1, 40, List.of("steady"),
                    "보석의 결을 읽어 결함을 건드리지 않고 지나갑니다.", "결함 시도 성공률 -10%p"),
            node("trader", "보석 상인", "emerald", GEM, 3, 3, 4, 1, 40, List.of("thrift"),
                    "보석 값을 잘 알아 세공한 보석을 더 비싸게 팝니다.", "세공 보석 판매가 +10%"),
            node("master", "명장의 손길", "diamond", GEM, 4, 4, 0, 1, 60, List.of("grain"),
                    "마무리 손질로 보석의 빛을 한 번 더 살립니다.", "세공 최종 점수 +1 (최대 20점)"),
            node("recut", "다시 다듬기", "shears", GEM, 4, 4, 2, 1, 60, List.of("trader"),
                    "마음에 들지 않는 보석을 한 번 더 깎아 봅니다.", "커먼 결과를 하루 1회 무료로 재세공"),
            node("rare", "희귀 원석", "echo_shard", GEM, 4, 4, 4, 2, 60, List.of("trader"),
                    "깊은 곳에서 귀한 보석의 원석을 더 자주 찾습니다.", "오팔·엔더라이트 원석 출현 확률 +10%"),
            node("mythic", "신화의 세공", "nether_star", GEM, 5, 5, 0, 2, 80, List.of("master"),
                    "전설로 남을 보석을 빚어냅니다. 미스틱 등급이 조금 더 쉬워집니다.", "미스틱 기준 점수 17점 → 16점"),
            // 채굴 (columns 4~6): 야생 채광과 에고 광산(plan/기획/mine.md)
            node("arm", "강인한 팔", "golden_pickaxe", DIG, 1, 1, 10, 1, 1, List.of(HUB),
                    "곡괭이질에 힘이 붙어 돌과 광석을 더 빨리 캡니다. 효율 각인과 따로 적용됩니다.", "채굴 속도 +5%"),
            node("survey", "광맥 탐지", "compass", DIG, 2, 2, 8, 1, 20, List.of("arm"),
                    "웅크린 채 곡괭이를 들면 가장 가까운 재료 광물의 방향을 느낍니다.", "탐지 범위 24칸 · 재사용 대기 60초"),
            node("focus", "집중 채굴", "blaze_powder", DIG, 2, 2, 10, 1, 20, List.of("arm"),
                    "같은 광석을 이어서 캘수록 손이 빨라집니다. 다른 블록을 캐면 초기화됩니다.", "연속 채굴마다 속도 +2% (최대 10회)"),
            node("stamina", "지구력", "golden_apple", DIG, 2, 2, 12, 1, 20, List.of("arm"),
                    "오래 일해도 쉽게 지치지 않습니다.", "채굴 중 허기 소모 -20%"),
            node("hawkeye", "매의 눈", "spyglass", DIG, 3, 3, 8, 1, 40, List.of("survey"),
                    "광석을 캐면 주변에 숨은 같은 광석의 윤곽이 잠시 보입니다.", "반경 6칸 · 3초 동안 표시"),
            node("deepbreath", "깊은 숨", "heart_of_the_sea", DIG, 3, 3, 10, 1, 40, List.of("focus"),
                    "에고 광산 깊은 층의 무거운 공기에도 곡괭이가 덜 무뎌집니다.", "에고 광산 층별 채굴 속도 감소 -30%"),
            node("insight", "숙련의 깨달음", "experience_bottle", DIG, 3, 3, 12, 1, 40, List.of("stamina"),
                    "일하면서 배웁니다. 광석을 캘 때 경험 구슬이 더 나옵니다.", "광석 경험 구슬 +25%"),
            node("ladder", "길잡이", "ladder", DIG, 4, 4, 8, 1, 60, List.of("hawkeye"),
                    "에고 광산에서 아래층으로 가는 사다리를 더 잘 찾아냅니다.", "사다리 등장 확률 +20%"),
            node("delver", "심층 광부", "iron_chestplate", DIG, 4, 4, 10, 2, 60, List.of("deepbreath"),
                    "깊은 층의 몹에게도 쉽게 밀리지 않습니다.", "에고 광산 몹에게 받는 피해 -10%"),
            node("pack", "넉넉한 배낭", "bundle", DIG, 4, 4, 12, 1, 60, List.of("insight"),
                    "짐 싸는 요령이 생겨 캔 광물이 바로 가방에 들어옵니다.", "캔 광물 자동 획득"),
            node("lamp", "광부의 등불", "lantern", DIG, 5, 5, 8, 1, 80, List.of("ladder"),
                    "어두운 갱도에 익숙해져 빛이 없어도 손이 느려지지 않습니다.", "어둠 속 채굴 속도 감소 없음"),
            node("undying", "불굴의 광부", "totem_of_undying", DIG, 5, 5, 12, 2, 80, List.of("pack"),
                    "갱도에서 쓰러질 만큼 다쳐도 한 번은 버텨 냅니다.", "지하에서 치명상 1회 방어 · 대기 10분")),
            List.of(new LevelReward(10, "iron_pickaxe", "Lv. 10 달성", "견습 광부의 곡괭이"),
                    new LevelReward(20, "gold_ingot", "Lv. 20 달성", "골드 2,000"),
                    new LevelReward(40, "enchanted_book", "Lv. 40 달성", "행운 II 각인서"),
                    new LevelReward(50, "diamond", "Lv. 50 달성", "채광 VIP 라운지 입장"),
                    new LevelReward(100, "netherite_pickaxe", "Lv. 100 달성", "칭호 「광맥의 주인」")),
            List.of(new Bonus("채굴 속도", 0.2), new Bonus("채광 경험치", 0.1), new Bonus("광물 판매가", 0.1)),
            "광석 1개당",
            List.of(new XpSource("coal", "석탄", "5"), new XpSource("raw_copper", "구리 원석", "6"),
                    new XpSource("raw_iron", "철 원석", "10"), new XpSource("redstone", "레드스톤", "12"),
                    new XpSource("raw_gold", "금 원석", "14"), new XpSource("lapis_lazuli", "청금석", "16"),
                    new XpSource("diamond", "다이아몬드", "40"), new XpSource("emerald", "에메랄드", "50")),
            "섬세한 손길로 캔 광석은 경험치를 주지 않습니다.",
            List.of(new Stat("누적 경험치", "745,293 XP"), new Stat("서버 순위 (누적 경험치)", "17위")));

    /*
     * Every skill has two branches: the left one in columns 0~2 (h 0~4) under column 1, the right one in columns 4~6
     * (h 8~12) under column 5. Column 3 holds only the skill itself.
     * <pre>
     *           left (h0~4)               right (h8~12)
     * row 1          L1             ·          R1
     * row 2     L2   L3   L4              R2   R3   R4
     * ...
     * </pre>
     */

    /**
     * 모험: 사냥 (몹 처치), 탐험 (구조물 · 전리품 상자 · 고고학 · 시련의 회당).
     * Nodes avoid the sword and bow enchantments (약탈, 날카로움, 힘 …).
     */
    static final Skill ADVENTURE = new Skill("adventure", "모험", "diamond_sword", 100, 5, List.of(25, 50, 75, 100),
            List.of(HUNT, LOOT), List.of(
            // 사냥 (columns 0~2)
            n("track", "추적", "bone", HUNT, 1, 2, 1, HUB,
                    "쓰러뜨린 몹의 흔적을 읽어 같은 무리를 찾아냅니다.", "처치 시 반경 16칸 같은 몹 발광 5초"),
            n("weakspot", "약점 간파", "spider_eye", HUNT, 2, 0, 1, "track",
                    "몹의 약한 곳을 알아 더 아프게 칩니다. 보스에게는 통하지 않습니다.", "일반 몹에게 주는 피해 +5%"),
            n("tanner", "가죽 손질", "leather", HUNT, 2, 2, 1, "track",
                    "잡은 짐승의 가죽과 깃털을 버리지 않고 챙깁니다.", "동물 처치 시 25% 확률로 재료 1개 추가"),
            n("aim", "숨 고르기", "arrow", HUNT, 3, 0, 1, "weakspot",
                    "시위를 당긴 채 숨을 참아 조준이 흔들리지 않습니다.", "활·쇠뇌 완전 충전 시 피해 +8%"),
            n("journal", "사냥 일지", "writable_book", HUNT, 3, 2, 1, "tanner",
                    "처음 보는 몹을 잡으면 일지에 적어 두고 많이 배웁니다.", "새 몹 종류 첫 처치 시 +200 XP"),
            n("standfast", "포위 돌파", "iron_ingot", HUNT, 4, 0, 1, "aim",
                    "몹에게 둘러싸여도 버팁니다.", "주변 6칸에 몹 3마리 이상이면 받는 피해 -10%"),
            n("chase", "끈질긴 추격", "rabbit_foot", HUNT, 4, 2, 2, "journal",
                    "적을 쓰러뜨린 기세로 다음 적에게 달려갑니다.", "몹 처치 후 3초간 이동 속도 +15%"),
            n("champion", "용사의 기백", "blaze_rod", HUNT, 5, 0, 2, "standfast",
                    "강한 적 앞에서 더 강해집니다.", "최대 체력 100 이상인 몹에게 주는 피해 +10%"),
            // 탐험 (columns 4~6)
            n("explorer", "탐험가의 감", "filled_map", LOOT, 1, 10, 1, HUB,
                    "구조물 가까이 가면 기척을 느낍니다.", "반경 48칸 안 구조물 방향 표시"),
            n("archaeology", "고고학자", "brush", LOOT, 2, 8, 1, "explorer",
                    "수상한 모래와 자갈을 능숙하게 솔질합니다.", "솔질 속도 +30%"),
            n("appraise", "보물 감별", "gold_ingot", LOOT, 2, 10, 1, "explorer",
                    "전리품 상자에서 귀한 물건을 알아봅니다.", "전리품 상자 희귀 아이템 확률 +5%"),
            n("traps", "함정 감지", "tripwire_hook", LOOT, 2, 12, 1, "explorer",
                    "구조물의 함정을 미리 알아챕니다.", "반경 8칸 압력판·철사·발사기 표시"),
            n("relic", "유물 사냥꾼", "archer_pottery_sherd", LOOT, 3, 8, 1, "archaeology",
                    "흙 속에 묻힌 옛 물건을 놓치지 않습니다.", "고고학 도자기 조각 확률 +10%"),
            n("firstfind", "첫 발견", "map", LOOT, 3, 10, 1, "appraise",
                    "처음 여는 상자에서 가장 많이 배웁니다.", "처음 연 전리품 상자 경험치 ×2"),
            n("trial", "시련 돌파", "trial_key", LOOT, 3, 12, 1, "traps",
                    "시련의 회당을 익숙하게 누빕니다.", "시련 열쇠 드롭 확률 +15%"),
            n("legend", "전설의 탐험가", "elytra", LOOT, 4, 10, 2, "firstfind",
                    "어느 구조물에서든 빈손으로 나오지 않습니다.", "전리품 상자 아이템 수 +1 (하루 20회)"),
            n("ominous", "불길한 시련", "ominous_trial_key", LOOT, 4, 12, 2, "trial",
                    "불길한 기운 속에서도 침착합니다.", "불길한 시련 몹에게 받는 피해 -10%")),
            rewards("iron_sword", "견습 모험가의 검", "약탈 II 각인서", "filled_map", "모험", "netherite_sword", "전설의 모험가"),
            List.of(new Bonus("몹에게 주는 피해", 0.1), new Bonus("모험 경험치", 0.1), new Bonus("전리품 판매가", 0.1)),
            "1회당",
            List.of(new XpSource("rotten_flesh", "좀비 처치", "5"), new XpSource("bone", "스켈레톤 처치", "6"),
                    new XpSource("gunpowder", "크리퍼 처치", "8"), new XpSource("ender_pearl", "엔더맨 처치", "15"),
                    new XpSource("blaze_rod", "블레이즈 처치", "12"), new XpSource("brush", "수상한 블록 솔질", "12"),
                    new XpSource("chest_minecart", "전리품 상자 열기", "30"), new XpSource("trial_key", "시련의 금고 열기", "40")),
            "스포너에서 나온 몹은 경험치를 주지 않습니다.",
            List.of(new Stat("누적 경험치", "171,257 XP"), new Stat("서버 순위 (누적 경험치)", "42위")));

    /**
     * 낚시: 어획 (미니게임 · 콤보 · 협동 · 낚시 포인트), 통발 (plan/기획/fishing.md 10절).
     * XP per grade is the plan's draft (skillpoint.md); nodes avoid the rod enchantments (미끼, 감응, 다중 투척 …).
     */
    static final Skill FISHING = new Skill("fishing", "낚시", "fishing_rod", 100, 5, List.of(25, 50, 75, 100),
            List.of(CATCH, TRAP), List.of(
            // 어획 (columns 0~2): 미니게임 · 콤보 · 협동 · 낚시 포인트
            n("feel", "낚시꾼의 손", "string", CATCH, 1, 2, 1, HUB,
                    "줄의 떨림을 먼저 느낍니다.", "미니게임 판정 구간 +5%"),
            n("calm", "침착함", "kelp", CATCH, 2, 0, 1, "feel",
                    "물고기가 날뛰어도 줄을 놓치지 않습니다.", "미니게임 실패 1회 무시 (낚시 10번마다)"),
            n("combo", "쉬지 않는 손", "sugar", CATCH, 2, 2, 1, "feel",
                    "손이 쉬지 않아 콤보가 오래갑니다.", "콤보 유지 시간 30초 → 36초"),
            n("tide", "물때 읽기", "water_bucket", CATCH, 2, 4, 1, "feel",
                    "물의 흐름으로 물고기가 모이는 자리를 알아냅니다.", "반경 32칸 낚시 포인트 방향 표시"),
            n("trophy", "월척", "salmon", CATCH, 3, 0, 1, "calm",
                    "큰 물고기를 낚을 때 손맛이 다릅니다.", "에픽 이상 어획 경험치 +20%"),
            n("together", "함께 낚기", "lead", CATCH, 3, 2, 1, "combo",
                    "다른 낚시꾼 곁에서 더 신이 납니다.", "협동 보너스 상한 50% → 60%"),
            n("spirit", "영기 감응", "glow_ink_sac", CATCH, 3, 4, 1, "tide",
                    "낚시 포인트의 기운을 오래 붙잡습니다.", "낚시 포인트 유지 시간 +20%"),
            n("strike", "명인의 챔질", "tropical_fish", CATCH, 4, 0, 2, "trophy",
                    "입질 순간을 정확히 잡아냅니다.", "미니게임 성공 시 경험치 2배 → 2.5배"),
            n("reel", "릴 손질", "iron_ingot", CATCH, 4, 2, 1, "together",
                    "낚싯대를 아껴 씁니다.", "낚싯대 내구도 소모 -20%"),
            n("pointer", "포인트 사냥꾼", "prismarine_shard", CATCH, 4, 4, 1, "spirit",
                    "포인트 안에서 낚으면 손맛이 다릅니다.", "낚시 포인트 안 어획 경험치 +15%"),
            n("seafavor", "바다의 총아", "nautilus_shell", CATCH, 5, 2, 2, "reel",
                    "바다가 아끼는 낚시꾼입니다.", "미스틱 어획 시 25% 확률로 파피루스 효과 유지"),
            n("deepcall", "심해의 부름", "heart_of_the_sea", CATCH, 5, 4, 2, "pointer",
                    "사라지는 포인트를 한 번 더 불러냅니다.", "포인트 종료 시 20% 확률로 30초 연장"),
            // 통발 (columns 4~6)
            n("knot", "통발 손질", "cod", TRAP, 1, 10, 1, HUB,
                    "통발 매듭을 단단히 묶습니다.", "통발 어획 시간 10~30분 → 9~27분"),
            n("bait", "미끼 절약", "pumpkin_seeds", TRAP, 2, 10, 1, "knot",
                    "미끼를 아껴 씁니다.", "미끼 투입 시 20% 확률로 미끼 유지"),
            n("net", "촘촘한 그물", "cobweb", TRAP, 2, 12, 1, "knot",
                    "그물코를 촘촘히 엮습니다.", "통발 1회 어획량 8~16 → 9~17"),
            n("extratrap", "통발 하나 더", "oak_boat", TRAP, 3, 10, 1, "bait",
                    "통발을 하나 더 돌볼 수 있습니다.", "통발 설치 한도 5 → 6"),
            n("fillet", "손질한 생선", "cooked_cod", TRAP, 3, 12, 1, "net",
                    "건져 올린 물고기를 바로 손질해 둡니다.", "통발 어획물 25%를 손질된 생선으로 획득"),
            n("market", "어시장", "emerald", TRAP, 4, 10, 1, "extratrap",
                    "생선 값을 잘 압니다.", "물고기 판매가 +10%"),
            n("chef", "요리사의 친구", "cooked_salmon", TRAP, 4, 12, 2, "fillet",
                    "물고기 요리를 하면서도 낚시를 배웁니다.", "물고기 요리 시 낚시 경험치 +50%"),
            n("fishery", "어장 주인", "salmon_bucket", TRAP, 5, 10, 2, "market",
                    "통발이 쉬지 않고 일합니다.", "회수할 때 가방의 미끼로 자동 재투입")),
            rewards("fishing_rod", "견습 낚시꾼의 낚싯대", "감응 II 각인서", "tropical_fish", "낚시", "nautilus_shell", "바다의 주인"),
            List.of(new Bonus("낚시 경험치", 0.1), new Bonus("물고기 판매가", 0.1), new Bonus("통발 어획량", 0.1)),
            "1마리당",
            List.of(new XpSource("cod", "커먼", "12~18"), new XpSource("salmon", "언커먼", "16~24"),
                    new XpSource("tropical_fish", "레어", "22~33"), new XpSource("pufferfish", "에픽", "30~45"),
                    new XpSource("nautilus_shell", "레전더리", "44~66"), new XpSource("heart_of_the_sea", "미스틱", "64~96")),
            "미니게임에 성공하면 그 낚시의 경험치가 2배입니다.",
            List.of(new Stat("누적 경험치", "1,450,980 XP"), new Stat("서버 순위 (누적 경험치)", "5위")));

    /**
     * 농사: 경작 (밭, plan/기획/farming.md, 울타리 포도 · 나무 열매 · 박과 작물, Kokonut_Contents), 목축 (번식 ·
     * 양털 · 우유). Nodes avoid the hoe enchantments (수확, 파종, 변이, 풍요, 채집).
     */
    static final Skill FARMING = new Skill("farming", "농사", "wheat", 100, 5, List.of(25, 50, 75, 100),
            List.of(FIELD, RANCH), List.of(
            // 경작 (columns 0~2): 밭 · 나무 열매 · 포도 · 박과 작물
            n("till", "흙 고르기", "wooden_hoe", FIELD, 1, 2, 1, HUB,
                    "흙을 고르게 갈아 작물이 잘 자랍니다.", "경작지 작물 성장 속도 +5%"),
            n("irrigate", "물길 내기", "bucket", FIELD, 2, 0, 1, "till",
                    "물가의 밭을 잘 돌봅니다.", "물 4칸 안 작물 성장 속도 +5%"),
            n("seeds", "씨앗 고르기", "wheat_seeds", FIELD, 2, 2, 1, "till",
                    "좋은 씨앗을 골라 남겨 둡니다.", "수확 시 씨앗 추가 드롭 +20%"),
            n("fruit", "열매 가꾸기", "apple", FIELD, 2, 4, 1, "till",
                    "나무와 덩굴의 열매를 정성껏 돌봅니다.", "나무 열매·포도 맺는 시간 -10%"),
            n("roots", "튼튼한 뿌리", "carrot", FIELD, 3, 0, 1, "irrigate",
                    "밭을 밟아도 작물이 쉽게 망가지지 않습니다.", "경작지를 밟아도 흙으로 돌아가지 않음"),
            n("season", "제철 작물", "potato", FIELD, 3, 2, 1, "seeds",
                    "제때 거둔 작물에서 많이 배웁니다.", "완숙 작물 수확 경험치 +15%"),
            n("vine", "포도 덩굴", "sweet_berries", FIELD, 3, 4, 1, "fruit",
                    "울타리를 타고 오르는 포도 덩굴을 잘 엮습니다.", "포도 송이 수확량 +1"),
            n("fertilize", "비료 장인", "bone_meal", FIELD, 4, 0, 2, "roots",
                    "뼛가루 한 번으로 더 크게 자랍니다.", "뼛가루 성장 단계 +1"),
            n("gourd", "호박밭", "melon_slice", FIELD, 4, 2, 1, "season",
                    "넓은 밭의 박과 작물을 돌보는 요령이 생깁니다.", "호박·수박 열매 맺는 속도 +20%"),
            n("shake", "흔들기 명수", "stick", FIELD, 4, 4, 1, "vine",
                    "나무를 한 번 흔들어 열매를 모두 떨어뜨립니다.", "흔들기 수확 시 열매 +1"),
            n("blessing", "대지의 축복", "golden_carrot", FIELD, 5, 2, 2, "gourd",
                    "땅이 주인을 알아봅니다.", "수확한 자리가 3% 확률로 바로 다시 완숙"),
            n("orchard", "과수원 주인", "golden_apple", FIELD, 5, 4, 2, "shake",
                    "과수원의 나무가 주인의 손길을 기억합니다.", "열매 나무 수확 후 다시 맺는 시간 -30%"),
            // 목축 (columns 4~6)
            n("herd", "목동", "lead", RANCH, 1, 10, 1, HUB,
                    "가축이 주인을 잘 따릅니다.", "먹이를 든 채 가축이 따라오는 거리 +50%"),
            n("breed", "번식 요령", "egg", RANCH, 2, 10, 1, "herd",
                    "짝을 잘 맞춰 줍니다.", "번식 대기 시간 5분 → 4분"),
            n("shear", "털 깎기", "white_wool", RANCH, 2, 12, 1, "herd",
                    "양털을 고르게 깎습니다.", "양털 깎기 시 양털 +1"),
            n("calf", "튼튼한 새끼", "saddle", RANCH, 3, 10, 1, "breed",
                    "잘 먹여 기른 새끼가 빨리 자랍니다.", "새끼 가축 성장 시간 -25%"),
            n("milk", "우유 짜기", "milk_bucket", RANCH, 3, 12, 1, "shear",
                    "젖소와 염소를 다루는 손이 익숙합니다.", "우유 짜기 시 20% 확률로 우유 1통 더"),
            n("livestock", "가축 상인", "emerald", RANCH, 4, 10, 1, "calf",
                    "가축과 축산물 값을 잘 압니다.", "축산물 판매가 +10%"),
            n("ranch", "목장 주인", "hay_block", RANCH, 4, 12, 2, "milk",
                    "넓은 목장을 혼자서도 돌봅니다.", "건초 더미 근처 가축 번식 대기 -50%"),
            n("whisper", "동물과 대화", "goat_horn", RANCH, 5, 10, 2, "livestock",
                    "동물의 기분을 읽습니다.", "가축 처치 시 재료 +1 · 이름 붙인 가축은 피해 -50%")),
            rewards("iron_hoe", "견습 농부의 괭이", "풍요 I 각인서", "pumpkin_pie", "농사", "netherite_hoe", "풍년의 주인"),
            List.of(new Bonus("작물 성장 속도", 0.1), new Bonus("농사 경험치", 0.1), new Bonus("작물·축산물 판매가", 0.1)),
            "1개·1회당",
            List.of(new XpSource("wheat", "밀", "2"), new XpSource("carrot", "당근", "2"),
                    new XpSource("potato", "감자", "2"), new XpSource("beetroot", "비트", "3"),
                    new XpSource("melon_slice", "수박 조각", "1"), new XpSource("sweet_berries", "포도 송이", "4"),
                    new XpSource("egg", "가축 번식", "10"), new XpSource("white_wool", "양털 깎기", "3")),
            "다 자라지 않은 작물은 경험치를 주지 않습니다.",
            List.of(new Stat("누적 경험치", "52,642 XP"), new Stat("서버 순위 (누적 경험치)", "88위")));

    /**
     * 요리: 조리 (도마 손질 · 냄비 · 프라이팬 · 화덕 · 훈연기, Kokonut_Cooking), 가공 (발효 · 포도 항아리 · 씨앗
     * 변환기). There are no cooking enchantments; the Lv. 40 reward is a recipe book instead of an engraving.
     */
    static final Skill COOKING = new Skill("cooking", "요리", "cake", 100, 5, List.of(25, 50, 75, 100),
            List.of(COOK, CRAFT), List.of(
            // 조리 (columns 0~2): 손질 · 냄비 · 화덕 · 훈연기
            n("heat", "불 조절", "campfire", COOK, 1, 2, 1, HUB,
                    "불 세기를 맞춰 태우지 않습니다.", "모든 조리 시간 -10%"),
            n("knife", "칼솜씨", "iron_sword", COOK, 2, 0, 1, "heat",
                    "재료를 다듬는 칼질이 손에 익습니다.", "도마 손질 결과물 +1 확률 10%"),
            n("pot", "냄비 요리", "beetroot_soup", COOK, 2, 2, 1, "heat",
                    "국물을 오래 끓여 깊은 맛을 냅니다.", "냄비 조리 시간 -15%"),
            n("oven", "화덕 장인", "baked_potato", COOK, 2, 4, 1, "heat",
                    "화덕에 굽는 음식이 노릇하게 익습니다.", "훈연기·화덕 굽기 시간 -25%"),
            n("quick", "빠른 손질", "carrot", COOK, 3, 0, 1, "knife",
                    "칼이 도마 위를 쉬지 않고 오갑니다.", "도마 손질 속도 +25%"),
            n("bigpot", "큰 냄비", "cauldron", COOK, 3, 2, 1, "pot",
                    "큰 냄비를 다룹니다.", "냄비 한 번에 조리 수 +1"),
            n("smoke", "훈제", "cooked_porkchop", COOK, 3, 4, 1, "oven",
                    "연기에 오래 익혀 쉽게 상하지 않습니다.", "훈연기 음식 포만감 +1"),
            n("masterknife", "장인의 칼", "golden_sword", COOK, 4, 0, 2, "quick",
                    "칼질 한 번에 두 몫을 해냅니다.", "도마 손질 시 10% 확률로 결과물 2배"),
            n("hearty", "든든한 밥상", "cooked_beef", COOK, 4, 2, 1, "bigpot",
                    "먹고 나면 한동안 힘이 납니다.", "요리를 먹으면 30초간 재생 I"),
            n("feast", "잔칫상", "pumpkin_pie", COOK, 4, 4, 2, "smoke",
                    "잔치 음식을 넉넉하게 차립니다.", "케이크·파이 조각 수 +2"),
            n("gourmet", "미식가", "rabbit_stew", COOK, 5, 2, 2, "hearty",
                    "요리의 효과를 끝까지 끌어냅니다.", "요리 효과 지속 시간 +30%"),
            // 가공 (columns 4~6)
            n("ferment", "발효의 기초", "glass_bottle", CRAFT, 1, 10, 1, HUB,
                    "항아리 속 시간을 읽습니다.", "발효 시간 -10%"),
            n("seedmaker", "씨앗 변환", "beetroot_seeds", CRAFT, 2, 10, 1, "ferment",
                    "씨앗 변환기를 능숙하게 다룹니다.", "씨앗 변환기 작업 시간 5분 → 4분"),
            n("aging", "숙성", "honey_bottle", CRAFT, 2, 12, 1, "ferment",
                    "오래 둘수록 맛이 깊어집니다.", "발효 결과물 +1 확률 15%"),
            n("seedbank", "씨앗 은행", "melon_seeds", CRAFT, 3, 10, 1, "seedmaker",
                    "변환기에서 씨앗을 더 받습니다.", "씨앗 변환 결과 16개 → 20개"),
            n("pots", "항아리 장인", "flower_pot", CRAFT, 3, 12, 1, "aging",
                    "항아리를 하나 더 돌봅니다.", "발효 항아리 동시 사용 +1"),
            n("label", "상표 붙이기", "name_tag", CRAFT, 4, 10, 1, "seedbank",
                    "가공품에 이름을 붙여 비싸게 팝니다.", "가공품 판매가 +10%"),
            n("spice", "비법 양념", "nether_wart", CRAFT, 4, 12, 2, "pots",
                    "직접 만든 양념으로 요리 맛을 살립니다.", "가공품이 든 요리 경험치 +20%"),
            n("artisan", "장인 정신", "brewing_stand", CRAFT, 5, 10, 2, "label",
                    "모든 가공 설비를 능숙하게 다룹니다.", "가공 설비 작업 시간 -20%")),
            List.of(new LevelReward(10, "bowl", "Lv. 10 달성", "견습 요리사의 냄비"),
                    new LevelReward(20, "gold_ingot", "Lv. 20 달성", "골드 2,000"),
                    new LevelReward(40, "knowledge_book", "Lv. 40 달성", "레시피 책 「잔칫날 요리」"),
                    new LevelReward(50, "cake", "Lv. 50 달성", "요리 VIP 라운지 입장"),
                    new LevelReward(100, "golden_carrot", "Lv. 100 달성", "칭호 「요리의 명인」")),
            List.of(new Bonus("요리 효과 시간", 0.1), new Bonus("요리 경험치", 0.1), new Bonus("요리·가공품 판매가", 0.1)),
            "1회당",
            List.of(new XpSource("iron_sword", "도마 손질", "3"), new XpSource("beetroot_soup", "냄비 요리", "10"),
                    new XpSource("baked_potato", "화덕·훈연기", "8"), new XpSource("cooked_beef", "프라이팬 요리", "10"),
                    new XpSource("pumpkin_pie", "케이크·파이", "20"), new XpSource("beetroot_seeds", "씨앗 변환", "15"),
                    new XpSource("glass_bottle", "발효", "25")),
            "물고기 요리는 낚시 경험치도 함께 줍니다.",
            List.of(new Stat("누적 경험치", "31,408 XP"), new Stat("서버 순위 (누적 경험치)", "104위")));

    /** Every skill, in the order of the tabs above the book. */
    static final List<Skill> ALL = List.of(FARMING, COOKING, FISHING, MINING, ADVENTURE);

    /** The skill with {@code id}, or 채광 when there is none. */
    static Skill byId(String id) {
        for (Skill s : ALL) if (s.id().equals(id)) return s;
        return MINING;
    }

    private SkillCatalog() {
    }
}
