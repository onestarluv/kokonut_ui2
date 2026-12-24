package org.crebs.coreui.menu.shop;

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
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.kokonut.TitleSearch;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.crebs.coreui.menu.shop.ShopCatalog.Product;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;
import org.crebs.coreui.menu.style.Skin;

import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * The shop in the shared look ({@link Skin}, layout picked by the user): shop name and balances on top; left column =
 * search and 8 product rows with their price, pager; right = the chosen product large, its price and description,
 * quantity, total, balance afterwards and the buy button. Shops only sell to players; players sell through the shipping
 * bin. There are no categories, search narrows the one list (name, Hangul initials, description; see
 * {@link TitleSearch}). Every click rebuilds the frame from an immutable {@link State}.
 *
 * Trades run through Kokonut-Core ({@code ShopTrades}: async currency calls, Core re-checks the balance). The
 * balances shown come from Core's non-blocking {@code CurrencyUtil.snapshot}, which is for display only. The pack holds
 * a large picture ({@code big/<icon>}) and icons for any row position only for products that are on sale
 * ({@link ShopRegistry#pictures}).
 */
public final class ShopMenu {
    static final String ID = "kokonut-shop";
    static final int ROWS = 8, MAX_QUANTITY = 64;
    /** Rows: 22 px every 24 from y 62; the last one ends above the field's seam (256). */
    private static final int LEFT = 14, ROW_X = 8, ROW_W = 190, ROW_Y = 62, ROW_STEP = 24, ROW_H = 22;
    /** Right side: the picture (80 px), the name column, the end of the numbers, the buy button. */
    private static final int PICTURE_X = 225, NAME_X = 320, NAME_W = 146, RIGHT = 224, NUMBERS_END = 379, BUY_X = 394, BUY_Y = 214;
    public static final int PICTURE_Y = 68;

    record State(String query, int page, String selected, int quantity) {
        static final State START = new State("", 0, null, 1);

        State page(int p) { return new State(query, p, null, 1); }
        State select(Product p) { return new State(query, page, p.id(), p.id().equals(selected) ? quantity : 1); }
        State quantity(int q) { return new State(query, page, selected, Math.clamp(q, 1, MAX_QUANTITY)); }
        State search(String q) { return new State(q, 0, null, 1); }
    }

    interface Actions {
        void go(Player p, State next);
        void search(Player p);
        void trade(Player p, Product product, int quantity);
        void close(Player p);
    }

    private ShopMenu() {
    }

    /** Returns false while the shop glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player, ShopCatalog shop) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.SHOP) || !g.containsKey("skin/row_190") || !g.containsKey("menu/bar/coin_gold")) return false;
        player.playSound(player, Sound.BLOCK_BARREL_OPEN, SoundCategory.BLOCKS, 0.5f, 1f);
        show(coreUi, player, shop, State.START);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, ShopCatalog shop, State state) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), shop, state, wallet(coreUi, player), new Actions() {
            public void go(Player p, State next) { show(coreUi, p, shop, next); }
            public void search(Player p) { askQuery(coreUi, p, shop, state); }
            public void trade(Player p, Product product, int quantity) { ShopMenu.trade(coreUi, p, shop, product, quantity, state); }
            public void close(Player p) { coreUi.close(p); }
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

    /** Native dialog with a text field, as on the title screen; "검색" reopens the list filtered. */
    private static void askQuery(CoreUi coreUi, Player player, ShopCatalog shop, State state) {
        coreUi.removeSession(player);
        var once = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
        ActionButton search = ActionButton.builder(Component.text("검색")).width(100)
                .action(DialogAction.customClick((response, audience) -> onMain(coreUi, () -> {
                    String query = Objects.requireNonNullElse(response.getText("query"), "").strip();
                    show(coreUi, player, shop, state.search(query));
                }), once)).build();
        ActionButton cancel = ActionButton.builder(Component.text("취소")).width(100)
                .action(DialogAction.customClick((response, audience) -> onMain(coreUi,
                        () -> show(coreUi, player, shop, state)), once)).build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("상품 검색"))
                        .canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "이름 · 초성 · 설명"), 240)))
                        .inputs(List.of(DialogInput.text("query", Component.text("검색어"))
                                .initial(state.query()).maxLength(32).width(200).build()))
                        .build())
                .type(DialogType.confirmation(search, cancel))));
    }

    private static void onMain(CoreUi coreUi, Runnable task) {
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(coreUi, task);
    }

    /** Real trade through Kokonut-Core ({@code ShopTrades}); redraws with fresh balances if the shop is still open. */
    private static void trade(CoreUi coreUi, Player player, ShopCatalog shop, Product product, int units, State state) {
        if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            Messages.send(player, "재화 플러그인이 꺼져 있어서 지금은 거래할 수 없습니다.");
            return;
        }
        try {
            org.crebs.coreui.menu.kokonut.ShopTrades.buy(coreUi, player, shop, product, units, () -> {
                if (stillOpen(coreUi, player)) show(coreUi, player, shop, state);
            });
        } catch (LinkageError olderCore) {
            Messages.send(player, "재화 플러그인 버전이 맞지 않아 거래할 수 없습니다.");
        }
    }

    private static boolean stillOpen(CoreUi coreUi, Player player) {
        return player.isOnline() && coreUi.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false);
    }

    /**
     * One frame; pure apart from the callbacks, so offline checks and the preview tool can build it with sample data.
     * {@code wallet} is null while Core's snapshot is loading (or Core is off).
     */
    static CoreMenu build(Map<String, Glyph> g, ShopCatalog shop, State state, Wallet wallet, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, "상점", 480, Skin.HEIGHT);
        List<Product> all = shop.products();
        List<Product> shown = TitleSearch.filter(all, state.query(),
                p -> new TitleSearch.Target(p.name(), String.join(" ", p.description())));
        int pages = Math.max(1, (shown.size() + ROWS - 1) / ROWS), page = Math.clamp(state.page(), 0, pages - 1);
        List<Product> rows = shown.subList(Math.min(shown.size(), page * ROWS), Math.min(shown.size(), (page + 1) * ROWS));
        Product selected = shown.stream().filter(p -> p.id().equals(state.selected())).findFirst()
                .orElse(rows.isEmpty() ? null : rows.getFirst());

        // Shop name, balances, close.
        Skin.field(c.b, g, Skin.Field.SHOP);
        Skin.tabs(c.b, g, LEFT, List.of(Skin.Tab.open(shop.name())));
        Skin.close(c.b, g, 472, act::close);
        if (wallet != null) {
            int x = 450;
            for (Currency currency : List.of(Currency.KOKONUT, Currency.GOLD, Currency.SILVER))
                x -= money(c, currency, wallet.of(currency), x, Skin.CLOSE_Y, INK) + 10;
        }

        // Left column: search, products, pager.
        boolean searching = !state.query().isEmpty();
        c.image("skin/lens", LEFT, 43);
        c.fitted(searching ? state.query() : "이름 · 초성으로 검색", 27, 42, 148, searching ? INK : DIM);
        c.image("skin/line_180", 12, 55);
        c.click(12, 38, searching ? 164 : 180, 17, act::search, null);
        if (searching) {
            c.image("menu/bar/close", 180, 43);
            c.click(177, 38, 15, 17, p -> act.go(p, state.search("")), null, true);
        }
        if (shown.isEmpty()) c.text(all.isEmpty() ? "준비된 상품이 없습니다" : "검색 결과가 없습니다", LEFT, 69, DIM);
        for (int i = 0; i < rows.size(); i++) {
            Product p = rows.get(i);
            int y = ROW_Y + i * ROW_STEP;
            boolean picked = p == selected, shortOf = wallet != null && wallet.of(p.currency()) < p.price();
            if (picked) c.image("skin/row_190", ROW_X, y);
            icon(c, p, ROW_X + 10, y + 3);
            int priceW = money(c, p.currency(), p.price(), 184, y + 7, shortOf ? RED : picked ? INK : BODY);
            c.fitted(p.name(), ROW_X + 33, y + 7, 184 - priceW - 6 - (ROW_X + 33), picked ? INK : BODY);
            c.click(ROW_X, y, ROW_W, ROW_H, pl -> act.go(pl, state.select(p)),
                    HoverEvent.showText(Component.text(p.name() + " · 1개 " + p.currency().format(p.price()) + " " + p.currency().label)));
        }
        if (pages > 1) {
            c.centered((page + 1) + " / " + pages, 78, 40, 259, BODY);
            if (page > 0) {
                c.image("skin/prev", 73, 259);
                c.click(66, 254, 18, 18, pl -> act.go(pl, state.page(page - 1)), null, true);
            }
            if (page + 1 < pages) {
                c.image("skin/next", 119, 259);
                c.click(112, 254, 18, 18, pl -> act.go(pl, state.page(page + 1)), null, true);
            }
        }
        if (selected == null) return c.build();

        // The chosen product.
        Glyph picture = g.get("big/" + ShopRegistry.picture(selected));
        c.image("skin/stage", 199, 50);
        if (picture != null) c.image(picture.id(), PICTURE_X, PICTURE_Y);
        else icon(c, selected, PICTURE_X + 32, 101);
        c.big(selected.name(), NAME_X, 64, NAME_W, INK);
        double balance = wallet == null ? Double.NaN : wallet.of(selected.currency());
        c.image(coin(selected.currency()), NAME_X, 86);
        c.text(selected.currency().format(selected.price()), NAME_X + 11, 86, wallet != null && balance < selected.price() ? RED : BODY);
        List<String> lines = selected.description().stream().flatMap(line -> c.wrap(line, NAME_W).stream()).toList();
        for (int i = 0; i < lines.size() && i < 5; i++) c.text(lines.get(i), NAME_X, 105 + i * 12, BODY);

        // Quantity (item count), total, balance afterwards, buy.
        int q = Math.min(state.quantity(), MAX_QUANTITY), y = 181;
        c.image("skin/line_248", RIGHT, 170);
        c.text("수량", RIGHT, y + 6, DIM);
        step(c, "-10", 252, 26, y, q > 1 ? pl -> act.go(pl, state.quantity(q - 10)) : null);
        step(c, "-", 281, 20, y, q > 1 ? pl -> act.go(pl, state.quantity(q - 1)) : null);
        Component number = TextWidths.big(String.valueOf(q), ACCENT);
        c.label(number, 316 - TextWidths.width(number) / 2, y + 3);
        step(c, "+", 330, 20, y, q < MAX_QUANTITY ? pl -> act.go(pl, state.quantity(q + 1)) : null);
        step(c, "+10", 353, 26, y, q < MAX_QUANTITY ? pl -> act.go(pl, state.quantity(q + 10)) : null);

        double total = selected.price() * q;
        boolean ok = wallet != null && balance >= total;
        c.text("합계", RIGHT, 216, DIM);
        money(c, selected.currency(), total, NUMBERS_END, 216, wallet != null && !ok ? RED : INK);
        c.text("구매 후 잔액", RIGHT, 232, DIM);
        if (ok) money(c, selected.currency(), balance - total, NUMBERS_END, 232, INK);
        else if (wallet != null) {
            c.right("부족", NUMBERS_END, 232, RED);
            money(c, selected.currency(), total - balance, NUMBERS_END - c.width("부족") - 4, 232, RED);
        }
        c.image(ok ? "skin/go_78" : "skin/go_78_off", BUY_X, BUY_Y);
        c.centered(wallet == null ? "잔액 확인 중" : ok ? "구매하기" : "잔액 부족", BUY_X, 78, BUY_Y + 9, ok ? Skin.DARK : wallet == null ? DIM : RED);
        if (ok) c.click(BUY_X, BUY_Y, 78, 26, pl -> act.trade(pl, selected, q), null, true);
        return c.build();
    }

    private static String coin(Currency currency) {
        return "menu/bar/coin_" + currency.name().toLowerCase(Locale.ROOT);
    }

    /** The currency's coin and the amount, ending at {@code right}; returns the width. */
    private static int money(BookCanvas c, Currency currency, double amount, int right, int y, TextColor color) {
        String value = currency.format(amount);
        int width = 11 + c.width(value);
        c.image(coin(currency), right - width, y);
        c.text(value, right - width + 11, y, color);
        return width;
    }

    /** A quantity button; pale and dead when {@code onClick} is null. */
    private static void step(BookCanvas c, String label, int x, int width, int y, Consumer<Player> onClick) {
        c.image("skin/btn_" + width + (onClick == null ? "_off" : ""), x, y);
        c.centered(label, x, width, y + 6, onClick == null ? DIM : INK);
        if (onClick != null) c.click(x, y, width, 20, onClick, null, true);
    }

    /** The product's 16 px icon, or "?" when the pack does not have it for this place. */
    private static void icon(BookCanvas c, Product p, int x, int y) {
        Glyph icon = c.g.get(String.valueOf(ShopRegistry.picture(p)));
        c.image(icon != null && icon.supportsOffset(Math.floorMod(y, 9)) ? icon.id() : "menu/ui/unknown_item", x, y);
    }
}
