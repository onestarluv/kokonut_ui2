package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutMail.api.MailboxService;
import org.bukkit.Server;
import org.bukkit.entity.Player;

import java.util.OptionalLong;
import java.util.UUID;

/** Kokonut-Mail mailbox access. Only load this class after confirming Kokonut-Mail is enabled. */
public final class MailBridge {
    private MailBridge() {
    }

    /**
     * Makes CoreUi's dialog the mailbox screen: Kokonut-Mail asks a registered {@link kr.gomsv.kokonutMail.api.MailboxView}
     * first and falls back to its chest GUI when this returns false (glyphs not loaded, or an older Kokonut-Mail).
     * Bukkit drops the registration when CoreUi is disabled.
     */
    public static void registerView(org.crebs.coreui.CoreUi coreUi) {
        coreUi.getServer().getServicesManager().register(kr.gomsv.kokonutMail.api.MailboxView.class, player -> {
            MailboxService mail = player.getServer().getServicesManager().load(MailboxService.class);
            if (mail == null) return false;
            try {
                return MailMenu.open(coreUi, mail, player);
            } catch (LinkageError olderMailPlugin) {
                return false;
            }
        }, coreUi, org.bukkit.plugin.ServicePriority.Normal);
    }

    /** Opens the player's mailbox through Kokonut-Mail's public service; false when the service is not registered. */
    public static boolean open(Player player) {
        MailboxService mail = player.getServer().getServicesManager().load(MailboxService.class);
        if (mail == null) return false;
        mail.open(player);
        return true;
    }

    /**
     * Mails items back to a player who is no longer here (main thread). The future completes false when the mailbox
     * refused or failed, so the caller can log the items for an operator.
     */
    public static java.util.concurrent.CompletableFuture<Boolean> returnItems(Server server, UUID player,
                                                                              java.util.List<org.bukkit.inventory.ItemStack> items,
                                                                              String bundleName, String deduplicationKey) {
        MailboxService mail = server.getServicesManager().load(MailboxService.class);
        if (mail == null) return java.util.concurrent.CompletableFuture.completedFuture(false);
        try {
            return mail.sendBundle(player, items, "상점", "coreui:shop-return", bundleName, deduplicationKey)
                    .handle((result, error) -> error == null && result != null && result.success());
        } catch (RuntimeException | LinkageError failure) {
            return java.util.concurrent.CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Last known unclaimed mail count (memory only, may lag one poll); empty when unknown or when the installed
     * Kokonut-Mail predates {@code unclaimedCount}.
     */
    public static OptionalLong unclaimed(Server server, UUID player) {
        MailboxService mail = server.getServicesManager().load(MailboxService.class);
        if (mail == null) return OptionalLong.empty();
        try {
            return mail.unclaimedCount(player);
        } catch (LinkageError olderMailPlugin) {
            return OptionalLong.empty();
        }
    }
}
