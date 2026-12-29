package org.crebs.coreui.menu.skill;

import kr.gomsv.kokonutCore.api.skill.SkillProgress;
import kr.gomsv.kokonutCore.api.skill.SkillRules;
import kr.gomsv.kokonutCore.api.skill.SkillType;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.skill.SkillCatalog.Node;
import org.crebs.coreui.menu.skill.SkillCatalog.Skill;
import org.crebs.coreui.menu.skill.SkillMenu.State;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the 숙련도 screen, built offline with stand-in glyphs from Core's progress records. */
class SkillMenuTest {
    /** Every glyph exists (16 px, all text-line offsets), as with a fully loaded pack. */
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) { return new Glyph((String) key, 16, 16, 8, 16); }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(SkillMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);
    private static final long LV50 = SkillRules.xpToReach(50), LV100 = SkillRules.xpToReach(100);

    /** Records what the clicked hotspots asked for. */
    private static final class Log implements SkillMenu.Actions {
        final List<String> calls = new ArrayList<>();
        State last;
        public void go(Player p, State state) { last = state; calls.add("go " + state.skill() + " " + state.selected() + " " + state.confirmReset()); }
        public void choose(Player p, Node node) { calls.add("choose " + node.option()); }
        public void reset(Player p) { calls.add("reset"); }
        public void close(Player p) { calls.add("close"); }
    }

    private static SkillProgress progress(long xp, int promoted, String first, String second) {
        return new SkillProgress(xp, promoted, first, second, Set.of());
    }

    /** The 농사 screen with {@code farming}; every other skill is untouched. */
    private static CoreMenu menu(SkillProgress farming, String selected, boolean confirm, long kokonut, boolean open, Log log) {
        Map<SkillType, SkillProgress> all = new EnumMap<>(SkillType.class);
        for (SkillType type : SkillType.values()) all.put(type, SkillProgress.EMPTY);
        all.put(SkillType.FARMING, farming);
        return SkillMenu.build(GLYPHS, new SkillMenu.View(all, kokonut, open), new State("farming", selected, confirm, false), log);
    }

    /** The 보상 page of 농사. */
    private static CoreMenu rewards(SkillProgress farming, Log log) {
        Map<SkillType, SkillProgress> all = new EnumMap<>(SkillType.class);
        for (SkillType type : SkillType.values()) all.put(type, SkillProgress.EMPTY);
        all.put(SkillType.FARMING, farming);
        return SkillMenu.build(GLYPHS, new SkillMenu.View(all, -1, false), new State("farming", null, false, true), log);
    }

    private static void clickText(CoreMenu menu, String text) {
        var b = menu.getElements().stream().filter(LabelElement.class::isInstance)
                .filter(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label()).equals(text)).findFirst().orElseThrow().properties().bounds();
        click(menu, b.x() + b.width() / 2, b.y() + 4);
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

    private static void has(CoreMenu menu, String... expected) {
        List<String> texts = texts(menu);
        for (String text : expected) assertTrue(texts.contains(text), text + " missing in " + texts);
    }

    private static Optional<HotspotElement> spot(CoreMenu menu, int x, int y) {
        return menu.getElements().stream().filter(HotspotElement.class::isInstance).map(e -> (HotspotElement) e).filter(e -> {
            var b = e.properties().bounds();
            return x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height();
        }).findFirst();
    }

    private static void click(CoreMenu menu, int x, int y) { spot(menu, x, y).orElseThrow().onClick().accept(PLAYER); }

    private static boolean clickable(CoreMenu menu, int x, int y) { return spot(menu, x, y).filter(s -> s.onClick() != null).isPresent(); }

    @Test
    void everySkillHasTheChoicesCoreKnows() {
        assertEquals(List.of("농사", "가공", "낚시", "채광", "모험"), SkillCatalog.ALL.stream().map(Skill::name).toList());
        for (Skill skill : SkillCatalog.ALL) {
            Set<String> options = new HashSet<>();
            for (Node n : skill.nodes()) {
                assertTrue(options.add(n.option()));
                assertEquals(SkillProgress.choiceLevel(n.option()), n.level(), n.option());
                assertEquals(n.level() == 50 ? null : n.option().substring(0, 1), n.parent());
            }
            var known = new HashSet<>(SkillRules.FIRST_CHOICES);
            known.addAll(SkillRules.SECOND_CHOICES);
            assertEquals(known, options);
        }
    }

    /** The real pack has every glyph the screen draws, connectors included. */
    @Test
    void everyGlyphIsBundled() throws IOException {
        String glyphs = Files.readString(Path.of("src/main/resources/bundled-glyphs.yml"));
        String items = Files.readString(Path.of("src/main/resources/bundled-vanilla-items.yml"));
        String icons = Files.readString(Path.of("src/main/resources/bundled-vanilla-glyphs.yml"));
        assertTrue(items.contains("\n  item/bundle:"));
        for (Skill skill : SkillCatalog.ALL) {
            List<String> used = new ArrayList<>(List.of(skill.icon()));
            skill.nodes().forEach(n -> used.add(n.icon()));
            for (String icon : used) {
                assertTrue(items.contains("\n  item/" + icon + ":"), icon);
                assertTrue(icons.contains("\n  skill/icon/" + icon + ":"), icon);
            }
        }
        for (var p : List.of(SkillProgress.EMPTY, progress(LV100, 100, "A", "A2")))
            for (String id : images(menu(p, null, false, -1, true, new Log())))
                if (id.startsWith("skill/ui/")) assertTrue(glyphs.contains("\n  " + id + ":"), id);
    }

    @Test
    void newPlayerSeesLevelZero() {
        CoreMenu menu = menu(SkillProgress.EMPTY, null, false, -1, false, new Log());
        has(menu, "농사 숙련도", "Lv. 0 / 100", "0 / 2,147 XP", "0 / 2", "승급 50 · 100레벨", "A 계열", "잠김", "준비 중",
                "숙련도 Lv. 50 이상 (현재 0)", "50레벨 승급 퀘스트 완료");
        assertEquals(6, count(menu, "skill/ui/node_locked"));
        assertEquals(2, count(menu, "dex/ui/slot_normal"), "two next skills");
        assertEquals(342, menu.getHeight());
        assertFalse(menu.showsScreenWarning());
        assertFalse(menu.hasHoverFrame());
    }

    @Test
    void waitingForThePromotionFreezesXp() {
        CoreMenu menu = menu(progress(LV50, 0, null, null), "A", false, -1, true, new Log());
        has(menu, "Lv. 50 / 100", "승급 퀘스트 대기", "잠김");
        assertFalse(texts(menu).stream().anyMatch(t -> t.endsWith(" XP")));
        assertEquals(1, count(menu, "skill/ui/check"));
        assertEquals(1, count(menu, "skill/ui/cross"));
        assertFalse(clickable(menu, 396, 160));
    }

    @Test
    void aBranchIsChosenAtFifty() {
        Log log = new Log();
        CoreMenu menu = menu(progress(LV50 + 5, 50, null, null), null, false, -1, true, log);
        has(menu, "선택 가능", "이 기술 선택");
        assertEquals(2, count(menu, "skill/ui/node_open"));
        click(menu, 396, 169);
        click(menu, 356, 259);  // B (h 10, row 1)
        click(menu, 56, 309);   // A1 (h 0, row 2)
        assertEquals(List.of("choose A", "go farming B false", "go farming A1 false"), log.calls);
    }

    @Test
    void nothingCanBeChosenBeforeTheSkillsAreReady() {
        CoreMenu menu = menu(progress(LV50, 50, null, null), "A", false, -1, false, new Log());
        has(menu, "준비 중", SkillCatalog.UNDECIDED);
        assertFalse(clickable(menu, 396, 160));
    }

    @Test
    void hundredOnlyOffersTheChosenBranch() {
        Log log = new Log();
        var p = progress(LV100, 100, "B", null);
        CoreMenu menu = menu(p, null, false, -1, true, log);
        has(menu, "최고 레벨", "B 계열 하위 기술 1", "「B 계열」 선택");
        assertEquals(1, count(menu, "skill/ui/node_on"));
        assertEquals(2, count(menu, "skill/ui/node_open"));
        assertEquals(1, count(menu, "skill/ui/edge_on_r120"));
        click(menu, 396, 169);
        assertEquals(List.of("choose B1"), log.calls);
        CoreMenu other = menu(p, "A", false, -1, true, log);
        has(other, "이미 「B 계열」을(를) 골랐습니다", "잠김");
        assertFalse(clickable(other, 396, 160));
    }

    @Test
    void resetAsksFirstAndNeedsFiftyKokonut() {
        assertEquals(50, SkillMenu.RESET_COST);
        var p = progress(LV100, 100, "A", "A1");
        Log log = new Log();
        click(menu(p, "A", false, -1, true, log), 416, 54);
        CoreMenu confirm = menu(p, "A", true, 80, true, log);
        has(confirm, "기술 2개 초기화", "코코넛 50");
        click(confirm, 386, 54);
        click(confirm, 426, 54);
        assertEquals(List.of("go farming A true", "go farming A false", "reset"), log.calls);
        CoreMenu poor = menu(p, "A", true, 30, true, log);
        has(poor, "코코넛 50 (보유 30)");
        click(poor, 426, 54);
        click(menu(progress(LV100, 100, null, null), "A", true, 80, true, log), 416, 54);
        assertEquals(3, log.calls.size(), "a short balance or nothing chosen: no reset");
    }

    @Test
    void rewardsShowWhatWasReachedAndClaimed() {
        var p = new SkillProgress(SkillRules.xpToReach(35), 0, null, null, Set.of(10));
        CoreMenu menu = rewards(p, new Log());
        has(menu, "농사 숙련도", "Lv. 35 / 100", "받은 보상", "1 / 10", "Lv. 10", "Lv. 100");
        assertEquals(1, Collections.frequency(texts(menu), "받음"));
        assertEquals(2, Collections.frequency(texts(menu), "달성"));
        assertEquals(7, Collections.frequency(texts(menu), "잠김"));
        assertEquals(1, count(menu, "skill/ui/node_on"));
        assertEquals(2, count(menu, "skill/ui/node_open"));
        assertEquals(7, count(menu, "skill/ui/node_locked"));
        assertEquals(menu(p, null, false, -1, false, new Log()).getHeight(), menu.getHeight(), "the pages do not jump");
    }

    @Test
    void rewardsHaveTheirOwnPage() {
        Log log = new Log();
        CoreMenu skills = menu(SkillProgress.EMPTY, "B", false, -1, false, log), rewards = rewards(SkillProgress.EMPTY, log);
        assertFalse(texts(skills).contains("받은 보상"));
        assertFalse(texts(rewards).contains("요구 조건"));
        clickText(skills, "보상");
        assertEquals(new State("farming", "B", false, true), log.last);
        clickText(rewards, "기술");
        assertEquals(new State("farming", null, false, false), log.last);
        clickText(rewards, "낚시 Lv.0");
        assertEquals(new State("fishing", null, false, true), log.last, "another skill's rewards");
        int seam = org.crebs.coreui.menu.style.Skin.HEAD_ROOM + 198;
        for (CoreMenu menu : List.of(skills, rewards)) for (var e : menu.getElements()) {
            var b = e.bounds();
            if (!(e instanceof GlyphElement image) || image.glyph().id().startsWith("skin/")) continue;
            assertFalse(b.y() / 9 < seam / 9 && b.y() + (image.glyph().id().startsWith("skill/ui/node_") ? 36 : 16) > seam, image.glyph().id() + " crosses the seam");
        }
    }

    @Test
    void tabsOpenTheOtherSkills() {
        Log log = new Log();
        CoreMenu menu = menu(progress(SkillRules.xpToReach(12), 0, null, null), "A", false, -1, false, log);
        has(menu, "농사 Lv.12", "Lv. 12 / 100", "가공 Lv.0", "낚시 Lv.0", "채광 Lv.0", "모험 Lv.0");
        for (String other : List.of("가공 Lv.0", "낚시 Lv.0", "채광 Lv.0", "모험 Lv.0")) {
            var b = menu.getElements().stream().filter(LabelElement.class::isInstance)
                    .filter(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label()).equals(other)).findFirst().orElseThrow().properties().bounds();
            click(menu, b.x() + b.width() / 2, b.y() + 4);
        }
        assertFalse(clickable(menu, 46, 23), "the open skill");
        assertEquals(List.of("processing", "fishing", "mining", "adventure"), log.calls.stream().map(c -> c.split(" ")[1]).toList());
    }

    @Test
    void tabsStayInPlaceAndClearOfThePagesAtEveryLevel() {
        for (int level : new int[]{0, 100}) {
            Map<SkillType, SkillProgress> all = new EnumMap<>(SkillType.class);
            for (SkillType type : SkillType.values()) all.put(type, progress(SkillRules.xpToReach(level), 100, null, null));
            List<List<Integer>> places = SkillCatalog.ALL.stream().map(skill -> {
                CoreMenu menu = SkillMenu.build(GLYPHS, new SkillMenu.View(all, -1, false), new State(skill.id(), null, false, false), new Log());
                int pages = menu.getElements().stream().filter(LabelElement.class::isInstance)
                        .filter(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label()).equals("기술")).findFirst().orElseThrow().bounds().x();
                var tabs = menu.getElements().stream().filter(e -> e instanceof LabelElement && e.id().matches("tab\\d")).map(e -> e.bounds()).toList();
                for (int i = 1; i < tabs.size(); i++) assertEquals(14, tabs.get(i).x() - tabs.get(i - 1).x() - tabs.get(i - 1).width(), "even gaps");
                for (var tab : tabs) assertTrue(tab.x() + tab.width() + 10 <= pages, skill.id() + " at level " + level + ": " + tab + " reaches " + pages);
                return tabs.stream().map(b -> b.x()).toList();
            }).toList();
            assertEquals(5, places.getFirst().size());
            assertEquals(1, places.stream().distinct().count(), places.toString());
        }
    }
}
