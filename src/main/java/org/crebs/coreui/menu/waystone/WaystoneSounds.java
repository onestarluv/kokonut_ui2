package org.crebs.coreui.menu.waystone;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

/**
 * Every waystone sound in one place. Menu presses already click ({@code UI_BUTTON_CLICK} in CoreUi); these add the
 * waystone's own voice on top. "Personal" sounds play for the player only; place, break and arrive/leave are heard
 * by everyone near.
 */
final class WaystoneSounds {
    private WaystoneSounds() {
    }

    /** The screen opens. */
    static void open(Player p) {
        p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.8f, 1.0f);
        p.playSound(p, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.BLOCKS, 0.35f, 1.6f);
    }

    /** A row is chosen: a soft crystal tap, higher for rows further down so moving through the list "plays". */
    static void select(Player p, int row) {
        p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.MASTER, 0.6f, 1.2f + Math.min(row, 6) * 0.08f);
    }

    /** The list scrolls. */
    static void scroll(Player p) {
        p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.5f, 1.2f);
    }

    /** The name was changed: a chisel-like tap. */
    static void renamed(Player p) {
        p.playSound(p, Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundCategory.MASTER, 0.8f, 1.1f);
        p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.MASTER, 0.6f, 1.5f);
    }

    /** Public switched on (rising) or off (falling). */
    static void publicToggled(Player p, boolean open) {
        p.playSound(p, open ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.MASTER, 0.6f, 1.4f);
    }

    /** First right-click: the runes are carved for this player. */
    static void activate(Player p, Location at) {
        p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1f, 0.8f);
        p.playSound(at, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.BLOCKS, 0.8f, 1.2f);
        p.playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.BLOCKS, 0.5f, 1.5f);
    }

    /** A waystone is set up (everyone near hears it). */
    static void place(Location at) {
        at.getWorld().playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.BLOCKS, 0.8f, 1.2f);
    }

    /** A waystone is broken (everyone near hears it). */
    static void broken(Location at) {
        at.getWorld().playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, SoundCategory.BLOCKS, 0.9f, 1.0f);
    }

    /** The fare was paid. */
    static void paid(Player p) {
        p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.6f);
        p.playSound(p, Sound.BLOCK_CHAIN_PLACE, SoundCategory.PLAYERS, 0.6f, 1.8f);
    }

    /** Not enough silver, the waystone vanished, a payment error. */
    static void refused(Player p) {
        p.playSound(p, Sound.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.8f, 1f);
        p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_BREAK, SoundCategory.BLOCKS, 0.4f, 0.6f);
    }

    /** Leaving: heard where the player stood. */
    static void leave(Location from) {
        from.getWorld().playSound(from, Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS, 0.6f, 1.6f);
        from.getWorld().playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.5f, 1.2f);
    }

    /** Arriving: heard at the destination waystone. */
    static void arrive(Player p) {
        Location at = p.getLocation();
        at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.6f, 1.0f);
        at.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 0.8f, 1.2f);
    }
}
