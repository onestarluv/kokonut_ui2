package org.crebs.coreui.menu.village;

import kr.gomsv.kokonutCore.api.village.VillageLevels;
import kr.gomsv.kokonutCore.api.village.VillageTech;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.Backdrop;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.village.VillageMenu.Actions;
import org.crebs.coreui.menu.village.VillageMenu.State;
import org.crebs.coreui.menu.village.VillageMenu.View;
import org.crebs.coreui.menu.village.VillageStore.Fund;
import org.crebs.coreui.menu.village.VillageStore.Overview;
import org.crebs.coreui.menu.village.VillageStore.Village;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the village screens, built offline with stand-in glyphs. */
class VillageMenuTest {
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) { return new Glyph((String) key, 16, 16, 8, 16, Glyph.ALL_OFFSETS); }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(VillageMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);

    private static CoreMenu menu(Overview o, State state, List<Object[]> calls) {
        Actions log = (Actions) Proxy.newProxyInstance(VillageMenuTest.class.getClassLoader(), new Class<?>[]{Actions.class}, (proxy, method, args) -> {
            var call = new ArrayList<Object>(List.of(method.getName()));
            call.addAll(Arrays.asList(args).subList(1, args.length));
            calls.add(call.toArray());
            return null;
        });
        return VillageMenu.build(GLYPHS, o, VillageStore.SAMPLE_OWNER, state, log);
    }

    private static List<String> texts(Overview o, State state) {
        return menu(o, state, new ArrayList<>()).getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    /** What every clickable area does. */
    private static List<Object[]> clicks(Overview o, State state) {
        var calls = new ArrayList<Object[]>();
        for (var e : menu(o, state, calls).getElements()) if (e instanceof HotspotElement spot) spot.onClick().accept(PLAYER);
        return calls;
    }

    private static List<String> names(Overview o, State state) {
        return clicks(o, state).stream().map(c -> (String) c[0]).toList();
    }

    /** The questions a click opens, e.g. "buy". */
    private static List<String> questions(Overview o, State state) {
        return clicks(o, state).stream().filter(c -> c[0].equals("go") && ((State) c[1]).ask() != null).map(c -> ((State) c[1]).ask()).toList();
    }

    private static Overview with(Fund fund) {
        Overview o = VillageStore.sample(true);
        return new Overview(o.village(), o.invites(), o.createCost(), o.startMembers(), fund);
    }

    private static Fund fund(long balance, long purchased, long cap, long points, long price) {
        Fund f = VillageStore.sampleFund(true);
        return new Fund(balance, 0, purchased, cap, points, price, f.minDonation(), true, true, f.techs(), f.donations());
    }

    @Test
    void theMainPageShowsLevelAndExperience() {
        Overview o = VillageStore.sample(true);
        assertTrue(texts(o, State.MAIN).containsAll(List.of("3레벨", "2,345 / 2,850", "마을 기금", "마을 테크")), texts(o, State.MAIN).toString());
        Village v = o.village();
        Village last = new Village(v.id(), v.name(), 10, 12_350, 12_300, -1, v.members(), v.maxMembers(), v.chunks(), v.maxChunks(),
                v.nextChunkCost(), v.home(), v.founded(), v.icon(), v.notice(), v.noticeBy(), v.noticeAt());
        assertTrue(texts(new Overview(last, List.of(), 0, 12, o.fund()), State.MAIN).containsAll(List.of("10레벨", "12,350")));
        assertEquals(VillageLevels.MAX, VillageMenu.MAX_LEVEL);
    }

    @Test
    void withoutAFundItsScreensStayClosed() {
        assertTrue(clicks(with(null), State.MAIN).stream().noneMatch(c -> c[0].equals("go") && ((State) c[1]).view() == View.FUND));
        assertTrue(texts(with(null), State.FUND).contains("마을 공지"));
    }

    @Test
    void aDonationIsAskedTwiceAndKeepsOneRequest() {
        Overview o = VillageStore.sample(true);
        assertTrue(names(o, State.FUND).contains("askDonation"));
        assertFalse(names(o, State.FUND).contains("donate"));
        State asked = State.donation(12_000);
        assertNotNull(asked.request());
        assertTrue(texts(o, asked).containsAll(List.of("12,000 실버", "정말 기부")));
        var donate = clicks(o, asked).stream().filter(c -> c[0].equals("donate")).toList();
        assertEquals(1, donate.size());
        assertSame(asked, donate.getFirst()[1], "both clicks of a double click carry the same request");
    }

    @Test
    void donationAmountsAreWholeNumbers() {
        assertEquals(12_000, VillageMenu.amount("12,000"));
        assertEquals(1_000, VillageMenu.amount(" 1000 "));
        for (String bad : List.of("", "-5", "1.5", "천", "9999999999999999")) assertEquals(-1, VillageMenu.amount(bad), bad);
    }

    @Test
    void pointsAreLimitedByFundAndLevel() {
        assertEquals(2, fund(1_000_000, 8, 10, 0, 100_000).buyable());
        assertEquals(1, fund(199_999, 0, 10, 0, 100_000).buyable());
        assertEquals(10, fund(1_000_000, 500, -1, 0, 100_000).buyable());
        assertEquals(0, fund(1_000_000, 0, 10, 0, 0).buyable());
        assertEquals(0, fund(1_000_000, 11, 10, 0, 100_000).buyable());
        State three = State.tech("trade", 3);
        assertTrue(texts(with(fund(1_000_000, 0, 10, 0, 100_000)), three).containsAll(List.of("3 TP", "300,000 실버")));
        assertTrue(questions(with(fund(1_000_000, 0, 10, 0, 100_000)), three).contains(VillageMenu.BUY));
        assertFalse(questions(with(fund(1_000_000, 0, 10, 0, 0)), three).contains(VillageMenu.BUY), "no price");
        assertFalse(questions(with(fund(99_999, 0, 10, 0, 100_000)), three).contains(VillageMenu.BUY));
        State asked = three.asking(VillageMenu.BUY);
        var bought = clicks(with(fund(1_000_000, 0, 10, 0, 100_000)), asked).stream().filter(c -> c[0].equals("buyPoints")).toList();
        assertEquals(1, bought.size());
        assertEquals(3, ((State) bought.getFirst()[1]).amount());
        assertNotNull(((State) bought.getFirst()[1]).request());
    }

    @Test
    void onlyOpenAffordableTechsTakePoints() {
        Overview rich = with(fund(0, 0, 10, 3, 100_000)), poor = with(fund(0, 0, 10, 2, 100_000));
        assertEquals(List.of(VillageMenu.INVEST), questions(rich, State.tech("trade", 1)));
        assertEquals(List.of(), questions(poor, State.tech("trade", 1)));
        assertEquals(List.of(), questions(rich, State.tech("health", 1)), "last level");
        assertEquals(List.of(), questions(rich, State.tech("feast", 1)), "closed");
        assertTrue(names(rich, State.tech("trade", 1).asking(VillageMenu.INVEST)).contains("invest"));
        assertFalse(names(rich, State.tech("feast", 1).asking(VillageMenu.INVEST)).contains("invest"));
    }

    @Test
    void residentsOnlyLookAtTheTechs() {
        Overview o = with(VillageStore.sampleFund(false));
        for (String ask : new String[]{null, VillageMenu.BUY, VillageMenu.INVEST}) {
            State state = State.tech("trade", 1).asking(ask);
            assertFalse(names(o, state).contains("buyPoints") || names(o, state).contains("invest"));
            assertEquals(List.of(), questions(o, state));
        }
    }

    /** Names, levels and costs of the sample are Core's, and every open tech says what it does. */
    @Test
    void theBridgeDescribesEveryTech() {
        var shown = VillageStore.sampleFund(true).techs();
        assertEquals(VillageTech.values().length, shown.size());
        for (VillageTech tech : VillageTech.values()) {
            var sample = shown.get(tech.ordinal());
            assertEquals(sample, VillageBridge.tech(tech, sample.level()));
        }
        assertEquals("+1.5", VillageBridge.tech(VillageTech.ATTACK, 3).now());
        assertEquals("-20%", VillageBridge.tech(VillageTech.WORKSHOP, 4).now());
        assertEquals("+30%", VillageBridge.tech(VillageTech.ARTISAN, 3).now());
    }

    @Test
    void everythingStandsOnTheBackdrop() throws Exception {
        for (State state : List.of(State.MAIN, State.FUND, State.donation(1_000_000), State.tech("trade", 1), State.tech("feast", 1)))
            Backdrop.assertSolid(menu(VillageStore.sample(true), state, new ArrayList<>()));
    }
}
