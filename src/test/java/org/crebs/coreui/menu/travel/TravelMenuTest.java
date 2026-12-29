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

    private static final class Log implements TravelMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void page(Player p, int page) { calls.add("page " + page); }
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

    /** Clicks the middle of a text: a server's name on its card. */
    private static void click(CoreMenu menu, String text) {
        int[] at = at(menu, text);
        click(menu, at[0], at[1]);
    }

    private static int[] at(CoreMenu menu, String text) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .filter(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label()).equals(text)).map(e -> e.properties().bounds())
                .map(b -> new int[]{b.x() + b.width() / 2, b.y() + 4}).findFirst().orElseThrow();
    }

    private static long count(List<String> all, String one) {
        return all.stream().filter(one::equals).count();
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
        assertEquals(List.of("서버", "거주", "야생"), TODAY.categories().stream().map(Category::name).toList());
        assertEquals(List.of(2, 5, 4), TODAY.categories().stream().map(c -> c.servers().size()).toList());
        assertEquals(Status.NOT_READY, TODAY.category("home").server("home2").status());
        assertEquals("-", TODAY.category("home").server("home2").count());
        assertEquals(Status.SMOOTH, TODAY.category("server").server("spawn").status());
        assertEquals(10, TODAY.online());
        assertEquals("oak_sapling", TODAY.category("wild").icon());
    }

    @Test
    void everyServerShowsAtOnceAndACardTravelsThere() {
        Log log = new Log();
        CoreMenu menu = TravelMenu.build(GLYPHS, TODAY, -1, log);
        List<String> texts = texts(menu), images = images(menu);
        assertTrue(texts.containsAll(List.of("서버 이동", "전체 접속 10명", "서버", "3명", "거주", "7명", "야생", "0명", "로비", "스폰",
                "거주 1채널", "거주 5채널", "야생 1채널", "야생 4채널", "3/100", "7/100", "원활", "현재 위치")));
        assertEquals(11, images.stream().filter("travel/gauge"::equals).count());
        assertEquals(List.of(1L, 1L, 9L), List.of(count(images, "travel/card_on"), count(images, "travel/card"), count(images, "travel/card_off")));
        assertEquals(9, count(texts, "준비 중"), "servers the proxy does not have yet");
        assertTrue(texts.stream().noneMatch(text -> text.contains(" / ")), "one page");
        click(menu, "스폰");
        click(menu, "거주 1채널");  // the player is on it
        click(menu, "야생 3채널");  // not on the proxy yet
        assertEquals(List.of("travel spawn"), log.calls);
    }

    @Test
    void beforeTheFirstReportServersCanStillBeChosen() {
        Log log = new Log();
        CoreMenu start = TravelMenu.build(GLYPHS, TravelCatalog.of(Map.of(), false, null), -1, log);
        assertEquals(11, count(texts(start), "확인 중"));
        assertEquals(0, count(images(start), "travel/card_on"));
        click(start, "로비");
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

        Log log = new Log();
        CoreMenu menu = TravelMenu.build(GLYPHS, TravelCatalog.of(Map.of("home1", new Live(true, 1, 100), "home2", new Live(true, 100, 100),
                "home3", new Live(false, 0, 0), "home4", new Live(true, 85, 100)), true, "home1"), -1, log);
        assertTrue(texts(menu).containsAll(List.of("포화", "100/100", "점검 중", "혼잡")));
        click(menu, "거주 2채널");
        click(menu, "거주 3채널");
        assertEquals(List.of(), log.calls);
        click(menu, "거주 4채널");
        assertEquals(List.of("travel home4"), log.calls);
    }

    @Test
    void theGaugeIsAsFullAsTheServer() {
        int[][] cases = {{0, 100, 0}, {1, 100, 1}, {50, 100, 29}, {99, 100, 58}, {100, 100, 58}, {130, 100, 58}, {5, 0, 0}};
        for (int[] c : cases) {
            Server server = new Server("spawn", "스폰", List.of(), Status.SMOOTH, c[0], c[1]);
            assertEquals(c[2], TravelMenu.filled(server), c[0] + "/" + c[1]);
            // The pieces lie side by side from the frame's inside on, the bright end on the last pixel.
            CoreMenu menu = TravelMenu.build(GLYPHS, new TravelCatalog(List.of(new Category("x", "서버", "compass", List.of(server))), null), 0, new Log());
            var gauge = menu.getElements().stream().filter(e -> e instanceof GlyphElement g && g.glyph().id().equals("travel/gauge")).findFirst().orElseThrow().bounds();
            int at = gauge.x() + 1;
            for (var e : menu.getElements()) {
                if (!(e instanceof GlyphElement g)) continue;
                String id = g.glyph().id();
                if (id.startsWith("travel/fill_smooth_")) {
                    assertEquals(at, e.bounds().x());
                    at += Integer.parseInt(id.substring("travel/fill_smooth_".length()));
                } else if (id.equals("travel/end_smooth")) assertEquals(at - 1, e.bounds().x());
            }
            assertEquals(gauge.x() + 1 + c[2], at);
        }
    }

    @Test
    void moreThanFiveOfAKindGoOnASecondPageAndAnEmptyKindSaysSo() {
        List<Server> many = java.util.stream.IntStream.rangeClosed(1, 7).mapToObj(i -> new Server("w" + i, "야생 " + i + "채널", List.of(), Status.SMOOTH, 0, 60)).toList();
        TravelCatalog catalog = new TravelCatalog(List.of(new Category("x", "서버", "compass", List.of()), new Category("w", "야생", "oak_sapling", many)), "w6");
        Log log = new Log();
        CoreMenu own = TravelMenu.build(GLYPHS, catalog, -1, log), first = TravelMenu.build(GLYPHS, catalog, 0, log);
        assertTrue(texts(own).containsAll(List.of("야생 6채널", "야생 7채널", "현재 위치", "2 / 2", "준비 중")), "the page with the player's server");
        assertFalse(texts(own).contains("야생 1채널"));
        assertTrue(texts(first).containsAll(List.of("야생 1채널", "야생 5채널", "1 / 2")));
        click(first, at(first, "1 / 2")[0] + 26, at(first, "1 / 2")[1]);
        click(own, at(own, "2 / 2")[0] - 26, at(own, "2 / 2")[1]);
        assertEquals(List.of("page 1", "page 0"), log.calls);
    }

    /** With the offsets of the real pack: every glyph has a font for its height, and no text leaves its card. */
    @Test
    void everythingSitsWhereItCanBeDrawn() throws Exception {
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.File("src/main/resources/bundled-glyphs.yml"));
        int margin = org.crebs.coreui.menu.style.Skin.MARGIN, head = org.crebs.coreui.menu.style.Skin.HEAD_ROOM;
        CoreMenu menu = TravelMenu.build(GLYPHS, TODAY, -1, new Log());
        org.crebs.coreui.menu.Backdrop.assertSolid(menu);
        for (var element : menu.getElements()) {
            var b = element.properties().bounds();
            if (element instanceof GlyphElement image) {
                String id = image.glyph().id();
                int offset = Math.floorMod(b.y(), 9);
                assertTrue(image.glyph().supportsOffset(offset), id + " at y " + b.y());
                if (id.startsWith("travel/")) {
                    var entry = java.util.Objects.requireNonNull(yaml.getConfigurationSection("glyphs." + id) != null
                            ? yaml.getConfigurationSection("glyphs." + id) : yaml.getConfigurationSection(id), id + " is not registered");
                    assertTrue(!entry.contains("offsets") || entry.getIntegerList("offsets").contains(offset), id + " at y " + b.y());
                    assertTrue(new java.io.File("src/main/resources/bundled-glyphs/" + id + ".png").isFile(), id);
                }
            } else if (element instanceof LabelElement label && b.y() >= head + TravelMenu.CARD_Y) {
                int inColumn = (b.x() - margin - org.crebs.coreui.menu.book.BookCanvas.LEFT) % TravelMenu.COLUMN_STEP;
                assertTrue(inColumn + b.width() <= TravelMenu.COLUMN_W, texts(menu) + " " + b);
                boolean second = (b.y() - head - TravelMenu.CARD_Y) % TravelMenu.CARD_STEP > 12;
                if (second) assertTrue(inColumn + b.width() < TravelMenu.GAUGE_X, "runs into the gauge: " + label.properties().label());
                assertNotEquals(8, b.y() % 9, "clipped");
            }
        }
    }
}
