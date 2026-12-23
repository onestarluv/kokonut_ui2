package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutAccessories.api.AccessoryService;
import org.bukkit.entity.Player;

/** Kokonut-Accessories access. Only load this class after confirming Kokonut-Accessories is enabled. */
final class AccessoryBridge {
    private AccessoryBridge() {
    }

    /** Opens the player's accessory and costume screen; false when the service is not registered. */
    static boolean open(Player player) {
        AccessoryService accessories = player.getServer().getServicesManager().load(AccessoryService.class);
        if (accessories == null) return false;
        accessories.open(player);
        return true;
    }
}
