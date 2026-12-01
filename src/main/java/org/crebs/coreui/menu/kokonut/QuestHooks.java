package org.crebs.coreui.menu.kokonut;

import java.util.UUID;

/** Quest progress from CoreUi (판매 상자·상점). Does nothing on a Core without quests. Any thread. */
public final class QuestHooks {
    private static boolean missing;

    private QuestHooks() {
    }

    public static void progress(UUID player, String key, int amount) {
        if (missing) return;
        try {
            kr.gomsv.kokonutCore.api.quest.Quests.progress(player, key, amount);
        } catch (LinkageError olderCore) {
            missing = true;
        }
    }
}
