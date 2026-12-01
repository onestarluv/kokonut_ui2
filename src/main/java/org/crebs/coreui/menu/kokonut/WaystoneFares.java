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
 * Waystone travel fares through Kokonut-Core's currency API (silver). Core's take/add hit the database, so they run
 * off the main thread ({@link ShopTrades#async}). Only load this class after confirming Kokonut-Core is enabled.
 */
public final class WaystoneFares {
    /** Players whose payment is in flight (a second click waits for the first). */
    private static final Set<UUID> BUSY = new HashSet<>();

    private WaystoneFares() {
    }

    public enum Result { PAID, SHORT, ERROR, BUSY }

    /**
     * Core lookups for waystones: village membership (cached, online players), owner nicknames (cached), and village
     * names (asked when a waystone becomes 마을, and refreshed from the territories once a minute).
     */
    public static void registerVillages(CoreUi plugin) {
        org.bukkit.Server server = plugin.getServer();
        java.util.function.Supplier<kr.gomsv.kokonutCore.api.village.VillageService> service =
                () -> server.getServicesManager().load(kr.gomsv.kokonutCore.api.village.VillageService.class);
        org.crebs.coreui.menu.waystone.Waystones.villages(player -> {
            var s = service.get();
            return s == null ? 0 : s.villageId(player).orElse(0);
        });
        org.crebs.coreui.menu.waystone.Waystones.ownerNames(player -> {
            var nickname = kr.gomsv.kokonutCore.api.util.ServerNicknameUtil.cachedNickname(player);
            return nickname == null ? null : nickname.orElse(null);
        });
        // 허용 목록 입력칸: 별명 또는 계정명으로 접속자 찾기 (Core 캐시, DB 조회 없음)
        org.crebs.coreui.menu.waystone.Waystones.playerFinder(kr.gomsv.kokonutCore.api.util.ServerNicknameUtil::findOnline);
        org.crebs.coreui.menu.waystone.Waystones.villageNames(player -> {
            var s = service.get();
            if (s == null) return;
            s.overview(player, overview -> {
                if (overview.village() != null) {
                    org.crebs.coreui.menu.waystone.Waystones.nameVillage(overview.village().id(), overview.village().name());
                }
            });
        });
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            var s = service.get();
            if (s == null) return;
            s.territories(list -> {
                for (var t : list) org.crebs.coreui.menu.waystone.Waystones.nameVillage(t.villageId(), t.villageName());
            });
        }, 40L, 1200L);
    }

    /** Takes {@code silver}; {@code then} runs on the main thread. */
    public static void charge(CoreUi plugin, Player player, long silver, String reason, Consumer<Result> then) {
        UUID id = player.getUniqueId();
        if (!BUSY.add(id)) { then.accept(Result.BUSY); return; }
        var context = new CurrencyChangeContext("waystone", reason, id);
        ShopTrades.async(plugin, () -> CurrencyUtil.takeSilver(id, (double) silver, context), (paid, error) -> {
            BUSY.remove(id);
            then.accept(error != null ? Result.ERROR : Boolean.TRUE.equals(paid) ? Result.PAID : Result.SHORT);
        });
    }

    /** Gives {@code silver} back (the teleport did not happen). */
    public static void refund(CoreUi plugin, UUID id, long silver, String reason) {
        var context = new CurrencyChangeContext("waystone", reason, id);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                CurrencyUtil.addSilver(id, (double) silver, context);
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Waystone refund failed for " + id + ": $" + silver, failure);
            }
        });
    }
}
