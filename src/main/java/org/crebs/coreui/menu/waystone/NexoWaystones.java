package org.crebs.coreui.menu.waystone;

import com.nexomc.nexo.api.FurnitureItemOverride;
import com.nexomc.nexo.api.NexoFurniture;
import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.api.events.furniture.NexoFurnitureBreakEvent;
import com.nexomc.nexo.api.events.furniture.NexoFurnitureInteractEvent;
import com.nexomc.nexo.api.events.furniture.NexoFurniturePlaceEvent;
import com.nexomc.nexo.items.ItemBuilder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.menu.waystone.Waystones.Waystone;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * The Nexo side of waystones ({@code plugins/Nexo/items/furniture/decor.yml} {@value Waystones#NEXO_ID}).
 * <ul>
 *   <li>Placing one registers it (named after the item's anvil name) and activates it for the placer.</li>
 *   <li>Right-clicking: the first time activates it for that player; after that opens the waystone screen.</li>
 *   <li>Each player sees the waystones they activated with runes carved: the furniture item is swapped per player to
 *       {@value Waystones#ACTIVE_ID} through Nexo's furniture item override. Nobody else sees those runes.</li>
 *   <li>Breaking one removes it from every player's list.</li>
 * </ul>
 * Only loaded while Nexo is enabled.
 */
public final class NexoWaystones implements Listener {
    private final CoreUi plugin;
    private @Nullable ItemStack active;

    private NexoWaystones(CoreUi plugin) {
        this.plugin = plugin;
    }

    public static void register(CoreUi plugin) {
        NexoWaystones hook = new NexoWaystones(plugin);
        NexoFurniture.unregisterItemOverrides(plugin);
        NexoFurniture.registerItemOverride(plugin, hook::itemFor, Set.of(Waystones.NEXO_ID));
        plugin.getServer().getPluginManager().registerEvents(hook, plugin);
        // Access changes (private list, village, public) change who sees the runes: send the furniture again.
        Waystones.onChange(w -> {
            Location at = w.block();
            if (at == null || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
            ItemDisplay base = NexoFurniture.baseEntity(at);
            if (base != null) refresh(base);
        });
    }

    public static void unregister(CoreUi plugin) {
        NexoFurniture.unregisterItemOverrides(plugin);
    }

    /** What {@code furniture.getPlayer()} is sent for a waystone: with runes when they may use it. */
    private ItemStack itemFor(FurnitureItemOverride.Furniture furniture) {
        ItemStack original = furniture.getItem();
        Player viewer = furniture.getPlayer();
        if (viewer == null) return original;
        Waystone w = Waystones.get(Waystones.key(furniture.getBaseEntity().getLocation()));
        if (w == null || !Waystones.canUse(viewer.getUniqueId(), w)) return original;
        ItemStack runes = activeItem();
        return runes == null ? original : runes;
    }

    /** Built once Nexo has loaded its items (null before, or when decor.yml has no active waystone). */
    private @Nullable ItemStack activeItem() {
        if (active == null) {
            ItemBuilder builder = NexoItems.itemFromId(Waystones.ACTIVE_ID);
            if (builder != null) active = builder.build();
        }
        return active == null ? null : active.clone();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(NexoFurniturePlaceEvent event) {
        if (!Waystones.NEXO_ID.equals(event.getMechanic().getItemID())) return;
        ItemDisplay base = event.getBaseEntity();
        Player player = event.getPlayer();
        Waystone w = Waystones.register(base.getLocation(), base.getLocation().getYaw(), anvilName(event.getItemInHand()), player.getUniqueId());
        Waystones.activate(player.getUniqueId(), w.key());
        // The furniture is sent to viewers after this event; refresh once it is out so the placer sees the runes.
        Bukkit.getScheduler().runTask(plugin, () -> refresh(base));
        WaystoneSounds.place(base.getLocation());
        Messages.send(player, "웨이스톤 '" + w.name() + "'을(를) 세웠습니다. 우클릭하면 활성화한 웨이스톤으로 이동할 수 있습니다.");
    }

    /**
     * Runs even when the event comes in cancelled: inside a protected region (Kokonut_Guard) Nexo marks it
     * {@code useFurniture = DENY} and the guard denies the hand too, which reads as cancelled. Using a waystone
     * changes no blocks, so region protection must not stop it (breaking one still goes through the protection).
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(NexoFurnitureInteractEvent event) {
        if (!Waystones.NEXO_ID.equals(event.getMechanic().getItemID())) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        ItemDisplay base = event.getBaseEntity();
        Location at = base.getLocation();
        Waystone w = Waystones.register(at, at.getYaw(), null, null);
        java.util.UUID id = player.getUniqueId();
        if (w.access() == Waystones.Access.VILLAGE && Waystones.villageName(w.village()) == null
                && Waystones.villageOf(id) == w.village()) Waystones.learnVillage(player);
        if (!Waystones.canUse(id, w) && !Waystones.mayActivate(id, w)) {
            WaystoneSounds.refused(player);
            Messages.send(player, Waystones.refusal(w));
            return;
        }
        if (!Waystones.canUse(id, w) && Waystones.activate(id, w.key())) {
            refresh(base);
            WaystoneSounds.activate(player, at);
            player.spawnParticle(Particle.ENCHANT, at.clone().add(0, 1.0, 0), 60, 0.4, 0.6, 0.4, 0.6);
            Messages.send(player, "웨이스톤 '" + w.name() + "'에 룬이 새겨졌습니다. 이제 다른 웨이스톤에서 이곳으로 이동할 수 있습니다.");
            return;
        }
        if (!WaystoneMenu.open(plugin, player, w.key())) {
            Messages.send(player, "웨이스톤 화면을 아직 불러오는 중입니다. 잠시 후 다시 열어 주십시오.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(NexoFurnitureBreakEvent event) {
        if (!Waystones.NEXO_ID.equals(event.getMechanic().getItemID())) return;
        Waystone w = Waystones.get(Waystones.key(event.getBaseEntity().getLocation()));
        if (w == null) return;
        Waystones.remove(w.key());
        WaystoneSounds.broken(event.getBaseEntity().getLocation());
        if (event.getPlayer() != null) Messages.send(event.getPlayer(), "웨이스톤 '" + w.name() + "'이(가) 부서져 모든 목록에서 사라졌습니다.");
    }

    private static void refresh(ItemDisplay base) {
        if (base.isValid() && NexoFurniture.isFurniture(base)) NexoFurniture.refreshFurnitureItem(base);
    }

    /** The name given on an anvil (Nexo's own item name is not a custom name), or null. */
    private static @Nullable String anvilName(@Nullable ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (!meta.hasCustomName() || meta.customName() == null) return null;
        String name = PlainTextComponentSerializer.plainText().serialize(meta.customName()).strip();
        return name.isEmpty() ? null : name.codePointCount(0, name.length()) > Waystones.NAME_MAX ? name.substring(0, name.offsetByCodePoints(0, Waystones.NAME_MAX)) : name;
    }
}
