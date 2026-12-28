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
import org.crebs.coreui.menu.shop.ShopGoods;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Shop trades through Kokonut-Core's currency API. Core's take/add calls hit the database, so they run off the main
 * thread (as Core's own /재화 command does); inventory changes stay on the main thread.
 * Buying: check inventory space → take the currency (Core refuses when the balance is short) → give the items. If the
 * player left or the server stopped in between, the payment is refunded ({@link OpenPayments}). Players sell only through the shipping bin
 * ({@link org.crebs.coreui.menu.shipping.ShippingBins}); shops never buy from them.
 * <p>
 * One trade per player at a time. Only load this class after confirming Kokonut-Core is enabled.
 */
public final class ShopTrades {
    private static final Set<UUID> BUSY = new HashSet<>();
    /** Payments of shops, furniture and waystones without their goods yet. */
    static final OpenPayments OPEN = new OpenPayments();

    private ShopTrades() {
    }

    /** Plugin disable: waits for running payments, then refunds what was paid but not handed over. */
    public static void disable(CoreUi plugin) {
        OPEN.close(10, TimeUnit.SECONDS, plugin.getLogger());
    }

    public static boolean busy(Player player) {
        return BUSY.contains(player.getUniqueId());
    }

    /** Buys {@code units} single items; {@code done} runs on the main thread when it has finished (or failed). */
    public static void buy(CoreUi plugin, Player player, ShopCatalog shop, Product product, int units, Runnable done) {
        if (units < 1 || shop.mode() != Mode.BUY) { done.run(); return; }
        if (!BUSY.add(player.getUniqueId())) return;
        int count = units;
        double total = total(product.currency(), product.price() * units);
        UUID id = player.getUniqueId();
        var context = new CurrencyChangeContext("shop:" + shop.id(),
                "상점 구매 " + shop.name() + " · " + product.name() + " " + count + "개", id);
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
            String what = "shop " + shop.id() + ", " + id + ": " + product.currency() + " " + total;
            charge(plugin, what, () -> take(id, product.currency(), total, context), () -> add(id, product.currency(), total,
                    refundContext(shop, "서버 종료", id)), (paid, error) -> {
                if (error != null) { finish(player, false, "결제 중 오류가 났습니다. 잠시 후 다시 시도해 주십시오.", done); return; }
                if (!paid) { finish(player, false, product.currency().label + "이(가) 부족합니다.", done); return; }
                if (!player.isOnline()) { refund(plugin, id, product.currency(), total, shop); BUSY.remove(id); return; }
                give(player, plain, count);
                QuestHooks.progress(id, "shop_buy", 1);
                finish(player, true, product.name() + " " + count + "개를 샀습니다. (-" + product.currency().format(total) + " " + product.currency().label + ")", done);
            });
        }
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

    private static CurrencyChangeContext refundContext(ShopCatalog shop, String reason, UUID id) {
        return new CurrencyChangeContext("shop:" + shop.id(), "상점 구매 환불 (지급 전 " + reason + ")", id);
    }

    private static void refund(CoreUi plugin, UUID id, Currency currency, double amount, ShopCatalog shop) {
        giveBack(plugin, "shop " + shop.id() + ", " + id + ": " + currency + " " + amount,
                () -> add(id, currency, amount, refundContext(shop, "접속 종료", id)));
    }

    interface Work<T> { T run(); }
    interface Then<T> { void accept(T value, Throwable error); }

    /**
     * Runs {@code work} off the main thread and {@code then} back on it. {@code then} never runs when the server stops
     * in between: work that takes money goes through {@link #charge} (or settles everything itself, {@link SkillResets}).
     */
    static <T> void async(CoreUi plugin, Work<T> work, Then<T> then) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (!OPEN.begin()) return;
            try {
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
            } finally {
                OPEN.end();
            }
        });
    }

    /**
     * {@link #async} for a payment that is handed over at once in {@code then}. When the server stops before that,
     * {@code refund} (off the main thread) gives the money back and {@code then} does not run.
     */
    static void charge(CoreUi plugin, String what, Work<Boolean> take, Runnable refund, Then<Boolean> then) {
        chargeOpen(plugin, what, take, refund, (id, error) -> {
            if (id != null && !OPEN.settle(id)) return; // given back already
            then.accept(id != null, error);
        });
    }

    /** Like {@link #charge}, but the payment stays open: {@code then} gets its id (null = not paid) and settles it later. */
    static void chargeOpen(CoreUi plugin, String what, Work<Boolean> take, Runnable refund, Then<Long> then) {
        async(plugin, () -> {
            if (!take.run()) return null;
            long id = OPEN.newId();
            OPEN.paid(id, what, refund);
            return id;
        }, then);
    }

    /** Runs {@code refund} off the main thread, or at the latest when the plugin is disabled. */
    static void giveBack(CoreUi plugin, String what, Runnable refund) {
        long id = OPEN.newId();
        OPEN.paid(id, what, refund);
        if (!plugin.isEnabled()) return; // disable() gives it back
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (!OPEN.begin()) return;
            try {
                if (OPEN.settle(id)) refund.run();
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Refund failed, give it back by hand: " + what, failure);
            } finally {
                OPEN.end();
            }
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

    /** Gives {@code count} items in full stacks; anything that no longer fits drops at the player's feet (then true). */
    static boolean give(Player player, ItemStack plain, int count) {
        List<ItemStack> stacks = new ArrayList<>();
        for (int left = count; left > 0; left -= plain.getMaxStackSize()) stacks.add(plain.asQuantity(Math.min(left, plain.getMaxStackSize())));
        var left = player.getInventory().addItem(stacks.toArray(ItemStack[]::new)).values();
        for (ItemStack rest : left) player.getWorld().dropItemNaturally(player.getLocation(), rest);
        return !left.isEmpty();
    }
}
