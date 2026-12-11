package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.currency.CurrencyChangeContext;
import kr.gomsv.kokonutCore.api.util.CurrencyUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * The 숙련도 reset fee (kokonut) through Kokonut-Core's currency API. Core's take/add hit the database, so they run
 * off the main thread ({@link ShopTrades#async}); Core refuses when the balance is short. Only load this class after
 * confirming Kokonut-Core is enabled.
 */
public final class SkillResets {
    /** Players whose payment is in flight (a second click waits for the first). */
    private static final Set<UUID> BUSY = new HashSet<>();

    private SkillResets() {
    }

    public enum Result { PAID, SHORT, ERROR, BUSY }

    /** Takes {@code kokonut} for resetting {@code skill}; {@code then} runs on the main thread. */
    public static void charge(CoreUi plugin, Player player, long kokonut, String skill, Consumer<Result> then) {
        UUID id = player.getUniqueId();
        if (!BUSY.add(id)) { then.accept(Result.BUSY); return; }
        var context = new CurrencyChangeContext("skill:reset", skill + " 숙련도 초기화", id);
        ShopTrades.async(plugin, () -> CurrencyUtil.takeKokonut(id, kokonut, context), (paid, error) -> {
            BUSY.remove(id);
            then.accept(error != null ? Result.ERROR : Boolean.TRUE.equals(paid) ? Result.PAID : Result.SHORT);
        });
    }

    /** Gives the fee back (the reset did not happen). */
    public static void refund(CoreUi plugin, UUID id, long kokonut, String skill) {
        var context = new CurrencyChangeContext("skill:reset", skill + " 숙련도 초기화 환불 (초기화 전 취소)", id);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                CurrencyUtil.addKokonut(id, kokonut, context);
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Skill reset refund failed for " + id + ": kokonut " + kokonut, failure);
            }
        });
    }
}
