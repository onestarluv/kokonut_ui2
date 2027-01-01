package org.crebs.coreui.menu.kokonut;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import net.kyori.adventure.key.Key;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.profile.PlayerTextures;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;
import org.crebs.coreui.pack.NpcSkins;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * 저사양 모드를 켠 플레이어에게만 스폰의 움직이는 장식을 줄인다 (느린 컴퓨터용). 다른 플레이어의 화면은 그대로다.
 * <ul>
 *   <li>{@link Setting#LOW_BIRDS}: 나비·비둘기 모델을 보내지 않는다.</li>
 *   <li>{@link Setting#LOW_NPC}: 서 있는 NPC 의 모델(조각 7~48개) 대신 같은 옷차림의 마네킹 하나를 보여준다.
 *       앉거나 누운 NPC({@link #SEATED})와 밴드, 주요 NPC({@link #MAIN})는 그대로 둔다. 마네킹을 누르면 원래 NPC 를 누른 것과 같다.</li>
 * </ul>
 * 엔티티를 {@code hideEntity} 로 숨기면 Kokonut_Model 도 그 플레이어에게서 모델을 지운다. 아무도 켜지 않았으면 하는 일이 없다.
 * 메인 스레드에서만.
 */
public final class CalmDecor implements Listener {
    private static final int PERIOD = 10;
    /** 서 있지 않은 동작의 NPC 모델 (앉기·눕기·무릎 꿇기). 새로 앉은 NPC 모델을 만들면 여기에 넣는다. */
    static final Set<String> SEATED = Set.of(
            "port_angler", "port_bench_news", "port_bench_talk", "town_beach_nap", "town_beach_sit", "town_beggar",
            "town_bench_read", "town_camp_a", "town_camp_b", "town_greens_buyer", "town_host", "town_listener_sit",
            "town_miner_b", "town_ne_sofa", "town_pond_fish", "town_pond_nap", "town_reader", "town_west_sofa");

    /** 이야기를 이끄는 NPC (호프만·아가타·한나·마르코·소금·헬렌) 의 모델: 저사양 모드에서도 움직인다. */
    static final Set<String> MAIN = Set.of("hoffman", "agatha", "smith", "trader", "tavern_cook", "helen");

    enum Kind { BIRD, STANDING, OTHER }

    /** 숨긴 엔티티 (플레이어 → 엔티티). */
    private final Map<UUID, Set<UUID>> hidden = new HashMap<>();
    /** NPC → 그 자리에 선 마네킹. */
    private final Map<UUID, Mannequin> stands = new HashMap<>();
    private final CoreUi plugin;
    private boolean warned;

    private static @Nullable CalmDecor instance;

    private CalmDecor(CoreUi plugin) {
        this.plugin = plugin;
    }

    public static void enable(CoreUi plugin) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled("Kokonut_Model")) return;
        instance = new CalmDecor(plugin);
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, instance::tick, 40L, PERIOD);
    }

    public static void disable() {
        if (instance == null) return;
        instance.stands.values().forEach(Entity::remove);
        instance = null;
    }

    /** 모델 이름으로 나눈다. {@code npc}: Citizens NPC 인지, {@code player}: 진짜 플레이어인지. */
    static Kind kind(String model, boolean npc, boolean player) {
        if (player) return Kind.OTHER;
        if (model.startsWith("scenes_pigeon") || model.startsWith("scenes_butterflies") || model.startsWith("scene_butterfly")) return Kind.BIRD;
        return npc && !SEATED.contains(model) && !MAIN.contains(model) && !model.startsWith("town_band_") ? Kind.STANDING : Kind.OTHER;
    }

    private void tick() {
        try {
            update();
        } catch (RuntimeException | LinkageError failure) {
            if (!warned) plugin.getLogger().log(Level.WARNING, "움직이는 장식 숨기기에 실패했습니다", failure);
            warned = true;
        }
    }

    private void update() {
        boolean any = false;
        for (Player p : plugin.getServer().getOnlinePlayers()) any |= calm(p, Setting.LOW_BIRDS) || calm(p, Setting.LOW_NPC);
        if (!any && hidden.isEmpty() && stands.isEmpty()) return;

        Set<UUID> standing = new HashSet<>();
        for (EntityTrackerRegistry registry : EntityTrackerRegistry.registries()) {
            EntityTracker tracker = registry.first();
            Entity entity = plugin.getServer().getEntity(registry.uuid());
            if (tracker == null || entity == null || !entity.isValid()) continue;
            boolean npc = entity.hasMetadata("NPC");
            switch (kind(tracker.name(), npc, entity instanceof Player && !npc)) {
                case BIRD -> {
                    for (Player p : entity.getWorld().getPlayers()) hide(p, entity, calm(p, Setting.LOW_BIRDS));
                }
                case STANDING -> {
                    Mannequin stand = stand(entity, tracker.name());
                    if (stand != null) standing.add(entity.getUniqueId());
                    for (Player p : entity.getWorld().getPlayers()) {
                        boolean still = stand != null && calm(p, Setting.LOW_NPC);
                        if (stand != null && still != p.canSee(stand)) {
                            if (still) p.showEntity(plugin, stand);
                            else p.hideEntity(plugin, stand);
                        }
                        hide(p, entity, still);
                    }
                }
                case OTHER -> { }
            }
        }
        // 모델이 벗겨진 엔티티도 다시 보이게 한다 (위에서는 모델이 있는 것만 본다)
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (calm(p, Setting.LOW_BIRDS) || calm(p, Setting.LOW_NPC)) continue;
            Set<UUID> left = hidden.remove(p.getUniqueId());
            if (left == null) continue;
            for (UUID id : left) {
                Entity entity = plugin.getServer().getEntity(id);
                if (entity != null) p.showEntity(plugin, entity);
            }
        }
        stands.entrySet().removeIf(e -> {
            if (standing.contains(e.getKey())) return false;
            e.getValue().remove();
            return true;
        });
    }

    private static boolean calm(Player player, Setting setting) {
        return PlayerSettings.reduced(player.getUniqueId(), setting);
    }

    private void hide(Player player, Entity entity, boolean hide) {
        UUID id = player.getUniqueId();
        if (hide) {
            if (player.canSee(entity)) {
                // 사람 모양 NPC 는 showEntity 로 다시 보여줄 때 서버가 탭 목록에도 올린다 (Citizens 는 가까이 있는 NPC 만 지운다).
                // 숨기기 전에 탭에서 뺀다고 해 두면 올리지 않는다. 보이는 동안에만 정할 수 있다.
                if (entity instanceof Player npc) player.unlistPlayer(npc);
                player.hideEntity(plugin, entity);
            }
            hidden.computeIfAbsent(id, _ -> new HashSet<>()).add(entity.getUniqueId());
            return;
        }
        Set<UUID> of = hidden.get(id);
        if (of == null || !of.remove(entity.getUniqueId())) return;
        player.showEntity(plugin, entity);
        if (of.isEmpty()) hidden.remove(id);
    }

    /** NPC 자리의 마네킹. 저사양 모드를 켠 사람이 그 월드에 없거나 입힐 스킨이 없거나 만들지 못하면 null (원래 NPC 를 그대로 보여준다). */
    private @Nullable Mannequin stand(Entity npc, String model) {
        boolean wanted = false;
        for (Player p : npc.getWorld().getPlayers()) wanted |= calm(p, Setting.LOW_NPC);
        if (!wanted) return null;
        Location at = npc.getLocation();
        Mannequin now = stands.get(npc.getUniqueId());
        if (now != null && now.isValid() && now.getWorld().equals(at.getWorld())) {
            // 도는 것은 따라 하지 않고 (가만히 서 있는다) 자리를 옮겼을 때만 옮긴다.
            if (now.getLocation().distanceSquared(at) > 1.0e-3) place(now, npc, at);
            return now;
        }
        ResolvableProfile profile = profile(npc, model);
        if (profile == null) return null;
        Mannequin made = at.getWorld().spawn(at, Mannequin.class, m -> {
            m.setPersistent(false);
            m.setVisibleByDefault(false);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setGravity(false);
            m.setCollidable(false);
            m.setImmovable(true);
            m.setDescription(null);
            m.setProfile(profile);
        });
        if (!made.isValid()) return null; // 다른 플러그인이 소환을 막았다
        place(made, npc, at);
        stands.put(npc.getUniqueId(), made);
        return made;
    }

    private static void place(Mannequin stand, Entity npc, Location at) {
        Location to = at.clone();
        if (npc instanceof LivingEntity living) to.setYaw(living.getBodyYaw());
        to.setPitch(0);
        stand.teleport(to);
        stand.setBodyYaw(to.getYaw());
    }

    /** 모델의 스킨, 없으면 NPC 에 씌운 계정 스킨. */
    private static @Nullable ResolvableProfile profile(Entity npc, String model) {
        if (NpcSkins.names().contains(model)) {
            return ResolvableProfile.resolvableProfile().skinPatch(s -> s.body(Key.key("coreui", "npc_skin/" + model))
                    .model(PlayerTextures.SkinModel.CLASSIC)).build();
        }
        if (npc instanceof Player player && player.getPlayerProfile().hasTextures()) {
            return ResolvableProfile.resolvableProfile(player.getPlayerProfile());
        }
        return null;
    }

    /** 마네킹을 누르면 원래 NPC 를 누른 것으로 바꾼다 (대화·상점). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEntityEvent event) {
        Entity npc = owner(event.getRightClicked());
        if (npc == null) return;
        event.setCancelled(true);
        new PlayerInteractEntityEvent(event.getPlayer(), npc, event.getHand()).callEvent();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractAt(PlayerInteractAtEntityEvent event) {
        if (owner(event.getRightClicked()) != null) event.setCancelled(true);
    }

    private @Nullable Entity owner(Entity clicked) {
        if (!(clicked instanceof Mannequin)) return null;
        for (var e : stands.entrySet()) if (e.getValue().equals(clicked)) return plugin.getServer().getEntity(e.getKey());
        return null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        hidden.remove(event.getPlayer().getUniqueId());
    }
}
