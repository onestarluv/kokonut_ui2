package org.crebs.coreui.menu.quest;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.quest.QuestCatalog.Giver;
import org.crebs.coreui.menu.quest.QuestCatalog.Objective;
import org.crebs.coreui.menu.quest.QuestCatalog.Quest;
import org.crebs.coreui.menu.quest.QuestCatalog.Status;
import org.crebs.coreui.menu.style.Skin;

import java.util.*;
import java.util.function.Consumer;

import org.crebs.coreui.menu.book.BookCanvas;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Quest journal in the book style. Left page: title and counts, status tabs (진행 중 · 시작 가능 · 완료 with counts), then one
 * framed list grouped by quest giver, one line per quest (state dot, name, progress). Right page: one framed detail, top to
 * bottom: state and giver, name, progress strip, description, numbered objectives, and the rewards at the bottom; the
 * actions sit under the frame. Quests are accepted and usually reported at NPCs ({@link QuestOfferMenu}). There are no
 * player levels on the server.
 */
public final class QuestMenu {
    static final String ID = "kokonut-quest";
    /** List lines (group headers and quests); none starts at y 145..152, see {@link BookCanvas}. */
    private static final int[] LINE_Y = {73, 89, 105, 121, 137, 153, 169, 185, 201, 217, 233};
    private static final int[] GOAL_Y = {110, 123, 136, 155, 168};
    static final int LIST_Y = 70, INNER = 188, IN = RIGHT + 6;

    /** One list line: a giver's header ({@code quest} null) or a quest with its number in the group. */
    record Line(Giver giver, int size, Quest quest, int number) { }

    record State(Status filter, int page, String selected) {
        static final State START = new State(Status.ACTIVE, 0, null);

        State filter(Status f) { return new State(f, 0, null); }
        State page(int p) { return new State(filter, p, null); }
    }

    interface Actions {
        void go(Player p, State next);
        /** Moves the quest to {@code status} (prototype store), reports it and redraws. */
        void move(Player p, Quest quest, Status status, String message, boolean good);
        void close(Player p);
        default void village(Player p) { }
    }

    private static QuestSource source = QuestSource.SAMPLE;

    private QuestMenu() {
    }

    /** Kokonut-Core quests replace the prototype data (CoreUi enable). */
    public static void source(QuestSource next) {
        source = next == null ? QuestSource.SAMPLE : next;
    }

    static QuestSource source() {
        return source;
    }

    /** Returns false while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player) {
        if (!ready(coreUi)) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
        show(coreUi, player, State.START);
        return true;
    }

    static boolean ready(CoreUi coreUi) {
        var g = coreUi.getGlyphs().all();
        return Skin.ready(g, Skin.Field.TWO) && g.containsKey("quest/ui/speech_200") && g.containsKey("dex/ui/bar_100")
                && g.containsKey("quest/ui/row_194") && g.containsKey("dex/ui/btn_dark_64");
    }

    static void show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return;
        QuestCatalog catalog = source.catalog(player);
        coreUi.open(player, build(coreUi.getGlyphs().all(), catalog, state, Quest::status, new Actions() {
            public void go(Player p, State next) { show(coreUi, p, next); }
            public void move(Player p, Quest quest, Status status, String message, boolean good) {
                QuestSource.Outcome out = source.move(p, quest, status);
                if (out.message() != null) feedback(p, out.message(), out.ok());
                show(coreUi, p, state);
            }
            public void close(Player p) { coreUi.close(p); }
            public void village(Player p) { VillageQuestMenu.open(coreUi, p); }
        }));
    }

    /** The dark field with the two screens in the title line: 퀘스트 (the player's own) and 마을. */
    static void tabs(BookCanvas c, boolean village, Consumer<Player> personal, Consumer<Player> villageTab, Consumer<Player> close) {
        List<Skin.Tab> tabs = new ArrayList<>();
        if (!village) tabs.add(Skin.Tab.open("퀘스트"));
        else if (personal != null) tabs.add(new Skin.Tab("퀘스트", personal));
        if (village) tabs.add(Skin.Tab.open("마을"));
        else if (villageTab != null) tabs.add(new Skin.Tab("마을", villageTab));
        c.chrome(close, tabs.toArray(Skin.Tab[]::new));
    }

    static void feedback(Player p, String message, boolean good) {
        Messages.send(p, message);
        if (good) p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
        else p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 0.8f);
    }

    /** Title with the counts at its right end, a rule and the status tabs. */
    static void header(BookCanvas c, String title, String counts, List<String> labels, int open, TextColor countColor, java.util.function.BiConsumer<Player, Integer> pick) {
        c.text(title, LEFT, TOP, INK);
        c.right(counts, LEFT + PAGE, TOP, countColor);
        c.image("shop/ui/divider_200", LEFT, 42);
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            c.button(i == open ? "dark" : "paper", 64, labels.get(i), LEFT + i * 68, 46, INK,
                    i == open ? null : p -> pick.accept(p, index));
        }
    }

    /** The list frame and the detail frame, each in two pieces that meet at y 153. */
    static void frames(BookCanvas c) {
        c.image("quest/ui/panel_list", LEFT, LIST_Y);
        c.image("quest/ui/panel_bottom", LEFT, 153);
        c.image("quest/ui/panel_detail", RIGHT, TOP);
        c.image("quest/ui/panel_bottom", RIGHT, 153);
    }

    static void group(BookCanvas c, int y, String name, int size, String note) {
        c.image("quest/ui/group_194", LEFT + 3, y);
        c.right(note, LEFT + PAGE - 7, y + 3, DIM);
        String shown = name + " ";
        c.fitted(shown, LEFT + 7, y + 3, 130, INK);
        c.text(String.valueOf(size), LEFT + 7 + Math.min(130, c.width(shown)) + 2, y + 3, DIM);
    }

    static void row(BookCanvas c, int y, String dot, String name, String progress, TextColor color, boolean picked) {
        if (picked) c.image("quest/ui/row_194", LEFT + 3, y);
        c.image("quest/ui/dot_" + dot, LEFT + 8, y + 5);
        c.right(progress, LEFT + PAGE - 7, y + 3, color);
        c.fitted(name, LEFT + 17, y + 3, PAGE - 30 - c.width(progress), INK);
    }

    /** Top of the detail: state · who, the step count, the name and the progress strip. */
    static void summary(BookCanvas c, String dot, String state, String steps, String name, int done, int total) {
        c.image("quest/ui/dot_" + dot, IN, TOP + 7);
        c.right(steps, IN + INNER, TOP + 5, DIM);
        c.fitted(state, IN + 9, TOP + 5, INNER - 15 - c.width(steps), dot.equals("ready") || dot.equals("done") ? GREEN : GOLD);
        c.fitted(name, IN, 49, INNER, INK);
        c.image("quest/ui/strip_188", IN, 61);
        c.text(done + " / " + total, IN + 4, 64, done >= total ? GREEN : GOLD);
        c.bar(IN + INNER - 104, 64, total == 0 ? 1 : done / (double) total);
    }

    /** Groups the quests by giver (catalog order) and cuts them into pages; a group running over repeats its header. */
    static List<List<Line>> pages(QuestCatalog catalog, List<Quest> shown) {
        Map<String, List<Quest>> groups = new LinkedHashMap<>();
        for (Quest q : shown) groups.computeIfAbsent(q.giver(), id -> new ArrayList<>()).add(q);
        List<List<Line>> pages = new ArrayList<>();
        List<Line> page = new ArrayList<>();
        for (var group : groups.entrySet()) {
            Giver giver = catalog.giver(group.getKey());
            Line header = new Line(giver, group.getValue().size(), null, 0);
            if (page.size() + 2 > LINE_Y.length) { pages.add(page); page = new ArrayList<>(); }
            page.add(header);
            int number = 0;
            for (Quest q : group.getValue()) {
                if (page.size() == LINE_Y.length) { pages.add(page); page = new ArrayList<>(List.of(header)); }
                page.add(new Line(giver, group.getValue().size(), q, ++number));
            }
        }
        if (!page.isEmpty() || pages.isEmpty()) pages.add(page);
        return pages;
    }

    private static String dot(Status status, Quest q) {
        return switch (status) {
            case DONE -> "done";
            case OFFERED -> "offered";
            case ACTIVE -> q.complete() ? "ready" : "active";
        };
    }

    /** One frame; pure apart from the callbacks, so offline checks and the preview tool can build it. */
    static CoreMenu build(Map<String, Glyph> g, QuestCatalog catalog, State state, QuestProgress.View progress, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, "퀘스트");
        c.b.noHoverFrame(); // 퀘스트 일지에는 공통 마우스 올림 테두리가 어울리지 않는다.
        Map<Status, List<Quest>> byStatus = new EnumMap<>(Status.class);
        for (Status s : Status.values()) byStatus.put(s, catalog.quests().stream().filter(q -> progress.status(q) == s).toList());
        List<Quest> shown = byStatus.get(state.filter());
        int active = byStatus.get(Status.ACTIVE).size();
        List<List<Line>> pages = pages(catalog, shown);
        int page = Math.clamp(state.page(), 0, pages.size() - 1);
        List<Line> lines = pages.get(page);
        Quest selected = shown.stream().filter(q -> q.id().equals(state.selected())).findFirst()
                .orElseGet(() -> lines.stream().map(Line::quest).filter(Objects::nonNull).findFirst().orElse(null));

        tabs(c, false, null, act::village, act::close);

        // Left page.
        header(c, "퀘스트 일지", "진행 " + active + " / " + QuestCatalog.MAX_ACTIVE + " · 완료 " + byStatus.get(Status.DONE).size(),
                List.of("진행 중 " + active, "시작 가능 " + byStatus.get(Status.OFFERED).size(), "완료 " + byStatus.get(Status.DONE).size()),
                Status.JOURNAL.indexOf(state.filter()), active >= QuestCatalog.MAX_ACTIVE ? RED : DIM,
                (p, i) -> act.go(p, state.filter(Status.JOURNAL.get(i))));
        frames(c);
        if (shown.isEmpty()) {
            c.centered(switch (state.filter()) {
                case ACTIVE -> "진행 중인 퀘스트가 없습니다";
                case OFFERED -> "시작할 수 있는 퀘스트가 없습니다";
                case DONE -> "완료한 퀘스트가 없습니다";
            }, LEFT, PAGE, 130, DIM);
            if (state.filter() == Status.ACTIVE) c.centered("마을 NPC에게 말을 걸어 의뢰를 받아 보십시오", LEFT, PAGE, 160, DIM);
        }
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            int y = LINE_Y[i];
            Quest q = line.quest();
            if (q == null) {
                group(c, y, line.giver() == null ? "의뢰" : line.giver().name(), line.size(), "의뢰인");
                continue;
            }
            Status s = state.filter();
            String right = s == Status.DONE ? "완료" : s == Status.OFFERED ? "목표 " + q.objectives().size() + "개"
                    : q.complete() ? "완료 가능" : q.done() + " / " + q.total();
            row(c, y, dot(s, q), line.number() + ". " + q.name(), right, s == Status.DONE || (s == Status.ACTIVE && q.complete()) ? GREEN : DIM,
                    selected != null && selected.id().equals(q.id()));
            c.click(LEFT + 3, y, PAGE - 6, 14, p -> act.go(p, new State(state.filter(), page, q.id())), null);
        }
        if (pages.size() > 1) {
            c.button("paper", 20, "<", LEFT + 132, BUTTON_Y, INK, page > 0 ? p -> act.go(p, state.page(page - 1)) : null);
            c.centered((page + 1) + "/" + pages.size(), LEFT + 152, 28, BUTTON_Y + 6, INK);
            c.button("paper", 20, ">", LEFT + 180, BUTTON_Y, INK, page + 1 < pages.size() ? p -> act.go(p, state.page(page + 1)) : null);
        }

        // Right page.
        if (selected == null) return c.build();
        Quest q = selected;
        Status status = progress.status(q);
        boolean done = status == Status.DONE;
        Giver giver = catalog.giver(q.giver());
        String stamp = switch (status) {
            case DONE -> "완료";
            case OFFERED -> "시작 가능";
            case ACTIVE -> q.complete() ? "완료 가능" : "진행 중";
        };
        long reached = done ? q.objectives().size() : q.objectives().stream().filter(Objective::complete).count();
        summary(c, dot(status, q), stamp + (giver == null ? "" : " · " + giver.name()), "목표 " + reached + "/" + q.objectives().size(),
                q.name(), done ? q.total() : q.done(), q.total());
        for (int i = 0; i < q.description().size() && i < 2; i++) c.fitted(q.description().get(i), IN, 79 + i * 11, INNER, BODY);

        c.image("quest/ui/rule_188", IN, 104);
        for (int i = 0; i < q.objectives().size() && i < GOAL_Y.length; i++) {
            Objective o = q.objectives().get(i);
            boolean reachedGoal = done || o.complete();
            String count = (done ? o.total() : Math.min(o.done(), o.total())) + " / " + o.total();
            c.text(String.valueOf(i + 1), IN, GOAL_Y[i], reachedGoal ? GREEN : GOLD);
            c.right(count, IN + INNER, GOAL_Y[i], reachedGoal ? GREEN : DIM);
            c.fitted(o.text(), IN + 10, GOAL_Y[i], INNER - 16 - c.width(count), reachedGoal ? GREEN : INK);
        }

        c.image("quest/ui/rule_188", IN, 196);
        c.text("보상", IN, 202, DIM);
        if (done) c.right("받음", IN + INNER, 202, GREEN);
        c.rewards(q.rewards(), IN, 216, IN + INNER);

        c.button("paper", 98, "위치 찾기", RIGHT, BUTTON_Y, INK, p -> {
            Messages.send(p, "[프로토타입] " + (giver == null ? "의뢰인" : giver.name()) + " 위치 안내는 아직 연결되지 않았습니다.");
        });
        int bx = RIGHT + PAGE - 98;
        if (done) c.button("off", 98, "완료한 퀘스트", bx, BUTTON_Y, DIM, null);
        else if (status == Status.OFFERED) c.button("off", 98, "의뢰인에게 받기", bx, BUTTON_Y, DIM, null,
                "의뢰인에게 말을 걸면 시작할 수 있습니다");
        else if (q.complete()) c.button("green", 98, "완료하기", bx, BUTTON_Y, WHITE,
                p -> act.move(p, q, Status.DONE, "'" + q.name() + "' 완료! [프로토타입] 보상은 지급되지 않습니다.", true));
        else {
            c.button("paper", 98, "포기하기", bx, BUTTON_Y, RED,
                    p -> act.move(p, q, Status.OFFERED, "'" + q.name() + "' 퀘스트를 포기했습니다. 의뢰인에게 다시 받을 수 있습니다.", false),
                    "진행도는 사라지고, 의뢰인에게 다시 받을 수 있습니다");
        }
        return c.build();
    }
}
