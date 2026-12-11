package org.crebs.coreui.menu.dex;

import org.crebs.coreui.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.dex.DexCatalog.*;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.shipping.ShippingTotals;
import org.crebs.coreui.menu.style.ThemeColour;

import java.util.*;
import java.util.function.Consumer;

/**
 * Book-style item dex (categories: 광물·농작물·식물·물고기·유물·기타) drawn with the bundled {@code dex/...} glyphs.
 * Every click rebuilds the menu from an immutable {@link State}.
 * All sizes are GUI pixels; the book is 456×272 with tabs above it and bookmarks on its right edge.
 */
public final class ItemDexMenu {
    static final int WIDTH = 480, HEIGHT = 292;
    private static final int BOOK_Y = 20, TOP = 31, LEFT = 15, RIGHT = 240, PAGE = 200;
    /** Detail header column right of the 64 px picture; first grid row. */
    private static final int NAME_X = RIGHT + 84, GRID_Y = 57;
    private static final int GRID_COLS = 8, GRID_ROWS = 8, PER_PAGE = GRID_COLS * GRID_ROWS, BUTTON_Y = 258;
    private static final TextColor INK = TextColor.color(0x3B2A1A), DIM = TextColor.color(0x7A6446),
            BODY = TextColor.color(0x5A4630), GREEN = TextColor.color(0x3E7A22), GOLD = TextColor.color(0xA8740A),
            PAPER = TextColor.color(0xF6ECD0),
            WHITE = TextColor.color(0xFFFFFF),
            SILHOUETTE = TextColor.color(0x3A2A1A);

    public enum View { DEX, REWARD }

    public enum Filter {
        ALL("전체"), FOUND("등록"), MISSING("미등록");
        final String label;
        Filter(String label) { this.label = label; }
    }

    /** {@code claimed} holds the collection milestone ids taken this session (entries have no reward of their own). */
    record State(View view, String category, String selected, Filter filter, int page, Set<String> claimed) {
        static State initial(DexCatalog catalog) {
            Category first = catalog.categories().getFirst();
            String selected = firstFound(first);
            return new State(View.DEX, first.key(), selected, Filter.ALL, pageOf(first, selected), Set.of());
        }

        State with(View v) { return new State(v, category, selected, filter, page, claimed); }
        State category(Category c) {
            String first = firstFound(c);
            return new State(view, c.key(), first, Filter.ALL, pageOf(c, first), claimed);
        }
        State select(String id) { return new State(view, category, id, filter, page, claimed); }
        State filter(Filter f) { return new State(view, category, selected, f, 0, claimed); }
        State page(int p) { return new State(view, category, selected, filter, p, claimed); }
        State claim(String id) {
            Set<String> next = new HashSet<>(claimed);
            next.add(id);
            return new State(view, category, selected, filter, page, Set.copyOf(next));
        }
    }

    private ItemDexMenu() {
    }

    /** Returns false while the dex glyphs are not loaded (pack still generating or images removed). */
    public static boolean open(CoreUi coreUi, Player player) {
        if (!coreUi.getGlyphs().all().containsKey("dex/ui/page_0_0")) return false;
        DexCatalog catalog = DexCatalog.sample();
        show(coreUi, player, catalog, State.initial(catalog));
        return true;
    }

    private static void show(CoreUi coreUi, Player player, DexCatalog catalog, State state) {
        coreUi.open(player, build(coreUi, coreUi.getGlyphs().all(), catalog, state));
    }

    /** Builds one frame; {@code coreUi} is only used inside click callbacks, so offline checks may pass null. */
    static CoreMenu build(CoreUi coreUi, Map<String, Glyph> glyphs, DexCatalog catalog, State state) {
        Canvas c = new Canvas(coreUi, glyphs, catalog, state);
        c.frame();
        switch (state.view()) {
            case DEX -> { c.dexList(); c.dexDetail(); }
            case REWARD -> { c.rewardCategory(); c.rewardGlobal(); }
        }
        return c.b.build();
    }

    /** The grid page (filter 전체) that shows {@code id}; 0 when it is not in the category. */
    private static int pageOf(Category category, String id) {
        int index = category.entries().stream().map(Entry::id).toList().indexOf(id);
        return Math.max(0, index) / PER_PAGE;
    }

    /** Opens on the newest registration when there is one, otherwise the first registered entry. */
    private static String firstFound(Category category) {
        return category.entries().stream().filter(e -> e.found() && e.isNew()).map(Entry::id).findFirst()
                .or(() -> category.entries().stream().filter(Entry::found).map(Entry::id).findFirst()).orElse("");
    }

    /** One frame under construction; small helpers keep element ids unique. */
    private static final class Canvas {
        final CoreUi coreUi;
        final Map<String, Glyph> g;
        final DexCatalog catalog;
        final State state;
        final Category category;
        final CoreMenuBuilder b;
        int ids;

        Canvas(CoreUi coreUi, Map<String, Glyph> g, DexCatalog catalog, State state) {
            this.coreUi = coreUi;
            this.g = g;
            this.catalog = catalog;
            this.state = state;
            this.category = catalog.category(state.category());
            this.b = CoreMenu.builder("item-dex").title(Component.text("도감"))
                    .theme(ThemeColour.DARK).noBackground().size(WIDTH, HEIGHT);
        }

        // ------------------------------------------------------------ shared chrome
        void frame() {
            // CoreUi paints text line by line and every dex glyph hangs from the line its top is on, so elements
            // whose top is lower are painted later (on top). The lower book tiles start on a line boundary (y=153).
            for (int col = 0; col < 2; col++) {
                image("ui/page_0_" + col, col * 228, BOOK_Y);
                image("ui/page_1_" + col, col * 228, BOOK_Y + 133);
            }
            List<Category> cats = catalog.categories();
            for (int i = 0; i < cats.size(); i++) {
                Category cat = cats.get(i);
                boolean active = state.view() == View.DEX && cat.key().equals(category.key());
                int x = 16 + i * 60;
                image("ui/tab_" + cat.key() + (active ? "_on" : "_off"), x, 0);
                image("item/" + cat.icon(), x + 4, 2);
                text(cat.label(), x + 22, 6, WHITE);
                // The book (top line 2) is painted after the tab, so a strip on that line reconnects the active tab.
                if (active) image("ui/tab_" + cat.key() + "_join", x + 1, BOOK_Y);
                click(x, 0, 56, 20, p -> go(p, state.with(View.DEX).category(cat)));
            }
            image("ui/close", 432, 0);
            click(432, 0, 20, 20, p -> coreUi.close(p));
            // Bookmarks: {glyph name, vanilla item icon}. The active one sticks out 4px further.
            String[][] marks = {{"dex", "knowledge_book"}, {"reward", "nether_star"}};
            for (int i = 0; i < marks.length; i++) {
                View view = View.values()[i];
                boolean active = state.view() == view;
                int y = 34 + i * 24, width = active ? 26 : 22;
                image("ui/bookmark_" + marks[i][0] + (active ? "_on" : "_off"), 454, y);
                image("item/" + marks[i][1], 454 + width - 19, y + 2);
                click(454, y, width, 20, p -> go(p, state.with(view)));
            }
        }

        // ------------------------------------------------------------ dex
        void dexList() {
            text(category.label() + " 도감", LEFT, TOP, INK);
            long seen = category.entries().stream().filter(e -> e.status() == Status.SEEN).count();
            right("등록 " + category.registered() + " · 미획득 " + seen + " / " + category.total(), LEFT + PAGE, TOP, DIM);
            progress(LEFT, 44, 200, category.registered() / (double) category.total(), seen / (double) category.total());

            List<Entry> slots = filtered();
            int pages = Math.max(1, (slots.size() + PER_PAGE - 1) / PER_PAGE);
            int page = Math.min(state.page(), pages - 1);
            for (int i = 0; i < PER_PAGE; i++) {
                int index = page * PER_PAGE + i;
                if (index >= slots.size()) break;
                Entry entry = slots.get(index);
                // Rows every 24 px from y=57: the gap between rows 4 and 5 holds the y=153 tile seam, so no slot spans it.
                int x = LEFT + 6 + (i % GRID_COLS) * 24, y = GRID_Y + (i / GRID_COLS) * 24;
                if (entry == null) {
                    image("ui/slot_locked", x, y);
                    continue;
                }
                boolean selected = entry.id().equals(state.selected());
                if (entry.status() == Status.LOCKED) {
                    // Not discovered yet: the "?" slot, still selectable (its page shows only "???").
                    image(selected ? "ui/slot_selected" : "ui/slot_locked", x, y);
                    if (selected) centered("?", x, 20, y + 6, DIM);
                    click(x, y, 20, 20, p -> go(p, state.select(entry.id())));
                    continue;
                }
                image(selected ? "ui/slot_selected" : "ui/slot_normal", x, y);
                image("item/" + entry.icon(), x + 2, y + 2, entry.found() ? null : SILHOUETTE);
                click(x, y, 20, 20, p -> go(p, state.select(entry.id())));
            }
            if (category.entries().isEmpty()) {
                centered("샘플 데이터는 광물·물고기만 있습니다", LEFT, PAGE, 160, DIM);
            }

            for (int i = 0; i < Filter.values().length; i++) {
                Filter filter = Filter.values()[i];
                boolean on = filter == state.filter();
                button(on ? "dark" : "paper", 36, filter.label, LEFT + i * 40, BUTTON_Y, on ? PAPER : INK,
                        p -> go(p, state.filter(filter)));
            }
            button("paper", 20, "<", LEFT + 132, BUTTON_Y, INK, p -> go(p, state.page(Math.max(0, page - 1))));
            centered((page + 1) + "/" + pages, LEFT + 152, 28, BUTTON_Y + 6, INK);
            button("paper", 20, ">", LEFT + 180, BUTTON_Y, INK, p -> go(p, state.page(Math.min(pages - 1, page + 1))));
        }

        /** Entries for the grid in dex order; null marks a not-yet-discovered slot. */
        List<Entry> filtered() {
            List<Entry> all = new ArrayList<>(category.entries());
            while (all.size() < category.total()) all.add(null);
            return switch (state.filter()) {
                case ALL -> all;
                case FOUND -> all.stream().filter(e -> e != null && e.found()).toList();
                case MISSING -> all.stream().filter(e -> e == null || !e.found()).toList();
            };
        }

        void dexDetail() {
            Entry e = category.entries().stream().filter(x -> x.id().equals(state.selected())).findFirst().orElse(null);
            if (e == null) {
                centered("아직 기록된 아이템이 없습니다", RIGHT, PAGE, 140, DIM);
                return;
            }
            boolean found = e.found();
            int no = category.entries().indexOf(e) + 1;
            // Header straight on the page: the 64 px picture in a 76 px slot (tools/dex_fish.py) on the left; number,
            // big bold name and grade beside it. The frame is added first: same text line, so the picture paints over it.
            image("portrait_frame", RIGHT, TOP);
            if (e.status() != Status.LOCKED) image("portrait/" + e.icon(), RIGHT + 6, TOP + 6, found ? null : SILHOUETTE);
            else centered("?", RIGHT, 76, TOP + 34, DIM);
            text(String.format("No.%03d", no), NAME_X, TOP + 13, DIM);
            if (!found) right("미획득", RIGHT + PAGE, TOP + 13, DIM);
            else if (e.isNew()) right("NEW", RIGHT + PAGE, TOP + 13, GOLD);
            // Names are pre-drawn larger than text (tools/dex_fish.py: dex/name/<icon>); other entries use bold text.
            String nameGlyph = "dex/name/" + (e.status() == Status.LOCKED ? "unknown" : e.icon());
            if (g.containsKey(nameGlyph)) image(nameGlyph.substring(4), NAME_X, TOP + 31, INK);
            else label(Component.text(e.name(), INK, TextDecoration.BOLD), NAME_X, TOP + 32);
            // The grade in its Nexo name colour with a darker copy 1 px down-right, like the game's text shadow, so
            // even white (커먼) reads on the page.
            if (e.colour() < 0) {
                text(e.rarityLabel(), NAME_X, TOP + 51, DIM);
            } else {
                text(e.rarityLabel(), NAME_X + 1, TOP + 52, TextColor.color((e.colour() & 0xFCFCFC) >> 2));
                text(e.rarityLabel(), NAME_X, TOP + 51, TextColor.color(e.colour()));
            }

            // The page runs top to bottom: header, description, then where / how / price as label-over-value blocks
            // split by rules, down to the left page's button row. Everything above the y=153 tile seam ends by 153.
            image("rule", RIGHT, 112);
            if (found) {
                for (int i = 0; i < e.description().size(); i++) text(e.description().get(i), RIGHT, 119 + i * 12, BODY);
            } else {
                text("아직 획득하지 못했다.", RIGHT, 119, DIM);
            }
            image("rule", RIGHT, 150);
            // Where, how and the price stay hidden until the first catch.
            String[] labels = {"획득처", "획득 방법", "판매가"};
            for (int i = 0; i < labels.length; i++) {
                int y = 158 + i * 33;
                text(labels[i], RIGHT, y, DIM);
                if (!found) text("???", RIGHT, y + 12, DIM);
                if (i < labels.length - 1) image("rule", RIGHT, y + 26);
            }
            if (found) {
                text(e.where(), RIGHT, 170, INK);
                text(e.how(), RIGHT, 203, INK);
                if (e.sell().isEmpty()) text("-", RIGHT, 236, INK);
                else label(ShippingTotals.coins(e.sell(), INK), RIGHT, 236);
            } else {
                button("paper", 52, "획득 힌트", RIGHT + PAGE - 52, BUTTON_Y, INK,
                        p -> Messages.send(p, e.name() + " · " + e.description().getFirst()));
            }
        }

        // ------------------------------------------------------------ rewards
        void rewardCategory() {
            text("수집 보상 · " + category.label(), LEFT, TOP, INK);
            right("등록 " + category.registered() + " / " + category.total(), LEFT + PAGE, TOP, DIM);
            if (category.milestones().isEmpty()) {
                centered("이 카테고리의 보상은 준비 중입니다", LEFT, PAGE, 120, DIM);
                return;
            }
            milestones(category.milestones(), LEFT, 49);
        }

        void rewardGlobal() {
            text("전체 도감 보상", RIGHT, TOP, INK);
            right("전체 " + catalog.registered() + " / " + catalog.total(), RIGHT + PAGE, TOP, DIM);
            milestones(catalog.globalMilestones(), RIGHT, 49);
            int left = claimable();
            text("받을 수 있는 보상 " + left + "개", RIGHT, 162, left > 0 ? GREEN : DIM);
            if (left > 0) {
                button("green", 100, "모두 받기 (" + left + ")", RIGHT + 100, BUTTON_Y, WHITE, p -> {
                    State next = state;
                    for (Category cat : catalog.categories())
                        for (Milestone m : cat.milestones())
                            if (isClaimable(m)) next = next.claim(m.id());
                    for (Milestone m : catalog.globalMilestones()) if (isClaimable(m)) next = next.claim(m.id());
                    Messages.send(p, "보상 " + left + "개를 받았습니다 (샘플)");
                    go(p, next);
                });
            } else {
                button("off", 100, "모두 받음", RIGHT + 100, BUTTON_Y, DIM, null);
            }
        }

        void milestones(List<Milestone> list, int x, int y) {
            for (Milestone m : list) {
                boolean locked = m.state() == MilestoneState.LOCKED;
                image("ui/slot_normal", x, y);
                image("item/" + m.icon(), x + 2, y + 2);
                boolean claimable = isClaimable(m);
                text(m.title(), x + 26, y + 1, locked ? DIM : claimable ? GREEN : INK);
                text(m.reward(), x + 26, y + 12, DIM);
                if (claimable) {
                    button("green", 46, "받기", x + 154, y, WHITE, p -> {
                        Messages.send(p, m.title() + " 보상: " + m.reward() + " (샘플)");
                        go(p, state.claim(m.id()));
                    });
                } else {
                    String label = m.state() == MilestoneState.DONE || state.claimed().contains(m.id()) ? "완료"
                            : locked ? "잠김" : m.progress() + "/" + m.goal();
                    button("off", 46, label, x + 154, y, DIM, null);
                }
                y += 26;
            }
        }

        boolean isClaimable(Milestone m) {
            return m.state() == MilestoneState.CLAIMABLE && !state.claimed().contains(m.id());
        }

        int claimable() {
            int count = 0;
            for (Category cat : catalog.categories()) for (Milestone m : cat.milestones()) if (isClaimable(m)) count++;
            for (Milestone m : catalog.globalMilestones()) if (isClaimable(m)) count++;
            return count;
        }

        // ------------------------------------------------------------ primitives
        void go(Player player, State next) {
            coreUi.open(player, build(coreUi, coreUi.getGlyphs().all(), catalog, next));
        }

        void image(String name, int x, int y) {
            image(name, x, y, null);
        }

        /** {@code tint} multiplies the image colours; {@link #SILHOUETTE} turns an item into a dark shape. */
        void image(String name, int x, int y, TextColor tint) {
            Glyph glyph = Objects.requireNonNull(g.get("dex/" + name), "missing glyph dex/" + name);
            var element = b.glyph("img" + ids++, glyph).position(x, y);
            if (tint != null) element.tint(tint);
            element.add();
        }

        void click(int x, int y, int w, int h, Consumer<Player> onClick) {
            b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick).add();
        }

        void text(String value, int x, int y, TextColor color) {
            Component text = Component.text(value, color);
            b.label("txt" + ids++, text).position(x, y)
                    .size(Math.max(1, Math.min(TextWidths.width(text), WIDTH - x)), 9).add();
        }

        void right(String value, int rightX, int y, TextColor color) {
            text(value, rightX - TextWidths.width(Component.text(value)), y, color);
        }

        void label(Component text, int x, int y) {
            b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(TextWidths.width(text), WIDTH - x)), 9).add();
        }

        void right(Component text, int rightX, int y) {
            int width = TextWidths.width(text), x = rightX - width;
            b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(width, WIDTH - x)), 9).add();
        }

        void centered(String value, int x, int width, int y, TextColor color) {
            text(value, x + (width - TextWidths.width(Component.text(value))) / 2, y, color);
        }

        /** A pre-drawn button glyph with centred text; a null action draws it without a hotspot (disabled). */
        void button(String kind, int width, String label, int x, int y, TextColor color, Consumer<Player> onClick) {
            image("ui/btn_" + kind + "_" + width, x, y);
            centered(label, x, width, y + 6, color);
            if (onClick != null) b.hotspot("hit" + ids++).position(x, y).size(width, 20).onClick(onClick).framed().add();
        }

        /** Bar background plus power-of-two fill pieces (green = registered, tan = seen only). */
        void progress(int x, int y, int width, double done, double seen) {
            image("ui/bar_" + width, x, y);
            int inner = width - 2, cursor = x + 1;
            int filled = (int) Math.round(inner * Math.clamp(done, 0, 1));
            int extra = (int) Math.round(inner * Math.clamp(seen, 0, 1));
            cursor = pieces("fill", Math.min(filled, inner), cursor, y + 1);
            pieces("seen", Math.min(extra, inner - filled), cursor, y + 1);
        }

        int pieces(String kind, int amount, int x, int y) {
            for (int piece = 128; piece >= 1; piece /= 2) {
                while (amount >= piece) {
                    image("ui/" + kind + "_" + piece, x, y);
                    x += piece;
                    amount -= piece;
                }
            }
            return x;
        }
    }
}
