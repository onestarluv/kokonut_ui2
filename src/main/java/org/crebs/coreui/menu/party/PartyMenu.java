package org.crebs.coreui.menu.party;

import kr.gomsv.kokonutCore.api.party.Parties;
import kr.gomsv.kokonutCore.api.party.Parties.Invite;
import kr.gomsv.kokonutCore.api.party.Parties.Member;
import kr.gomsv.kokonutCore.api.party.Parties.Nearby;
import kr.gomsv.kokonutCore.api.party.Parties.Overview;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.kokonut.MainMenu;
import org.crebs.coreui.menu.style.Skin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Party screen, opened from the 파티 tab or {@code /파티}. Data and every change go through Kokonut-Core's
 * {@link Parties}, which checks everything again, so the buttons shown here are only a convenience.
 * <ul>
 *   <li>Without a party: founding one on the left, the received invitation (수락 / 거절) on the right.</li>
 *   <li>The leader: the members on the left, on the right the players within {@link Parties#INVITE_RANGE} blocks with an
 *       초대 button each; 해산 asks once more.</li>
 *   <li>A member: the members across both pages; 탈퇴 asks once more.</li>
 * </ul>
 * Only load this class after confirming Kokonut-Core is enabled, and treat a {@link LinkageError} as "Core too old".
 */
public final class PartyMenu {
    static final String ID = "kokonut-party";
    /** Rows start on 9 px lines (the client's head object lands exactly there). */
    static final int ROW_Y = 54, MEMBER_STEP = 18, MEMBER_ROWS = 10, NEAR_STEP = 27, NEAR_ROWS = 7;

    /** {@code ask}: 탈퇴 or 해산 waits for its second click. */
    record State(int members, int nearby, boolean ask) {
        static final State START = new State(0, 0, false);
        State membersPage(int page) { return new State(page, nearby, false); }
        State nearbyPage(int page) { return new State(members, page, false); }
        State asking() { return new State(members, nearby, true); }
        State calm() { return new State(members, nearby, false); }
    }

    /** What the buttons do; {@link #build} only draws. */
    interface Actions {
        void go(Player p, State next);
        void mainMenu(Player p);
        void village(Player p);
        void create(Player p);
        void accept(Player p, Invite invite);
        void reject(Player p, Invite invite);
        void invite(Player p, Nearby target);
        void refresh(Player p);
        void chat(Player p);
        void leave(Player p);
        void disband(Player p);
        void close(Player p);
    }

    private PartyMenu() {
    }

    /** Starts loading and opens the screen when the data arrives; false while the glyphs are not loaded or Core has no parties. */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.TWO) || !Skin.ready(g, Skin.Field.ONE)) return false;
        Parties parties = coreUi.getServer().getServicesManager().load(Parties.class);
        if (parties == null) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1.1f);
        reload(coreUi, parties, player, State.START);
        return true;
    }

    private static void reload(CoreUi coreUi, Parties parties, Player player, State state) {
        parties.overview(player, overview -> {
            if (overview == null) Messages.send(player, "파티 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주십시오.");
            else show(coreUi, parties, player, overview, state);
        });
    }

    private static void show(CoreUi coreUi, Parties parties, Player player, Overview overview, State state) {
        Consumer<Parties.Result> after = result -> {
            Messages.send(player, result.message());
            if (result.success()) player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
            else player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 0.8f);
            reload(coreUi, parties, player, state.calm());
        };
        boolean chatting = parties.chatting(player);
        coreUi.open(player, build(coreUi.getGlyphs().all(), overview, player.getUniqueId(), chatting, state, PartyMenu::head, new Actions() {
            public void go(Player p, State next) { show(coreUi, parties, p, overview, next); }
            public void mainMenu(Player p) { MainMenu.openMain(coreUi, p); }
            public void village(Player p) { MainMenu.openVillage(coreUi, p); }
            public void create(Player p) { parties.create(p, after); }
            public void accept(Player p, Invite invite) { parties.accept(p, invite.party(), after); }
            public void reject(Player p, Invite invite) { parties.reject(p, invite.party(), after); }
            public void invite(Player p, Nearby target) { parties.invite(p, target.id(), after); }
            public void refresh(Player p) { reload(coreUi, parties, p, state.calm()); }
            public void chat(Player p) {
                coreUi.close(p);
                parties.chat(p, !chatting);
            }
            public void leave(Player p) { parties.leave(p, after); }
            public void disband(Player p) { parties.disband(p, after); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** A player on this server with their signed skin; of others the client looks the skin up by its id. */
    private static PlayerHeadObjectContents head(UUID id) {
        Player here = org.bukkit.Bukkit.getPlayer(id);
        return here != null ? MainMenu.head(here) : ObjectContents.playerHead().id(id).hat(true).build();
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. */
    static CoreMenu build(Map<String, Glyph> g, Overview o, UUID viewer, boolean chatting, State state,
                          Function<UUID, PlayerHeadObjectContents> heads, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, "파티");
        boolean leads = o.leads(viewer), member = !o.members().isEmpty() && !leads;
        c.chrome(member ? Skin.Field.ONE : Skin.Field.TWO, act::close,
                MainMenu.tabs(MainMenu.Screen.PARTY, act::mainMenu, act::village, null));
        if (o.members().isEmpty()) none(c, o.invite(), heads, act);
        else {
            members(c, o, leads ? 1 : 2, state, heads, act);
            c.button("paper", 98, chatting ? "일반 채팅" : "파티 채팅", LEFT, BUTTON_Y, INK, act::chat);
            String end = leads ? "해산" : "탈퇴";
            c.button("paper", 98, state.ask() ? "정말 " + end : "파티 " + end, LEFT + 102, BUTTON_Y, RED,
                    !state.ask() ? p -> act.go(p, state.asking()) : leads ? act::disband : act::leave);
            if (leads) nearby(c, o.nearby(), o.full(), state, heads, act);
        }
        return c.build();
    }

    private static void none(BookCanvas c, Invite invite, Function<UUID, PlayerHeadObjectContents> heads, Actions act) {
        c.text("내 파티", LEFT, TOP, INK);
        c.image("shop/ui/divider_200", LEFT, 43);
        c.centered("가입한 파티가 없습니다", LEFT, PAGE, 120, DIM);
        c.button("green", 98, "파티 만들기", LEFT, BUTTON_Y, WHITE, act::create);

        c.text("받은 초대", RIGHT, TOP, INK);
        c.image("shop/ui/divider_200", RIGHT, 43);
        if (invite == null) {
            c.centered("받은 초대가 없습니다", RIGHT, PAGE, 120, DIM);
            return;
        }
        c.head(heads.apply(invite.inviter()), RIGHT, ROW_Y);
        c.fitted(invite.inviterName() + "님의 파티", RIGHT + 13, ROW_Y, PAGE - 50, INK);
        c.right(invite.members() + "/" + Parties.MAX_MEMBERS, RIGHT + PAGE, ROW_Y, DIM);
        c.button("paper", 98, "거절", RIGHT, BUTTON_Y, INK, p -> act.reject(p, invite));
        if (invite.full()) c.button("off", 98, "수락", RIGHT + 102, BUTTON_Y, DIM, null);
        else c.button("green", 98, "수락", RIGHT + 102, BUTTON_Y, WHITE, p -> act.accept(p, invite));
    }

    private static void members(BookCanvas c, Overview o, int columns, State state, Function<UUID, PlayerHeadObjectContents> heads, Actions act) {
        int right = columns == 1 ? LEFT + PAGE : RIGHT + PAGE;
        c.text("파티원", LEFT, TOP, INK);
        c.right(o.members().size() + "/" + Parties.MAX_MEMBERS, right, TOP, DIM);
        c.image("shop/ui/divider_200", LEFT, 43);
        if (columns == 2) c.image("shop/ui/divider_200", RIGHT, 43);
        int size = MEMBER_ROWS * columns, page = page(o.members(), size, state.members());
        List<Member> rows = rows(o.members(), size, page);
        for (int i = 0; i < rows.size(); i++) {
            Member m = rows.get(i);
            int x = i < MEMBER_ROWS ? LEFT : RIGHT, y = ROW_Y + i % MEMBER_ROWS * MEMBER_STEP;
            c.head(heads.apply(m.id()), x, y);
            c.fitted(m.name(), x + 13, y, PAGE - 55, INK);
            if (m.leader()) c.right("파티장", x + PAGE, y, GOLD);
        }
        pager(c, right, page, pages(o.members(), size), (p, next) -> act.go(p, state.membersPage(next)));
    }

    private static void nearby(BookCanvas c, List<Nearby> near, boolean full, State state, Function<UUID, PlayerHeadObjectContents> heads, Actions act) {
        c.text("가까운 플레이어", RIGHT, TOP, INK);
        c.right(Parties.INVITE_RANGE + "블록", RIGHT + PAGE, TOP, DIM);
        c.image("shop/ui/divider_200", RIGHT, 43);
        if (near.isEmpty()) c.centered("초대할 플레이어가 없습니다", RIGHT, PAGE, 120, DIM);
        int page = page(near, NEAR_ROWS, state.nearby());
        List<Nearby> rows = rows(near, NEAR_ROWS, page);
        for (int i = 0; i < rows.size(); i++) {
            Nearby n = rows.get(i);
            int y = ROW_Y + i * NEAR_STEP;
            c.head(heads.apply(n.id()), RIGHT, y);
            c.fitted(n.name(), RIGHT + 13, y, PAGE - 105, INK);
            c.right(n.distance() + "블록", RIGHT + PAGE - 54, y, DIM);
            if (n.pending()) c.button("off", 46, "초대 중", RIGHT + PAGE - 46, y - 6, DIM, null);
            else if (full) c.button("off", 46, "초대", RIGHT + PAGE - 46, y - 6, DIM, null);
            else c.button("green", 46, "초대", RIGHT + PAGE - 46, y - 6, WHITE, p -> act.invite(p, n));
        }
        c.button("paper", 98, "새로고침", RIGHT, BUTTON_Y, INK, act::refresh);
        pager(c, RIGHT + PAGE, page, pages(near, NEAR_ROWS), (p, next) -> act.go(p, state.nearbyPage(next)));
    }

    static int pages(List<?> all, int size) { return Math.max(1, Math.ceilDiv(all.size(), size)); }

    private static int page(List<?> all, int size, int wanted) { return Math.clamp(wanted, 0, pages(all, size) - 1); }

    private static <T> List<T> rows(List<T> all, int size, int page) {
        return all.subList(page * size, Math.min(all.size(), (page + 1) * size));
    }

    /** "1 / 2" between two arrows, above the bottom buttons with its right end at {@code right}; nothing for a single page. */
    private static void pager(BookCanvas c, int right, int page, int pages, java.util.function.BiConsumer<Player, Integer> go) {
        if (pages < 2) return;
        int y = 243;
        c.centered((page + 1) + " / " + pages, right - 60, 60, y, BODY);
        if (page > 0) {
            c.image("skin/prev", right - 64, y);
            c.click(right - 70, y - 4, 16, 16, p -> go.accept(p, page - 1), null, true);
        }
        if (page + 1 < pages) {
            c.image("skin/next", right - 4, y);
            c.click(right - 10, y - 4, 16, 16, p -> go.accept(p, page + 1), null, true);
        }
    }
}
