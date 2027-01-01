package org.crebs.coreui.menu.hologram;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.ModelRotation;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.entity.Player;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * 메뉴를 고르는 손: 플레이어를 Kokonut_Model 플레이어 모델 {@value #MODEL} 로 그리고 매 틱 {@link HandPose} 를 넣는다.
 * 본인에게는 보내지 않는다. Kokonut_Model 클래스를 참조하므로 그 플러그인이 켜져 있을 때만 쓴다.
 */
final class HologramHand {
    static final String PLUGIN = "Kokonut_Model", MODEL = "ui_user", ANIMATION = "use";

    private final EntityTracker tracker;
    private final UUID owner;
    private volatile HandPose pose;

    /** {@code spared} 인 사람에게는 손 대신 원래 모습이 그대로 보인다. 모델이 없거나 이미 다른 모델(연주·감정표현·탈것)을 쓰고 있으면 null. */
    static @Nullable HologramHand create(Player player, float yaw, Vector3f hand, Predicate<UUID> spared) {
        if (othersOn(player.getUniqueId(), null)) return null;
        var renderer = BetterModel.limbOrNull(MODEL);
        if (renderer == null || renderer.animation(ANIMATION).isEmpty()) return null;
        var made = new HologramHand(player, HandPose.of(yaw, hand), spared);
        if (made.tracker.animate(ANIMATION, AnimationModifier.builder().start(1).end(0).type(AnimationIterator.Type.LOOP).build())) return made;
        made.close();
        return null;
    }

    private HologramHand(Player player, HandPose first, Predicate<UUID> spared) {
        owner = player.getUniqueId();
        pose = first;
        tracker = BetterModel.limbOrNull(MODEL).getOrCreate(BukkitAdapter.adapt(player), TrackerModifier.DEFAULT, created -> {
            created.spawnCondition(viewer -> !viewer.uuid().equals(owner) && !spared.test(viewer.uuid()));
            created.bodyRotator().lockRotation(true);
            created.rotation(() -> ModelRotation.EMPTY);   // 방향도 자세에 들어 있다
            for (RenderedBone bone : created.bones()) {
                String name = bone.name().rawName();
                bone.addGlobalRotModifier(b -> true, q -> q.set(pose.body()));
                bone.addLocalRotModifier(b -> true, q -> q.set(pose.joint(name)));
            }
        });
    }

    void update(float yaw, Vector3f hand) {
        var next = HandPose.of(yaw, hand);
        tracker.task(() -> pose = next);
    }

    /** 다른 동작(연주·감정표현·도약)이 시작되어 몸이 두 개로 보이거나, 모델이 밖에서 닫혔다. */
    boolean broken() { return tracker.isClosed() || othersOn(owner, tracker); }

    void close() {
        if (!tracker.isClosed()) tracker.close();
    }

    private static boolean othersOn(UUID id, @Nullable EntityTracker mine) {
        var registry = BetterModel.registryOrNull(id);
        return registry != null && registry.trackers().stream().anyMatch(t -> t != mine && !t.isClosed());
    }
}
