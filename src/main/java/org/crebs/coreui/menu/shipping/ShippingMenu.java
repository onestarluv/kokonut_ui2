package org.crebs.coreui.menu.shipping;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.shop.SellPrices;
import org.crebs.coreui.menu.shop.ShopGoods;
import org.crebs.coreui.menu.vanilla.VanillaCanvas;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.crebs.coreui.menu.vanilla.VanillaCanvas.HINT;
import static org.crebs.coreui.menu.vanilla.VanillaCanvas.LABEL;
import static org.crebs.coreui.menu.vanilla.VanillaCanvas.SLOT;

/**
 * The shipping bin screen, Stardew Valley style, in the vanilla container style of the furniture workbench
 * ({@link VanillaCanvas}): opened by right-clicking the Nexo block {@value ShippingBins#NEXO_ID}.
 * Little text: the title, this player's waiting money and the time left; every explanation is a tooltip.
 * <ul>
 *   <li>Title row: 판매 상자 (tooltip: how it works) and, on the right, what this player has waiting in the bin
 *       ({@code $1,234}; tooltip: also the whole bin).</li>
 *   <li>Middle: only the stacks in the player's inventory that have a sell price, packed into 4 rows of 9 in
 *       inventory order (hotbar first). Clicking a stack puts it all in.</li>
 *   <li>Bottom: the last stack this player put into this bin and the time left until it sells ({@code 4:12}).
 *       Clicking it takes it back (only that one, like Stardew).</li>
 * </ul>
 * A dialog cannot take dragged items, so putting in is a click, as in Stardew. The screen is drawn once per click;
 * the countdowns are the time when it was drawn.
 * <p>Item icons ({@code item/<key>}, {@code nexo/<id>} from {@code bundled-nexo-items.yml}) have one font provider,
 * so every slot's top is at y % 9 == 1 (icons at y % 9 == 2; 18 px rows keep that). The panel
 * ({@code tools/shipping_art.py}) already contains the slots; coordinates here must match it.</p>
 */
public final class ShippingMenu {
    static final String ID = "kokonut-shipping";
    static final int WIDTH = 176, HEIGHT = 125;
    static final String PANEL = "shipping/ui/panel_" + WIDTH + "_" + HEIGHT;
    static final int GRID_X = 8, GRID_Y = 19, COLS = 9, ROWS = 4, LAST_X = 8, LAST_Y = 100;
    /** Storage slots of a player inventory: 0-8 hotbar, 9-35 the three rows. */
    static final int STORAGE = 36;
    /** Farther than this from the bin and the screen stops putting things in. */
    static final double REACH = 8;
    /** Money ($, ₩) is never coloured: in tooltips it stays white, on the panel the label grey. */
    private static final TextColor WHITE = TextColor.color(0xFFFFFF),
            GREY = TextColor.color(0xAAAAAA), GREEN = TextColor.color(0x7CD67C);

    /** One drawn stack: its icon glyph, count, name, and price text ({@code null} when it cannot be sold: not listed). */
    public record Stack(String icon, int amount, Component name, @Nullable String price) {}

    /**
     * One frame: the inventory ({@value #STORAGE} storage slots, null for empty), the last stack with the
     * milliseconds left until it sells, this player's waiting money and the whole bin's, and the sale interval ("5분").
     */
    public record View(@Nullable Stack[] inventory, @Nullable Stack last, long lastLeft, String mine, String bin, String interval) {}

    public interface Actions {
        void ship(Player p, int slot);
        void takeBack(Player p);
    }

    private ShippingMenu() {
    }

    /** False while the panel glyph is not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player, String bin) {
        if (!ShippingBins.canPay()) {
            Messages.send(player, "재화 플러그인이 꺼져 있어서 지금은 판매 상자를 쓸 수 없습니다.");
            return true;
        }
        if (!ShippingBins.canSave()) {
            Messages.send(player, "저장 파일에 문제가 있어서 지금은 판매 상자를 쓸 수 없습니다. 관리자에게 알려 주십시오.");
            return true;
        }
        if (!coreUi.getGlyphs().all().containsKey(PANEL)) return false;
        player.playSound(player, Sound.BLOCK_BARREL_OPEN, SoundCategory.BLOCKS, 0.7f, 1.1f);
        show(coreUi, player, bin);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, String bin) {
        if (!player.isOnline()) return;
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        ItemStack[] drawn = new ItemStack[STORAGE];
        ItemStack[] contents = player.getInventory().getStorageContents();
        Stack[] stacks = new Stack[STORAGE];
        for (int i = 0; i < STORAGE && i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType().isAir()) continue;
            drawn[i] = item.clone();
            stacks[i] = stack(g, item);
        }
        long now = System.currentTimeMillis();
        ShippingEntry last = ShippingBins.last(player.getUniqueId(), bin);
        Stack lastStack = last == null ? null : stack(g, ShippingBins.item(last), price(last));
        List<ShippingEntry> waiting = ShippingBins.waiting(bin);
        List<ShippingEntry> mine = waiting.stream().filter(e -> e.owner().equals(player.getUniqueId())).toList();
        View view = new View(stacks, lastStack, last == null ? 0 : last.sellAt() - now,
                ShippingTotals.of(mine).compact(), ShippingTotals.of(waiting).compact(), left(ShippingBins.intervalMillis()));
        coreUi.open(player, build(g, view, new Actions() {
            public void ship(Player p, int slot) { ShippingMenu.ship(coreUi, p, bin, slot, drawn[slot]); }
            public void takeBack(Player p) { ShippingMenu.takeBack(coreUi, p, bin); }
        }));
    }

    private static void ship(CoreUi coreUi, Player player, String bin, int slot, @Nullable ItemStack drawn) {
        if (!ShippingBins.exists(bin)) {
            Messages.send(player, "판매 상자가 없어졌습니다.");
            coreUi.close(player);
            return;
        }
        if (!near(player, bin)) {
            Messages.send(player, "판매 상자에서 너무 멀어졌습니다. 상자 가까이에서 다시 열어 주십시오.");
            coreUi.close(player);
            return;
        }
        ItemStack now = player.getInventory().getItem(slot);
        // The screen shows a snapshot: put in only what is still there, unchanged.
        if (drawn != null && now != null && now.isSimilar(drawn) && now.getAmount() == drawn.getAmount()) {
            if (ShippingBins.ship(player, bin, now.clone())) {
                player.getInventory().setItem(slot, null);
                player.playSound(player, Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 0.8f);
            } else {
                player.playSound(player, Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.5f, 1f);
            }
        }
        show(coreUi, player, bin);
    }

    private static void takeBack(CoreUi coreUi, Player player, String bin) {
        ItemStack item = ShippingBins.takeBack(player, bin);
        if (item != null) {
            for (ItemStack rest : player.getInventory().addItem(item).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
            }
            player.playSound(player, Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 1.3f);
        }
        show(coreUi, player, bin);
    }

    private static boolean near(Player player, String bin) {
        Block block = ShippingBins.block(bin);
        return block != null && block.getWorld().equals(player.getWorld())
                && block.getLocation().add(0.5, 0.5, 0.5).distanceSquared(player.getLocation()) <= REACH * REACH;
    }

    private static Stack stack(Map<String, Glyph> g, ItemStack item) {
        SellPrices.Price price = ShippingBins.price(item);
        String priced = null;
        if (price != null) {
            var currency = price.product().currency();
            priced = ShippingTotals.money(currency, ShippingEntry.round(currency, price.product().price() * item.getAmount()));
        }
        return stack(g, item, priced);
    }

    private static Stack stack(Map<String, Glyph> g, ItemStack item, @Nullable String price) {
        return new Stack(icon(g, item), item.getAmount(), name(item), price);
    }

    private static String price(ShippingEntry entry) {
        return ShippingTotals.money(entry.currency(), entry.total());
    }

    /** {@code nexo/<id>} for flat Nexo items, else the vanilla icon of the item type, else "?". */
    static String icon(Map<String, Glyph> g, ItemStack item) {
        String nexo = item.hasItemMeta() ? ShopGoods.nexoIdOf(item) : null;
        if (nexo != null && usable(g.get("nexo/" + nexo))) return "nexo/" + nexo;
        String vanilla = "item/" + item.getType().getKey().getKey();
        return usable(g.get(vanilla)) ? vanilla : "menu/ui/unknown_item";
    }

    private static boolean usable(@Nullable Glyph glyph) {
        return glyph != null && glyph.supportsOffset(2);
    }

    /** The item's own name; vanilla names stay translatable, so the client shows them in its language. */
    private static Component name(ItemStack item) {
        return item.effectiveName();
    }

    /** "4:12", "0:05": the countdown next to the last stack; never below 0:00. */
    static String clock(long millis) {
        long s = Math.max(0, (millis + 999) / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** "4분 12초", "12초"; never below 0초. */
    static String left(long millis) {
        long s = Math.max(0, (millis + 999) / 1000);
        if (s >= 60 && s % 60 == 0) return (s / 60) + "분";
        return s >= 60 ? (s / 60) + "분 " + (s % 60) + "초" : s + "초";
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. */
    public static CoreMenu build(Map<String, Glyph> g, View view, Actions act) {
        VanillaCanvas c = new VanillaCanvas(g, ID, "판매 상자", WIDTH, HEIGHT);
        c.image(PANEL, 0, 0);

        // Title row: the title explains the bin on hover; this player's waiting money on the right.
        c.text("판매 상자", 8, 6, LABEL);
        c.click(8, 5, c.width("판매 상자"), 10, p -> { }, tip(Component.text("판매 상자"),
                line("아이템을 누르면 상자에 넣습니다.", GREY),
                line("넣은 아이템은 " + view.interval() + "마다 정각에 한꺼번에 팔립니다.", GREY),
                line("(예: 6:00, 6:05, 6:10 … 6:55)", GREY),
                line("마지막에 넣은 것 하나만 되찾을 수 있습니다.", GREY)));
        // The coins stay white (a grey coin turns dark), the digits take the label grey.
        Component mine = ShippingTotals.coins(view.mine(), LABEL);
        int moneyW = TextWidths.width(mine);
        c.b.label("money", mine).position(WIDTH - 8 - moneyW, 6).size(moneyW, 9).add();
        c.click(WIDTH - 8 - moneyW, 5, moneyW, 10, p -> { }, tip(Component.text("판매 대기"),
                line("내 몫 " + view.mine(), WHITE), ShippingTotals.coins("상자 전체 " + view.bin(), GREY)));

        // Only sellable stacks, packed in inventory order; each remembers its inventory slot.
        Stack[] inventory = view.inventory();
        int shown = 0;
        for (int i = 0; i < STORAGE && i < inventory.length && shown < COLS * ROWS; i++) {
            Stack s = inventory[i];
            if (s == null || s.price() == null) continue;
            int x = GRID_X + shown % COLS * SLOT, y = GRID_Y + shown / COLS * SLOT;
            shown++;
            drawStack(c, s, x, y);
            int slot = i;
            c.click(x, y, SLOT, SLOT, p -> act.ship(p, slot), tip(counted(s),
                    line("판매가 " + s.price(), WHITE), line("누르면 판매 상자에 넣습니다", GREEN)));
        }
        if (shown == 0) {
            String none = "팔 수 있는 아이템이 없습니다";
            c.text(none, (WIDTH - c.width(none)) / 2, GRID_Y + 32, HINT);
        }

        // The last stack put in, with its countdown: take it back by clicking.
        Stack last = view.last();
        if (last == null) {
            c.click(LAST_X, LAST_Y, SLOT, SLOT, p -> { }, tip(Component.text("마지막에 넣은 것"),
                    line("상자에 넣은 아이템이 여기 보여요.", GREY)));
        } else {
            drawStack(c, last, LAST_X, LAST_Y);
            String clock = clock(view.lastLeft());
            c.text(clock, LAST_X + SLOT + 4, LAST_Y + 5, HINT);
            c.click(LAST_X, LAST_Y, SLOT + 4 + c.width(clock), SLOT, act::takeBack, tip(counted(last),
                    line(left(view.lastLeft()) + " 뒤 판매 · " + last.price(), WHITE), line("누르면 되찾습니다", GREEN)));
        }
        return c.build();
    }

    private static void drawStack(VanillaCanvas c, Stack s, int slotX, int slotY) {
        String icon = c.g.containsKey(s.icon()) ? s.icon() : "menu/ui/unknown_item";
        c.image(icon, slotX + 1, slotY + 1);
        if (s.amount() > 1) c.count(s.amount(), slotX, slotY, true);
    }

    private static Component line(String text, TextColor color) {
        return Component.text(text, color);
    }

    /** "양파 x64" over the tooltip lines. */
    private static Component counted(Stack s) {
        return s.amount() > 1 ? s.name().append(Component.text(" x" + s.amount(), GREY)) : s.name();
    }

    private static HoverEvent<Component> tip(Component title, Component... lines) {
        Component text = title;
        for (Component l : Arrays.asList(lines)) text = text.append(Component.newline()).append(l);
        return HoverEvent.showText(text);
    }
}
