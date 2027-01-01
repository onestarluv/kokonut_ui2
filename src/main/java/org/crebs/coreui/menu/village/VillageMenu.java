package org.crebs.coreui.menu.village;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.village.VillageStore.Donation;
import org.crebs.coreui.menu.village.VillageStore.Fund;
import org.crebs.coreui.menu.village.VillageStore.Invite;
import org.crebs.coreui.menu.village.VillageStore.Member;
import org.crebs.coreui.menu.village.VillageStore.Overview;
import org.crebs.coreui.menu.village.VillageStore.Role;
import org.crebs.coreui.menu.village.VillageStore.Tech;
import org.crebs.coreui.menu.village.VillageStore.Village;

import java.text.NumberFormat;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.crebs.coreui.menu.MenuTasks;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Village screens, opened from the main menu's green 마을 tab or {@code /마을}. Data and every change go through
 * Kokonut-Core's village service ({@link VillageBridge}); Core checks permissions again, so the buttons shown here
 * are only a convenience. Views share the book and the tab row (메인 메뉴 red/inactive, 마을 green/active):
 * <ul>
 *   <li>{@link View#NONE}: no village yet: founding (cost, 마을 창설 → name dialog) and received invitations
 *       (수락 / 거절).</li>
 *   <li>{@link View#MAIN}: village card (the icon well opens the icon picker for the 마을장), home, 마을로 이동 /
 *       주민 목록; right page = the notice (마을장·관리자 edit it in a multi-line dialog), 마을 기금, 마을 테크.</li>
 *   <li>{@link View#FUND}: the shared silver and the latest donations; 기부 asks for the amount in a dialog, then once more.</li>
 *   <li>{@link View#TECH}: the techs, buying tech points with the fund and investing them (both ask once more).</li>
 *   <li>{@link View#MEMBERS}: 8 px skin heads with nicknames and roles (마을장, 관리자, then by join date), 초대 for
 *       마을장·관리자; the selected member's details and own introduction (소개 수정 / 탈퇴 on your own row),
 *       관리자 지정·해제 (마을장) and 추방 (마을장: anyone, 관리자: 주민; asks once more).</li>
 *   <li>{@link View#ICON}: a grid of icons, a preview, 취소 / 적용.</li>
 * </ul>
 * Navigation between views reuses the loaded snapshot; after a change the snapshot is loaded again.
 */
public final class VillageMenu {
    static final String ID = "kokonut-village";
    static final int MAX_LEVEL = 10;
    /** Member rows, 18 px apart on 9 px lines (the client's head object lands exactly there). */
    private static final int[] MEMBER_Y = {45, 63, 81, 99, 117, 135, 153, 171, 189, 207, 225};
    /** Invitation rows on the right page of {@link View#NONE} . */
    private static final int[] INVITE_Y = {49, 63, 77, 91, 105, 119};
    /** Notice lines, 12 px apart. */
    private static final int[] NOTICE_Y = {49, 61, 73, 85, 97, 109, 121, 133, 145, 157, 169, 181, 193, 205, 217};
    /** Donation rows, one page. */
    private static final int DONATIONS = 16;
    /** Tech rows, 15 px apart from here. */
    private static final int TECH_Y = 49;
    /** Icon picker: 36 px wells with 32 px icons, 5 per row. */
    private static final int[] ICON_Y = {45, 87, 129, 171};
    private static final int ICON_COLS = 5, ICONS_PER_PAGE = ICON_COLS * 4;
    /** Icon choices: {@code vil} is the hand-drawn village icon, the rest are vanilla item keys (32 px glyphs). */
    static final List<String[]> ICONS = List.of(
            new String[]{"vil", "마을"}, new String[]{"emerald", "에메랄드"}, new String[]{"diamond", "다이아몬드"},
            new String[]{"gold_ingot", "금 주괴"}, new String[]{"iron_ingot", "철 주괴"}, new String[]{"amethyst_shard", "자수정"},
            new String[]{"heart_of_the_sea", "바다의 심장"}, new String[]{"nether_star", "네더의 별"},
            new String[]{"wheat", "밀"}, new String[]{"oak_sapling", "참나무 묘목"}, new String[]{"cherry_sapling", "벚나무 묘목"},
            new String[]{"bamboo", "대나무"}, new String[]{"sweet_berries", "달콤한 열매"}, new String[]{"apple", "사과"},
            new String[]{"golden_apple", "황금 사과"}, new String[]{"bread", "빵"}, new String[]{"cake", "케이크"},
            new String[]{"honeycomb", "벌집 조각"}, new String[]{"cod", "대구"}, new String[]{"nautilus_shell", "앵무조개 껍데기"},
            new String[]{"fishing_rod", "낚싯대"}, new String[]{"iron_pickaxe", "철 곡괭이"}, new String[]{"iron_sword", "철 검"},
            new String[]{"bow", "활"}, new String[]{"trident", "삼지창"}, new String[]{"blaze_rod", "블레이즈 막대"},
            new String[]{"compass", "나침반"}, new String[]{"filled_map", "지도"}, new String[]{"lantern", "랜턴"},
            new String[]{"writable_book", "책과 깃펜"}, new String[]{"feather", "깃털"}, new String[]{"ender_pearl", "엔더 진주"},
            new String[]{"slime_ball", "슬라임 볼"});

    enum View { NONE, MAIN, MEMBERS, ICON, SETTINGS, FUND, TECH }

    /** Actions that need a second click: the first one only turns the button into "정말 …". */
    static final String CLAIM = "claim", UNCLAIM = "unclaim", KICK = "kick", LEAVE = "leave", TRANSFER = "transfer", DISBAND = "disband",
            DONATE = "donate", BUY = "buy", INVEST = "invest";

    /**
     * {@code member}: selected member (MEMBERS) or invitation's village id (NONE); {@code ask}: which action waits for its
     * second click ({@link #CLAIM} …), null when none; {@code icon}: picked on ICON; {@code member} is the tech's code on
     * TECH. {@code amount}: silver to donate or points to buy; {@code request}: one per question, so that clicking its
     * answer twice pays once.
     */
    record State(View view, String member, String ask, String icon, int page, long amount, UUID request) {
        static final State MAIN = new State(View.MAIN, null, null, null, 0);
        static final State NONE = new State(View.NONE, null, null, null, 0);
        static final State SETTINGS = new State(View.SETTINGS, null, null, null, 0);
        static final State FUND = new State(View.FUND, null, null, null, 0);

        State(View view, String member, String ask, String icon, int page) { this(view, member, ask, icon, page, 1, null); }

        static State donation(long amount) { return new State(View.FUND, null, DONATE, null, 0, amount, UUID.randomUUID()); }
        static State tech(String code, long count) { return new State(View.TECH, code, null, null, 0, count, null); }

        static State members(String member) { return new State(View.MEMBERS, member, null, null, 0); }
        static State icon(String picked) { return new State(View.ICON, null, null, picked, 0); }
        static State invite(long village) { return new State(View.NONE, Long.toString(village), null, null, 0); }
        State page(int p) { return new State(view, null, null, icon, p); }
        State asking(String what) { return new State(view, member, what, icon, page, amount, UUID.randomUUID()); }
        boolean asks(String what) { return what.equals(ask); }
    }

    /** A change's outcome from Core; {@code message} is shown to the player either way. */
    record Reply(boolean ok, String message) { }

    /** Where the data comes from and where changes go (Kokonut-Core through {@link VillageBridge}). */
    interface Backend {
        /** {@code done} gets null when loading failed. */
        void load(Player p, Consumer<Overview> done);
        void create(Player p, String name, Consumer<Reply> done);
        void invite(Player p, String target, Consumer<Reply> done);
        void accept(Player p, long village, Consumer<Reply> done);
        void decline(Player p, long village, Consumer<Reply> done);
        void leave(Player p, Consumer<Reply> done);
        void kick(Player p, UUID target, Consumer<Reply> done);
        void setRole(Player p, UUID target, Role role, Consumer<Reply> done);
        void setIcon(Player p, String icon, Consumer<Reply> done);
        void setNotice(Player p, String text, Consumer<Reply> done);
        void setIntro(Player p, String text, Consumer<Reply> done);
        void home(Player p, Consumer<Reply> done);
        /** Buys the chunk the player stands in (마을장·관리자). */
        void claimChunk(Player p, Consumer<Reply> done);
        void unclaimChunk(Player p, Consumer<Reply> done);
        void setHome(Player p, Consumer<Reply> done);
        void transfer(Player p, UUID target, Consumer<Reply> done);
        void disband(Player p, Consumer<Reply> done);
        void donate(Player p, UUID request, long amount, Consumer<Reply> done);
        void buyPoints(Player p, UUID request, int count, long price, Consumer<Reply> done);
        void invest(Player p, Tech tech, Consumer<Reply> done);
        /** Territory border particles on/off; true when now on. */
        boolean toggleTerritoryView(Player p);
    }

    /** What the buttons do; {@link #build} only draws. */
    interface Actions {
        void go(Player p, State next);
        void mainMenu(Player p);
        void party(Player p);
        void create(Player p);
        void accept(Player p, Invite i);
        void decline(Player p, Invite i);
        void invite(Player p);
        void leave(Player p);
        void home(Player p);
        void claimChunk(Player p);
        void unclaimChunk(Player p);
        void setHome(Player p);
        void territoryView(Player p);
        void transfer(Player p, Member m);
        void disband(Player p);
        void askDonation(Player p);
        void donate(Player p, State asked);
        void buyPoints(Player p, State asked, long price);
        void invest(Player p, State asked, Tech tech);
        void editNotice(Player p, Village v);
        void editIntro(Player p, Member m);
        void toggleOfficer(Player p, Member m);
        void kick(Player p, Member m);
        void setIcon(Player p, String key);
        void tell(Player p, String message);
        void close(Player p);
    }

    private VillageMenu() {
    }

    /**
     * Starts loading and opens the screen when the data arrives. False while the glyphs are not loaded (pack still
     * generating or an older pack on the server) or Kokonut-Core has no village service.
     */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.TWO) || !g.containsKey("menu/icon/vil_32") || !g.containsKey("menu/ui/well_selected")
                || !g.containsKey("dex/ui/btn_paper_98") || !g.containsKey("dex/ui/btn_paper_52")) return false;
        Backend backend = backend(coreUi);
        if (backend == null) return false;
        player.playSound(player, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.BLOCKS, 0.6f, 1.2f);
        reload(coreUi, backend, player, null);
        return true;
    }

    private static Backend backend(CoreUi coreUi) {
        if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) return null;
        try {
            return VillageBridge.find(coreUi.getServer());
        } catch (LinkageError olderCore) {
            return null;
        }
    }

    /** Loads the snapshot again, then shows {@code next} (null: the village's main page, or NONE without a village). */
    private static void reload(CoreUi coreUi, Backend backend, Player player, State next) {
        backend.load(player, overview -> {
            if (!player.isOnline()) return;
            if (overview == null) { Messages.send(player, "마을 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주십시오."); return; }
            State state = next;
            if (overview.village() == null) state = state != null && state.view() == View.NONE ? state : State.NONE;
            else if (state == null || state.view() == View.NONE) state = State.MAIN;
            show(coreUi, backend, player, overview, state);
        });
    }

    private static void show(CoreUi coreUi, Backend backend, Player player, Overview overview, State state) {
        if (!player.isOnline()) return;
        UUID viewer = player.getUniqueId();
        // A change's result: message, then fresh data on {@code next}.
        java.util.function.BiFunction<Player, State, Consumer<Reply>> after = (p, next) -> reply -> {
            feedback(p, reply.message(), reply.ok());
            reload(coreUi, backend, p, next);
        };
        coreUi.open(player, build(coreUi.getGlyphs().all(), overview, viewer, state, new Actions() {
            public void go(Player p, State next) { show(coreUi, backend, p, overview, next); }
            public void mainMenu(Player p) {
                org.crebs.coreui.menu.kokonut.MainMenu.openMain(coreUi, p);
            }
            public void party(Player p) { org.crebs.coreui.menu.kokonut.MainMenu.openParty(coreUi, p); }
            public void create(Player p) { askName(coreUi, backend, p, overview); }
            public void accept(Player p, Invite i) { backend.accept(p, i.villageId(), after.apply(p, State.MAIN)); }
            public void decline(Player p, Invite i) { backend.decline(p, i.villageId(), after.apply(p, State.NONE)); }
            public void invite(Player p) { askInvite(coreUi, backend, p, overview); }
            public void leave(Player p) { backend.leave(p, after.apply(p, State.NONE)); }
            public void claimChunk(Player p) { backend.claimChunk(p, after.apply(p, State.MAIN)); }
            public void unclaimChunk(Player p) { backend.unclaimChunk(p, after.apply(p, State.SETTINGS)); }
            public void setHome(Player p) { backend.setHome(p, after.apply(p, State.SETTINGS)); }
            public void territoryView(Player p) {
                coreUi.close(p);
                feedback(p, backend.toggleTerritoryView(p) ? "영토 보기를 켰습니다. 다시 누르거나 /마을 영토 보기 로 꺼요." : "영토 보기를 껐습니다.", true);
            }
            public void transfer(Player p, Member m) { backend.transfer(p, m.id(), after.apply(p, State.members(m.id().toString()))); }
            public void disband(Player p) { backend.disband(p, after.apply(p, State.NONE)); }
            public void askDonation(Player p) { askAmount(coreUi, backend, p, overview); }
            public void donate(Player p, State asked) { backend.donate(p, asked.request(), asked.amount(), after.apply(p, State.FUND)); }
            public void buyPoints(Player p, State asked, long price) {
                backend.buyPoints(p, asked.request(), (int) asked.amount(), price, after.apply(p, State.tech(asked.member(), 1)));
            }
            public void invest(Player p, State asked, Tech tech) { backend.invest(p, tech, after.apply(p, State.tech(tech.code(), asked.amount()))); }
            public void home(Player p) {
                coreUi.close(p);
                backend.home(p, reply -> feedback(p, reply.message(), reply.ok()));
            }
            public void editNotice(Player p, Village v) { askNotice(coreUi, backend, p, overview, v); }
            public void editIntro(Player p, Member m) { askIntro(coreUi, backend, p, overview, m); }
            public void toggleOfficer(Player p, Member m) {
                backend.setRole(p, m.id(), m.role() == Role.OFFICER ? Role.MEMBER : Role.OFFICER, after.apply(p, State.members(m.id().toString())));
            }
            public void kick(Player p, Member m) { backend.kick(p, m.id(), after.apply(p, State.members(null))); }
            public void setIcon(Player p, String key) { backend.setIcon(p, key, after.apply(p, State.MAIN)); }
            public void tell(Player p, String message) { feedback(p, message, false); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    private static void feedback(Player p, String message, boolean good) {
        if (!p.isOnline()) return;
        Messages.send(p, message);
        if (good) p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
        else p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 0.8f);
    }

    // ---- input dialogs ----

    /** One text dialog: 저장/취소; {@code save} gets the stripped text, {@code cancel} reopens the screen. */
    private static void ask(CoreUi coreUi, Player player, String title, String body, String key, String label, String initial,
                            int maxLength, int[] lines, String saveLabel, Consumer<String> save, Runnable cancel) {
        coreUi.removeSession(player);
        var once = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
        ActionButton ok = ActionButton.builder(Component.text(saveLabel)).width(100)
                .action(DialogAction.customClick((response, audience) -> MenuTasks.onMain(coreUi,
                        () -> save.accept(Objects.requireNonNullElse(response.getText(key), "").strip())), once)).build();
        ActionButton no = ActionButton.builder(Component.text("취소")).width(100)
                .action(DialogAction.customClick((response, audience) -> MenuTasks.onMain(coreUi, cancel), once)).build();
        var input = DialogInput.text(key, Component.text(label)).initial(initial).maxLength(maxLength).width(300);
        if (lines != null) input.multiline(TextDialogInput.MultilineOptions.create(lines[0], lines[1]));
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                        .body(body == null ? List.of() : List.of(DialogBody.plainMessage(Component.text(body), 260)))
                        .inputs(List.of(input.build()))
                        .build())
                .type(DialogType.confirmation(ok, no))));
    }

    private static void askName(CoreUi coreUi, Backend backend, Player player, Overview o) {
        ask(coreUi, player, "마을 창설", money(o.createCost()) + " 실버 · 한글·영문·숫자 2~12자",
                "name", "마을 이름", "", 12, null, "창설", name -> {
                    if (name.isEmpty()) { show(coreUi, backend, player, o, State.NONE); return; }
                    backend.create(player, name, reply -> {
                        feedback(player, reply.message(), reply.ok());
                        reload(coreUi, backend, player, reply.ok() ? State.MAIN : State.NONE);
                    });
                }, () -> show(coreUi, backend, player, o, State.NONE));
    }

    private static void askInvite(CoreUi coreUi, Backend backend, Player player, Overview o) {
        ask(coreUi, player, "주민 초대", "초대는 3일 동안 유효합니다.",
                "target", "닉네임", "", 32, null, "초대", target -> {
                    if (target.isEmpty()) { show(coreUi, backend, player, o, State.members(null)); return; }
                    backend.invite(player, target, reply -> {
                        feedback(player, reply.message(), reply.ok());
                        reload(coreUi, backend, player, State.members(null));
                    });
                }, () -> show(coreUi, backend, player, o, State.members(null)));
    }

    /** The silver to donate; the fund screen then asks once more with the amount written out. */
    private static void askAmount(CoreUi coreUi, Backend backend, Player player, Overview o) {
        ask(coreUi, player, "마을 기금 기부", money(o.fund().minDonation()) + " 실버 이상",
                "amount", "실버", "", 15, null, "다음", text -> {
                    long amount = amount(text);
                    if (!text.isEmpty() && amount < o.fund().minDonation())
                        feedback(player, amount < 0 ? "금액은 숫자로 입력하십시오." : "기부는 " + money(o.fund().minDonation()) + " 실버부터 할 수 있습니다.", false);
                    show(coreUi, backend, player, o, amount < o.fund().minDonation() ? State.FUND : State.donation(amount));
                }, () -> show(coreUi, backend, player, o, State.FUND));
    }

    /** "12,000" and "12000" alike; -1 when it is not a whole number. */
    static long amount(String text) {
        String digits = text.replace(",", "").strip();
        return digits.matches("[0-9]{1,15}") ? Long.parseLong(digits) : -1;
    }

    /** Multi-line notice editor (Paper dialog); 저장 stores it and reopens the village screen. */
    private static void askNotice(CoreUi coreUi, Backend backend, Player player, Overview o, Village v) {
        ask(coreUi, player, "마을 공지 수정", null,
                "notice", "공지", v.notice(), 400, new int[]{12, 140}, "저장", text -> backend.setNotice(player, text, reply -> {
                    feedback(player, reply.message(), reply.ok());
                    reload(coreUi, backend, player, State.MAIN);
                }), () -> show(coreUi, backend, player, o, State.MAIN));
    }

    /** Multi-line introduction editor for the viewer's own member row. */
    private static void askIntro(CoreUi coreUi, Backend backend, Player player, Overview o, Member m) {
        State back = State.members(m.id().toString());
        ask(coreUi, player, "내 소개 수정", null,
                "intro", "소개", m.intro(), 200, new int[]{6, 90}, "저장", text -> backend.setIntro(player, text, reply -> {
                    feedback(player, reply.message(), reply.ok());
                    reload(coreUi, backend, player, back);
                }), () -> show(coreUi, backend, player, o, back));
    }

    private static String money(long amount) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(amount);
    }

    // ---- drawing ----

    /** One frame; pure apart from the callbacks, so offline checks and the preview tool can build it. */
    static CoreMenu build(Map<String, Glyph> g, Overview o, UUID viewer, State state, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, "마을");
        c.chrome(act::close, org.crebs.coreui.menu.kokonut.MainMenu.tabs(org.crebs.coreui.menu.kokonut.MainMenu.Screen.VILLAGE, act::mainMenu, null, act::party));
        Village v = o.village();
        if (v == null) {
            none(c, o, state, act);
            return c.build();
        }
        Member me = v.member(viewer);
        Role role = me == null ? Role.MEMBER : me.role();
        switch (state.view()) {
            case NONE, MAIN -> main(c, o, v, role, state, act);
            case FUND, TECH -> {
                if (o.fund() == null) main(c, o, v, role, State.MAIN, act);
                else if (state.view() == View.FUND) fund(c, v, o.fund(), state, act);
                else tech(c, o.fund(), state, act);
            }
            case MEMBERS -> members(c, v, viewer, role, state, act);
            case ICON -> icons(c, v, state, act);
            case SETTINGS -> {
                if (role.manages()) settings(c, v, role, state, act);
                else main(c, o, v, role, State.MAIN, act);
            }
        }
        return c.build();
    }

    /** Village icon at 32 px inside a 36 px well at ({@code wellX}, {@code wellY}): the hand-drawn village icon or a
     * vanilla item's {@code village/icon/<key>} glyph (any y); the 16 px item icon if the 32 px one is missing. */
    private static void icon(BookCanvas c, String key, int wellX, int wellY) {
        if ("vil".equals(key)) c.image("menu/icon/vil_32", wellX + 2, wellY + 2);
        else if (c.g.containsKey("village/icon/" + key)) c.image("village/icon/" + key, wellX + 2, wellY + 2);
        else c.item(key, wellX + 10, wellY + 13);
    }

    private static String iconName(String key) {
        return ICONS.stream().filter(i -> i[0].equals(key)).map(i -> i[1]).findFirst().orElse(key);
    }

    /** No village: founding on the left, received invitations on the right. */
    private static void none(BookCanvas c, Overview o, State state, Actions act) {
        c.text("마을", LEFT, TOP, INK);
        c.image("menu/ui/well", LEFT, 43);
        icon(c, "vil", LEFT, 43);
        c.fitted("아직 마을이 없습니다", LEFT + 44, 49, PAGE - 44, INK);
        c.image("shop/ui/divider_200", LEFT, 85);
        String[][] rows = {{"창설 비용", money(o.createCost()) + " 실버"}, {"최대 인원", o.startMembers() + "명"},
                {"마을 레벨", "1 ~ " + MAX_LEVEL + "레벨"}, {"초대 유효", "3일"}};
        for (int i = 0; i < rows.length; i++) {
            c.text(rows[i][0], LEFT, 91 + i * 12, DIM);
            c.right(rows[i][1], LEFT + PAGE, 91 + i * 12, INK);
        }
        c.button("green", 98, "마을 창설", LEFT, BUTTON_Y, WHITE, act::create, "지금 서 있는 곳이 마을 홈과 첫 영토가 됩니다");

        // Right page: invitations.
        List<Invite> invites = o.invites();
        c.text("받은 초대", RIGHT, TOP, INK);
        c.right(invites.size() + "개", RIGHT + PAGE, TOP, DIM);
        c.image("shop/ui/divider_200", RIGHT, 43);
        if (invites.isEmpty()) {
            c.centered("받은 초대가 없습니다", RIGHT, PAGE, 120, DIM);
            return;
        }
        Invite picked = invites.stream().filter(i -> Long.toString(i.villageId()).equals(state.member())).findFirst().orElse(invites.getFirst());
        for (int i = 0; i < invites.size() && i < INVITE_Y.length; i++) {
            Invite inv = invites.get(i);
            int y = INVITE_Y[i];
            boolean selected = inv == picked;
            if (selected) c.image("skin/row_206_14", RIGHT - 6, y - 3);
            c.fitted(inv.name(), RIGHT, y, PAGE - 50, INK);
            c.right(inv.level() + "레벨", RIGHT + PAGE, y, DIM);
            c.click(RIGHT, y - 3, PAGE, 14, p -> act.go(p, State.invite(inv.villageId())), null);
        }
        c.image("menu/ui/well", RIGHT, 159);
        icon(c, picked.icon(), RIGHT, 159);
        c.fitted(picked.name(), RIGHT + 44, 162, PAGE - 44, INK);
        c.fitted("주민 " + picked.members() + "/" + picked.maxMembers() + "명", RIGHT + 44, 174, PAGE - 44, DIM);
        c.fitted(picked.inviter() + "님의 초대 · " + picked.at(), RIGHT, 203, PAGE, BODY);
        boolean full = picked.members() >= picked.maxMembers();
        c.button("paper", 98, "거절", RIGHT, BUTTON_Y, INK, p -> act.decline(p, picked));
        if (full) c.button("off", 98, "수락", RIGHT + PAGE - 98, BUTTON_Y, DIM, null, "인원이 가득 차서 들어갈 수 없습니다");
        else c.button("green", 98, "수락", RIGHT + PAGE - 98, BUTTON_Y, WHITE, p -> act.accept(p, picked));
    }

    private static void main(BookCanvas c, Overview o, Village v, Role role, State state, Actions act) {
        Member leader = v.owner();
        boolean owner = role == Role.OWNER;
        c.fitted(v.name(), LEFT, TOP, PAGE - 50, INK);
        c.right(v.level() + "레벨", LEFT + PAGE, TOP, GREEN);
        c.image("menu/ui/well", LEFT, 43);
        icon(c, v.icon(), LEFT, 43);
        if (owner) c.click(LEFT, 43, 36, 36, p -> act.go(p, State.icon(v.icon())), HoverEvent.showText(Component.text("마을 아이콘 바꾸기")));
        c.fitted("마을장 " + (leader == null ? "-" : leader.name()), LEFT + 44, 46, PAGE - 44, INK);
        c.fitted("주민 " + v.members().size() + "/" + v.maxMembers() + "명 · 영토 " + v.chunks() + "청크", LEFT + 44, 58, PAGE - 44, DIM);
        c.bar(LEFT + 44, 71, v.nextLevel() < 0 ? 1 : (double) (v.experience() - v.levelStart()) / (v.nextLevel() - v.levelStart()));

        c.image("shop/ui/divider_200", LEFT, 85);
        c.text("마을 홈", LEFT, 91, DIM);
        c.fitted(v.home(), LEFT, 103, PAGE, INK);
        c.text("창설일", LEFT, 117, DIM);
        c.right(v.founded(), LEFT + PAGE, 117, INK);
        c.text("내 역할", LEFT, 129, DIM);
        c.right(role.label, LEFT + PAGE, 129, role == Role.MEMBER ? INK : GREEN);
        // Territory: size, next price and, for the 마을장, buying the chunk they stand in.
        c.text("영토", LEFT, 141, DIM);
        c.right(v.chunks() + " / " + v.maxChunks() + "청크", LEFT + PAGE, 141, INK);
        c.text("다음 청크", LEFT, 153, DIM);
        String next = v.nextChunkCost() < 0 ? "더 넓힐 수 없음" : v.nextChunkCost() == 0 ? "무료" : money(v.nextChunkCost()) + " 실버";
        c.right(next, LEFT + PAGE, 153, v.nextChunkCost() == 0 ? GREEN : INK);
        c.text("경험치", LEFT, 165, DIM);
        c.right(experience(v), LEFT + PAGE, 165, INK);
        // Row above the bottom buttons: 관리자+ buy the chunk they stand in and open the settings; others see borders.
        if (role.manages()) {
            if (v.nextChunkCost() < 0) c.button("off", 98, "이 청크 구매", LEFT, 232, DIM, null, "영토가 최대입니다");
            else if (state.asks(CLAIM)) c.button("green", 98, "정말 구매", LEFT, 232, WHITE, act::claimChunk, "지금 서 있는 청크를 마을 기금 " + next + "로 사요");
            else c.button("paper", 98, "이 청크 구매", LEFT, 232, INK, p -> act.go(p, State.MAIN.asking(CLAIM)),
                    "지금 서 있는 청크를 마을 기금으로 사요 · 기존 영토와 맞닿아야 합니다");
            c.button("paper", 98, "마을 설정", LEFT + 102, 232, INK, p -> act.go(p, State.SETTINGS), "영토·홈·아이콘·공지·초대");
        } else {
            c.button("paper", 98, "영토 보기", LEFT, 232, INK, act::territoryView, "주변 영토 경계를 파티클로 보여 줍니다");
        }
        if ("-".equals(v.home())) c.button("off", 98, "마을로 이동", LEFT, BUTTON_Y, DIM, null, "마을 홈이 아직 없습니다");
        else c.button("paper", 98, "마을로 이동", LEFT, BUTTON_Y, INK, act::home);
        c.button("paper", 98, "주민 목록", LEFT + 102, BUTTON_Y, INK, p -> act.go(p, State.members(null)));

        // Right page: the notice.
        c.text("마을 공지", RIGHT, TOP, INK);
        if (!v.notice().isEmpty()) c.right(v.noticeBy() + " · " + v.noticeAt(), RIGHT + PAGE, TOP, DIM);
        c.image("shop/ui/divider_200", RIGHT, 43);
        if (v.notice().isEmpty()) {
            c.centered("아직 공지가 없습니다", RIGHT, PAGE, 120, DIM);
        } else {
            List<String> lines = c.wrap(v.notice(), PAGE);
            for (int i = 0; i < lines.size() && i < NOTICE_Y.length; i++) {
                boolean last = i == NOTICE_Y.length - 1 && lines.size() > NOTICE_Y.length;
                c.text(last ? lines.get(i) + " …" : lines.get(i), RIGHT, NOTICE_Y[i], BODY);
            }
        }
        if (role.manages()) c.button("paper", 98, "공지 수정", RIGHT + 102, 232, INK, p -> act.editNotice(p, v));
        if (o.fund() == null) {
            c.button("off", 98, "마을 기금", RIGHT, BUTTON_Y, DIM, null, "불러오지 못했습니다");
            c.button("off", 98, "마을 테크", RIGHT + 102, BUTTON_Y, DIM, null, "불러오지 못했습니다");
            return;
        }
        c.button("paper", 98, "마을 기금", RIGHT, BUTTON_Y, INK, p -> act.go(p, State.FUND));
        c.button("paper", 98, "마을 테크", RIGHT + 102, BUTTON_Y, INK, p -> act.go(p, State.tech(null, 1)));
    }

    /** "2,345 / 2,850", or the plain total at the last level. */
    private static String experience(Village v) {
        return money(v.experience()) + (v.nextLevel() < 0 ? "" : " / " + money(v.nextLevel()));
    }

    /** "8 / 10 TP": bought so far of what this village level allows. */
    private static String purchased(Fund f) {
        return money(f.purchased()) + (f.cap() < 0 ? "" : " / " + money(f.cap())) + " TP";
    }

    private static void rows(BookCanvas c, int y, List<String[]> rows) {
        for (String[] row : rows) {
            c.text(row[0], LEFT, y, DIM);
            c.right(row[1], LEFT + PAGE, y, INK);
            y += 12;
        }
    }

    private static void fund(BookCanvas c, Village v, Fund f, State state, Actions act) {
        c.text("마을 기금", LEFT, TOP, INK);
        c.right(v.level() + "레벨", LEFT + PAGE, TOP, GREEN);
        c.image("shop/ui/divider_200", LEFT, 43);
        var rows = new java.util.ArrayList<>(List.of(new String[]{"잔액", money(f.balance()) + " 실버"}, new String[]{"경험치", experience(v)},
                new String[]{"보유 TP", money(f.points()) + " TP"}, new String[]{"누적 구매", purchased(f)}));
        if (v.nextLevel() < 0) rows.add(new String[]{"교환 가능 경험치", money(f.exchangeable())});
        rows(c, 49, rows);
        if (state.asks(DONATE)) {
            c.text("기부할 금액", LEFT, 217, DIM);
            c.right(money(state.amount()) + " 실버", LEFT + PAGE, 217, GOLD);
            c.button("green", 98, "정말 기부", LEFT, 232, WHITE, p -> act.donate(p, state));
            c.button("paper", 98, "취소", LEFT + 102, 232, INK, p -> act.go(p, State.FUND));
        } else c.button("green", 98, "기부", LEFT, 232, WHITE, act::askDonation);
        c.button("paper", 98, "돌아가기", LEFT, BUTTON_Y, INK, p -> act.go(p, State.MAIN));
        c.button("paper", 98, "마을 테크", LEFT + 102, BUTTON_Y, INK, p -> act.go(p, State.tech(null, 1)));

        // Right page: the latest donations.
        c.text("최근 기부", RIGHT, TOP, INK);
        c.image("shop/ui/divider_200", RIGHT, 43);
        List<Donation> all = f.donations();
        if (all.isEmpty()) c.centered("아직 기부가 없습니다", RIGHT, PAGE, 120, DIM);
        int pages = Math.max(1, Math.ceilDiv(all.size(), DONATIONS)), page = Math.clamp(state.page(), 0, pages - 1);
        for (int i = 0; i < DONATIONS && page * DONATIONS + i < all.size(); i++) {
            Donation d = all.get(page * DONATIONS + i);
            int y = 49 + i * 12;
            c.fitted(d.name(), RIGHT, y, 70, INK);
            c.right(money(d.amount()), RIGHT + 142, y, INK);
            c.right(d.at(), RIGHT + PAGE, y, DIM);
        }
        if (pages > 1) {
            c.button("paper", 20, "<", RIGHT + 132, BUTTON_Y, INK, page > 0 ? p -> act.go(p, State.FUND.page(page - 1)) : null);
            c.centered((page + 1) + "/" + pages, RIGHT + 152, 28, BUTTON_Y + 6, INK);
            c.button("paper", 20, ">", RIGHT + 180, BUTTON_Y, INK, page + 1 < pages ? p -> act.go(p, State.FUND.page(page + 1)) : null);
        }
    }

    private static void tech(BookCanvas c, Fund f, State state, Actions act) {
        Tech picked = f.techs().stream().filter(t -> t.code().equals(state.member())).findFirst().orElse(f.techs().getFirst());
        c.text("마을 테크", LEFT, TOP, INK);
        c.right("보유 " + money(f.points()) + " TP", LEFT + PAGE, TOP, GREEN);
        for (int i = 0; i < f.techs().size(); i++) {
            Tech t = f.techs().get(i);
            int y = TECH_Y + i * 15;
            if (t == picked) c.image("skin/row_206_14", LEFT - 6, y - 3);
            c.text(t.name(), LEFT, y, t.open() ? INK : DIM);
            for (int n = 0; n < t.max(); n++) c.image(n < t.level() ? "dex/ui/pip_on" : "dex/ui/pip_off", LEFT + 90 + n * 8, y + 1);
            c.right(t.level() + " / " + t.max(), LEFT + PAGE, y, t.level() == t.max() ? GREEN : DIM);
            c.click(LEFT, y - 3, PAGE, 14, p -> act.go(p, State.tech(t.code(), state.amount())), null);
        }

        // Tech points: what the fund can buy.
        long buyable = f.buyable(), count = Math.clamp(state.amount(), 1, Math.max(1, buyable));
        c.image("shop/ui/divider_200", LEFT, 169);
        rows(c, 175, List.of(new String[]{"마을 기금", money(f.balance()) + " 실버"}, new String[]{"1 TP 가격", f.price() <= 0 ? "-" : money(f.price()) + " 실버"},
                new String[]{"누적 구매", purchased(f)}));
        if (f.buys()) {
            c.text("합계", LEFT, 211, DIM);
            c.right(f.price() <= 0 ? "-" : money(f.price() * count) + " 실버", LEFT + PAGE, 211, buyable < 1 ? RED : INK);
            Consumer<Player> less = count > 1 ? p -> act.go(p, State.tech(picked.code(), count - 1)) : null;
            Consumer<Player> more = count < buyable ? p -> act.go(p, State.tech(picked.code(), count + 1)) : null;
            c.button("paper", 20, "-", LEFT, 232, INK, less);
            c.centered(count + " TP", LEFT + 20, 58, 238, INK);
            c.button("paper", 20, "+", LEFT + 78, 232, INK, more);
            if (buyable < 1) c.button("off", 98, "TP 구매", LEFT + 102, 232, DIM, null,
                    f.price() <= 0 ? "지금은 살 수 없습니다" : f.cap() >= 0 && f.purchased() >= f.cap() ? "이 레벨에서 살 수 있는 TP를 모두 샀습니다" : "마을 기금이 부족합니다");
            else if (state.asks(BUY)) c.button("green", 98, "정말 구매", LEFT + 102, 232, WHITE,
                    p -> act.buyPoints(p, state, f.price()));
            else c.button("paper", 98, "TP 구매", LEFT + 102, 232, INK, p -> act.go(p, State.tech(picked.code(), count).asking(BUY)));
        }
        c.button("paper", 98, "돌아가기", LEFT, BUTTON_Y, INK, p -> act.go(p, State.MAIN));
        c.button("paper", 98, "마을 기금", LEFT + 102, BUTTON_Y, INK, p -> act.go(p, State.FUND));

        // Right page: the selected tech.
        c.text(picked.name(), RIGHT, TOP, INK);
        c.right(picked.level() + " / " + picked.max(), RIGHT + PAGE, TOP, picked.level() == picked.max() ? GREEN : DIM);
        c.image("shop/ui/divider_200", RIGHT, 43);
        if (!picked.open()) {
            c.centered("준비 중", RIGHT, PAGE, 120, DIM);
            return;
        }
        c.text(picked.effect(), RIGHT, 49, INK);
        c.text("현재", RIGHT, 67, DIM);
        c.right(picked.now().isEmpty() ? "-" : picked.now(), RIGHT + PAGE, 67, INK);
        if (picked.level() < picked.max()) {
            c.text("다음 레벨", RIGHT, 79, DIM);
            c.right(picked.next(), RIGHT + PAGE, 79, GREEN);
            c.text("필요 TP", RIGHT, 91, DIM);
            c.right(picked.cost() + " TP", RIGHT + PAGE, 91, f.points() < picked.cost() ? RED : INK);
        }
        if (!f.invests()) return;
        int x = RIGHT + PAGE - 98;
        if (picked.level() >= picked.max()) c.button("off", 98, "최대 레벨", x, BUTTON_Y, DIM, null);
        else if (f.points() < picked.cost()) c.button("off", 98, "투자", x, BUTTON_Y, DIM, null, "테크 포인트가 부족합니다");
        else if (state.asks(INVEST)) c.button("green", 98, "정말 투자", x, BUTTON_Y, WHITE, p -> act.invest(p, state, picked), picked.cost() + " TP 사용");
        else c.button("paper", 98, "투자", x, BUTTON_Y, INK, p -> act.go(p, State.tech(picked.code(), count).asking(INVEST)), picked.cost() + " TP 사용");
    }

    private static void members(BookCanvas c, Village v, UUID viewer, Role role, State state, Actions act) {
        List<Member> members = v.members();
        int pages = Math.max(1, (members.size() + MEMBER_Y.length - 1) / MEMBER_Y.length);
        int page = Math.clamp(state.page(), 0, pages - 1);
        List<Member> rows = members.subList(Math.min(members.size(), page * MEMBER_Y.length),
                Math.min(members.size(), (page + 1) * MEMBER_Y.length));
        Member selected = members.stream().filter(m -> m.id().toString().equals(state.member())).findFirst()
                .orElse(rows.isEmpty() ? null : rows.getFirst());

        c.text("주민 목록", LEFT, TOP, INK);
        c.right(members.size() + "/" + v.maxMembers() + "명", LEFT + PAGE, TOP, DIM);
        for (int i = 0; i < rows.size(); i++) {
            Member m = rows.get(i);
            int y = MEMBER_Y[i];
            boolean picked = selected != null && selected.id().equals(m.id());
            if (picked) c.image("skin/row_206_14", LEFT - 6, y - 3);
            c.head(head(m), LEFT, y);
            c.fitted(m.name(), LEFT + 11, y, PAGE - 70, INK);
            c.right(m.role().label, LEFT + PAGE, y, m.role() == Role.MEMBER ? DIM : GREEN);
            c.click(LEFT, y - 4, PAGE, 17, p -> act.go(p, State.members(m.id().toString())), null);
        }
        c.button("paper", 52, "돌아가기", LEFT, BUTTON_Y, INK, p -> act.go(p, State.MAIN));
        if (role.manages()) {
            if (members.size() < v.maxMembers()) c.button("paper", 52, "초대", LEFT + 56, BUTTON_Y, INK, act::invite);
            else c.button("paper", 52, "가득 참", LEFT + 56, BUTTON_Y, DIM, null, "마을 인원이 가득 찼습니다");
        }
        if (pages > 1) {
            c.button("paper", 20, "<", LEFT + 132, BUTTON_Y, INK, page > 0 ? p -> act.go(p, state.page(page - 1)) : null);
            c.centered((page + 1) + "/" + pages, LEFT + 152, 28, BUTTON_Y + 6, INK);
            c.button("paper", 20, ">", LEFT + 180, BUTTON_Y, INK, page + 1 < pages ? p -> act.go(p, state.page(page + 1)) : null);
        }

        // Right page: the selected member.
        if (selected == null) return;
        Member m = selected;
        c.head(head(m), RIGHT, 36);
        c.fitted(m.name(), RIGHT + 11, 36, PAGE - 70, INK);
        c.right(m.role().label, RIGHT + PAGE, 36, m.role() == Role.MEMBER ? DIM : GREEN);
        c.image("shop/ui/divider_200", RIGHT, 50);
        String[][] info = {{"역할", m.role().label}, {"가입일", m.joined()}, {"최근 접속", m.lastSeen()}};
        for (int i = 0; i < info.length; i++) {
            c.text(info[i][0], RIGHT, 57 + i * 12, DIM);
            c.right(info[i][1], RIGHT + PAGE, 57 + i * 12, INK);
        }
        // The member's own introduction (wrapped).
        c.image("shop/ui/divider_200", RIGHT, 96);
        boolean self = m.id().equals(viewer);
        c.text("소개", RIGHT, 102, DIM);
        if (m.intro().isEmpty()) c.text("아직 소개글이 없습니다", RIGHT, 115, DIM);
        else {
            List<String> lines = c.wrap(m.intro(), PAGE);
            int[] ys = {115, 127, 139, 151, 163, 175, 187, 199, 211};
            for (int i = 0; i < lines.size() && i < ys.length; i++)
                c.text(i == ys.length - 1 && lines.size() > ys.length ? lines.get(i) + " …" : lines.get(i), RIGHT, ys[i], BODY);
        }

        // Buttons: your own row edits your introduction (and leaves); 마을장/관리자 manage the others.
        int bx = RIGHT + PAGE - 98;
        boolean canKick = !self && (role == Role.OWNER ? m.role() != Role.OWNER : role == Role.OFFICER && m.role() == Role.MEMBER);
        if (self) {
            c.button("paper", 98, "소개 수정", RIGHT, BUTTON_Y, INK, p -> act.editIntro(p, m));
            if (role == Role.OWNER) c.button("off", 98, "탈퇴 불가", bx, BUTTON_Y, DIM, null, "마을장은 위임하거나 해산해야 합니다");
            else if (state.asks(LEAVE)) c.button("paper", 98, "정말 탈퇴", bx, BUTTON_Y, RED, act::leave, "한 번 더 누르면 마을에서 나갑니다");
            else c.button("paper", 98, "마을 탈퇴", bx, BUTTON_Y, RED, p -> act.go(p, State.members(m.id().toString()).asking(LEAVE)));
            return;
        }
        if (role == Role.OWNER) {
            if (m.role() == Role.MEMBER) c.button("green", 98, "관리자 지정", RIGHT, BUTTON_Y, WHITE, p -> act.toggleOfficer(p, m),
                    "초대·주민 추방·공지·영토를 맡겨요");
            else c.button("paper", 98, "관리자 해제", RIGHT, BUTTON_Y, INK, p -> act.toggleOfficer(p, m));
            if (state.asks(TRANSFER)) c.button("green", 98, "정말 위임", RIGHT, 232, WHITE, p -> act.transfer(p, m),
                    m.name() + "님이 마을장이 되고, 나는 관리자가 됩니다");
            else c.button("paper", 98, "마을장 위임", RIGHT, 232, INK, p -> act.go(p, State.members(m.id().toString()).asking(TRANSFER)));
        }
        if (canKick) {
            if (state.asks(KICK)) c.button("paper", 98, "정말 추방", bx, BUTTON_Y, RED, p -> act.kick(p, m), "한 번 더 누르면 " + m.name() + "님을 추방합니다");
            else c.button("paper", 98, "추방", bx, BUTTON_Y, RED, p -> act.go(p, State.members(m.id().toString()).asking(KICK)));
        }
    }

    /**
     * 마을 설정 (마을장·관리자): left = everyday management, right = 마을장 only. Buttons a 관리자 cannot use are drawn
     * off with the reason on mouse-over.
     */
    private static void settings(BookCanvas c, Village v, Role role, State state, Actions act) {
        boolean owner = role == Role.OWNER;
        c.text("마을 설정", LEFT, TOP, INK);
        c.right(role.label, LEFT + PAGE, TOP, GREEN);
        c.image("shop/ui/divider_200", LEFT, 43);
        int a = LEFT, b = LEFT + 102;
        c.button("paper", 98, "영토 보기", a, 51, INK, act::territoryView, "주변 영토 경계를 파티클로 보여 줍니다");
        if (state.asks(UNCLAIM)) c.button("paper", 98, "정말 해제", b, 51, RED, act::unclaimChunk, "지금 서 있는 청크를 영토에서 빼요 · 가격의 25%를 마을 기금으로 환불");
        else c.button("paper", 98, "이 청크 해제", b, 51, INK, p -> act.go(p, State.SETTINGS.asking(UNCLAIM)),
                "지금 서 있는 청크를 영토에서 빼요 · 가격의 25%를 마을 기금으로 환불");
        if (owner) c.button("paper", 98, "홈 위치 변경", a, 75, INK, act::setHome, "지금 위치를 마을 홈으로 · 우리 영토 안에서만");
        else c.button("off", 98, "홈 위치 변경", a, 75, DIM, null, "마을장만 바꿀 수 있습니다");
        if (owner) c.button("paper", 98, "아이콘 변경", b, 75, INK, p -> act.go(p, State.icon(v.icon())));
        else c.button("off", 98, "아이콘 변경", b, 75, DIM, null, "마을장만 바꿀 수 있습니다");
        // 공지 수정 is on the main page, 초대 on the member list.
        c.button("paper", 98, "돌아가기", LEFT, BUTTON_Y, INK, p -> act.go(p, State.MAIN));

        // Right page: 마을장 only.
        c.text("마을장 전용", RIGHT, TOP, INK);
        c.image("shop/ui/divider_200", RIGHT, 43);
        if (!owner) c.button("off", 98, "마을 해산", RIGHT, 51, DIM, null, "마을장만 할 수 있습니다");
        else if (state.asks(DISBAND)) c.button("paper", 98, "정말 해산", RIGHT, 51, RED, act::disband, "주민·영토·공지·기금·테크가 모두 사라집니다 · 되돌릴 수 없습니다");
        else c.button("paper", 98, "마을 해산", RIGHT, 51, RED, p -> act.go(p, State.SETTINGS.asking(DISBAND)),
                "주민·영토·공지·기금·테크가 모두 사라집니다");
        c.button(owner ? "paper" : "off", 98, "마을장 위임", RIGHT + 102, 51, owner ? INK : DIM, owner ? p -> act.go(p, State.members(null)) : null,
                owner ? "주민 목록에서 새 마을장을 골라요" : "마을장만 할 수 있습니다");
    }

    private static net.kyori.adventure.text.object.PlayerHeadObjectContents head(Member m) {
        return ObjectContents.playerHead().name(m.account()).hat(true).build();
    }

    private static void icons(BookCanvas c, Village v, State state, Actions act) {
        String picked = state.icon() == null ? v.icon() : state.icon();
        c.text("마을 아이콘 고르기", LEFT, TOP, INK);
        c.right(ICONS.size() + "개", LEFT + PAGE, TOP, DIM);
        int pages = Math.max(1, (ICONS.size() + ICONS_PER_PAGE - 1) / ICONS_PER_PAGE), page = Math.clamp(state.page(), 0, pages - 1);
        for (int i = 0; i < ICONS_PER_PAGE && page * ICONS_PER_PAGE + i < ICONS.size(); i++) {
            String[] option = ICONS.get(page * ICONS_PER_PAGE + i);
            int x = LEFT + (i % ICON_COLS) * 41, y = ICON_Y[i / ICON_COLS];
            c.image(option[0].equals(picked) ? "menu/ui/well_selected" : "menu/ui/well", x, y);
            icon(c, option[0], x, y);
            c.click(x, y, 36, 36, p -> act.go(p, new State(View.ICON, null, null, option[0], page)), HoverEvent.showText(Component.text(option[1])));
        }
        c.button("paper", 20, "<", LEFT + 132, BUTTON_Y, INK, page > 0 ? p -> act.go(p, new State(View.ICON, null, null, picked, page - 1)) : null);
        c.centered((page + 1) + "/" + pages, LEFT + 152, 28, BUTTON_Y + 6, INK);
        c.button("paper", 20, ">", LEFT + 180, BUTTON_Y, INK, page + 1 < pages ? p -> act.go(p, new State(View.ICON, null, null, picked, page + 1)) : null);

        // Right page: preview, 취소 / 적용.
        c.text("미리보기", RIGHT, TOP, INK);
        c.image("menu/ui/well", RIGHT, 43);
        icon(c, picked, RIGHT, 43);
        c.fitted(v.name(), RIGHT + 44, 49, PAGE - 44, INK);
        c.fitted(iconName(picked), RIGHT + 44, 61, PAGE - 44, picked.equals(v.icon()) ? DIM : GREEN);
        c.image("shop/ui/divider_200", RIGHT, 85);
        c.text("현재 아이콘", RIGHT, 91, DIM);
        c.right(iconName(v.icon()), RIGHT + PAGE, 91, INK);
        c.button("paper", 98, "취소", RIGHT, BUTTON_Y, INK, p -> act.go(p, State.MAIN));
        if (picked.equals(v.icon())) c.button("off", 98, "적용", RIGHT + PAGE - 98, BUTTON_Y, DIM, null);
        else c.button("green", 98, "적용", RIGHT + PAGE - 98, BUTTON_Y, WHITE, p -> act.setIcon(p, picked));
    }
}
