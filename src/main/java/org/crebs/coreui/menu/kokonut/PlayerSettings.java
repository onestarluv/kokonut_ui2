package org.crebs.coreui.menu.kokonut;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.FixedMetadataValue;
import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * 플레이어별 켜기/끄기 설정 (메인 메뉴 → 설정, {@link SettingsMenu}).
 * <p>
 * Kokonut-Core 가 켜져 있으면 MySQL 표 {@code <접두사>ui_settings} 에 {@code key=1,key=0} 문자열로 저장해 서버끼리 같다
 * ({@link MysqlPlayerText}). 접속 직전에 읽어 두고, 바꾸면 바로 반영하고 저장은 뒤에서 한다 ({@link PlayerSaves}: 읽지 못한 동안
 * 바꾼 설정은 읽은 뒤에 저장된 설정 위에 적용한다).
 * Core 가 없으면 이 서버 메모리에만 있다. {@link #on} 은 어느 스레드에서나 읽어도 된다 (패킷 스레드 포함).
 */
public final class PlayerSettings implements Listener {
    /**
     * 설정 항목. {@code key} 는 저장 문자열에 쓰므로 바꾸지 말 것.
     * {@code offMetadata} 가 있으면 꺼져 있는 동안 플레이어에게 그 이름의 Bukkit 메타데이터를 달아 둔다
     * (이 플러그인 클래스를 볼 수 없는 다른 플러그인이 {@code player.hasMetadata(...)} 로 확인한다).
     */
    public enum Setting {
        SELL_PRICE("sell_price", "판매가 표시", "인벤토리 아이템 설명에 판매 상자 가격을 보여줍니다.", true, null),
        /** 메뉴 화면이 GUI 크기보다 클 때 뜨는 "화면이 작아요" 알림 ({@code MenuRenderer.screenWarning}). */
        SCREEN_WARNING("screen_warning", "GUI 비율 알림", "화면이 메뉴보다 작을 때 GUI 비율을 줄이라는 알림을 보여줍니다.", true, null),
        /** 아래 둘은 kokonut_hpbar {@code HealthBarPlayerImpl.showHealthBar} 가 확인한다. 나누기 전의 값은 {@link #OLD_HEALTH_BAR}. */
        MOB_HEALTH_BAR("mob_health_bar", "몹", "몹을 보거나 때릴 때 머리 위에 체력바를 보여줍니다.", true,
                "kokonut_ui.health_bar_off"),
        PLAYER_HEALTH_BAR("player_health_bar", "플레이어", "다른 플레이어를 보거나 때릴 때 머리 위에 체력바를 보여줍니다.", true,
                "kokonut_ui.player_health_bar_off"),
        /** 켜면 아래 LOW_ 항목 가운데 켜진 것이 그 사람 화면에만 적용된다 ({@link #reduced}). */
        LOW_SPEC("low_spec", "저사양 모드", "화면이 느릴 때 움직이는 장식과 동작을 줄입니다.", false, null),
        /** 저사양 모드의 세부 항목: "자세히" 쪽에만 나온다. 앞의 둘은 {@link CalmDecor}, 뒤의 둘은 {@code UiHologram}. */
        LOW_BIRDS("low_birds", "나비·비둘기 숨기기", "마을에 날아다니는 나비와 비둘기를 숨깁니다.", true, null),
        LOW_NPC("low_npc", "서 있는 NPC 멈추기", "서 있는 NPC의 동작과 손에 든 물건을 숨깁니다.", true, null),
        LOW_MENU("low_menu", "메뉴 여는 모습 숨기기", "다른 플레이어가 메뉴를 볼 때 뜨는 판과 손동작을 숨깁니다.", true, null),
        LOW_CHEST("low_chest", "창고 여는 모습 숨기기", "다른 플레이어가 상자나 제작대를 쓸 때 뜨는 판과 손동작을 숨깁니다.", true, null),
        /** Kokonut_HUD {@code KokonutSkillModule} 이 확인한다. */
        SKILL_XP_HUD("skill_xp_hud", "HUD 표시", "숙련도 경험치를 얻을 때 화면 왼쪽에 보여줍니다.", true,
                "kokonut_ui.skill_xp_hud_off"),
        /** Kokonut-Core {@code CoreSkillService} 가 확인한다. */
        SKILL_XP_SOUND("skill_xp_sound", "경험치 소리", "숙련도 경험치를 얻을 때 소리를 들려줍니다.", true,
                "kokonut_ui.skill_xp_sound_off"),
        /** Kokonut_Enchants {@code LeapListener} 가 확인한다. */
        LEAP_ANIMATION("leap_animation", "도약 애니메이션", "도약할 때 몸 동작 애니메이션을 보여줍니다.", true,
                "kokonut_ui.leap_animation_off"),
        /** Kokonut_HUD {@code EnchantSkillCache}·{@code FishingMultiCastCache} 가 확인한다 (도약·자르반·다중 투척 쿨타임 칸). */
        SKILL_HUD("skill_hud", "스킬 HUD 표시", "도약·자르반·다중 투척 같은 스킬 쿨타임을 화면에 보여줍니다.", true,
                "kokonut_ui.skill_hud_off");

        public final String key, label, description;
        public final boolean defaultOn;
        public final @Nullable String offMetadata;

        Setting(String key, String label, String description, boolean defaultOn, @Nullable String offMetadata) {
            this.key = key;
            this.label = label;
            this.description = description;
            this.defaultOn = defaultOn;
            this.offMetadata = offMetadata;
        }
    }

    /** 몹과 플레이어로 나누기 전의 체력바 항목. 새 항목이 저장되어 있지 않으면 둘 다 이 값을 잇는다. */
    private static final String OLD_HEALTH_BAR = "health_bar";

    private static volatile @Nullable PlayerSaves<Map<Setting, Boolean>> saves;
    private static volatile CoreUi plugin;

    private PlayerSettings() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        PlayerSaves.Store store = null;
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                store = MysqlPlayerText.create(coreUi, "ui_settings", "settings", 1024);
            } catch (LinkageError olderCore) {
                // 아래 경고
            }
        }
        if (store == null) coreUi.getLogger().warning("Kokonut-Core DB 가 없어 플레이어 설정을 이 서버 메모리에만 저장합니다");
        saves = new PlayerSaves<>("Kokonut_UI settings", store, Map.of(), PlayerSettings::parse, PlayerSettings::format,
                (message, failure) -> coreUi.getLogger().log(Level.WARNING, "플레이어 설정: " + message, failure),
                PlayerSettings::loadedLate, 10_000);
        coreUi.getServer().getPluginManager().registerEvents(new PlayerSettings(), coreUi);
        // 플러그인이 켜질 때 이미 접속해 있던 플레이어
        for (var player : coreUi.getServer().getOnlinePlayers()) saves.ensure(player.getUniqueId());
    }

    public static void disable() {
        PlayerSaves<Map<Setting, Boolean>> s = saves;
        if (s != null) s.close();
    }

    /** 접속한 뒤에야 설정을 읽었다 (작업자 스레드): 메타데이터와 판매가 줄을 맞춘다. */
    private static void loadedLate(UUID id) {
        if (!plugin.isEnabled()) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Player player = plugin.getServer().getPlayer(id);
            if (player == null) return;
            mark(player);
            SellPriceLore.refresh(player);
        });
    }

    /** 켜져 있는지. 읽은 적이 없으면 기본값. 어느 스레드에서나. */
    public static boolean on(UUID player, Setting setting) {
        PlayerSaves<Map<Setting, Boolean>> s = saves;
        return s == null ? setting.defaultOn : s.get(player).getOrDefault(setting, setting.defaultOn);
    }

    /** 저사양 모드가 켜져 있고 세부 항목 {@code low} 도 켜져 있는지. 어느 스레드에서나. */
    public static boolean reduced(UUID player, Setting low) {
        return on(player, Setting.LOW_SPEC) && on(player, low);
    }

    /** 바꾸고 (메인 스레드) 뒤에서 저장한다. */
    public static void set(UUID player, Setting setting, boolean on) {
        PlayerSaves<Map<Setting, Boolean>> s = saves;
        if (s == null) return;
        s.edit(player, values -> {
            Map<Setting, Boolean> now = new EnumMap<>(Setting.class);
            now.putAll(values);
            now.put(setting, on);
            return now;
        });
        Player online = plugin.getServer().getPlayer(player);
        if (online != null) mark(online);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        PlayerSaves<Map<Setting, Boolean>> s = saves;
        if (s != null) s.login(event.getUniqueId());
    }

    /** 꺼진 설정의 메타데이터를 달고 켜진 설정의 것은 뗀다 (메인 스레드). */
    static void mark(Player player) {
        for (Setting s : Setting.values()) {
            if (s.offMetadata == null) continue;
            if (on(player.getUniqueId(), s)) player.removeMetadata(s.offMetadata, plugin);
            else player.setMetadata(s.offMetadata, new FixedMetadataValue(plugin, true));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        mark(event.getPlayer());
        PlayerSaves<Map<Setting, Boolean>> s = saves;
        if (s != null) s.ensure(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PlayerSaves<Map<Setting, Boolean>> s = saves;
        if (s != null) s.forget(event.getPlayer().getUniqueId());
    }

    static Map<Setting, Boolean> parse(String text) {
        Map<Setting, Boolean> values = new EnumMap<>(Setting.class);
        Boolean oldHealthBar = null;
        for (String part : text.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String key = part.substring(0, eq).strip();
            boolean on = part.substring(eq + 1).strip().equals("1");
            if (key.equals(OLD_HEALTH_BAR)) oldHealthBar = on;
            for (Setting s : Setting.values()) if (s.key.equals(key)) values.put(s, on);
        }
        if (oldHealthBar != null) {
            values.putIfAbsent(Setting.MOB_HEALTH_BAR, oldHealthBar);
            values.putIfAbsent(Setting.PLAYER_HEALTH_BAR, oldHealthBar);
        }
        return values;
    }

    static String format(Map<Setting, Boolean> values) {
        StringBuilder out = new StringBuilder();
        for (var e : values.entrySet()) {
            if (!out.isEmpty()) out.append(',');
            out.append(e.getKey().key).append('=').append(e.getValue() ? '1' : '0');
        }
        return out.toString();
    }
}
