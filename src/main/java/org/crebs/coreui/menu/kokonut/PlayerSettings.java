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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * 플레이어별 켜기/끄기 설정 (메인 메뉴 → 설정, {@link SettingsMenu}).
 * <p>
 * Kokonut-Core 가 켜져 있으면 MySQL 표 {@code <접두사>ui_settings} 에 {@code key=1,key=0} 문자열로 저장해 서버끼리 같다
 * ({@link MysqlSettingsStore}). 접속 직전에 읽어 두고, 바꾸면 바로 캐시에 넣고 저장은 한 줄로 선 작업자 스레드가 한다.
 * Core 가 없으면 이 서버 메모리에만 있다. {@link #on} 은 어느 스레드에서나 읽어도 된다 (패킷 스레드 포함).
 */
public final class PlayerSettings implements Listener {
    /** 설정 화면의 구역 (화면에 그리는 순서). */
    public enum Section {
        DISPLAY("표시"), EFFECT("효과");

        public final String label;

        Section(String label) {
            this.label = label;
        }
    }

    /**
     * 설정 항목. {@code key} 는 저장 문자열에 쓰므로 바꾸지 말 것.
     * {@code offMetadata} 가 있으면 꺼져 있는 동안 플레이어에게 그 이름의 Bukkit 메타데이터를 달아 둔다
     * (이 플러그인 클래스를 볼 수 없는 다른 플러그인이 {@code player.hasMetadata(...)} 로 확인한다).
     */
    public enum Setting {
        SELL_PRICE("sell_price", Section.DISPLAY, "판매가 표시", "인벤토리 아이템 설명에 판매 상자 가격을 보여줍니다.", true, null),
        /** 메뉴 화면이 GUI 크기보다 클 때 뜨는 "화면이 작아요" 알림 ({@code MenuRenderer.screenWarning}). */
        SCREEN_WARNING("screen_warning", Section.DISPLAY, "GUI 비율 알림", "화면이 메뉴보다 작을 때 GUI 비율을 줄이라는 알림을 보여줍니다.", true, null),
        /** kokonut_hpbar {@code HealthBarPlayerImpl.showHealthBar} 가 확인한다. */
        HEALTH_BAR("health_bar", Section.DISPLAY, "몬스터 체력바", "몬스터를 보거나 때릴 때 머리 위에 체력바를 보여줍니다.", true,
                "kokonut_ui.health_bar_off"),
        /** Kokonut_Enchants {@code LeapListener} 가 확인한다. */
        LEAP_ANIMATION("leap_animation", Section.EFFECT, "도약 애니메이션", "도약할 때 몸 동작 애니메이션을 보여줍니다.", true,
                "kokonut_ui.leap_animation_off"),
        /** Kokonut_HUD {@code EnchantSkillCache}·{@code FishingMultiCastCache} 가 확인한다 (도약·자르반·다중 투척 쿨타임 칸). */
        SKILL_HUD("skill_hud", Section.EFFECT, "스킬 HUD 표시", "도약·자르반·다중 투척 같은 스킬 쿨타임을 화면에 보여줍니다.", true,
                "kokonut_ui.skill_hud_off");

        public final String key, label, description;
        public final Section section;
        public final boolean defaultOn;
        public final @Nullable String offMetadata;

        Setting(String key, Section section, String label, String description, boolean defaultOn, @Nullable String offMetadata) {
            this.key = key;
            this.section = section;
            this.label = label;
            this.description = description;
            this.defaultOn = defaultOn;
            this.offMetadata = offMetadata;
        }
    }

    interface Store {
        @Nullable String load(UUID player) throws Exception;

        void save(UUID player, String values) throws Exception;
    }

    private static final Map<UUID, Map<Setting, Boolean>> CACHE = new ConcurrentHashMap<>();
    private static volatile @Nullable Store store;
    private static volatile @Nullable ExecutorService worker;
    private static volatile CoreUi plugin;

    private PlayerSettings() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        coreUi.getServer().getPluginManager().registerEvents(new PlayerSettings(), coreUi);
        worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Kokonut_UI settings");
            t.setDaemon(true);
            return t;
        });
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                MysqlSettingsStore mysql = MysqlSettingsStore.create(coreUi);
                if (mysql != null) {
                    worker.execute(() -> {
                        try {
                            mysql.createTable();
                            store = mysql;
                        } catch (Exception failure) {
                            coreUi.getLogger().log(Level.WARNING, "설정 표를 만들지 못했습니다 (이 서버 메모리에만 저장)", failure);
                        }
                    });
                    // 플러그인이 켜질 때 이미 접속해 있던 플레이어
                    for (var player : coreUi.getServer().getOnlinePlayers()) {
                        UUID id = player.getUniqueId();
                        worker.execute(() -> {
                            read(id);
                            coreUi.getServer().getScheduler().runTask(coreUi, () -> {
                                if (player.isOnline()) mark(player);
                            });
                        });
                    }
                    return;
                }
            } catch (LinkageError olderCore) {
                // 아래 경고
            }
        }
        coreUi.getLogger().warning("Kokonut-Core DB 가 없어 플레이어 설정을 이 서버 메모리에만 저장합니다");
    }

    public static void disable() {
        ExecutorService w = worker;
        if (w == null) return;
        w.shutdown();
        try {
            w.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** 켜져 있는지. 읽은 적이 없으면 기본값. 어느 스레드에서나. */
    public static boolean on(UUID player, Setting setting) {
        Map<Setting, Boolean> values = CACHE.get(player);
        Boolean value = values == null ? null : values.get(setting);
        return value == null ? setting.defaultOn : value;
    }

    /** 바꾸고 (메인 스레드) 뒤에서 저장한다. */
    public static void set(UUID player, Setting setting, boolean on) {
        Map<Setting, Boolean> values = CACHE.computeIfAbsent(player, id -> new ConcurrentHashMap<>());
        values.put(setting, on);
        Player online = plugin.getServer().getPlayer(player);
        if (online != null) mark(online);
        Store s = store;
        ExecutorService w = worker;
        if (s == null || w == null || w.isShutdown()) return;
        String text = format(values);
        w.execute(() -> {
            try {
                s.save(player, text);
            } catch (Exception failure) {
                plugin.getLogger().log(Level.WARNING, "설정을 저장하지 못했어요: " + player, failure);
            }
        });
    }

    /** DB 에서 읽어 캐시에 넣는다 (작업자 스레드에서). */
    private static void read(UUID player) {
        Store s = store;
        if (s == null) return;
        try {
            String text = s.load(player);
            if (text != null) CACHE.put(player, parse(text));
        } catch (Exception failure) {
            plugin.getLogger().log(Level.WARNING, "설정을 읽지 못했어요: " + player, failure);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        ExecutorService w = worker;
        if (store == null || w == null || w.isShutdown()) return;
        UUID id = event.getUniqueId();
        try {
            w.submit(() -> read(id)).get(5, TimeUnit.SECONDS);
        } catch (Exception failure) {
            plugin.getLogger().log(Level.WARNING, "설정을 읽지 못했어요: " + id, failure);
        }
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
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        CACHE.remove(event.getPlayer().getUniqueId());
    }

    static Map<Setting, Boolean> parse(String text) {
        Map<Setting, Boolean> values = new ConcurrentHashMap<>();
        for (String part : text.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String key = part.substring(0, eq).strip();
            for (Setting s : Setting.values()) if (s.key.equals(key)) values.put(s, part.substring(eq + 1).strip().equals("1"));
        }
        return values;
    }

    static String format(Map<Setting, Boolean> values) {
        StringBuilder out = new StringBuilder();
        for (var e : new EnumMap<>(values).entrySet()) {
            if (!out.isEmpty()) out.append(',');
            out.append(e.getKey().key).append('=').append(e.getValue() ? '1' : '0');
        }
        return out.toString();
    }
}
