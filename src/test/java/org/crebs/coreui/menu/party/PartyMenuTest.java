package org.crebs.coreui.menu.party;

import kr.gomsv.kokonutCore.api.party.Parties.Invite;
import kr.gomsv.kokonutCore.api.party.Parties.Member;
import kr.gomsv.kokonutCore.api.party.Parties.Nearby;
import kr.gomsv.kokonutCore.api.party.Parties.Overview;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.Backdrop;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.element.PlayerHeadElement;
import org.crebs.coreui.menu.party.PartyMenu.Actions;
import org.crebs.coreui.menu.party.PartyMenu.State;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the party screen, built offline with stand-in glyphs. */
class PartyMenuTest {
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) { return new Glyph((String) key, 16, 16, 8, 16, Glyph.ALL_OFFSETS); }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(PartyMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);
    private static final UUID ME = new UUID(0, 0);
    private static final Invite INVITE = new Invite(new UUID(9, 9), new UUID(0, 1), "달빛", 3);

    private static Overview party(int members, int nearby) {
        return new Overview(IntStream.range(0, members).mapToObj(i -> new Member(new UUID(0, i), "파티원" + i, i == 0)).toList(), null,
                IntStream.range(0, nearby).mapToObj(i -> new Nearby(new UUID(1, i), "이웃" + i, i, i == 1)).toList());
    }

    private static CoreMenu menu(Overview o, UUID viewer, State state, List<Object[]> calls) {
        Actions log = (Actions) Proxy.newProxyInstance(PartyMenuTest.class.getClassLoader(), new Class<?>[]{Actions.class}, (proxy, method, args) -> {
            calls.add(new Object[]{method.getName(), args.length > 1 ? args[1] : null});
            return null;
        });
        return PartyMenu.build(GLYPHS, o, viewer, false, state, id -> ObjectContents.playerHead().id(id).build(), log);
    }

    private static List<String> texts(Overview o, UUID viewer, State state) {
        return menu(o, viewer, state, new ArrayList<>()).getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    private static List<Object[]> clicks(Overview o, UUID viewer, State state) {
        var calls = new ArrayList<Object[]>();
        for (var e : menu(o, viewer, state, calls).getElements()) if (e instanceof HotspotElement spot) spot.onClick().accept(PLAYER);
        return calls;
    }

    private static List<String> names(Overview o, UUID viewer, State state) {
        return clicks(o, viewer, state).stream().map(c -> (String) c[0]).toList();
    }

    @Test
    void withoutAPartyOneCanFoundOrAnswer() {
        Overview none = new Overview(List.of(), null, List.of());
        assertEquals(List.of("mainMenu", "village", "close", "create"), names(none, ME, State.START));
        Overview invited = new Overview(List.of(), INVITE, List.of());
        assertTrue(texts(invited, ME, State.START).contains("달빛님의 파티"));
        assertEquals(List.of("mainMenu", "village", "close", "create", "reject", "accept"), names(invited, ME, State.START));
        assertSame(INVITE, clicks(invited, ME, State.START).getLast()[1]);
    }

    @Test
    void onlyTheLeaderSeesWhoIsNearAndNobodyIsInvitedTwice() {
        Overview o = party(3, 3);
        var invited = clicks(o, ME, State.START).stream().filter(c -> c[0].equals("invite")).map(c -> ((Nearby) c[1]).name()).toList();
        assertEquals(List.of("이웃0", "이웃2"), invited, "이웃1 still has an invitation");
        UUID member = new UUID(0, 1);
        assertFalse(names(o, member, State.START).contains("invite"));
        assertFalse(texts(o, member, State.START).contains("가까운 플레이어"));
    }

    @Test
    void aFullPartyInvitesAndTakesNobody() {
        assertTrue(texts(party(3, 2), ME, State.START).contains("3/4"));
        assertTrue(names(party(3, 2), ME, State.START).contains("invite"));
        for (int size : new int[]{4, 6}) { // 6: from before there was a limit
            assertTrue(texts(party(size, 2), ME, State.START).contains(size + "/4"));
            assertFalse(names(party(size, 2), ME, State.START).contains("invite"));
        }
        Overview invited = new Overview(List.of(), new Invite(new UUID(9, 9), new UUID(0, 1), "달빛", 4), List.of());
        assertTrue(texts(invited, ME, State.START).contains("4/4"));
        assertFalse(names(invited, ME, State.START).contains("accept"));
        assertTrue(names(invited, ME, State.START).contains("reject"));
    }

    @Test
    void leavingAndDisbandingAskOnceMore() {
        Overview o = party(3, 0);
        UUID member = new UUID(0, 1);
        assertFalse(names(o, ME, State.START).contains("disband"));
        assertTrue(names(o, ME, State.START.asking()).contains("disband"));
        assertFalse(names(o, ME, State.START.asking()).contains("leave"));
        assertFalse(names(o, member, State.START).contains("leave"));
        assertTrue(names(o, member, State.START.asking()).contains("leave"));
        assertFalse(names(o, member, State.START.asking()).contains("disband"));
    }

    @Test
    void everyoneIsOnSomePage() {
        Overview o = party(23, 16);
        var members = new ArrayList<String>();
        for (int page = 0; page < 3; page++) members.addAll(texts(o, ME, new State(page, 0, false)).stream().filter(t -> t.startsWith("파티원") && t.length() > 3).toList());
        assertEquals(23, members.stream().distinct().count());
        var near = new ArrayList<String>();
        for (int page = 0; page < 3; page++) near.addAll(texts(o, ME, new State(0, page, false)).stream().filter(t -> t.startsWith("이웃")).toList());
        assertEquals(16, near.size());
        assertTrue(texts(o, ME, new State(99, 99, false)).contains("3 / 3"), "a page that is gone shows the last one");
    }

    @Test
    void everythingStandsOnTheBackdropAndHeadsOnATextLine() throws Exception {
        for (Overview o : List.of(party(1, 0), party(23, 16), new Overview(List.of(), INVITE, List.of()), new Overview(List.of(), null, List.of())))
            for (UUID viewer : List.of(ME, new UUID(0, 1))) {
                CoreMenu menu = menu(o, viewer, State.START, new ArrayList<>());
                Backdrop.assertSolid(menu);
                for (var e : menu.getElements()) {
                    if (e instanceof PlayerHeadElement) assertEquals(0, e.bounds().y() % 9);
                    if (e instanceof LabelElement) assertNotEquals(8, e.bounds().y() % 9, "cut off by the client: " + e);
                }
            }
    }
}
