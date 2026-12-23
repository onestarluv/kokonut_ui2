package org.crebs.coreui.menu.travel;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.travel.TravelCatalog.Category;
import org.crebs.coreui.menu.travel.TravelCatalog.Live;
import org.crebs.coreui.menu.travel.TravelCatalog.Server;
import org.crebs.coreui.menu.travel.TravelCatalog.Status;
import org.crebs.coreui.menu.travel.TravelMenu.State;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the server travel screen, built offline with stand-in glyphs and fixed proxy reports. */
class TravelMenuTest {
    /** Vanilla item icons only have the font provider for offset 2, like the real pack. */
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) {
            String id = (String) key;
            return new Glyph(id, 16, 16, 8, 16, id.startsWith("item/") ? 1 << 2 : Glyph.ALL_OFFSETS);
        }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(TravelMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);
    /** Today's network as the proxy reports it: only spawn and home1 are registered; the player is on home1. */
    private static final TravelCatalog TODAY = TravelCatalog.of(Map.of(
            "spawn", new Live(true, 3, 100), "home1", new Live(true, 7, 100)), true, "home1");
    /** Centre of the 이동 button. */
    private static final int[] GO = {TravelMenu.GO_X + 50, org.crebs.coreui.menu.book.BookCanvas.BUTTON_Y + 10};

    private static final class Log implements TravelMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void go(Player p, State next) { calls.add("go " + next.category() + " " + next.server() + " " + next.page()); }
        public void travel(Player p, Server server) { calls.add("travel " + server.id()); }
        public void close(Player p) { calls.add("close"); }
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    private static List<String> images(CoreMenu menu) {
        return menu.getElements().stream().filter(GlyphElement.class::isInstance).map(e -> ((GlyphElement) e).glyph().id()).toList();
    }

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

    /** The middle of a text: a category in the line over the list, or what a pager shows. */
    private static int[] at(CoreMenu menu, String text) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .filter(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label()).equals(text)).map(e -> e.properties().bounds())
                .map(b -> new int[]{b.x() + b.width() / 2, b.y() + 4}).findFirst().orElseThrow();
    }

    private static int[] row(int i) {
        return new int[]{TravelMenu.NAME_X + 60, TravelMenu.ROW_Y + i * TravelMenu.ROW_STEP + 9};
    }

    @Test
    void definitionsCoverThePlannedServers() {
        List<String> ids = TravelCatalog.CATEGORIES.stream().flatMap(g -> g.servers().stream()).map(TravelCatalog.Definition::id).toList();
        assertEquals(List.of("lobby", "spawn", "home1", "home2", "home3", "home4", "home5", "wild1", "wild2", "wild3", "wild4"), ids);
        // Before the first report every planned server shows, as 확인 중.
        TravelCatalog waiting = TravelCatalog.of(Map.of(), false, null);
        assertEquals(5, waiting.category("home").servers().size());
        assertTrue(waiting.category("home").servers().stream().allMatch(s -> s.status() == Status.UNKNOWN && s.count().equals("…")));
        // After it, every planned server still shows; those the proxy does not have are 준비 중.
        assertEquals(List.of("전체", "서버", "거주", "야생"), TODAY.categories().stream().map(Category::name).toList());
        assertEquals(List.of(11, 2, 5, 4), TODAY.categories().stream().map(c -> c.servers().size()).toList());
        assertEquals(Status.NOT_READY, TODAY.category("home").server("home2").status());
        assertEquals("-", TODAY.category("home").server("home2").count());
        assertEquals(Status.SMOOTH, TODAY.category("server").server("spawn").status());
        assertEquals(10, TODAY.category(TravelCatalog.ALL).online());
        assertEquals(10, TODAY.online(), "전체 is not counted twice");
        assertEquals(TravelCatalog.ALL, TODAY.categoryOf("home1").id(), "전체 comes first");
    }

    @Test
    void opensOnThePlayersOwnServerWhichCannotBeTravelledTo() {
        Log log = new Log();
        CoreMenu menu = TravelMenu.build(GLYPHS, TODAY, State.START, log);
        List<String> texts = texts(menu);
        assertTrue(texts.containsAll(List.of("서버 이동", "전체 접속 10명", "전체", "서버", "거주", "야생",
                "로비", "스폰", "거주 1채널", "거주 5채널", "7/100", "3/100", "원활", "현재 위치", "1 / 2")));
        assertFalse(texts.contains("이동"));
        List<String> images = images(menu);
        assertEquals(1, images.stream().filter("skin/here"::equals).count());
        assertTrue(images.contains("dex/ui/btn_off_100"));
        click(menu, GO[0], GO[1]);
        assertEquals(List.of(), log.calls, "already on this server");
    }

    @Test
    void travellingToSpawn() {
        Log log = new Log();
        CoreMenu start = TravelMenu.build(GLYPHS, TODAY, State.START, log);
        click(start, at(start, "서버")[0], at(start, "서버")[1]);
        CoreMenu server = TravelMenu.build(GLYPHS, TODAY, new State("server", null, 0), log);
        assertTrue(texts(server).containsAll(List.of("로비", "스폰", "3/100", "처음 접속하면 도착하는 곳입니다.", "준비 중")),
                "서버 starts on 로비, which is not on the proxy yet");
        click(server, row(1)[0], row(1)[1]);
        CoreMenu spawn = TravelMenu.build(GLYPHS, TODAY, new State("server", "spawn", 0), log);
        assertTrue(texts(spawn).containsAll(List.of("모험가들이 모이는 중심 마을입니다.", "이동")));
        click(spawn, row(1)[0], row(1)[1]);   // already chosen: nothing
        click(spawn, GO[0], GO[1]);
        assertEquals(List.of("go server null 0", "go server spawn 0", "travel spawn"), log.calls);
    }

    @Test
    void serversNotOnTheProxyShowButCannotBeEntered() {
        Log log = new Log();
        CoreMenu wild = TravelMenu.build(GLYPHS, TODAY, new State("wild", null, 0), log);
        assertTrue(texts(wild).containsAll(List.of("야생 1채널", "야생 2채널", "야생 3채널", "야생 4채널", "-")));
        assertEquals(1, images(wild).stream().filter("skin/row_206"::equals).count(), "the chosen one");
        assertEquals(6, texts(wild).stream().filter("준비 중"::equals).count(), "four rows, the chosen server and its button");
        assertTrue(images(wild).contains("dex/ui/btn_off_100"));
        click(wild, GO[0], GO[1]);
        click(TravelMenu.build(GLYPHS, TODAY, new State("server", "lobby", 0), log), GO[0], GO[1]);
        assertEquals(List.of(), log.calls);

        CoreMenu home = TravelMenu.build(GLYPHS, TODAY, new State("home", null, 0), log);
        assertTrue(texts(home).containsAll(List.of("거주 1채널", "거주 2채널", "거주 3채널", "거주 4채널", "거주 5채널")));
        assertEquals(1, TravelMenu.pages(TODAY.category("home")));
    }

    @Test
    void anEmptyCategoryStillSaysSo() {
        TravelCatalog empty = new TravelCatalog(List.of(new Category("x", "분류", "bell", "설명", List.of())), null);
        Log log = new Log();
        CoreMenu menu = TravelMenu.build(GLYPHS, empty, State.START, log);
        assertTrue(texts(menu).containsAll(List.of("아직 열린 서버가 없습니다", "준비 중")));
        click(menu, GO[0], GO[1]);
        assertEquals(List.of(), log.calls);
    }

    @Test
    void beforeTheFirstReportServersCanStillBeChosen() {
        TravelCatalog waiting = TravelCatalog.of(Map.of(), false, null);
        Log log = new Log();
        CoreMenu start = TravelMenu.build(GLYPHS, waiting, State.START, log);
        assertTrue(texts(start).containsAll(List.of("로비", "…", "확인 중", "이동")), "no current server: the first category");
        click(start, GO[0], GO[1]);
        assertEquals(List.of("travel lobby"), log.calls, "the proxy decides when nothing is known yet");
    }

    @Test
    void downAndFullServersCannotBeEntered() {
        assertEquals(Status.UNKNOWN, Server.status(null));
        assertEquals(Status.DOWN, Server.status(new Live(false, 0, 0)));
        assertEquals(Status.SMOOTH, Server.status(new Live(true, 5, 0)));
        assertEquals(Status.SMOOTH, Server.status(new Live(true, 79, 100)));
        assertEquals(Status.BUSY, Server.status(new Live(true, 80, 100)));
        assertEquals(Status.FULL, Server.status(new Live(true, 100, 100)));

        TravelCatalog catalog = TravelCatalog.of(Map.of("home1", new Live(true, 1, 100), "home2", new Live(true, 100, 100),
                "home3", new Live(false, 0, 0)), true, "home1");
        for (String[] pick : new String[][]{{"home2", "포화", "100/100"}, {"home3", "점검 중", "-"}}) {
            Log log = new Log();
            CoreMenu menu = TravelMenu.build(GLYPHS, catalog, new State("home", pick[0], 0), log);
            assertTrue(texts(menu).contains(pick[2]));
            assertEquals(3, texts(menu).stream().filter(pick[1]::equals).count(), "in the row, beside the chosen server and on the button");
            click(menu, GO[0], GO[1]);
            assertEquals(List.of(), log.calls, pick[0]);
        }
    }

    @Test
    void theAllTabHasTwoPagesAndOpensOnTheOwnOne() {
        TravelCatalog onWild4 = TravelCatalog.of(Map.of("wild4", new Live(true, 2, 100)), true, "wild4");
        assertEquals(2, TravelMenu.pages(onWild4.category(TravelCatalog.ALL)));
        Log log = new Log();
        CoreMenu last = TravelMenu.build(GLYPHS, onWild4, State.START, log);
        assertTrue(texts(last).containsAll(List.of("야생 2채널", "야생 4채널", "2/100", "현재 위치", "2 / 2")), "the page with the player's server");
        assertFalse(texts(last).contains("로비"));
        CoreMenu first = TravelMenu.build(GLYPHS, onWild4, new State(null, null, 0), log);
        assertTrue(texts(first).containsAll(List.of("로비", "1 / 2")), "turned back by the player: stays there");
        int[] pager = at(first, "1 / 2");
        click(first, pager[0] + 23, pager[1]);
        click(last, pager[0] - 23, pager[1]);
        assertEquals(List.of("go null null 1", "go null null 0"), log.calls);
    }

    @Test
    void everyGlyphSitsWhereItsFontCanDrawItAndRowTextStaysInsideItsRow() {
        for (State state : List.of(State.START, new State("server", null, 0), new State("wild", null, 0))) {
            for (var element : TravelMenu.build(GLYPHS, TODAY, state, new Log()).getElements()) {
                var b = element.properties().bounds();
                if (element instanceof GlyphElement image) {
                    assertTrue(image.glyph().supportsOffset(Math.floorMod(b.y(), 9)), image.glyph().id() + " at y " + b.y());
                } else if (element instanceof LabelElement && b.x() < org.crebs.coreui.menu.book.BookCanvas.RIGHT
                        && b.y() > TravelMenu.ROW_Y && b.y() < TravelMenu.PAGER_Y) {
                    assertTrue(b.x() + b.width() <= org.crebs.coreui.menu.book.BookCanvas.LEFT + org.crebs.coreui.menu.book.BookCanvas.PAGE,
                            "text ends at x " + (b.x() + b.width()));
                }
            }
        }
    }
}
