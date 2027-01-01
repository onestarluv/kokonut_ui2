package org.crebs.coreui.menu.quest;

import kr.gomsv.kokonutCore.api.village.VillageQuests.Goal;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;
import org.crebs.coreui.menu.shop.ShopGoods;

import java.util.ArrayList;
import java.util.List;

/** Which items a village quest goal takes ({@link Goal#accepts()}), and moving them in and out of an inventory. */
final class VillageGoals {
    private VillageGoals() { }

    /** Vanilla items count only as they come (no name, enchantment or damage); Nexo items and fish by their id. */
    static boolean accepts(Goal goal, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Material type = stack.getType();
        String nexo = ShopGoods.nexoIdOf(stack), fish = ShopGoods.fishGrade(stack);
        boolean plain = !stack.hasItemMeta() || stack.isSimilar(new ItemStack(type));
        for (String wanted : goal.accepts()) {
            if (wanted.startsWith("nexo:") ? wanted.substring(5).equals(nexo)
                    : wanted.startsWith("fish:") ? wanted.substring(5).equals(fish)
                    : plain && (wanted.startsWith("#") ? kind(wanted).isTagged(type) : type.getKey().getKey().equals(wanted))) return true;
        }
        return false;
    }

    private static Tag<Material> kind(String tag) {
        return switch (tag) {
            case "#logs" -> Tag.LOGS;
            case "#planks" -> Tag.PLANKS;
            case "#wool" -> Tag.WOOL;
            default -> throw new IllegalArgumentException("unknown item group " + tag);
        };
    }

    /** Takes up to {@code most} accepted items out of {@code contents} and returns them. */
    static List<ItemStack> take(Goal goal, ItemStack[] contents, int most) {
        var taken = new ArrayList<ItemStack>();
        for (int i = 0; i < contents.length && most > 0; i++) {
            var stack = contents[i];
            if (!accepts(goal, stack)) continue;
            int amount = Math.min(most, stack.getAmount());
            taken.add(stack.asQuantity(amount));
            contents[i] = amount == stack.getAmount() ? null : stack.asQuantity(stack.getAmount() - amount);
            most -= amount;
        }
        return taken;
    }

    /** The last {@code amount} items of {@code stacks}: what goes back when the village took only some. */
    static List<ItemStack> last(List<ItemStack> stacks, int amount) {
        var out = new ArrayList<ItemStack>();
        for (int i = stacks.size() - 1; i >= 0 && amount > 0; i--) {
            int back = Math.min(amount, stacks.get(i).getAmount());
            out.add(stacks.get(i).asQuantity(back));
            amount -= back;
        }
        return out;
    }

    /** {@code contents} with {@code stacks} added, or null when they do not all fit. */
    static ItemStack[] with(ItemStack[] contents, List<ItemStack> stacks) {
        var bag = Bukkit.createInventory(null, 36);
        bag.setContents(contents);
        return bag.addItem(stacks.stream().map(ItemStack::clone).toArray(ItemStack[]::new)).isEmpty() ? bag.getContents() : null;
    }
}
