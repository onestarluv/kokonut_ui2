package org.crebs.coreui.menu.kokonut;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;

/**
 * kokonut_ineteraction (InteractionVisualizer 포크) 의 작업 블록 시각 효과 켜기/끄기. 그 플러그인의 "시각 효과 설정"
 * 상자 화면({@code ToggleGui}) 과 같은 값을 쓴다: 항목 = {@code InteractionVisualizerAPI.getRegisteredEntries()},
 * 켜짐 = {@code Toggle.hasAnyEnabled}, 바꾸기 = {@code Toggle.toggleAll} (모든 모듈 함께).
 * 컴파일 의존 없이 그 플러그인의 클래스 로더로 리플렉션한다. 메인 스레드에서만.
 * <p>
 * 판매 상자 위 남은 시간({@link #SHIPPING_BIN})처럼 다른 플러그인이 그리는 표시도 같은 설정 칸을 쓴다 (항목은 그 플러그인의
 * {@code PreferenceManager.KOKONUT_ENTRIES}, 기본 켜짐). {@link #showTo} 가 켠 플레이어에게만 보이게 한다.
 */
public final class VisualEffects {
    public static final String PLUGIN = "kokonut_ineteraction";
    static final String PERMISSION = "interactionvisualizer.toggle";
    /** 판매 상자 위 남은 시간·금액 표시의 설정 칸. */
    public static final String SHIPPING_BIN = "shipping_bin";

    /** 항목 하나. {@code icon} 은 바닐라 아이템 키 (글리프 {@code item/<icon>}). */
    public record Entry(Object key, String name, String icon) {}

    private static Plugin loaded;
    private static Method entries, friendlyName, hasAny, toggleAll, hasAnyEntry;
    private static Constructor<?> entryOf;
    private static Class<?> entryKey;
    private static boolean warned;

    private VisualEffects() {
    }

    /** 플러그인이 켜져 있고 이 플레이어가 바꿀 수 있는지. */
    public static boolean available(Player player) {
        return bind() && player.hasPermission(PERMISSION);
    }

    public static List<Entry> entries() {
        if (!bind()) return List.of();
        try {
            List<Entry> out = new ArrayList<>();
            for (Object key : (List<?>) entries.invoke(null)) {
                out.add(new Entry(key, (String) friendlyName.invoke(null, key), icon(key.toString())));
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(failure);
            return List.of();
        }
    }

    /** 항목 중 하나라도 켜져 있으면 true. */
    public static boolean anyOn(Player player, List<Entry> of) {
        if (of.isEmpty() || !bind()) return false;
        try {
            return (boolean) hasAny.invoke(null, player, keys(of));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(failure);
            return false;
        }
    }

    /** 항목들을 모두 {@code on} 으로 (모든 모듈 함께, 채팅 안내 없이). */
    public static void set(Player player, List<Entry> of, boolean on, String group) {
        if (of.isEmpty() || !bind()) return;
        try {
            toggleAll.invoke(null, player, player, on, group, false, keys(of));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(failure);
        }
    }

    /** 이 플레이어가 {@code key} 표시를 켰는지. 플러그인이 없으면 true (설정할 곳이 없으니 보인다). */
    public static boolean shows(Player player, String key) {
        if (!bind()) return true;
        try {
            return (boolean) hasAnyEntry.invoke(null, player.getUniqueId(), entryOf.newInstance(key));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(failure);
            return true;
        }
    }

    /**
     * {@code display}(만들 때 {@code setVisibleByDefault(false)})를 같은 월드에서 {@code key} 를 켠 플레이어에게만 보이게 한다.
     * 설정 변경·접속은 다음 호출 때 반영되므로 1초마다 부른다.
     */
    public static void showTo(Plugin plugin, Entity display, String key) {
        for (Player player : display.getWorld().getPlayers()) {
            boolean want = shows(player, key);
            if (want != player.canSee(display)) {
                if (want) player.showEntity(plugin, display);
                else player.hideEntity(plugin, display);
            }
        }
    }

    private static Object keys(List<Entry> of) {
        Object array = Array.newInstance(entryKey, of.size());
        for (int i = 0; i < of.size(); i++) Array.set(array, i, of.get(i).key());
        return array;
    }

    /** {@code ToggleGui.icon} 과 같은 규칙: 이름 뒷부분 = 아이템 키, 몇 개만 따로. */
    static String icon(String id) {
        String key = id.substring(id.indexOf(':') + 1).toLowerCase(Locale.ROOT);
        return switch (key) {
            case "enchantment_table" -> "enchanting_table";
            case "double_chest" -> "chest";
            case "banner" -> "white_banner";
            case "item" -> "diamond";
            case "villager" -> "villager_spawn_egg";
            case "beacon" -> "nether_star"; // 신호기는 아이콘 글리프가 없다
            case "shipping_bin" -> "emerald";
            case "seed_converter" -> "wheat_seeds";
            default -> key;
        };
    }

    private static boolean bind() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(PLUGIN);
        if (plugin == null || !plugin.isEnabled()) return false;
        if (plugin == loaded) return entries != null;
        loaded = plugin;
        entries = null;
        try {
            ClassLoader loader = plugin.getClass().getClassLoader();
            Class<?> api = Class.forName("com.loohp.interactionvisualizer.api.InteractionVisualizerAPI", true, loader);
            Class<?> toggle = Class.forName("com.loohp.interactionvisualizer.Toggle", true, loader);
            entryKey = Class.forName("com.loohp.interactionvisualizer.objectholders.EntryKey", true, loader);
            Class<?> keyArray = entryKey.arrayType();
            friendlyName = api.getMethod("getUserFriendlyName", entryKey);
            hasAny = toggle.getMethod("hasAnyEnabled", Player.class, keyArray);
            toggleAll = toggle.getMethod("toggleAll", CommandSender.class, Player.class, Boolean.class, String.class, boolean.class, keyArray);
            hasAnyEntry = api.getMethod("hasAnyPreferenceEnabled", UUID.class, entryKey);
            entryOf = entryKey.getConstructor(String.class);
            entries = api.getMethod("getRegisteredEntries");
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            fail(failure);
            return false;
        }
    }

    private static void fail(Throwable failure) {
        if (warned) return;
        warned = true;
        @Nullable Plugin ui = Bukkit.getPluginManager().getPlugin("Kokonut_UI");
        if (ui != null) ui.getLogger().log(Level.WARNING, "kokonut_ineteraction 시각 효과 설정을 읽지 못했습니다", failure);
    }
}
