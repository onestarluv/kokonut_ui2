package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.currency.CurrencyChangeContext;
import kr.gomsv.kokonutCore.api.util.CurrencyUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.menu.shop.ShopCatalog;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.crebs.coreui.menu.shop.ShopCatalog.Mode;
import org.crebs.coreui.menu.shop.ShopCatalog.Product;
import org.crebs.coreui.menu.shop.SellTiers;
import org.crebs.coreui.menu.shop.ShopGoods;
import org.crebs.coreui.menu.shop.ShopRegistry;

import java.util.*;
import java.util.logging.Level;

/**
 * Shop trades through Kokonut-Core's currency API. Core's take/add calls hit the database, so they run off the main
 * thread (as Core's own /재화 command does); inventory changes stay on the main thread.
 * <ul>
 *   <li>Buy: check inventory space → take the currency (Core refuses when the balance is short) → give the items.
 *       If the player left in between, the payment is refunded.</li>
 *   <li>Sell: take the plain items from the storage slots → add the currency. If paying fails the items go back.</li>
 * </ul>
 * One trade per player at a time. Only load this class after confirming Kokonut-Core is enabled.
 */
public final class ShopTrades {
    private static final Set<UUID> BUSY = new HashSet<>();

    private ShopTrades() {
    }

    public static boolean busy(Player player) {
        return BUSY.contains(player.getUniqueId());
    }

    /** Trades {@code units} single items; {@code done} runs on the main thread when it has finished (or failed). */
    public static void trade(CoreUi plugin, Player player, ShopCatalog shop, Product product, int units, Runnable done) {
        if (units < 1) { done.run(); return; }
        if (!BUSY.add(player.getUniqueId())) return;
        int count = units;
        double total = total(product.currency(), product.price() * units);
        UUID id = player.getUniqueId();
        var context = new CurrencyChangeContext("shop:" + shop.id(),
                "상점 " + shop.mode().verb + " " + shop.name() + " · " + product.name() + " " + count + "개", id);
        if (shop.mode() == Mode.SELL) { sell(plugin, player, shop, product, count, total, context, done); return; }
        ItemStack plain = ShopGoods.create(product);
        if (plain == null) {
            finish(player, false, "지금은 이 상품을 살 수 없습니다. 잠시 후 다시 시도해 주십시오.", done);
            return;
        }
        {
            if (space(player.getInventory(), plain) < count) {
                finish(player, false, "인벤토리 공간이 부족합니다. " + count + "개가 들어갈 자리를 비워 주십시오.", done);
                return;
            }
            async(plugin, () -> take(id, product.currency(), total, context), (paid, error) -> {
                if (error != null) { finish(player, false, "결제 중 오류가 났습니다. 잠시 후 다시 시도해 주십시오.", done); return; }
                if (!paid) { finish(player, false, product.currency().label + "이(가) 부족합니다.", done); return; }
                if (!player.isOnline()) { refund(plugin, id, product.currency(), total, shop); BUSY.remove(id); return; }
                give(player, plain, count);
                QuestHooks.progress(id, "shop_buy", 1);
                finish(player, true, product.name() + " " + count + "개를 샀습니다. (-" + product.currency().format(total) + " " + product.currency().label + ")", done);
            });
        }
    }

    /**
     * Sell: take the matching items, then (off the main thread) count the base total towards today's sales when the
     * shop is tiered and pay what the tiers allow. If paying fails the sales count is undone and the same items go back.
     */
    private static void sell(CoreUi plugin, Player player, ShopCatalog shop, Product product, int count, double gross,
                             CurrencyChangeContext context, Runnable done) {
        UUID id = player.getUniqueId();
        List<ItemStack> taken = ShopGoods.remove(player.getInventory(), product, count);
        if (taken == null) {
            finish(player, false, product.name() + "이(가) " + count + "개 필요합니다.", done);
            return;
        }
        boolean tiered = shop.tieredFor(product);
        SellTiers tiers = ShopRegistry.tiers();
        async(plugin, () -> {
            double pay = gross;
            if (tiered) {
                double after = DailySales.add(plugin, id, tiers, gross);
                pay = tiers.payout(after - gross, gross);
            }
            try {
                if (pay > 0) add(id, product.currency(), pay, context);
            } catch (RuntimeException failure) {
                if (tiered) DailySales.add(plugin, id, tiers, -gross);
                throw failure;
            }
            return pay;
        }, (pay, error) -> {
            if (error != null) {
                if (player.isOnline()) giveBack(player, taken);
                else returnByMail(plugin, id, player.getName(), product.name(), count, taken);
                finish(player, false, "정산 중 오류가 나서 아이템을 돌려드렸습니다.", done);
                return;
            }
            if (tiered) SellPriceLore.refresh(player); // 구간이 바뀌었을 수 있다
            String label = product.currency().label;
            String note = pay + 0.005 < gross
                    ? " · 판매 단가 구간 적용, 기본 " + product.currency().format(gross) + " " + label : "";
            finish(player, true, product.name() + " " + count + "개를 팔았습니다. (+" + product.currency().format(pay) + " " + label + note + ")", done);
        });
    }

    /**
     * The player left while a failed sale was being settled: mail the items back. If the mailbox is missing or refuses,
     * the items are logged in full (Base64 of {@link ItemStack#serializeItemsAsBytes}) so an operator can restore them.
     */
    private static void returnByMail(CoreUi plugin, UUID id, String name, String product, int count, List<ItemStack> taken) {
        String bundle = "판매 취소 반환: " + product + " " + count + "개";
        java.util.concurrent.CompletableFuture<Boolean> sent;
        if (plugin.getServer().getPluginManager().isPluginEnabled("Kokonut-Mail")) {
            sent = MailBridge.returnItems(plugin.getServer(), id, taken, bundle, "shop-return:" + UUID.randomUUID());
        } else {
            sent = java.util.concurrent.CompletableFuture.completedFuture(false);
        }
        String backup = Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(taken));
        sent.thenAccept(ok -> {
            if (ok) plugin.getLogger().warning("Shop sell payout failed while " + name + " (" + id + ") was offline; "
                    + count + " " + product + " were mailed back");
            else plugin.getLogger().severe("Shop sell payout failed while " + name + " (" + id + ") was offline and the items "
                    + "could not be mailed; restore by hand. items(base64)=" + backup);
        });
    }

    private static void giveBack(Player player, List<ItemStack> items) {
        for (ItemStack rest : player.getInventory().addItem(items.toArray(ItemStack[]::new)).values())
            player.getWorld().dropItemNaturally(player.getLocation(), rest);
    }

    private static double total(Currency currency, double raw) {
        return currency.whole() ? Math.round(raw) : Math.round(raw * 100) / 100.0;
    }

    private static boolean take(UUID id, Currency currency, double amount, CurrencyChangeContext context) {
        return switch (currency) {
            case SILVER -> CurrencyUtil.takeSilver(id, amount, context);
            case GOLD -> CurrencyUtil.takeGold(id, (long) amount, context);
            case KOKONUT -> CurrencyUtil.takeKokonut(id, (long) amount, context);
        };
    }

    private static void add(UUID id, Currency currency, double amount, CurrencyChangeContext context) {
        switch (currency) {
            case SILVER -> CurrencyUtil.addSilver(id, amount, context);
            case GOLD -> CurrencyUtil.addGold(id, (long) amount, context);
            case KOKONUT -> CurrencyUtil.addKokonut(id, (long) amount, context);
        }
    }

    private static void refund(CoreUi plugin, UUID id, Currency currency, double amount, ShopCatalog shop) {
        var context = new CurrencyChangeContext("shop:" + shop.id(), "상점 구매 환불 (지급 전 접속 종료)", id);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                add(id, currency, amount, context);
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Shop refund failed for " + id + ": " + currency + " " + amount, failure);
            }
        });
    }

    interface Work<T> { T run(); }
    interface Then<T> { void accept(T value, Throwable error); }

    /** Runs {@code work} off the main thread and {@code then} back on it; shared with {@link FurnitureCrafts}. */
    static <T> void async(CoreUi plugin, Work<T> work, Then<T> then) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            T value = null;
            Throwable error = null;
            try {
                value = work.run();
            } catch (Throwable failure) {
                error = failure;
                plugin.getLogger().log(Level.SEVERE, "Currency call failed", failure);
            }
            T v = value;
            Throwable e = error;
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> then.accept(v, e));
        });
    }

    private static void finish(Player player, boolean ok, String message, Runnable done) {
        BUSY.remove(player.getUniqueId());
        if (!player.isOnline()) return;
        Messages.send(player, message);
        if (ok) player.playSound(player, Sound.ENTITY_VILLAGER_TRADE, SoundCategory.NEUTRAL, 0.7f, 1f);
        else player.playSound(player, Sound.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.8f, 1f);
        done.run();
    }

    /** How many {@code plain} items still fit in the 36 storage slots. */
    static int space(PlayerInventory inventory, ItemStack plain) {
        int max = plain.getMaxStackSize(), free = 0;
        for (ItemStack item : inventory.getStorageContents()) {
            if (item == null || item.getType().isAir()) free += max;
            else if (item.isSimilar(plain)) free += Math.max(0, max - item.getAmount());
        }
        return free;
    }

    /** How many plain (no custom name, enchantments, ...) items the storage slots hold. */
    public static int held(PlayerInventory inventory, ItemStack plain) {
        int count = 0;
        for (ItemStack item : inventory.getStorageContents()) if (item != null && item.isSimilar(plain)) count += item.getAmount();
        return count;
    }

    static boolean removePlain(PlayerInventory inventory, ItemStack plain, int count) {
        if (held(inventory, plain) < count) return false;
        int slots = inventory.getStorageContents().length; // storage slots are inventory slots 0..35
        for (int slot = 0; slot < slots && count > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !item.isSimilar(plain)) continue;
            int take = Math.min(count, item.getAmount());
            count -= take;
            inventory.setItem(slot, take == item.getAmount() ? null : item.asQuantity(item.getAmount() - take));
        }
        return true;
    }

    /** Gives {@code count} items in full stacks; anything that no longer fits drops at the player's feet. */
    static void give(Player player, ItemStack plain, int count) {
        List<ItemStack> stacks = new ArrayList<>();
        for (int left = count; left > 0; left -= plain.getMaxStackSize()) stacks.add(plain.asQuantity(Math.min(left, plain.getMaxStackSize())));
        for (ItemStack rest : player.getInventory().addItem(stacks.toArray(ItemStack[]::new)).values())
            player.getWorld().dropItemNaturally(player.getLocation(), rest);
    }
}
