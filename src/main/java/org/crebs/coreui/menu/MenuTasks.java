package org.crebs.coreui.menu;

import org.bukkit.Bukkit;
import org.crebs.coreui.CoreUi;

/** Brings a dialog click or a finished lookup back to the main thread before it draws a menu. */
public final class MenuTasks {
    private MenuTasks() {
    }

    /** Runs now when already on the main thread, otherwise on the next tick (not at all once the plugin is off). */
    public static void onMain(CoreUi coreUi, Runnable task) {
        if (Bukkit.isPrimaryThread()) task.run();
        else if (coreUi.isEnabled()) Bukkit.getScheduler().runTask(coreUi, task);
    }
}
