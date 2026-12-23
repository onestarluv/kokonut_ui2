package org.crebs.coreui.menu.shipping;

import com.nexomc.nexo.api.NexoBlocks;
import com.nexomc.nexo.api.events.custom_block.NexoBlockBreakEvent;
import com.nexomc.nexo.api.events.custom_block.NexoBlockInteractEvent;
import com.nexomc.nexo.mechanics.custom_block.CustomBlockMechanic;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.crebs.coreui.CoreUi;

/**
 * Opens the shipping bin screen when a player right-clicks the Nexo block {@value ShippingBins#NEXO_ID}
 * ({@code plugins/Nexo/items/furniture/shop_blocks.yml}). Sneaking keeps the vanilla behaviour (placing a block against it).
 * Breaking the bin drops every stack still waiting in it, so nothing in a broken bin sells.
 * Only loaded while Nexo is enabled.
 */
public final class NexoShippingBins implements Listener {
    private final CoreUi plugin;

    private NexoShippingBins(CoreUi plugin) {
        this.plugin = plugin;
    }

    public static void register(CoreUi plugin) {
        ShippingBins.binCheck(block -> {
            CustomBlockMechanic mechanic = NexoBlocks.customBlockMechanic(block);
            return mechanic != null && ShippingBins.NEXO_ID.equals(mechanic.getItemID());
        });
        plugin.getServer().getPluginManager().registerEvents(new NexoShippingBins(plugin), plugin);
    }

    /**
     * Runs even when the event comes in cancelled: inside a protected region (Kokonut_Guard) Nexo's own listener
     * cancels it at HIGH when {@code ProtectionLib.canInteract} says no. Opening the bin changes no blocks, so region
     * protection must not stop it (breaking the bin still goes through the protection). HIGHEST: after that cancel.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(NexoBlockInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        if (!ShippingBins.NEXO_ID.equals(event.getMechanic().getItemID())) return;
        if (event.getPlayer().isSneaking()) return;
        event.setCancelled(true);
        if (!ShippingMenu.open(plugin, event.getPlayer(), ShippingBins.key(event.getBlock()))) {
            org.crebs.coreui.Messages.send(event.getPlayer(), "판매 상자 화면을 아직 불러오는 중입니다. 잠시 후 다시 열어 주십시오.");
        }
    }

    /** Every unsold stack comes back out where the bin was (also for a breaking player who did not put it in). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(NexoBlockBreakEvent event) {
        if (!ShippingBins.NEXO_ID.equals(event.getMechanic().getItemID())) return;
        int spilled = ShippingBins.spill(event.getBlock());
        if (spilled > 0 && event.getPlayer() != null) {
            org.crebs.coreui.Messages.send(event.getPlayer(), "판매 상자가 부서져서 안에 있던 아이템 " + spilled + "묶음이 나왔습니다.");
        }
    }
}
