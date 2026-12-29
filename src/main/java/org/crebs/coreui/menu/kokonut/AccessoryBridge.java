package org.crebs.coreui.menu.kokonut;

import io.papermc.paper.datacomponent.DataComponentTypes;
import kr.gomsv.kokonutAccessories.api.AccessoryService;
import kr.gomsv.kokonutAccessories.api.AccessorySlot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.kokonut.EquipmentMenu.Item;
import org.crebs.coreui.menu.kokonut.EquipmentMenu.Page;
import org.crebs.coreui.menu.kokonut.EquipmentMenu.Slot;
import org.crebs.coreui.menu.kokonut.EquipmentMenu.Stat;
import org.crebs.coreui.menu.kokonut.EquipmentMenu.View;
import org.crebs.coreui.menu.shop.ShopGoods;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Kokonut-Accessories access: the items and moves behind {@link EquipmentMenu}. Every move happens in
 * {@link AccessoryService}, which checks again what the player really has; this class only names a slot.
 * Only load it after confirming Kokonut-Accessories is enabled.
 */
final class AccessoryBridge {
    /** The colour of undyed leather. */
    private static final TextColor LEATHER = TextColor.color(0xA06540);
    private static final Properties NAMES = names();
    /** Players whose last move is still being saved. */
    private static final Set<UUID> MOVING = new HashSet<>();

    /** {@code chosen} null = the stats (장신구 page only). */
    private record State(Page page, Slot chosen, int list) { }

    /** An inventory item that fits the chosen slot, as drawn. */
    private record Owned(int source, ItemStack item) { }

    private AccessoryBridge() {
    }

    /** Opens the equipment screen, or the plugin's own chest screen while the pictures are not loaded; false when the service is not registered. */
    static boolean open(CoreUi coreUi, Player player) {
        AccessoryService accessories = player.getServer().getServicesManager().load(AccessoryService.class);
        if (accessories == null) return false;
        try {
            if (EquipmentMenu.ready(coreUi.getGlyphs().all())) {
                if (!accessories.equipment(player).ready()) return false;
                player.playSound(player, Sound.ITEM_ARMOR_EQUIP_LEATHER, SoundCategory.MASTER, 0.7f, 1f);
                show(coreUi, accessories, player, new State(Page.GEAR, Slot.HEAD, 0));
                return true;
            }
        } catch (LinkageError | UnsupportedOperationException olderAccessories) {
            // The chest screen below.
        }
        coreUi.close(player);
        accessories.open(player);
        return true;
    }

    private static void show(CoreUi coreUi, AccessoryService accessories, Player player, State state) {
        if (!player.isOnline()) return;
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        var equipment = accessories.equipment(player);
        Map<Slot, Item> worn = new EnumMap<>(Slot.class);
        Set<Slot> closed = EnumSet.noneOf(Slot.class), locked = EnumSet.noneOf(Slot.class);
        for (Slot slot : Slot.values()) {
            ItemStack item = slot.armor() ? player.getInventory().getItem(EquipmentSlot.valueOf(slot.id)) : equipment.items().get(AccessorySlot.valueOf(slot.id));
            if (item != null && !item.isEmpty()) worn.put(slot, item(g, accessories, item));
            if (slot.armor()) continue;
            if (equipment.closed().contains(AccessorySlot.valueOf(slot.id))) closed.add(slot);
            if (equipment.locked().contains(AccessorySlot.valueOf(slot.id))) locked.add(slot);
        }
        Slot chosen = state.chosen();
        List<Owned> owned = chosen == null ? List.of() : owned(accessories, player, chosen);
        List<Item> drawn = new ArrayList<>();
        Item wearing = chosen == null ? null : worn.get(chosen);
        if (wearing != null) drawn.add(wearing);
        for (Owned o : owned) drawn.add(item(g, accessories, o.item()));
        List<Stat> stats = chosen == null ? accessories.stats(player).stream().map(s -> new Stat(s.name(), s.value(), s.bonus())).toList() : List.of();
        int per = state.page() == Page.GEAR ? EquipmentMenu.ROWS : EquipmentMenu.CARDS;
        State now = new State(state.page(), chosen, Math.clamp(state.list(), 0, Math.max(0, (drawn.size() - 1) / per)));
        View view = new View(now.page(), chosen, worn, closed, locked, List.copyOf(drawn), wearing != null, now.list(), stats);
        coreUi.open(player, EquipmentMenu.build(g, view, new EquipmentMenu.Actions() {
            public void page(Player p, Page page) { show(coreUi, accessories, p, new State(page, page == Page.GEAR ? Slot.HEAD : null, 0)); }
            public void choose(Player p, Slot slot) {
                // The chosen accessory slot clicked again: back to the stats.
                show(coreUi, accessories, p, new State(now.page(), slot == chosen && slot.page == Page.ACCESSORY ? null : slot, 0));
            }
            public void eye(Player p, Slot slot) { move(coreUi, accessories, p, now, () -> accessories.toggleAsync(p, AccessorySlot.valueOf(slot.id)), false); }
            public void list(Player p, int list) { show(coreUi, accessories, p, new State(now.page(), chosen, list)); }
            public void close(Player p) { coreUi.close(p); }
            public void takeOff(Player p) {
                move(coreUi, accessories, p, now, () -> chosen.armor()
                        ? CompletableFuture.completedFuture(accessories.removeArmor(p, EquipmentSlot.valueOf(chosen.id)))
                        : accessories.unequipAsync(p, AccessorySlot.valueOf(chosen.id)), true);
            }
            public void wear(Player p, int index) {
                Owned o = owned.get(index - (wearing == null ? 0 : 1));
                // The screen shows a snapshot: wear only what is still there, unchanged.
                if (!o.item().equals(p.getInventory().getItem(o.source()))) {
                    show(coreUi, accessories, p, now);
                    return;
                }
                State first = new State(now.page(), chosen, 0);
                move(coreUi, accessories, p, first, () -> chosen.armor()
                        ? CompletableFuture.completedFuture(accessories.wearArmor(p, o.source(), EquipmentSlot.valueOf(chosen.id)))
                        : accessories.wearAsync(p, o.source(), AccessorySlot.valueOf(chosen.id)), true);
            }
        }));
    }

    /** Runs one move at a time and redraws the screen, if it is still open, when it has been saved. */
    private static void move(CoreUi coreUi, AccessoryService accessories, Player player, State state, java.util.function.Supplier<CompletableFuture<String>> move, boolean sound) {
        UUID id = player.getUniqueId();
        if (!MOVING.add(id)) return;
        CompletableFuture<String> done;
        try {
            done = move.get();
        } catch (RuntimeException failed) {
            MOVING.remove(id);
            throw failed;
        }
        done.whenComplete((result, error) -> org.crebs.coreui.menu.MenuTasks.onMain(coreUi, () -> {
            MOVING.remove(id);
            if (!player.isOnline()) return;
            String why = error != null ? "NOT_READY" : result;
            if (why.equals("OK")) player.playSound(player, sound ? Sound.ITEM_ARMOR_EQUIP_GENERIC : Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, sound ? 1f : 0.4f, 1f);
            else {
                player.playSound(player, Sound.ENTITY_VILLAGER_NO, SoundCategory.MASTER, 0.7f, 1f);
                switch (why) {
                    case "NO_SPACE" -> Messages.send(player, "인벤토리에 빈 칸이 없습니다.");
                    case "BOUND" -> Messages.send(player, "귀속 저주가 걸린 장비는 벗을 수 없습니다.");
                    case "NOT_READY" -> Messages.send(player, "장비를 준비하고 있습니다. 잠시 뒤 다시 해 주십시오.");
                    default -> { }  // The accessory plugin has told the player, or the screen was out of date.
                }
            }
            if (TitleMenu.stillOpen(coreUi, player, EquipmentMenu.ID)) show(coreUi, accessories, player, state);
        }));
    }

    /** What fits the slot, in inventory order. Wings and bags are left out of the real chestplates: they have their own row. */
    private static List<Owned> owned(AccessoryService accessories, Player player, Slot slot) {
        List<Owned> owned = new ArrayList<>();
        for (int i = 0; i <= 40; i++) {
            if (i > 35 && i != 40) continue;
            ItemStack item = player.getInventory().getItem(i);
            if (item == null || item.isEmpty()) continue;
            boolean fits;
            if (slot.armor()) {
                var worn = item.getData(DataComponentTypes.EQUIPPABLE);
                fits = worn != null && worn.slot().name().equals(slot.id) && !accessories.fits(player, AccessorySlot.elytra_1, item)
                        && !accessories.fits(player, AccessorySlot.costume_back, item);
            } else fits = accessories.fits(player, AccessorySlot.valueOf(slot.id), item);
            if (fits) owned.add(new Owned(i, item.clone()));
        }
        return owned;
    }

    private static Item item(Map<String, Glyph> g, AccessoryService accessories, ItemStack item) {
        String nexo = ShopGoods.nexoIdOf(item), key = item.getType().getKey().getKey(), icon = "nexo/" + nexo;
        TextColor tint = null;
        if (nexo == null || !usable(g.get(icon))) {
            var model = item.getData(DataComponentTypes.ITEM_MODEL);
            icon = "item/" + (model != null && model.namespace().equals("minecraft") ? model.value() : key);
            if (!usable(g.get(icon))) icon = "menu/ui/unknown_item";
            else if (key.startsWith("leather_") && icon.equals("item/" + key)) {
                var dye = item.getData(DataComponentTypes.DYED_COLOR);
                tint = dye == null ? LEATHER : TextColor.color(dye.color().asRGB());
            }
        }
        List<Stat> stats = accessories.stats(item).stream().map(s -> new Stat(s.name(), s.value(), s.bonus())).toList();
        return new Item(icon, tint, name(item.effectiveName(), key), stats, item);
    }

    private static boolean usable(Glyph glyph) {
        return glyph != null && glyph.supportsOffset(2);
    }

    /** The plain name; vanilla names are only known to the client, so {@code equipment-names.properties} has them. */
    static String name(Component name, String key) {
        String plain = name instanceof TranslatableComponent ? "" : PlainTextComponentSerializer.plainText().serialize(name).strip();
        return plain.isEmpty() ? NAMES.getProperty(key, key.replace('_', ' ')) : plain;
    }

    private static Properties names() {
        Properties names = new Properties();
        try (var in = AccessoryBridge.class.getResourceAsStream("/equipment-names.properties")) {
            if (in != null) names.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return names;
    }
}
