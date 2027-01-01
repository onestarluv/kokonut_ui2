package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.currency.CurrencyChangeContext;
import kr.gomsv.kokonutCore.api.util.CurrencyUtil;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.skill.SkillResetPayment;
import org.crebs.coreui.menu.skill.SkillResetPayment.Outcome;
import org.crebs.coreui.menu.skill.SkillResetPayment.Status;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * The 숙련도 reset fee (kokonut) through Kokonut-Core's currency API. Payment, save and refund run together off the
 * main thread ({@link ShopTrades#async}), so a player who leaves or a server that stops between them does not lose the
 * fee to a callback that never ran. Only load this class after confirming Kokonut-Core is enabled.
 */
public final class SkillResets {
    /** Main thread: players whose reset is in flight (a second click waits for the first). */
    private static final Set<UUID> BUSY = new HashSet<>();

    private SkillResets() {
    }

    /**
     * Takes {@code kokonut} and runs {@code save} (off the main thread); the fee goes back when it fails. {@code then}
     * runs on the main thread; it is not called when a reset of this player is already running.
     */
    public static void reset(CoreUi plugin, Player player, long kokonut, String skill, SkillResetPayment.LimitCheck check, SkillResetPayment.Save save,
                             Consumer<Outcome> then) {
        UUID id = player.getUniqueId();
        if (!BUSY.add(id)) return;
        var wallet = new SkillResetPayment.Wallet() {
            public boolean take() {
                return CurrencyUtil.takeKokonut(id, kokonut, new CurrencyChangeContext("skill:reset", skill + " 숙련도 초기화", id));
            }
            public void refund(String reason) {
                CurrencyUtil.addKokonut(id, kokonut,
                        new CurrencyChangeContext("skill:reset", skill + " 숙련도 초기화 환불 (" + reason + ")", id));
            }
        };
        ShopTrades.async(plugin, () -> {
            Outcome outcome = SkillResetPayment.run(wallet, check, save);
            if (outcome.error() != null) {
                plugin.getLogger().log(Level.SEVERE, "Skill reset " + outcome.status() + " for " + id + " (" + skill + ", "
                        + kokonut + " kokonut)" + (outcome.status() == Status.REFUND_FAILED ? ": give the fee back by hand" : ""),
                        outcome.error());
            }
            return outcome;
        }, (outcome, error) -> {
            BUSY.remove(id);
            then.accept(error == null ? outcome : new Outcome(Status.PAY_FAILED, 0, error));
        });
    }
}
