package org.crebs.coreui.menu.waystone;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.waystone.Waystones.Waystone;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The waystone's name floating over it, for everyone: a text display in the bold font, the same as the MiniMessage
 * {@code <font:minecraft:bold>name} (built as a component, so a name is never read as MiniMessage tags), with the
 * owner (일반 · 프라이빗) or the village (마을) in grey under it.
 * <p>Displays are not saved with the chunk: once a second each waystone in a loaded chunk gets one (or its text is
 * updated after a rename), and the display goes away when the chunk unloads or the waystone is removed.</p>
 */
final class WaystoneLabels {
    static final Key FONT = Key.key("minecraft", "bold");
    /** Height over the waystone's block (the model is two blocks tall). */
    static final double HEIGHT = 2.4;

    private static final Map<String, UUID> DISPLAYS = new HashMap<>();
    private static final Map<String, Component> SHOWN = new HashMap<>();
    private static @Nullable BukkitTask task;

    private WaystoneLabels() {
    }

    static void enable(CoreUi coreUi) {
        task = Bukkit.getScheduler().runTaskTimer(coreUi, WaystoneLabels::tick, 20L, 20L);
    }

    static void disable() {
        if (task != null) task.cancel();
        task = null;
        for (UUID id : DISPLAYS.values()) {
            Entity e = Bukkit.getEntity(id);
            if (e != null) e.remove();
        }
        DISPLAYS.clear();
        SHOWN.clear();
    }

    /**
     * The name in bold, and under it who it belongs to: 일반 · 프라이빗 the owner ("소유자 닉네임"), 마을 the village
     * ("마을 이름"); nothing more for 퍼블릭 (or while the name is not known yet).
     */
    static Component text(Waystone w) {
        Component title = Component.text(w.name(), NamedTextColor.WHITE).font(FONT);
        String sub = switch (w.access()) {
            case NORMAL, PRIVATE -> {
                String owner = w.owner() == null ? null : Waystones.ownerName(w.owner());
                yield owner == null ? null : "소유자 " + owner;
            }
            case VILLAGE -> {
                String village = Waystones.villageName(w.village());
                yield "마을 " + (village == null ? "" : village);
            }
            case PUBLIC -> null;
        };
        if (sub == null || sub.isBlank()) return title;
        // Siblings under an empty root: children of the title would inherit its bold font.
        return Component.empty().append(title).append(Component.newline()).append(Component.text(sub.strip(), NamedTextColor.GRAY));
    }

    private static void tick() {
        Set<String> keys = new HashSet<>(DISPLAYS.keySet());
        for (Waystone w : Waystones.all()) keys.add(w.key());
        for (String key : keys) refresh(key);
    }

    /** Spawns, updates or removes the label of one waystone (runs now, e.g. right after a rename or a break). */
    static void refresh(String key) {
        Waystone w = Waystones.get(key);
        UUID id = DISPLAYS.get(key);
        Entity existing = id == null ? null : Bukkit.getEntity(id);
        TextDisplay display = existing instanceof TextDisplay td && td.isValid() ? td : null;
        if (display == null && id != null) {
            DISPLAYS.remove(key);
            SHOWN.remove(key);
        }
        Location block = w == null ? null : w.block();
        boolean loaded = block != null && block.getWorld().isChunkLoaded(block.getBlockX() >> 4, block.getBlockZ() >> 4);
        if (!loaded) {
            if (display != null) display.remove();
            DISPLAYS.remove(key);
            SHOWN.remove(key);
            return;
        }
        Component text = text(w);
        if (display == null) {
            Location at = block.clone().add(0.5, HEIGHT, 0.5);
            display = block.getWorld().spawn(at, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setShadowed(true);
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setViewRange(0.5f); // 0.5 x 64 = 32 blocks
                d.text(text);
            });
            DISPLAYS.put(key, display.getUniqueId());
            SHOWN.put(key, text);
        } else if (!text.equals(SHOWN.get(key))) {
            display.text(text);
            SHOWN.put(key, text);
        }
    }
}
