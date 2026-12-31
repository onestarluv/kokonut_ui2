package org.crebs.coreui.menu.emote;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 감정표현 재생: 그 감정표현의 Kokonut_Model 플레이어 모델(plugins/Kokonut_Model/players/&lt;모델&gt;.bbmodel)을 붙여
 * 애니메이션을 틀고, 끝나면 모델을 뗀다. 반복 방식은 애니메이션 자체 설정을 따른다: 한 번 재생은 끝나면 떼고,
 * 반복·마지막 자세 유지는 움직일 때까지 계속한다.
 * <ul>
 *   <li>걷거나 뛰거나(시작 자리에서 {@value #MOVE_LIMIT} 블록 넘게), 죽거나, 나가면 바로 멈춘다.</li>
 *   <li>다른 모델이 이미 붙어 있으면(악기 연주·도약) 끊지 않고 거절한다. 감정표현 중에 다른 감정표현을 고르면 바꾼다.</li>
 * </ul>
 * Kokonut_Model 클래스를 참조하므로 그 플러그인이 켜져 있을 때만 부른다 ({@link #PLUGIN}).
 */
final class EmotePlayer {
    static final String PLUGIN = "Kokonut_Model";
    private static final double MOVE_LIMIT = 0.3;
    /** 반복 방식은 애니메이션 것 그대로 (type 비움). */
    private static final AnimationModifier MODIFIER = AnimationModifier.builder().start(3).end(3).build();

    private record Active(EntityTracker tracker, BukkitTask task) { }

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();

    private EmotePlayer() {
    }

    /** 재생을 시작하면 null, 못 하면 플레이어에게 보여 줄 이유. */
    static @Nullable String play(Plugin plugin, Player player, EmoteCatalog.Emote emote) {
        ModelRenderer model = BetterModel.limbOrNull(emote.model());
        if (model == null || model.animation(emote.animation()).isEmpty()) {
            plugin.getLogger().warning("감정표현 '" + emote.id() + "' 을 찾지 못했습니다 (Kokonut_Model 의 players/"
                    + emote.model() + ".bbmodel 확인)");
            return "감정표현을 아직 불러오지 못했습니다.";
        }
        if (player.isInsideVehicle() || player.isGliding() || player.isSwimming() || !player.isOnGround()) {
            return "땅에 서 있을 때만 감정표현을 할 수 있습니다.";
        }
        UUID id = player.getUniqueId();
        stop(id);
        org.crebs.coreui.menu.hologram.UiHologram.releaseHand(player);
        var registry = BetterModel.registryOrNull(id);
        if (registry != null && registry.trackers().stream().anyMatch(other -> !other.isClosed())) {
            return "다른 동작 중에는 감정표현을 할 수 없습니다.";
        }
        EntityTracker tracker = model.getOrCreate(BukkitAdapter.adapt(player));
        // 끝나는 알림은 뼈마다 한 번씩 오므로 닫기는 한 번만 한다
        if (!tracker.animate(emote.animation(), MODIFIER, () -> finish(id, tracker))) {
            tracker.close();
            return "감정표현을 재생하지 못했습니다.";
        }
        Location start = player.getLocation();
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (tracker.isClosed() || !player.isOnline() || player.isDead() || moved(start, player.getLocation())) {
                finish(id, tracker);
            }
        }, 1L, 1L);
        ACTIVE.put(id, new Active(tracker, task));
        return null;
    }

    private static boolean moved(Location start, Location now) {
        if (now.getWorld() != start.getWorld()) return true;
        double dx = now.getX() - start.getX(), dy = now.getY() - start.getY(), dz = now.getZ() - start.getZ();
        return dx * dx + dz * dz > MOVE_LIMIT * MOVE_LIMIT || Math.abs(dy) > 0.6;
    }

    static void stop(UUID id) {
        Active active = ACTIVE.remove(id);
        if (active == null) return;
        active.task().cancel();
        if (!active.tracker().isClosed()) active.tracker().close();
    }

    private static void finish(UUID id, EntityTracker tracker) {
        Active current = ACTIVE.get(id);
        if (current != null && current.tracker() == tracker) {
            ACTIVE.remove(id);
            current.task().cancel();
        }
        if (!tracker.isClosed()) tracker.close();
    }
}
