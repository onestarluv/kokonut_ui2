package org.crebs.coreui.menu.trade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.shipping.ShippingTotals;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.trade.TradeBoard.Goods;
import org.crebs.coreui.menu.trade.TradeBoard.Ship;
import org.crebs.coreui.menu.trade.TradeBoard.State;
import org.crebs.coreui.menu.trade.TradeBoard.Upgrade;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * The trade screens ({@code /coreui trade [list|reroll|upgrade] [player]}, opened by the trade NPC): a row per ship with
 * its four goods and what it is at (reward, time left, 3골드 받기, price of a locked one), the reroll and the upgrades.
 * <p>
 * The board is {@link TradeBoard#sample()} for now, and no button moves money or items: they answer that trade is not
 * open yet. Balances are Core's display snapshot. Pictures: {@code tools/trade_art.py}.
 */
public final class TradeMenu {
    static final String ID = "kokonut-trade";
    /** Texts in a row stand 4 to 7 (mod 9) px under its top, so that no row puts one on a clipped line (BookCanvas). */
    /** Rows end above the field's seam at y 256: its lower tiles are painted over anything that crosses it. */
    static final int ROW_W = 425, ROW_Y = 36, ROW_STEP = 44, ROW_H = 41, UP_Y = 40, UP_STEP = 72, UP_H = 64;
    static final int GOODS_X = LEFT + 56, GOODS_STEP = 72, NAME_W = 46, SIDE_R = LEFT + ROW_W - 8, SIDE_W = 64, SIDE_X = SIDE_R - SIDE_W;
    /** Goods that have left are drawn dark. */
    private static final TextColor AWAY = TextColor.color(0x707880);

    public enum Page {
        LIST("무역 목록"), REROLL("리롤"), UPGRADE("업그레이드");

        final String label;

        Page(String label) { this.label = label; }

        /** The command's word for it, or null. */
        public static Page of(String word) {
            for (Page page : values()) if (page.word().equals(word.toLowerCase(Locale.ROOT))) return page;
            return null;
        }

        public String word() { return name().toLowerCase(Locale.ROOT); }
    }

    public interface Actions {
        void page(Player p, Page page);
        void claim(Player p, int ship);
        void reroll(Player p);
        void upgrade(Player p, Upgrade upgrade);
        void close(Player p);
    }

    private TradeMenu() {
    }

    /** False while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player, Page page) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.ONE) || !g.containsKey("trade/row_0")) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.NEUTRAL, 0.7f, 1f);
        show(coreUi, player, page);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, Page page) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), TradeBoard.sample(), wallet(coreUi, player), page, new Actions() {
            public void page(Player p, Page next) { show(coreUi, p, next); }
            public void claim(Player p, int ship) { notYet(p); }
            public void reroll(Player p) { notYet(p); }
            public void upgrade(Player p, Upgrade upgrade) { notYet(p); }
            public void close(Player p) { coreUi.close(p); }
            private void notYet(Player p) {
                coreUi.close(p);
                Messages.send(p, "무역은 아직 준비 중입니다.");
            }
        }));
    }

    private static Wallet wallet(CoreUi coreUi, Player player) {
        if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) return null;
        try {
            return org.crebs.coreui.menu.kokonut.CoreBalance.wallet(player.getUniqueId()).orElse(null);
        } catch (LinkageError olderCore) {
            return null;
        }
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. {@code wallet} null = still loading. */
    public static CoreMenu build(Map<String, Glyph> g, TradeBoard board, Wallet wallet, Page page, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, page.label);
        List<Skin.Tab> tabs = new ArrayList<>();
        for (Page p : Page.values()) tabs.add(p == page ? Skin.Tab.open(p.label) : new Skin.Tab(p.label, who -> act.page(who, p)));
        c.chrome(Skin.Field.ONE, act::close, tabs.toArray(Skin.Tab[]::new));
        int x = right(c, "$" + (wallet == null ? "…" : NUMBER.format(Math.floor(wallet.silver()))), RIGHT + PAGE - 24, Skin.CLOSE_Y, INK);
        right(c, "₩" + (wallet == null ? "…" : NUMBER.format(wallet.gold())), x - 10, Skin.CLOSE_Y, INK);

        double silver = wallet == null ? -1 : wallet.silver();
        switch (page) {
            case LIST -> list(c, board, silver, act);
            case REROLL -> reroll(c, board, silver, act);
            case UPGRADE -> upgrades(c, board, silver, act);
        }
        return c.build();
    }

    private static void list(BookCanvas c, TradeBoard board, double silver, Actions act) {
        boolean next = true;  // only the first locked ship can be opened
        for (int i = 0; i < board.ships().size(); i++) {
            Ship ship = board.ships().get(i);
            int y = ROW_Y + i * ROW_STEP;
            boolean locked = ship.state() == State.LOCKED;
            row(c, ship.state() == State.READY ? "on" : locked ? "off" : null, y);
            c.text(ship.number() + "번 배", LEFT + 10, y + (locked ? 16 : 7), locked ? DIM : INK);
            if (locked) {
                c.text("잠김", GOODS_X, y + 16, DIM);
                int level = ship.number() - 3;  // two ships are open from the start
                right(c, "$" + NUMBER.format(Upgrade.SLOTS.cost(level)), next ? SIDE_X - 10 : SIDE_R, y + 16, DIM);
                if (next) button(c, Upgrade.SLOTS.action, false, board.upgradeBlocked(Upgrade.SLOTS, silver) != null, SIDE_X, y + 10,
                        p -> act.upgrade(p, Upgrade.SLOTS));
                next = false;
                continue;
            }
            int placed = ship.placed();
            c.text(placed + "/" + TradeBoard.GOODS, LEFT + 10, y + 22, placed == TradeBoard.GOODS ? GREEN : DIM);
            goods(c, ship, y, true);
            switch (ship.state()) {
                case WAITING -> {
                    c.right(TradeBoard.time(ship.left()), SIDE_R, y + 7, GOLD);
                    gauge(c, gone(ship), SIDE_X, y + 24);
                }
                case READY -> button(c, TradeBoard.REWARD_GOLD + "골드 받기", true, false, SIDE_X, y + 10, p -> act.claim(p, ship.number()));
                default -> {
                    c.text("보상", SIDE_X, y + 16, DIM);
                    right(c, "₩" + TradeBoard.REWARD_GOLD, SIDE_R, y + 16, GOLD);
                }
            }
        }
    }

    /** Pixels of the 62 px gauge the wait has filled. */
    static int gone(Ship ship) {
        return ship.total() <= 0 ? 0 : (int) Math.clamp((SIDE_W - 2) * (ship.total() - ship.left()) / ship.total(), 0, SIDE_W - 2);
    }

    /** The travel screen's gauge ({@code TravelMenu.gauge}) in gold: frame, fill, its bright end, quarter marks. */
    private static void gauge(BookCanvas c, int fill, int x, int y) {
        c.image("trade/gauge", x, y);
        int cursor = x + 1;
        for (int piece = 32, left = fill; piece >= 1; piece /= 2) for (; left >= piece; left -= piece, cursor += piece) c.image("trade/fill_" + piece, cursor, y);
        if (fill > 0) c.image("trade/end", cursor - 1, y);
        c.image("trade/marks", x, y);
    }

    /** The four goods of a ship; with {@code details} their amounts and which boxes stand on it. */
    private static void goods(BookCanvas c, Ship ship, int y, boolean details) {
        boolean away = ship.state() == State.WAITING;
        for (int i = 0; i < ship.goods().size(); i++) {
            Goods goods = ship.goods().get(i);
            int x = GOODS_X + i * GOODS_STEP;
            c.image("dex/ui/slot_normal", x, y + 10);
            c.image(c.g.containsKey(goods.icon()) ? goods.icon() : "menu/ui/unknown_item", x + 2, y + 12, away ? AWAY : null);
            c.fitted(goods.name(), x + 24, y + (details ? 7 : 16), NAME_W, away ? DIM : INK);
            if (!details) continue;
            c.text(goods.amount() + "개", x + 24, y + 22, DIM);
            if (goods.placed()) c.image("skill/ui/check", x + 14, y + 25);
        }
    }

    private static void reroll(BookCanvas c, TradeBoard board, double silver, Actions act) {
        int y = ROW_Y;
        for (Ship ship : board.ships()) {
            if (ship.state() == State.LOCKED) continue;
            boolean open = ship.state() == State.OPEN;
            row(c, open ? null : "off", y);
            c.text(ship.number() + "번 배", LEFT + 10, y + 16, open ? INK : DIM);
            if (open) {
                goods(c, ship, y, false);
                if (ship.placed() > 0) c.right("박스 회수 필요", SIDE_R, y + 16, RED);
            } else c.right(ship.state() == State.WAITING ? "대기 중" : "보상 대기", SIDE_R, y + 16, DIM);
            y += ROW_STEP;
        }
        String blocked = board.rerollBlocked(silver);
        c.text("비용", LEFT, 264, DIM);
        c.label(ShippingTotals.coins("$" + NUMBER.format(TradeBoard.REROLL_COST), silver >= 0 && silver < TradeBoard.REROLL_COST ? RED : INK), LEFT + 26, 264);
        c.text("다음 리롤", LEFT + 100, 264, DIM);
        c.text(board.rerollLeft() > 0 ? TradeBoard.time(board.rerollLeft()) : "가능", LEFT + 146, 264, board.rerollLeft() > 0 ? INK : GREEN);
        c.button(blocked == null ? "green" : "off", 100, "목록 리롤", LEFT + ROW_W - 100, BUTTON_Y, blocked == null ? INK : DIM, blocked == null ? act::reroll : null);
    }

    private static void upgrades(BookCanvas c, TradeBoard board, double silver, Actions act) {
        for (Upgrade upgrade : Upgrade.values()) {
            int y = UP_Y + upgrade.ordinal() * UP_STEP, level = board.level(upgrade);
            c.image("trade/up_0", LEFT, y);
            c.image("trade/up_1", LEFT + 213, y);
            c.text(upgrade.label, LEFT + 12, y + 16, INK);
            for (int i = 0; i < upgrade.max(); i++) c.image(i < level ? "trade/step_on" : "trade/step_off", LEFT + 12 + i * 17, y + 36);
            c.text(level + "/" + upgrade.max(), LEFT + 105, y + 36, DIM);
            c.text(upgrade.effect(level), LEFT + 174, y + 27, level == upgrade.max() ? GREEN : DIM);
            String blocked = board.upgradeBlocked(upgrade, silver);
            if (level == upgrade.max()) {
                c.right(blocked, SIDE_R, y + 27, DIM);
                continue;
            }
            c.image("skin/next", LEFT + 215, y + 28);
            c.text(upgrade.effect(level + 1), LEFT + 231, y + 27, GREEN);
            right(c, "$" + NUMBER.format(upgrade.cost(level)), SIDE_X - 10, y + 27, INK);
            button(c, upgrade.action, true, blocked != null, SIDE_X, y + 21, p -> act.upgrade(p, upgrade));
            if (blocked != null) c.right(blocked, SIDE_R, y + 46, RED);
        }
    }

    /** A ship's row, in two pictures (a glyph is at most 256 px wide). {@code kind}: null, "on" or "off". */
    private static void row(BookCanvas c, String kind, int y) {
        String id = kind == null ? "trade/row_" : "trade/row_" + kind + "_";
        c.image(id + 0, LEFT, y);
        c.image(id + 1, LEFT + 213, y);
    }

    /** 64 px wide: white for the main action, grey for a lesser one, dim and dead when {@code off}. */
    private static void button(BookCanvas c, String label, boolean main, boolean off, int x, int y, java.util.function.Consumer<Player> onClick) {
        c.image(off ? "trade/btn_off" : main ? "trade/btn_main" : "dex/ui/btn_paper_64", x, y);
        c.centered(label, x, SIDE_W, y + 6, off ? DIM : main ? Skin.DARK : INK);
        if (!off) c.click(x, y, SIDE_W, 20, onClick, null, true);
    }

    /** An amount with its coin ($ silver, ₩ gold) ending at {@code rightX}; returns where it starts. */
    private static int right(BookCanvas c, String money, int rightX, int y, TextColor color) {
        Component text = ShippingTotals.coins(money, color);
        int x = rightX - TextWidths.width(text);
        c.label(text, x, y);
        return x;
    }
}
