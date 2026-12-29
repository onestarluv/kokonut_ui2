package org.crebs.coreui.menu.trade;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.Backdrop;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;
import org.crebs.coreui.menu.trade.TradeBoard.Goods;
import org.crebs.coreui.menu.trade.TradeBoard.Ship;
import org.crebs.coreui.menu.trade.TradeBoard.State;
import org.crebs.coreui.menu.trade.TradeBoard.Upgrade;
import org.crebs.coreui.menu.trade.TradeMenu.Page;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the trade screens, built offline with stand-in glyphs. */
class TradeMenuTest {
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) { return new Glyph((String) key, 16, 16, 8, 16, Glyph.ALL_OFFSETS); }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(TradeMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);
    private static final Wallet RICH = new Wallet(1e9, 18, 0);

    private static final class Log implements TradeMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void page(Player p, Page page) { calls.add("page " + page); }
        public void claim(Player p, int ship) { calls.add("claim " + ship); }
        public void reroll(Player p) { calls.add("reroll"); }
        public void upgrade(Player p, Upgrade upgrade) { calls.add("upgrade " + upgrade); }
        public void close(Player p) { calls.add("close"); }
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    /** What every clickable area does, in the order it was drawn. */
    private static List<String> clicks(TradeBoard board, Wallet wallet, Page page) {
        Log log = new Log();
        for (var e : TradeMenu.build(GLYPHS, board, wallet, page, log).getElements())
            if (e instanceof HotspotElement spot) spot.onClick().accept(PLAYER);
        return log.calls;
    }

    private static Ship open(int number, int placed) {
        return new Ship(number, State.OPEN, IntStream.range(0, 4).mapToObj(i -> TradeBoard.goods("corn", "옥수수", 30, i < placed)).toList(), 0, 0);
    }

    private static TradeBoard board(int placed, long rerollLeft, int slots, int wait, int amount) {
        return new TradeBoard(IntStream.rangeClosed(1, 5).mapToObj(i -> i <= slots + 2 ? open(i, placed) : Ship.locked(i)).toList(),
                rerollLeft, slots, wait, amount);
    }

    @Test
    void theTabsStayInPlaceOnEveryPage() {
        var places = java.util.Arrays.stream(Page.values()).map(page -> TradeMenu.build(GLYPHS, TradeBoard.sample(), RICH, page, new Log())
                .getElements().stream().filter(e -> e instanceof LabelElement && e.id().matches("tab\\d")).map(e -> e.bounds()).toList()).toList();
        for (var tabs : places) for (int i = 1; i < tabs.size(); i++)
            assertEquals(14, tabs.get(i).x() - tabs.get(i - 1).x() - tabs.get(i - 1).width(), "even gaps");
        assertEquals(3, places.getFirst().size());
        assertEquals(1, places.stream().distinct().count(), places.toString());
    }

    @Test
    void theListOffersTheRewardAndOnlyTheNextShip() {
        assertEquals(List.of("page REROLL", "page UPGRADE", "close", "claim 3", "upgrade SLOTS"), clicks(TradeBoard.sample(), RICH, Page.LIST));
        assertEquals(List.of("page REROLL", "page UPGRADE", "close", "claim 3"), clicks(TradeBoard.sample(), new Wallet(249_999, 0, 0), Page.LIST));
        List<String> texts = texts(TradeMenu.build(GLYPHS, TradeBoard.sample(), RICH, Page.LIST, new Log()));
        assertTrue(texts.containsAll(List.of("1번 배", "2/4", "4/4", "고등어", "28개", "장인 3개", "18시간 43분", "3골드 받기", "₩3", "잠김", "$250,000", "$500,000")), texts.toString());
        assertEquals(1, texts.stream().filter("칸 열기"::equals).count());
    }

    @Test
    void theVillageBonusShowsInTheReward() {
        var goods = open(1, 4).goods();
        TradeBoard board = new TradeBoard(List.of(new Ship(1, State.READY, goods, 0, 0, 5), new Ship(2, State.READY, goods, 0, 0)), 0, 0, 0, 0);
        List<String> texts = texts(TradeMenu.build(GLYPHS, board, RICH, Page.LIST, new Log()));
        assertTrue(texts.containsAll(List.of("5골드 받기", "3골드 받기")), texts.toString());
    }

    @Test
    void boxesOnAShipBlockTheRerollAndTheAmountUpgrade() {
        assertEquals("박스 회수 필요", board(1, 0, 0, 0, 0).rerollBlocked(1e9));
        assertEquals("박스 회수 필요", board(1, 0, 0, 0, 0).upgradeBlocked(Upgrade.AMOUNT, 1e9));
        assertNull(board(1, 0, 0, 0, 0).upgradeBlocked(Upgrade.WAIT, 1e9));
        TradeBoard departed = new TradeBoard(List.of(open(1, 0), new Ship(2, State.WAITING, open(2, 4).goods(), 60, 120)), 0, 0, 0, 0);
        assertFalse(departed.boxesOut(), "the boxes of a departed ship are gone");
        assertNull(departed.rerollBlocked(20_000));
        assertEquals("실버 부족", departed.rerollBlocked(19_999));
        assertNull(departed.rerollBlocked(-1), "an unknown balance does not lock the button");
        assertEquals("23시간 1분", board(0, 23 * 3600 + 1, 0, 0, 0).rerollBlocked(1e9));
        assertEquals("바꿀 목록 없음", new TradeBoard(List.of(departed.ships().get(1), Ship.locked(3)), 0, 0, 0, 0).rerollBlocked(1e9));
        assertTrue(clicks(departed, RICH, Page.REROLL).contains("reroll"));
        assertFalse(clicks(TradeBoard.sample(), RICH, Page.REROLL).contains("reroll"));
    }

    @Test
    void upgradesFollowThePlan() {
        assertEquals(List.of(850_000, 450_000, 525_000), java.util.Arrays.stream(Upgrade.values())
                .map(u -> IntStream.range(0, u.max()).map(u::cost).sum()).toList());
        assertEquals(List.of("2칸", "5칸", "24시간", "19시간", "0%", "30%"), java.util.Arrays.stream(Upgrade.values())
                .flatMap(u -> java.util.stream.Stream.of(u.effect(0), u.effect(u.max()))).toList());
        assertEquals(List.of("page LIST", "page REROLL", "close", "upgrade SLOTS", "upgrade WAIT", "upgrade AMOUNT"), clicks(board(0, 0, 0, 0, 0), RICH, Page.UPGRADE));
        assertEquals(List.of("page LIST", "page REROLL", "close"), clicks(board(0, 0, 3, 5, 3), RICH, Page.UPGRADE), "all at the last level");
    }

    /** The prices Kokonut-Contents charges are the ones shown. */
    @Test
    void theShownNumbersAreTheChargedOnes() {
        var core = kr.gomsv.kokonutCore.api.trade.TradeService.Upgrade.values();
        assertEquals(core.length, Upgrade.values().length);
        for (Upgrade shown : Upgrade.values()) {
            var charged = kr.gomsv.kokonutCore.api.trade.TradeService.Upgrade.valueOf(shown.name());
            assertEquals(charged.max(), shown.max());
            for (int level = 0; level < shown.max(); level++) assertEquals(charged.silver(level), shown.cost(level));
        }
        assertEquals(kr.gomsv.kokonutCore.api.trade.TradeService.REROLL_SILVER, TradeBoard.REROLL_COST);
        assertEquals(kr.gomsv.kokonutCore.api.trade.TradeService.REWARD_GOLD, TradeBoard.REWARD_GOLD);
        assertEquals(kr.gomsv.kokonutCore.api.trade.TradeService.GOODS, TradeBoard.GOODS);
    }

    /** Every goods picture exists in the bundled tables. */
    @Test
    void everyGoodHasAPicture() {
        for (String id : TradeBoard.ICONS) {
            boolean found = false;
            for (String name : List.of("bundled-glyphs", "bundled-nexo-items", "bundled-vanilla-items")) {
                var y = YamlConfiguration.loadConfiguration(new File("src/main/resources/" + name + ".yml"));
                found |= y.contains("glyphs." + id) || y.contains("vanilla." + id);
            }
            assertTrue(found, id);
        }
    }

    @Test
    void timeAndGauge() {
        assertEquals(List.of("0분", "1분", "1시간 0분", "24시간 0분"), List.of(TradeBoard.time(0), TradeBoard.time(1), TradeBoard.time(3600), TradeBoard.time(86400)));
        assertEquals(0, TradeMenu.gone(new Ship(1, State.WAITING, List.of(), 100, 100)));
        assertEquals(31, TradeMenu.gone(new Ship(1, State.WAITING, List.of(), 50, 100)));
        assertEquals(62, TradeMenu.gone(new Ship(1, State.WAITING, List.of(), 0, 100)));
    }

    /** With the real pack's pictures: each has a font for its height, texts neither clip, overlap nor leave the row, nothing crosses the seam. */
    @Test
    void everythingSitsWhereItCanBeDrawn() throws Exception {
        Map<String, YamlConfiguration> packs = new HashMap<>();
        for (String name : List.of("bundled-glyphs", "bundled-nexo-items", "bundled-dex-fish", "bundled-vanilla-items"))
            packs.put(name, YamlConfiguration.loadConfiguration(new File("src/main/resources/" + name + ".yml")));
        for (TradeBoard board : List.of(TradeBoard.sample(), board(0, 0, 3, 0, 0), board(0, 86_000, 3, 5, 3))) for (Page page : Page.values()) {
            CoreMenu menu = TradeMenu.build(GLYPHS, board, new Wallet(12_345_678, 1_234, 0), page, new Log());
            Backdrop.assertSolid(menu);
            var labels = menu.getElements().stream().filter(LabelElement.class::isInstance).toList();
            for (var e : labels) {
                var b = e.bounds();
                assertNotEquals(8, b.y() % 9, "clipped: " + e.properties().label());
                assertTrue(b.x() + b.width() <= 16 + 440, "leaves the row: " + e.properties().label());
                for (var other : labels) {
                    var o = other.bounds();
                    if (e != other && Math.abs(b.y() - o.y()) < 8) assertTrue(b.x() + b.width() <= o.x() || o.x() + o.width() <= b.x(),
                            page + ": " + e.properties().label() + " / " + other.properties().label());
                }
            }
            for (var e : menu.getElements()) {
                if (!(e instanceof GlyphElement image)) continue;
                String id = image.glyph().id();
                var entry = packs.values().stream().map(y -> y.getConfigurationSection((y.contains("vanilla") ? "vanilla." : "glyphs.") + id)).filter(java.util.Objects::nonNull).findFirst()
                        .orElseThrow(() -> new AssertionError(id + " is not registered"));
                int offset = e.bounds().y() % 9;
                assertTrue(!entry.contains("offsets") || TradeBoard.ICONS.contains(id) || entry.getIntegerList("offsets").contains(offset), id + " at y " + e.bounds().y());
                File png = new File("src/main/resources/bundled-glyphs/" + id + ".png");
                if (!png.isFile() || id.startsWith("skin/one")) continue;
                int bottom = e.bounds().y() + javax.imageio.ImageIO.read(png).getHeight();
                int seam = org.crebs.coreui.menu.style.Skin.HEAD_ROOM + 256;
                assertTrue(bottom <= seam || e.bounds().y() >= seam, id + " crosses the seam");
            }
        }
    }
}
