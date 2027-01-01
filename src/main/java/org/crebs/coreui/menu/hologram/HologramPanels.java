package org.crebs.coreui.menu.hologram;

import org.crebs.coreui.menu.casino.CasinoMenu;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** 어떤 화면에 어떤 판을 쓰는지, 그 판의 어느 자리를 짚는지. 판 그림과 자리 표는 {@code tools/hologram_art.py} 가 만든다. */
final class HologramPanels {
    /** 판 그림 위의 자리 (px). */
    record Spot(float x, float y, float width, float height) {
        float centerX() { return x + width / 2; }
        float centerY() { return y + height / 2; }
    }

    /** 자기 판이 없는 화면. */
    static final String LIST = "list";
    /** 자기 인벤토리를 누를 때처럼 판에 없는 곳: 판 아래쪽 가운데. */
    static final Spot BELOW = new Spot(28, 38, 8, 4);

    private static final Map<String, String> MENUS = Map.ofEntries(
            Map.entry("kokonut-main", "main"), Map.entry("item-dex", "dex"), Map.entry("kokonut-mail", "mail"),
            Map.entry("kokonut-emote", "emote"), Map.entry("kokonut-emote-edit", "emote"), Map.entry("kokonut-furniture", "furniture"),
            Map.entry("kokonut-gem", "gem"), Map.entry("kokonut-afterimage", "style"), Map.entry("kokonut-colornick", "style"),
            Map.entry("kokonut-damageskin", "style"), Map.entry("kokonut-title", "style"), Map.entry("kokonut-equipment", "equipment"),
            Map.entry("kokonut-nickname", "nickname"), Map.entry("kokonut-pets", "pet"), Map.entry("kokonut-pet-pickup", "pet"),
            Map.entry("kokonut-settings", "settings"), Map.entry("kokonut-livestock", "livestock"),
            Map.entry("kokonut-livestock-targets", "livestock"), Map.entry("kokonut-livestock-owned", "livestock"),
            Map.entry("kokonut-quest", "quest"), Map.entry("kokonut-quest-offer", "quest"), Map.entry("kokonut-village-quest", "quest"),
            Map.entry("kokonut-shipping", "shipping"), Map.entry("kokonut-shop", "shop"), Map.entry("kokonut-skill", "skill"),
            Map.entry("kokonut-smithy", "smithy"), Map.entry("kokonut-trade", "trade"), Map.entry("kokonut-travel", "travel"),
            Map.entry("kokonut-village", "village"), Map.entry("kokonut-waystone", "waystone"),
            Map.entry("kokonut-waystone-settings", "waystone"));

    private static final Set<String> KINDS = new HashSet<>();
    private static final Map<String, Spot> SPOTS = new HashMap<>();

    static {
        var table = new Properties();
        try (var in = HologramPanels.class.getResourceAsStream("/hologram-slots.properties")) {
            if (in == null) throw new IOException("missing");
            table.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new IllegalStateException("hologram-slots.properties", failure);
        }
        for (String key : table.stringPropertyNames()) {
            if (key.indexOf('.') < 0) {
                KINDS.add(key);
                continue;
            }
            String[] v = table.getProperty(key).split(",");
            SPOTS.put(key, new Spot(Float.parseFloat(v[0]), Float.parseFloat(v[1]), Float.parseFloat(v[2]), Float.parseFloat(v[3])));
        }
    }

    private HologramPanels() {
    }

    static Set<String> kinds() { return KINDS; }

    static Map<String, String> menus() { return MENUS; }

    /** 카지노는 테이블에 앉아 하는 게임이라 메뉴 판을 띄우지 않는다. */
    static boolean shown(String menuId) { return !menuId.equals(CasinoMenu.ID); }

    static String ofMenu(String menuId) { return MENUS.getOrDefault(menuId, LIST); }

    /** 바닐라 창(InventoryType 이름)의 판. E 키 인벤토리는 null (서버가 여는 창이 아니다). */
    static @Nullable String ofInventory(String type, int size) {
        return switch (type) {
            case "CRAFTING", "CREATIVE", "PLAYER" -> null;
            case "WORKBENCH" -> "craft";
            case "CHEST", "ENDER_CHEST", "SHULKER_BOX", "BARREL" -> "chest_" + Math.clamp((size + 8) / 9, 1, 6);
            case "FURNACE", "BLAST_FURNACE", "SMOKER" -> "furnace";
            case "ANVIL" -> "anvil";
            case "SMITHING" -> "smithing";
            case "STONECUTTER" -> "stonecutter";
            case "GRINDSTONE" -> "grindstone";
            case "LOOM" -> "loom";
            case "CARTOGRAPHY" -> "cartography";
            case "BREWING" -> "brewing";
            case "ENCHANTING" -> "enchanting";
            case "HOPPER" -> "hopper";
            case "DISPENSER", "DROPPER" -> "dispenser";
            case "CRAFTER" -> "crafter";
            default -> LIST;
        };
    }

    /** 판의 이름 붙은 자리 (바닐라 창은 슬롯 번호, 메인 메뉴는 버튼 이름). */
    static @Nullable Spot spot(String kind, String slot) { return SPOTS.get(kind + "." + slot); }

    /** 화면에서 누른 곳(0~1)을 판의 같은 곳으로 옮긴다. */
    static Spot scaled(float x, float y) {
        return new Spot(Math.clamp(3 + x * 60 - 4, 3, 55), Math.clamp(y * 44 - 4, 1, 35), 8, 8);
    }
}
