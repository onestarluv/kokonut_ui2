package org.crebs.coreui.menu;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Korean item names as plain text, for drawing and measuring. The server itself only knows the English vanilla
 * names, and {@link ItemStack#effectiveName()} wraps them in a styled component, so turning that into text gives
 * English. {@code item-names.properties} (made by tools/armor_item_icons.py) has the Korean ones.
 */
public final class ItemNames {
    private static final Properties KOREAN = load();

    private ItemNames() {
    }

    /** The item's own name (anvil, Nexo, fish), else the Korean vanilla name. */
    public static String of(ItemStack item) {
        String own = own(item);
        return own == null ? vanilla(item.getType().getKey().getKey()) : own;
    }

    /** The name given to this item, null when it only has its vanilla name. */
    @SuppressWarnings("UnstableApiUsage")
    public static @Nullable String own(ItemStack item) {
        Component name = item.getData(DataComponentTypes.CUSTOM_NAME);
        if (name == null) name = item.getData(DataComponentTypes.ITEM_NAME);
        return name == null ? null : own(name);
    }

    static @Nullable String own(Component name) {
        if (name instanceof TranslatableComponent) return null;
        String plain = plain(name).strip();
        return plain.isEmpty() ? null : plain;
    }

    /** {@code key} is the id without its namespace: diamond_helmet -> 다이아몬드 투구. */
    public static String vanilla(String key) {
        return KOREAN.getProperty(key, key.replace('_', ' '));
    }

    /** Vanilla names inside {@code name} in Korean too. */
    static String plain(Component name) {
        StringBuilder text = new StringBuilder();
        if (name instanceof TextComponent t) text.append(t.content());
        else if (name instanceof TranslatableComponent t) text.append(vanilla(t.key().substring(t.key().lastIndexOf('.') + 1)));
        for (Component child : name.children()) text.append(plain(child));
        return text.toString();
    }

    private static Properties load() {
        Properties names = new Properties();
        try (var in = ItemNames.class.getResourceAsStream("/item-names.properties")) {
            if (in != null) names.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return names;
    }
}
