package org.crebs.coreui.menu.dex;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.dex.DexCatalog.*;
import org.crebs.coreui.menu.kokonut.TitleSearch;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.shipping.ShippingTotals;

import java.time.Duration;
import java.util.*;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Item dex on one wide page with three columns: categories (with progress and the next overall reward), the
 * selected item over the newest registrations, and the category's grid (search, 못 얻은 것만, pages) over its reward track. The
 * 보상 button swaps the item and grid for the reward lists. Every click rebuilds the menu from an immutable
 * {@link State}. All sizes are GUI pixels.
 *
 * <p>The page art is cut at y {@value #SEAM}: nothing may start above it and reach past it (the lower tile is painted
 * later), and no text may start at y % 9 == 8 (clipped in game). {@code ItemDexLayoutTest} checks both.
 */
public final class ItemDexMenu {
    static final int SEAM = 234, BOTTOM = 283, RECENT_Y = 244;
    /** Columns: categories, item, grid. */
    static final int CAT = 14, CAT_W = 108, ITEM = 134, ITEM_W = 138, GRID = 284, GRID_W = 158;
    private static final int COLS = 7, ROWS = 5, PER_PAGE = COLS * ROWS, STEP = 21;
    private static final TextColor SILHOUETTE = TextColor.color(0x2C3640), LATER = TextColor.color(0x7A828A);

    enum View { DEX, REWARD }

    /** {@code claimed} holds the collection milestone ids taken this session (entries have no reward of their own). */
    record State(View view, String category, String selected, boolean missing, String query, int page, Set<String> claimed) {
        static State initial(DexCatalog catalog) {
            return new State(View.DEX, "", "", false, "", 0, Set.of()).category(catalog.categories().getFirst());
        }

        State view(View v) { return new State(v, category, selected, missing, query, page, claimed); }
        State category(Category c) {
            String first = firstFound(c);
            return new State(view, c.key(), first, false, "", pageOf(c, first), claimed);
        }
        /** Opens an entry of any category on the grid page that shows it. */
        State open(Category c, Entry e) { return new State(View.DEX, c.key(), e.id(), false, "", pageOf(c, e.id()), claimed); }
        State select(String id, int shownPage) { return new State(view, category, id, missing, query, shownPage, claimed); }
        State missing(boolean on) { return new State(view, category, selected, on, query, 0, claimed); }
        State search(String q) { return new State(View.DEX, category, selected, missing, q, 0, claimed); }
        State page(int p) { return new State(view, category, selected, missing, query, p, claimed); }
        State claim(String id) {
            Set<String> next = new HashSet<>(claimed);
            next.add(id);
            return new State(view, category, selected, missing, query, page, Set.copyOf(next));
        }
    }

    interface Actions {
        void go(Player p, State next);
        void search(Player p);
        void close(Player p);
    }

    private ItemDexMenu() {
    }

    /** Returns false while the dex glyphs are not loaded (pack still generating or images removed). */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.DEX) || !g.containsKey("dex/ui/btn_dark_64")) return false;
        DexCatalog catalog = DexCatalog.sample();
        show(coreUi, player, catalog, State.initial(catalog));
        return true;
    }

    private static void show(CoreUi coreUi, Player player, DexCatalog catalog, State state) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), catalog, state, new Actions() {
            public void go(Player p, State next) { show(coreUi, p, catalog, next); }
            public void search(Player p) { askQuery(coreUi, p, catalog, state); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** Native dialog with a text field, as in the shop; "검색" reopens the dex filtered. */
    private static void askQuery(CoreUi coreUi, Player player, DexCatalog catalog, State state) {
        coreUi.removeSession(player);
        var once = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
        ActionButton search = ActionButton.builder(Component.text("검색")).width(100)
                .action(DialogAction.customClick((response, audience) -> {
                    String query = Objects.requireNonNullElse(response.getText("query"), "").strip();
                    onMain(coreUi, () -> show(coreUi, player, catalog, state.search(query)));
                }, once)).build();
        ActionButton cancel = ActionButton.builder(Component.text("취소")).width(100)
                .action(DialogAction.customClick((response, audience) -> onMain(coreUi, () -> show(coreUi, player, catalog, state)), once)).build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("도감 검색"))
                        .canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "이름 · 초성 · 얻는 곳"), 240)))
                        .inputs(List.of(DialogInput.text("query", Component.text("검색어"))
                                .initial(state.query()).maxLength(32).width(200).build()))
                        .build())
                .type(DialogType.confirmation(search, cancel))));
    }

    private static void onMain(CoreUi coreUi, Runnable task) {
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(coreUi, task);
    }

    /** The grid page (unfiltered) that shows {@code id}; 0 when it is not in the category. */
    private static int pageOf(Category category, String id) {
        return Math.max(0, category.entries().stream().map(Entry::id).toList().indexOf(id)) / PER_PAGE;
    }

    /** Opens on the newest registration when there is one, otherwise the first registered entry. */
    private static String firstFound(Category category) {
        return category.entries().stream().filter(e -> e.found() && e.isNew()).map(Entry::id).findFirst()
                .or(() -> category.entries().stream().filter(Entry::found).map(Entry::id).findFirst()).orElse("");
    }

    /** Entries for the grid in dex order; null marks a not-yet-discovered slot. A search only finds known names. */
    static List<Entry> shown(Category category, State state) {
        List<Entry> all = new ArrayList<>(category.entries());
        if (state.query().isEmpty()) while (all.size() < category.total()) all.add(null);
        else all = new ArrayList<>(TitleSearch.filter(all.stream().filter(e -> e.status() != Status.LOCKED).toList(), state.query(),
                e -> new TitleSearch.Target(e.name(), e.found() ? e.where() : "")));
        if (state.missing()) all.removeIf(e -> e != null && e.found());
        return all;
    }

    private static int percent(int registered, int total) {
        return total == 0 ? 0 : registered * 100 / total;
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. */
    static CoreMenu build(Map<String, Glyph> glyphs, DexCatalog catalog, State state, Actions act) {
        return new Frame(new BookCanvas(glyphs, "item-dex", "도감"), catalog, state, act).build();
    }

    private record Frame(BookCanvas c, DexCatalog catalog, State state, Actions act) {
        Category category() { return catalog.category(state.category()); }

        CoreMenu build() {
            boolean rewards = state.view() == View.REWARD;
            c.chrome(Skin.Field.DEX, act::close, Skin.Tab.open(rewards ? "수집 보상" : "아이템 도감"));
            int left = claimable().size();
            c.button(rewards ? "dark" : "paper", 64, rewards ? "도감 보기" : left > 0 ? "보상 " + left : "보상", GRID + GRID_W - 64, 28,
                    left > 0 && !rewards ? GREEN : INK, p -> act.go(p, state.view(rewards ? View.DEX : View.REWARD)));
            c.right("전체 " + percent(catalog.registered(), catalog.total()) + "% · " + catalog.registered() + " / " + catalog.total(),
                    GRID + GRID_W - 72, 34, DIM);
            categories();
            if (rewards) {
                rewardList(category().label() + " 보상", category().milestones(), ITEM, ITEM_W);
                rewardList("전체 도감 보상", catalog.globalMilestones(), GRID, GRID_W);
                claimAll();
            } else {
                item();
                grid();
                track();
            }
            return c.build();
        }

        // ------------------------------------------------------------ left column
        void categories() {
            int y = 55;
            for (Category cat : catalog.categories()) {
                boolean open = cat.key().equals(category().key());
                if (open) c.image("dex/ui/row_108", CAT, y);
                c.image("dex/item/" + cat.icon(), CAT + 3, y + 1);
                c.text(cat.label(), CAT + 23, y + 5, INK);
                c.right(percent(cat.registered(), cat.total()) + "%", CAT + CAT_W - 5, y + 5, open ? GOLD : DIM);
                c.click(CAT, y, CAT_W, 18, p -> act.go(p, state.category(cat)), null);
                y += 24;
            }
            c.image("dex/ui/rule_108", CAT, 202);
            Milestone next = catalog.globalMilestones().stream().filter(m -> m.state() == MilestoneState.PROGRESS).findFirst().orElse(null);
            c.text("다음 보상", CAT, 209, GOLD);
            if (next == null) c.text("모두 모았습니다", CAT, 222, DIM);
            else {
                c.right(next.progress() + " / " + next.goal(), CAT + CAT_W, 209, DIM);
                c.fitted(next.reward(), CAT, 222, CAT_W, INK);
                bar(108, CAT, 237, next.progress() / (double) next.goal(), 0);
            }
        }

        // ------------------------------------------------------------ middle column
        void item() {
            Entry e = category().entries().stream().filter(x -> x.id().equals(state.selected())).findFirst().orElse(null);
            recent();
            c.image("dex/ui/frame_138", ITEM, 55);
            if (e == null) {
                c.centered("아직 기록이 없습니다", ITEM, ITEM_W, 87, DIM);
                return;
            }
            boolean locked = e.status() == Status.LOCKED;
            if (locked) c.centered("?", ITEM, ITEM_W, 87, DIM);
            else c.image("dex/portrait/" + e.icon(), ITEM + 37, 59, e.found() ? null : SILHOUETTE);
            // Names are pre-drawn larger than text (tools/dex_fish.py: dex/name/<icon>); other entries use plain text.
            Glyph name = c.g.get("dex/name/" + (locked ? "unknown" : e.icon()));
            if (name != null) c.image(name.id(), ITEM + (ITEM_W - name.width()) / 2, 132, INK);
            else c.centered(e.name(), ITEM, ITEM_W, 133, INK);
            grade(e);

            c.image("dex/ui/rule_138", ITEM, 158);
            int y = 163;
            for (String line : e.description()) y = lines(c.wrap(line, ITEM_W), ITEM, y, e.found() ? BODY : DIM);
            y = field("획득처", e.found() ? e.where() : "???", y + 4);
            y = field("획득 방법", e.found() ? e.how() : "???", y + 1);
            y = clear(y + 1);
            c.text("판매가", ITEM, y, DIM);
            if (e.found() && !e.sell().isEmpty()) {
                Component price = ShippingTotals.coins(e.sell(), INK);
                c.label(price, ITEM + ITEM_W - TextWidths.width(price), y);
            } else c.right(e.found() ? "-" : "???", ITEM + ITEM_W, y, e.found() ? INK : DIM);
        }

        /** The newest registrations of every category; a click opens that entry. */
        void recent() {
            c.text("최근 등록", ITEM, RECENT_Y, GOLD);
            int x = ITEM;
            for (Category cat : catalog.categories()) for (Entry e : cat.entries()) {
                if (!e.found() || !e.isNew() || x + 20 > ITEM + ITEM_W) continue;
                c.image("dex/ui/slot_normal", x, RECENT_Y + 11);
                c.image("dex/item/" + e.icon(), x + 2, RECENT_Y + 13);
                c.click(x, RECENT_Y + 11, 20, 20, p -> act.go(p, state.open(cat, e)), HoverEvent.showText(Component.text(e.name())));
                x += 22;
            }
            if (x == ITEM) c.text("아직 없음", ITEM, RECENT_Y + 14, DIM);
        }

        /** "No.001 · 커먼 · NEW" centred; the grade in its Nexo colour. */
        void grade(Entry e) {
            String number = String.format("No.%03d · ", category().entries().indexOf(e) + 1);
            String tail = !e.found() ? " · 미획득" : e.isNew() ? " · NEW" : "";
            int x = ITEM + (ITEM_W - c.width(number) - c.width(e.rarityLabel()) - c.width(tail)) / 2;
            c.text(number, x, 146, DIM);
            x += c.width(number);
            if (e.colour() < 0) c.text(e.rarityLabel(), x, 146, DIM);
            else c.text(e.rarityLabel(), x, 146, TextColor.color(e.colour()));
            c.text(tail, x + c.width(e.rarityLabel()), 146, e.found() ? GOLD : DIM);
        }

        /** Label at the left, the value beside it at the right end (wrapped when long); returns the next free y. */
        int field(String label, String value, int y) {
            y = clear(y);
            c.text(label, ITEM, y, DIM);
            for (String line : c.wrap(value, ITEM_W - 44)) {
                y = clear(y);
                c.right(line, ITEM + ITEM_W, y, value.equals("???") ? DIM : INK);
                y += 11;
            }
            return y;
        }

        int lines(List<String> lines, int x, int y, TextColor color) {
            for (String line : lines) {
                y = clear(y);
                c.text(line, x, y, color);
                y += 11;
            }
            return y;
        }

        /** The next y where a text line is neither clipped nor cut by the page seam. */
        static int clear(int y) {
            if (y > SEAM - 9 && y < SEAM) y = SEAM;
            return y % 9 == 8 ? y + 1 : y;
        }

        // ------------------------------------------------------------ right column
        void grid() {
            Category cat = category();
            c.text(cat.label() + " 도감", GRID, 56, GOLD);
            c.right(cat.registered() + " / " + cat.total(), GRID + GRID_W, 56, DIM);
            long seen = cat.entries().stream().filter(e -> e.status() == Status.SEEN).count();
            bar(158, GRID, 67, cat.registered() / (double) cat.total(), seen / (double) cat.total());

            boolean searching = !state.query().isEmpty();
            c.image("dex/ui/field_158", GRID, 76);
            c.fitted(searching ? state.query() : "이름 · 초성 · 얻는 곳", GRID + 14, 81, GRID_W - 38, searching ? INK : DIM);
            c.click(GRID, 76, searching ? GRID_W - 20 : GRID_W, 18, act::search, null);
            if (searching) {
                c.centered("x", GRID + GRID_W - 20, 20, 81, INK);
                c.click(GRID + GRID_W - 20, 76, 20, 18, p -> act.go(p, state.search("")), null);
            }

            List<Entry> slots = shown(cat, state);
            int pages = Math.max(1, (slots.size() + PER_PAGE - 1) / PER_PAGE), page = Math.clamp(state.page(), 0, pages - 1);
            c.button(state.missing() ? "dark" : "paper", 64, "못 얻은 것만", GRID, 97, INK,
                    p -> act.go(p, state.missing(!state.missing())));
            if (pages > 1) {
                c.button("paper", 20, "<", GRID + 90, 97, page > 0 ? INK : DIM, page > 0 ? p -> act.go(p, state.page(page - 1)) : null);
                c.centered((page + 1) + "/" + pages, GRID + 110, 28, 103, INK);
                c.button("paper", 20, ">", GRID + 138, 97, page + 1 < pages ? INK : DIM, page + 1 < pages ? p -> act.go(p, state.page(page + 1)) : null);
            }

            c.image("dex/ui/frame_158", GRID, 120);
            if (cat.entries().isEmpty() || slots.isEmpty())
                c.centered(cat.entries().isEmpty() ? "아직 준비 중인 도감입니다" : searching ? "찾는 아이템이 없습니다" : "모두 얻었습니다", GRID, GRID_W, 171, DIM);
            if (cat.entries().isEmpty()) return;
            for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < slots.size(); i++) {
                Entry e = slots.get(page * PER_PAGE + i);
                int x = GRID + 6 + i % COLS * STEP, y = 123 + i / COLS * STEP;
                if (e == null) {
                    c.image("dex/ui/slot_locked", x, y);
                    continue;
                }
                boolean picked = e.id().equals(state.selected()), locked = e.status() == Status.LOCKED;
                c.image(picked ? "dex/ui/slot_selected" : locked ? "dex/ui/slot_locked" : "dex/ui/slot_normal", x, y);
                if (!locked) c.image("dex/item/" + e.icon(), x + 2, y + 2, e.found() ? null : SILHOUETTE);
                else if (picked) c.centered("?", x, 20, clear(y + 6), DIM);
                c.click(x, y, 20, 20, p -> act.go(p, state.select(e.id(), page)), HoverEvent.showText(Component.text(e.name())));
            }
        }

        /** The category's reward steps from left to right; a reachable one is taken by clicking it. */
        void track() {
            List<Milestone> steps = category().milestones();
            c.text("보상", GRID, 235, GOLD);
            if (steps.isEmpty()) {
                c.text("준비 중입니다", GRID, 249, DIM);
                return;
            }
            int gap = steps.size() < 2 ? 0 : (GRID_W - 20) / (steps.size() - 1);
            for (int i = 0; i < steps.size(); i++) {
                Milestone m = steps.get(i);
                int x = GRID + i * gap;
                boolean ready = isClaimable(m), taken = taken(m);
                if (i > 0) pieces(taken || ready ? "fill" : "seen", gap - 20, x - gap + 20, 254);
                c.image(ready ? "dex/ui/slot_selected" : "dex/ui/slot_normal", x, 245);
                c.image("dex/item/" + m.icon(), x + 2, 247, ready || taken ? null : LATER);
                c.centered(taken ? "완료" : ready ? "받기" : m.goal() + "종", x - 5, 30, 267, taken || ready ? GREEN : DIM);
                c.click(x, 245, 20, 20, p -> { if (ready) claim(p, m); }, HoverEvent.showText(
                        Component.text(m.title() + " (" + m.progress() + " / " + m.goal() + ")").appendNewline().append(Component.text(m.reward()))));
            }
        }

        // ------------------------------------------------------------ rewards
        void rewardList(String title, List<Milestone> list, int x, int width) {
            c.text(title, x, 56, GOLD);
            if (list.isEmpty()) c.text("준비 중입니다", x, 73, DIM);
            int y = 70;
            for (Milestone m : list) {
                boolean ready = isClaimable(m), taken = taken(m);
                c.image(ready ? "dex/ui/slot_selected" : "dex/ui/slot_normal", x, y);
                c.image("dex/item/" + m.icon(), x + 2, y + 2, ready || taken ? null : LATER);
                String right = taken ? "완료" : ready ? "받기" : m.progress() + "/" + m.goal();
                c.right(right, x + width, clear(y + 1), taken || ready ? GREEN : DIM);
                c.fitted(m.title(), x + 25, clear(y + 1), width - 31 - c.width(right), ready ? GREEN : INK);
                c.fitted(m.reward(), x + 25, clear(y + 12), width - 25, DIM);
                c.click(x, y, width, 21, p -> { if (ready) claim(p, m); }, HoverEvent.showText(Component.text(m.reward())));
                y += 27;
            }
        }

        void claimAll() {
            List<Milestone> open = claimable();
            if (open.isEmpty()) c.button("off", 100, "받을 보상 없음", GRID + GRID_W - 100, 257, DIM, null);
            else c.button("green", 100, "모두 받기 (" + open.size() + ")", GRID + GRID_W - 100, 257, WHITE, p -> {
                State next = state;
                for (Milestone m : open) next = next.claim(m.id());
                Messages.send(p, "보상 " + open.size() + "개를 받았습니다 (샘플)");
                act.go(p, next);
            });
        }

        void claim(Player p, Milestone m) {
            Messages.send(p, m.title() + " 보상: " + m.reward() + " (샘플)");
            act.go(p, state.claim(m.id()));
        }

        boolean isClaimable(Milestone m) {
            return m.state() == MilestoneState.CLAIMABLE && !state.claimed().contains(m.id());
        }

        boolean taken(Milestone m) {
            return m.state() == MilestoneState.DONE || state.claimed().contains(m.id());
        }

        List<Milestone> claimable() {
            List<Milestone> out = new ArrayList<>();
            for (Category cat : catalog.categories()) cat.milestones().stream().filter(this::isClaimable).forEach(out::add);
            catalog.globalMilestones().stream().filter(this::isClaimable).forEach(out::add);
            return out;
        }

        // ------------------------------------------------------------ bars
        /** Bar background plus power-of-two fill pieces (green = registered, tan = seen only). */
        void bar(int width, int x, int y, double done, double seen) {
            c.image("dex/ui/bar_" + width, x, y);
            int inner = width - 2;
            int filled = (int) Math.round(inner * Math.clamp(done, 0, 1)), extra = (int) Math.round(inner * Math.clamp(seen, 0, 1));
            int cursor = pieces("fill", filled, x + 1, y + 1);
            pieces("seen", Math.min(extra, inner - filled), cursor, y + 1);
        }

        int pieces(String kind, int amount, int x, int y) {
            for (int piece = 128; piece >= 1; piece /= 2) {
                while (amount >= piece) {
                    c.image("dex/ui/" + kind + "_" + piece, x, y);
                    x += piece;
                    amount -= piece;
                }
            }
            return x;
        }
    }
}
