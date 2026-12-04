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
import org.crebs.coreui.menu.skill.SkillMenu.View;
import org.crebs.coreui.menu.skill.SkillStore.Progress;
import org.crebs.coreui.menu.skill.SkillStore.Status;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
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

    /** Records what the clicked hotspots asked for. */
    private static final class Log implements SkillMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void go(Player p, State state) { calls.add("go " + state.view() + " " + state.selected() + " " + state.confirmReset()); }
        public void invest(Player p, Node node) { calls.add("invest " + node.id()); }
        public void reset(Player p) { calls.add("reset"); }
        public void claim(Player p, LevelReward reward) { calls.add("claim " + reward.level()); }
        public void claimAll(Player p) { calls.add("claimAll"); }
        public void close(Player p) { calls.add("close"); }
    }

    private static CoreMenu tree(Progress progress, String selected, boolean confirm, Log log) {
        return SkillMenu.build(GLYPHS, MINING, progress, new State(View.TREE, selected, confirm), log);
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
    void catalogIsAConsistentTree() {
        Set<String> ids = new HashSet<>();
        Set<String> cells = new HashSet<>();
        for (Node n : MINING.nodes()) {
            assertTrue(ids.add(n.id()), "duplicate id " + n.id());
            assertTrue(cells.add(n.row() + ":" + n.h()), "two nodes share a cell: " + n.id());
            assertFalse(n.requires().isEmpty(), n.id() + " hangs in the air");
            for (String req : n.requires())
                assertTrue(SkillCatalog.HUB.equals(req) || MINING.node(req) != null, n.id() + " requires unknown " + req);
            assertTrue(n.level() <= MINING.maxLevel());
            // Top-down layout: one parent, one row below it, and a connector glyph for the side step
            // (straight, one column or two; the root at column 3 reaches two more).
            assertEquals(1, n.requires().size(), n.id() + " has one parent");
            Node parent = MINING.node(n.requires().getFirst());
            int parentRow = parent == null ? 0 : parent.row(), parentH = parent == null ? 6 : parent.h();
            assertEquals(parentRow + 1, n.row(), n.id() + " sits right below its parent");
            assertTrue(List.of(0, 2, 4).contains(Math.abs(n.h() - parentH)) || parent == null && Math.abs(n.h() - parentH) == 8,
                    n.id() + " has no connector glyph for its step");
            assertTrue(n.h() % 2 == 0 && n.h() >= 0 && n.h() <= 12 && n.row() >= 1 && n.row() <= 6, n.id() + " is off the grid");
        }
        assertEquals(22, ids.size());
        // Every point of a maxed skill can be spent, but not on everything: the tree forces a choice.
        int all = MINING.nodes().stream().mapToInt(Node::cost).sum();
        assertTrue(all > MINING.maxLevel() / MINING.levelsPerPoint());
    }

    @Test
    void sampleProgressCountsPoints() {
        Progress p = SkillStore.sample();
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
        assertEquals(2, SkillStore.of(id).points(MINING));

        LevelReward lv40 = MINING.rewards().get(2), lv50 = MINING.rewards().get(3);
        assertTrue(SkillStore.claim(id, lv40));
        assertFalse(SkillStore.claim(id, lv40), "claimed twice");
        assertFalse(SkillStore.claim(id, lv50), "level not reached");

        assertEquals(7, SkillStore.reset(id, MINING));
        assertEquals(9, SkillStore.of(id).points(MINING));
        assertTrue(SkillStore.of(id).claimed().contains(40), "a reset keeps claimed rewards");
    }

    // ---- 테크트리 ----

    @Test
    void treeShowsEveryNodeByStatusAndTheSelection() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "deepbreath", false, log);
        assertEquals(SkillMenu.ID, menu.getId());
        assertEquals(6 + 1, count(menu, "skill/ui/node_on"), "learned nodes and the root");
        assertEquals(22 + 1, count(menu, "skill/ui/node_on") + count(menu, "skill/ui/node_open") + count(menu, "skill/ui/node_locked"));
        assertEquals(1, count(menu, "skill/ui/ring"));
        assertEquals(0, count(menu, "skill/ui/hub"));
        // The root's three branches: one straight down (보조), one bracket to each side.
        assertTrue(images(menu).containsAll(List.of("skill/ui/edge_on_l56", "skill/ui/edge_on_v7", "skill/ui/edge_on_r56")));
        assertTrue(texts(menu).containsAll(List.of("채광 숙련도", "Lv. 46 / 100", "보유 3 P", "21,540 / 37,188 XP", "습득", "가능", "잠김", "초기화")));
    }

    @Test
    void clickingANodeSelectsIt() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "deepbreath", false, log);
        click(menu, 59, 100);   // 보석 감별 (h2, row 1)
        click(menu, 143, 181);  // 길잡이 (h8, row 4): locked nodes can be inspected too
        assertEquals(List.of("go TREE gemsense false", "go TREE ladder false"), log.calls);
    }

    @Test
    void openNodeListsRequirementsAndInvests() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "deepbreath", false, log);
        assertTrue(texts(menu).containsAll(List.of("깊은 숨", "습득 가능", "효과", "에고 광산 층별 채굴 속도 감소 -30%", "요구 조건",
                "「집중 채굴」 습득", "숙련도 Lv. 40 이상 (현재 46)", "포인트 1 P (보유 3 P)", "1 P 투자")));
        assertEquals(3, count(menu, "skill/ui/check"));
        assertEquals(0, count(menu, "skill/ui/cross"));
        click(menu, 380, 262);
        assertEquals(List.of("invest deepbreath"), log.calls);
    }

    @Test
    void lockedNodeSaysWhatIsMissingAndCannotBeBought() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "delver", false, log);
        assertTrue(texts(menu).containsAll(List.of("심층 광부", "「깊은 숨」 습득",
                "숙련도 Lv. 60 이상 (현재 46)", "이 가지의 마지막 기술입니다.")));
        assertEquals(2, count(menu, "skill/ui/cross"));
        assertEquals(1, count(menu, "skill/ui/check"), "the 2 P are there");
        assertFalse(clickable(menu, 380, 262));
    }

    @Test
    void learnedNodeLinksToTheNextOnes() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "gemsense", false, log);
        assertTrue(texts(menu).containsAll(List.of("습득 완료", "포인트 1 P 투자함", "이어지는 기술")));
        assertFalse(clickable(menu, 380, 262), "nothing to buy");
        click(menu, 250, 230);
        click(menu, 350, 230);
        assertEquals(2, log.calls.size());
        assertEquals(Set.of("go TREE steady false", "go TREE thrift false"), new HashSet<>(log.calls));
    }

    @Test
    void openNodeWithoutPointsIsNotBuyable() {
        Progress broke = new Progress(46, 0, 100, Set.of("gemsense", "steady", "thrift", "arm", "focus", "whet", "lamp", "stamina", "survey"), Set.of());
        assertEquals(0, broke.points(MINING));
        Log log = new Log();
        CoreMenu menu = tree(broke, "deepbreath", false, log);
        assertTrue(texts(menu).contains("포인트 1 P (보유 0 P)"));
        assertEquals(1, count(menu, "skill/ui/cross"));
        assertFalse(clickable(menu, 380, 262));
    }

    @Test
    void resetAsksFirst() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "resonance", false, log);
        click(menu, 190, 262);
        assertEquals(List.of("go TREE resonance true"), log.calls);

        CoreMenu confirm = tree(SkillStore.sample(), "resonance", true, log);
        assertTrue(texts(confirm).containsAll(List.of("6 P를 모두 돌려받으시겠습니까?", "취소", "확인")));
        click(confirm, 145, 262);
        click(confirm, 190, 262);
        assertEquals(List.of("go TREE resonance true", "go TREE resonance false", "reset"), log.calls);

        Progress fresh = new Progress(46, 0, 100, Set.of(), Set.of());
        assertFalse(clickable(tree(fresh, "resonance", false, log), 190, 262), "nothing to give back");
    }

    // ---- tabs ----

    @Test
    void tabsSwitchViewsAndTheActiveOneIsNotAButton() {
        Log log = new Log();
        CoreMenu menu = tree(SkillStore.sample(), "resonance", false, log);
        assertTrue(texts(menu).containsAll(List.of("테크트리", "보상 (2)", "정보")));
        assertFalse(clickable(menu, 30, 5));
        click(menu, 120, 5);
        click(menu, 210, 5);
        assertEquals(List.of("go REWARD resonance false", "go INFO resonance false"), log.calls);
    }

    // ---- 보상 ----

    @Test
    void rewardsOfferOnlyReachedUnclaimedLevels() {
        Log log = new Log();
        CoreMenu menu = SkillMenu.build(GLYPHS, MINING, SkillStore.sample(), new State(View.REWARD, "resonance", false), log);
        List<String> texts = texts(menu);
        assertEquals(1, texts.stream().filter("완료"::equals).count());
        assertEquals(2, texts.stream().filter("받기"::equals).count());
        assertEquals(2, texts.stream().filter("잠김"::equals).count());
        assertTrue(texts.containsAll(List.of("받을 수 있는 보상 2개", "모두 받기", "숙련 보너스", "+9.2%", "다음 레벨까지 15,648 XP",
                "Lv. 50에서 승급 퀘스트", "채광 VIP 라운지 입장")));
        assertFalse(clickable(menu, 190, 76), "Lv. 10 is claimed");
        click(menu, 190, 103);  // Lv. 20
        click(menu, 190, 130);  // Lv. 40
        assertFalse(clickable(menu, 190, 157), "Lv. 50 is not reached");
        click(menu, 160, 262);
        assertEquals(List.of("claim 20", "claim 40", "claimAll"), log.calls);

        Progress done = new Progress(46, 1840, 2600, Set.of(), Set.of(10, 20, 40));
        CoreMenu none = SkillMenu.build(GLYPHS, MINING, done, new State(View.REWARD, "resonance", false), log);
        assertTrue(texts(none).contains("보상"), "no count on the tab when nothing waits");
        assertFalse(clickable(none, 160, 262));
    }

    // ---- 정보 ----

    @Test
    void infoListsSourcesStatsAndBranches() {
        CoreMenu menu = SkillMenu.build(GLYPHS, MINING, SkillStore.sample(), new State(View.INFO, "resonance", false), new Log());
        assertTrue(texts(menu).containsAll(List.of("경험치 획득", "석탄", "+5 XP", "에메랄드", "+50 XP", "통계", "가지별 투자", "채굴", "세공", "보조", "포인트 규칙")));
    }

    @Test
    void maxLevelHidesTheXpCount() {
        Progress max = new Progress(100, 0, 0, Set.of("gemsense"), Set.of());
        List<String> texts = texts(tree(max, "gemsense", false, new Log()));
        assertTrue(texts.containsAll(List.of("Lv. 100 / 100", "최고 레벨", "보유 19 P")));
        List<String> reward = texts(SkillMenu.build(GLYPHS, MINING, max, new State(View.REWARD, "gemsense", false), new Log()));
        assertTrue(reward.containsAll(List.of("최고 레벨에 도달했습니다", "이후 경험치는 서버 순위에만 쌓입니다")));
    }

    // ---- 기획서(plan/기획/skillpoint.md) 규칙 ----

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

    @Test
    void pendingPromotionFreezesXp() {
        Progress stuck = new Progress(50, 0, SkillCatalog.xpToNext(50), Set.of(), Set.of(), true);
        List<String> tree = texts(tree(stuck, "gemsense", false, new Log()));
        assertTrue(tree.contains("승급 퀘스트 대기"));
        assertFalse(tree.stream().anyMatch(t -> t.endsWith(" XP")), "no XP count while frozen");
        List<String> reward = texts(SkillMenu.build(GLYPHS, MINING, stuck, new State(View.REWARD, "gemsense", false), new Log()));
        assertTrue(reward.contains("Lv. 50 승급 퀘스트를 완료해야 다시 성장합니다"));
        assertTrue(texts(SkillMenu.build(GLYPHS, MINING, stuck, new State(View.INFO, "gemsense", false), new Log()))
                .contains("· 25·50·75·100레벨에서 승급 퀘스트를 깨야 합니다."));
    }
}
