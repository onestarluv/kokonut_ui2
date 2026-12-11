package org.crebs.coreui.menu.skill;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.skill.SkillCatalog.LevelReward;
import org.crebs.coreui.menu.skill.SkillCatalog.Node;
import org.crebs.coreui.menu.skill.SkillCatalog.Skill;
import org.crebs.coreui.menu.skill.SkillMenu.State;
import org.crebs.coreui.menu.skill.SkillStore.Progress;
import org.crebs.coreui.menu.skill.SkillStore.Status;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the 숙련도 prototype and its sample data, built offline with stand-in glyphs. */
class SkillMenuTest {
    /** Every glyph exists (16 px, all text-line offsets), as with a fully loaded pack. */
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) { return new Glyph((String) key, 16, 16, 8, 16); }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(SkillMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);
    private static final Skill MINING = SkillCatalog.MINING;
    /** Tab levels: the samples' (농사 12 · 요리 10 · 낚시 61 · 채광 46 · 모험 23). */
    private static final Map<String, Integer> LEVELS = Map.of("mining", 46, "adventure", 23, "fishing", 61, "farming", 12,
            "cooking", 10);

    /** Records what the clicked hotspots asked for. */
    private static final class Log implements SkillMenu.Actions {
        final List<String> calls = new ArrayList<>();
        final List<State> states = new ArrayList<>();
        public void go(Player p, State state) {
            states.add(state);
            calls.add("go " + state.selected() + " " + state.confirmReset());
        }
        public void invest(Player p, Node node) { calls.add("invest " + node.id()); }
        public void reset(Player p) { calls.add("reset"); }
        public void close(Player p) { calls.add("close"); }
    }

    private static CoreMenu tree(Progress progress, String selected, boolean confirm, Log log) {
        return SkillMenu.build(GLYPHS, MINING, progress, LEVELS, new State("mining", selected, confirm), log);
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    private static List<String> images(CoreMenu menu) {
        return menu.getElements().stream().filter(GlyphElement.class::isInstance).map(e -> ((GlyphElement) e).glyph().id()).toList();
    }

    private static long count(CoreMenu menu, String glyph) {
        return images(menu).stream().filter(glyph::equals).count();
    }

    /** Clicks the hotspot that covers ({@code x}, {@code y}); fails when there is none. */
    private static void click(CoreMenu menu, int x, int y) {
        for (var element : menu.getElements()) {
            if (!(element instanceof HotspotElement spot)) continue;
            var b = spot.properties().bounds();
            if (x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height()) {
                spot.onClick().accept(PLAYER);
                return;
            }
        }
        fail("no hotspot at " + x + "," + y);
    }

    private static boolean clickable(CoreMenu menu, int x, int y) {
        return menu.getElements().stream().filter(HotspotElement.class::isInstance).map(e -> (HotspotElement) e)
                .filter(e -> e.onClick() != null).map(e -> e.properties().bounds())
                .anyMatch(b -> x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height());
    }

    // ---- sample data ----

    @Test
    void everySkillIsAConsistentTree() {
        assertEquals(List.of("농사", "요리", "낚시", "채광", "모험"), SkillCatalog.ALL.stream().map(Skill::name).toList());
        for (Skill skill : SkillCatalog.ALL) {
            Set<String> ids = new HashSet<>();
            Set<String> cells = new HashSet<>();
            assertEquals(2, skill.branches().size(), skill.name());
            for (Node n : skill.nodes()) {
                String at = skill.name() + " " + n.id();
                assertTrue(ids.add(n.id()), "duplicate id " + at);
                assertTrue(cells.add(n.row() + ":" + n.h()), "two nodes share a cell: " + at);
                assertTrue(skill.branches().contains(n.branch()), at + " is in another skill's branch");
                assertFalse(n.requires().isEmpty(), at + " hangs in the air");
                for (String req : n.requires())
                    assertTrue(SkillCatalog.HUB.equals(req) || skill.node(req) != null, at + " requires unknown " + req);
                assertTrue(n.level() <= skill.maxLevel());
                // Top-down layout: one parent, one row below it, and a connector glyph for the side step
                // (straight, one column or two).
                assertEquals(1, n.requires().size(), at + " has one parent");
                Node parent = skill.node(n.requires().getFirst());
                int parentRow = parent == null ? 0 : parent.row(), parentH = parent == null ? 6 : parent.h();
                assertEquals(parentRow + 1, n.row(), at + " sits right below its parent");
                assertTrue(List.of(0, 2, 4).contains(Math.abs(n.h() - parentH)), at + " has no connector glyph for its step");
                assertTrue(n.h() % 2 == 0 && n.h() >= 0 && n.h() <= 12 && n.row() >= 1 && n.row() <= 6, at + " is off the grid");
                if (parent != null) assertEquals(parent.branch(), n.branch(), at + " leaves its parent's branch");
                // 정보 tab rule: "가지 끝의 상위 기술은 2 P가 필요합니다."
                if (n.cost() == 2) assertTrue(skill.children(n).isEmpty(), at + " costs 2 P but is not a branch end");
            }
            // Every point of a maxed skill can be spent, but not on everything: the tree forces a choice.
            int all = skill.nodes().stream().mapToInt(Node::cost).sum();
            assertTrue(all > skill.maxLevel() / skill.levelsPerPoint(), skill.name());
            assertEquals(5, skill.rewards().size(), skill.name());
            assertTrue(skill.rewards().stream().anyMatch(r -> r.level() == 50 && r.reward().equals(skill.name() + " VIP 라운지 입장")),
                    skill.name() + ": the plan's VIP lounge at Lv. 50");
            assertTrue(skill.sources().size() <= 8, skill.name());
        }
        assertEquals(21, MINING.nodes().size());
    }

    /** The real pack has every glyph the five skills draw: tabs, 16 px node icons and 32 px detail icons. */
    @Test
    void everyGlyphTheSkillsDrawIsBundled() throws IOException {
        String glyphs = Files.readString(Path.of("src/main/resources/bundled-glyphs.yml"));
        String items = Files.readString(Path.of("src/main/resources/bundled-vanilla-items.yml"));
        String icons = Files.readString(Path.of("src/main/resources/bundled-vanilla-glyphs.yml"));
        for (Skill skill : SkillCatalog.ALL) {
            for (String suffix : List.of("", "_join", "_off")) {
                String tab = "skill/ui/tab_" + skill.id() + suffix;
                assertTrue(glyphs.contains("\n  " + tab + ":"), tab);
                assertTrue(Files.exists(Path.of("src/main/resources/bundled-glyphs/" + tab + ".png")), tab + ".png");
            }
            List<String> used = new ArrayList<>(List.of(skill.icon()));
            skill.nodes().forEach(n -> used.add(n.icon()));
            for (String icon : used) {
                assertTrue(items.contains("\n  item/" + icon + ":"), skill.name() + " item/" + icon);
                assertTrue(icons.contains("\n  skill/icon/" + icon + ":"), skill.name() + " skill/icon/" + icon);
            }
        }
    }

    @Test
    void newSkillsSpreadTheirBranchesEvenly() {
        // Two branches per skill, left in columns 0~2 and right in columns 4~6, each 8 to 12 nodes.
        for (Skill skill : SkillCatalog.ALL) {
            for (var b : skill.branches()) {
                long count = skill.nodes().stream().filter(n -> n.branch().equals(b)).count();
                assertTrue(count >= 8 && count <= 12, skill.name() + " " + b.label() + ": " + count);
                boolean left = b.equals(skill.branches().getFirst());
                assertTrue(skill.nodes().stream().filter(n -> n.branch().equals(b)).allMatch(n -> left ? n.h() <= 4 : n.h() >= 8),
                        skill.name() + " " + b.label() + " keeps to its half");
            }
        }
    }

    @Test
    void everySampleIsReachable() {
        for (Skill skill : SkillCatalog.ALL) {
            Progress p = SkillStore.sample(skill);
            assertTrue(p.points(skill) >= 0, skill.name() + " spends more than it earned");
            for (String id : p.learned()) {
                Node n = skill.node(id);
                assertNotNull(n, skill.name() + " learned unknown " + id);
                assertTrue(p.level() >= n.level(), skill.name() + " " + id + " needs a higher level");
                assertTrue(n.requires().stream().allMatch(p::has), skill.name() + " " + id + " skips its parent");
            }
            assertEquals(SkillCatalog.xpToNext(p.level()), p.xpNeed(), skill.name());
        }
        assertEquals(LEVELS, SkillStore.levels(UUID.randomUUID()));
    }

    @Test
    void sampleProgressCountsPoints() {
        Progress p = SkillStore.sample(MINING);
        assertEquals(9, p.earned(MINING));
        assertEquals(6, p.spent(MINING));
        assertEquals(3, p.points(MINING));
        assertEquals(Status.LEARNED, p.status(MINING.node("gemsense")));
        assertEquals(Status.OPEN, p.status(MINING.node("deepbreath")));
        assertEquals(Status.LOCKED, p.status(MINING.node("delver")), "Lv. 60");
        assertEquals(Status.LOCKED, p.status(MINING.node("mythic")), "three steps below 결 읽기");
        assertEquals(6, p.branchSpent(MINING).values().stream().mapToInt(Integer::intValue).sum());
    }

    @Test
    void storeLearnsResetsAndClaimsOnce() {
        UUID id = UUID.randomUUID();
        assertFalse(SkillStore.learn(id, MINING, MINING.node("delver")), "locked");
        assertTrue(SkillStore.learn(id, MINING, MINING.node("deepbreath")));
        assertFalse(SkillStore.learn(id, MINING, MINING.node("deepbreath")), "already learned");
        assertEquals(2, SkillStore.of(id, MINING).points(MINING));

        LevelReward lv40 = MINING.rewards().get(2), lv50 = MINING.rewards().get(3);
        assertTrue(SkillStore.claim(id, MINING, lv40));
        assertFalse(SkillStore.claim(id, MINING, lv40), "claimed twice");
        assertFalse(SkillStore.claim(id, MINING, lv50), "level not reached");

        assertEquals(7, SkillStore.reset(id, MINING));
        assertEquals(9, SkillStore.of(id, MINING).points(MINING));
        assertTrue(SkillStore.of(id, MINING).claimed().contains(40), "a reset keeps claimed rewards");
    }

    // ---- 테크트리 ----

    @Test
    void treeShowsEveryNodeByStatusAndTheSelection() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "deepbreath", false, log);
        assertEquals(SkillMenu.ID, menu.getId());
        assertEquals(6, count(menu, "skill/ui/node_on"), "learned nodes");
        assertEquals(21, count(menu, "skill/ui/node_on") + count(menu, "skill/ui/node_open") + count(menu, "skill/ui/node_locked"));
        assertEquals(1, count(menu, "skill/ui/hub"), "the skill itself");
        assertEquals(1, count(menu, "dex/ui/slot_normal"), "「심층 광부」 under 이어지는 기술");
        assertEquals(1, count(menu, "skill/ui/ring"));
        // The root's two branches: one bracket to each side.
        assertTrue(images(menu).containsAll(List.of("skill/ui/edge_on_l120", "skill/ui/edge_on_r120")));
        assertTrue(texts(menu).containsAll(List.of("채광 숙련도", "Lv. 46 / 100", "보유 포인트", "3 P", "21,540 / 37,188 XP",
                "습득", "가능", "잠김", "초기화", "세공 · 3 P", "채굴 · 3 P")));
    }

    @Test
    void theScreenIsOneTallSheetWithoutScreenWarning() {
        CoreMenu menu = tree(SkillStore.sample(MINING), "deepbreath", false, new Log());
        assertEquals(476, menu.getHeight());
        assertFalse(menu.showsScreenWarning(), "the dialog scrolls instead");
        assertFalse(menu.hasHoverFrame(), "frames would not follow the scroll");
        assertEquals(6, images(menu).stream().filter(i -> i.startsWith("skill/ui/sheet_")).count());
        assertFalse(images(menu).stream().anyMatch(i -> i.startsWith("dex/ui/page_")), "not the two-page book");
    }

    @Test
    void clickingANodeSelectsIt() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "deepbreath", false, log);
        click(menu, 100, 250);  // 보석 감별 (h2, row 1: x 90, y 243)
        click(menu, 280, 390);  // 길잡이 (h8, row 4: x 270, y 378): locked nodes can be inspected too
        assertEquals(List.of("go gemsense false", "go ladder false"), log.calls);
    }

    @Test
    void openNodeListsRequirementsAndInvests() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "deepbreath", false, log);
        assertTrue(texts(menu).containsAll(List.of("깊은 숨", "습득 가능", "효과", "에고 광산 층별 채굴 속도 감소 -30%", "요구 조건",
                "「집중 채굴」 습득", "숙련도 Lv. 40 이상 (현재 46)", "포인트 1 P (보유 3 P)", "1 P 투자")));
        assertEquals(3, count(menu, "skill/ui/check"));
        assertEquals(0, count(menu, "skill/ui/cross"));
        click(menu, 380, 160);
        assertEquals(List.of("invest deepbreath"), log.calls);
    }

    @Test
    void lockedNodeSaysWhatIsMissingAndCannotBeBought() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "delver", false, log);
        assertTrue(texts(menu).containsAll(List.of("심층 광부", "「깊은 숨」 습득",
                "숙련도 Lv. 60 이상 (현재 46)", "마지막 기술")));
        assertEquals(2, count(menu, "skill/ui/cross"));
        assertEquals(1, count(menu, "skill/ui/check"), "the 2 P are there");
        assertFalse(clickable(menu, 380, 160));
    }

    @Test
    void learnedNodeLinksToTheNextOnes() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "gemsense", false, log);
        assertTrue(texts(menu).containsAll(List.of("습득 완료", "포인트 1 P 투자함", "이어지는 기술")));
        assertFalse(clickable(menu, 380, 160), "nothing to buy");
        // The next nodes are 20 px slots after "이어지는 기술" (y 126).
        List<HotspotElement> slots = menu.getElements().stream().filter(HotspotElement.class::isInstance).map(e -> (HotspotElement) e)
                .filter(e -> e.properties().bounds().y() == 126 && e.properties().bounds().x() >= 240).toList();
        assertEquals(2, slots.size());
        slots.forEach(spot -> spot.onClick().accept(PLAYER));
        assertEquals(2, log.calls.size());
        assertEquals(Set.of("go steady false", "go thrift false"), new HashSet<>(log.calls));
    }

    @Test
    void openNodeWithoutPointsIsNotBuyable() {
        Progress broke = new Progress(46, 0, 100, Set.of("gemsense", "steady", "thrift", "arm", "focus", "stamina", "survey", "hawkeye", "insight"), Set.of());
        assertEquals(0, broke.points(MINING));
        Log log = new Log();
        CoreMenu menu = tree(broke, "deepbreath", false, log);
        assertTrue(texts(menu).contains("포인트 1 P (보유 0 P)"));
        assertEquals(1, count(menu, "skill/ui/cross"));
        assertFalse(clickable(menu, 380, 160));
    }

    @Test
    void resetAsksFirst() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "resonance", false, log);
        click(menu, 400, 45);   // 초기화, top right
        assertEquals(List.of("go resonance true"), log.calls);

        CoreMenu confirm = tree(SkillStore.sample(MINING), "resonance", true, log);
        assertTrue(texts(confirm).containsAll(List.of("6 P 모두 초기화", "코코넛 50", "취소", "확인")));
        click(confirm, 370, 45);  // 취소
        click(confirm, 410, 45);  // 확인
        assertEquals(List.of("go resonance true", "go resonance false", "reset"), log.calls);

        Progress fresh = new Progress(46, 0, 100, Set.of(), Set.of());
        click(tree(fresh, "resonance", false, log), 400, 45);  // a tooltip only: nothing to give back
        assertEquals(3, log.calls.size(), "nothing to give back");
    }

    @Test
    void resetCostsFiftyKokonutForTheWholeSkill() {
        assertEquals(50, SkillMenu.RESET_COST);
        Log log = new Log();
        State confirm = new State("mining", "deepbreath", true);
        CoreMenu poor = SkillMenu.build(GLYPHS, MINING, SkillStore.sample(MINING), LEVELS, 30, confirm, log);
        assertTrue(texts(poor).contains("코코넛 50 (보유 30)"));
        click(poor, 410, 45);
        assertEquals(List.of(), log.calls, "확인 waits for 50 kokonut (its hotspot only shows why)");

        CoreMenu rich = SkillMenu.build(GLYPHS, MINING, SkillStore.sample(MINING), LEVELS, 80, confirm, log);
        assertTrue(texts(rich).contains("코코넛 50"));
        click(rich, 410, 45);
        assertEquals(List.of("reset"), log.calls, "one reset for the whole tree; there is no per-node refund");
    }

    // ---- 숙련도 탭 ----

    @Test
    void tabsAreTheFiveSkillsWithTheirLevels() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(MINING), "deepbreath", false, log);
        assertTrue(texts(menu).containsAll(List.of("농사", "Lv.12", "요리", "Lv.10", "낚시", "Lv.61", "채광", "Lv.46", "모험", "Lv.23")));
        assertFalse(texts(menu).stream().anyMatch(t -> t.startsWith("보상") || t.equals("정보") || t.equals("테크트리")),
                "보상 · 정보 tabs are gone");
        // 채광 (fourth tab) is open: joined to the sheet and not a button; the others are darker and open their skill.
        assertEquals(List.of("skill/ui/tab_farming_off", "skill/ui/tab_cooking_off", "skill/ui/tab_fishing_off",
                        "skill/ui/tab_mining", "skill/ui/tab_mining_join", "skill/ui/tab_adventure_off"),
                images(menu).stream().filter(i -> i.startsWith("skill/ui/tab_")).toList());
        assertFalse(clickable(menu, 300, 5));
        assertFalse(clickable(menu, 97, 5), "2 px gap between tabs");
        click(menu, 30, 5);   // 농사
        click(menu, 110, 5);  // 요리
        click(menu, 200, 5);  // 낚시
        click(menu, 380, 5);  // 모험
        assertEquals(List.of("farming", "cooking", "fishing", "adventure"), log.states.stream().map(State::skill).toList());
        assertTrue(log.states.stream().allMatch(s -> s.selected() == null && !s.confirmReset()), "a new skill picks its own node");
    }

    @Test
    void everySkillOpensWithItsOwnTreeAndFirstOpenNode() {
        for (Skill skill : SkillCatalog.ALL) {
            Progress p = SkillStore.sample(skill);
            CoreMenu menu = SkillMenu.build(GLYPHS, skill, p, LEVELS, new State(skill.id(), null, false), new Log());
            List<String> texts = texts(menu);
            assertTrue(texts.containsAll(List.of(skill.name() + " 숙련도", "Lv. " + p.level() + " / 100")), skill.name());
            Node first = skill.nodes().stream().filter(n -> p.status(n) == Status.OPEN).findFirst().orElseThrow();
            assertTrue(texts.contains(first.name()), skill.name() + " selects " + first.name());
            assertEquals(skill.nodes().size(), count(menu, "skill/ui/node_on") + count(menu, "skill/ui/node_open")
                    + count(menu, "skill/ui/node_locked"), skill.name() + ": every node");
        }
    }

    @Test
    void storeKeepsEachSkillApart() {
        UUID id = UUID.randomUUID();
        Skill adventure = SkillCatalog.ADVENTURE;
        assertEquals(1, SkillStore.of(id, adventure).points(adventure));
        assertTrue(SkillStore.learn(id, adventure, adventure.node("weakspot")));
        assertEquals(0, SkillStore.of(id, adventure).points(adventure));
        assertEquals(3, SkillStore.of(id, MINING).points(MINING), "채광 is untouched");
        assertEquals(4, SkillStore.reset(id, adventure));
        assertEquals(6, SkillStore.of(id, MINING).spent(MINING));
    }

    // ---- 기획서(plan/기획/skillpoint.md) 규칙 ----

    @Test
    void maxLevelHidesTheXpCount() {
        Progress max = new Progress(100, 0, 0, Set.of("gemsense"), Set.of());
        List<String> texts = texts(tree(max, "gemsense", false, new Log()));
        assertTrue(texts.containsAll(List.of("Lv. 100 / 100", "최고 레벨", "19 P")));
    }

    @Test
    void pendingPromotionFreezesXp() {
        Progress stuck = new Progress(50, 0, SkillCatalog.xpToNext(50), Set.of(), Set.of(), true);
        List<String> tree = texts(tree(stuck, "gemsense", false, new Log()));
        assertTrue(tree.contains("승급 퀘스트 대기"));
        assertFalse(tree.stream().anyMatch(t -> t.endsWith(" XP")), "no XP count while frozen");
    }

    @Test
    void xpCurveMatchesThePlan() {
        assertEquals(2_147, SkillCatalog.xpToNext(0));
        assertEquals(37_760, SkillCatalog.xpToReach(10));
        assertEquals(40_955, SkillCatalog.xpToNext(49));
        assertEquals(880_000, SkillCatalog.xpToReach(50));
        assertEquals(130_451, SkillCatalog.xpToNext(99));
        assertEquals(5_000_000, SkillCatalog.xpToReach(100));
        assertEquals(List.of(25, 50, 75, 100), MINING.promotions());
    }

}
