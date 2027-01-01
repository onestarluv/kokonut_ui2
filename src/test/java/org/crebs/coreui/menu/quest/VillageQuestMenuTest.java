package org.crebs.coreui.menu.quest;

import kr.gomsv.kokonutCore.api.village.VillageQuestService.Board;
import kr.gomsv.kokonutCore.api.village.VillageQuestService.Entry;
import kr.gomsv.kokonutCore.api.village.VillageQuests;
import kr.gomsv.kokonutCore.api.village.VillageQuests.Quest;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.Backdrop;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.quest.VillageQuestMenu.Claim;
import org.crebs.coreui.menu.quest.VillageQuestMenu.Donations;
import org.crebs.coreui.menu.quest.VillageQuestMenu.State;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VillageQuestMenuTest {
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) { return new Glyph((String) key, 16, 16, 8, 16, Glyph.ALL_OFFSETS); }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(VillageQuestMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);

    private static Entry entry(Quest quest, int count, boolean done) {
        return new Entry(quest, Collections.nCopies(quest.goals().size(), count), done);
    }

    private static Board board(Entry... entries) { return new Board(7, LocalDate.of(2027, 1, 4), 5, 100, List.of(entries)); }

    private static CoreMenu menu(Board board, State state, Donations donations, List<String> calls) {
        return VillageQuestMenu.build(GLYPHS, board, "가입한 마을이 없습니다.", state, donations,
                (VillageQuestMenu.Actions) Proxy.newProxyInstance(VillageQuestMenuTest.class.getClassLoader(), new Class<?>[]{VillageQuestMenu.Actions.class},
                        (proxy, method, args) -> { calls.add(method.getName() + Arrays.asList(args).subList(1, args.length)); return null; }));
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    private static List<String> donations(Board board, State state, Donations mode) {
        var calls = new ArrayList<String>();
        for (var e : menu(board, state, mode, calls).getElements()) if (e instanceof HotspotElement spot) spot.onClick().accept(PLAYER);
        return calls.stream().filter(c -> c.startsWith("donate")).toList();
    }

    @Test
    void everyQuestFitsAndTakesEachGoal() throws Exception {
        for (Quest quest : VillageQuests.ALL) {
            Board board = board(entry(quest, 0, false));
            CoreMenu menu = menu(board, State.START, Donations.ON, new ArrayList<>());
            Backdrop.assertSolid(menu);
            var texts = texts(menu);
            for (var goal : quest.goals()) assertTrue(texts.contains(goal.label()), quest.id() + " cuts " + goal.label());
            assertTrue(texts.contains(quest.title()), quest.id());
            assertEquals(quest.goals().size(), donations(board, State.START, Donations.ON).size(), quest.id());
            for (var e : menu.getElements()) { // The frame's lower half is painted from y 153 on.
                var b = e.bounds();
                if (e instanceof GlyphElement g && !g.glyph().id().startsWith("skin/") && !g.glyph().id().startsWith("quest/ui/panel_"))
                    assertFalse(b.x() >= QuestMenu.IN && b.y() < 153 && b.y() > 144, quest.id() + " " + g.glyph().id());
            }
        }
    }

    @Test
    void iconsAreInTheGlyphTables() throws Exception {
        var ids = new java.util.HashSet<String>();
        for (String table : List.of("bundled-glyphs", "bundled-vanilla-glyphs", "bundled-vanilla-items", "bundled-nexo-items"))
            for (String line : Files.readAllLines(Path.of("src/main/resources/" + table + ".yml")))
                if (line.startsWith("  ") && line.endsWith(":") && !line.startsWith("   ")) ids.add(line.strip().replace(":", ""));
        Map<String, Glyph> known = new HashMap<>();
        for (String id : ids) known.put(id, GLYPHS.get(id));
        for (Quest quest : VillageQuests.ALL) for (var goal : quest.goals())
            assertNotEquals("menu/ui/unknown_item", VillageQuestMenu.icon(known, goal.icon()), quest.id() + " " + goal.icon());
    }

    @Test
    void onlyOpenGoalsTakeDonations() {
        Quest feast = VillageQuests.of("feast").orElseThrow(); // 밀 80, 생대구 40, 구운 감자 40
        Board board = board(new Entry(feast, List.of(80, 3, 0), false), entry(VillageQuests.of("harvest").orElseThrow(), 999, true));
        assertEquals(List.of("donate[State[done=false, selected=null], feast, 1]", "donate[State[done=false, selected=null], feast, 2]"),
                donations(board, State.START, Donations.ON));
        assertEquals(List.of(), donations(board, State.START, Donations.PENDING));
        assertEquals(List.of(), donations(board, State.START, Donations.OFF));
        assertEquals(List.of(), donations(board, new State(true, null), Donations.ON));
        var texts = texts(menu(board, State.START, Donations.ON, new ArrayList<>()));
        assertTrue(texts.containsAll(List.of("80 / 80", "3 / 40", "1월 11일 06:00까지", "마을 경험치 +100", "마을 기금 +50,000 실버")), texts.toString());
        assertTrue(texts(menu(null, State.START, Donations.ON, new ArrayList<>())).contains("가입한 마을이 없습니다."));
    }

    @Test
    void claimsSurviveStorage() {
        var claim = new Claim(UUID.randomUUID(), 12, LocalDate.of(2027, 1, 4), "feast", 2, 30);
        assertEquals(claim, Claim.decode(claim.encode()));
    }
}
