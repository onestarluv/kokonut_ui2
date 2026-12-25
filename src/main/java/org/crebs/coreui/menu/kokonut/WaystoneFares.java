package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.currency.CurrencyChangeContext;
import kr.gomsv.kokonutCore.api.util.CurrencyUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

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

    /** One paid trip. It stays open until {@link #arrived} or {@link #refund}; a stopping server gives it back. */
    public record Fare(UUID player, long silver, long payment) {}

    /** Takes {@code silver}; {@code then} runs on the main thread, with the fare when it was paid (null otherwise). */
    public static void charge(CoreUi plugin, Player player, long silver, String reason, BiConsumer<Result, @Nullable Fare> then) {
        UUID id = player.getUniqueId();
        if (!BUSY.add(id)) { then.accept(Result.BUSY, null); return; }
        var context = new CurrencyChangeContext("waystone", reason, id);
        ShopTrades.chargeOpen(plugin, what(id, silver), () -> CurrencyUtil.takeSilver(id, (double) silver, context),
                () -> add(id, silver, "웨이스톤 이동 환불 (서버 종료)"), (payment, error) -> {
            BUSY.remove(id);
            if (error != null) then.accept(Result.ERROR, null);
            else if (payment == null) then.accept(Result.SHORT, null);
            else then.accept(Result.PAID, new Fare(id, silver, payment));
        });
    }

    /** The trip was made: the fare is kept. */
    public static void arrived(Fare fare) {
        ShopTrades.OPEN.settle(fare.payment());
    }

    /** Gives the fare back (the teleport did not happen). While the server stops, disabling the plugin does it. */
    public static void refund(CoreUi plugin, Fare fare, String reason) {
        if (!plugin.isEnabled() || !ShopTrades.OPEN.settle(fare.payment())) return;
        ShopTrades.giveBack(plugin, what(fare.player(), fare.silver()), () -> add(fare.player(), fare.silver(), reason));
    }

    private static void add(UUID id, long silver, String reason) {
        CurrencyUtil.addSilver(id, (double) silver, new CurrencyChangeContext("waystone", reason, id));
    }

    private static String what(UUID id, long silver) {
        return "waystone fare, " + id + ": $" + silver;
    }
}
