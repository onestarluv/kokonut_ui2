package org.crebs.coreui.menu.emote;

import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * 플레이어마다 감정표현 휠 8칸에 넣은 감정표현 (칸마다 {@link EmoteCatalog} id, 빈 칸은 null).
 * <p>
 * Kokonut-Core 가 켜져 있으면 MySQL 표 {@code <접두사>emote_slots} 에 저장해 서버끼리 같다 ({@link Store}). 접속 직전
 * ({@code AsyncPlayerPreLoginEvent}) 에 읽어 두고, 바꾸면 바로 캐시에 넣고 저장은 한 줄로 선 작업자 스레드가 한다
 * (읽기도 같은 줄에 서므로 방금 바꾼 값을 놓치지 않는다). Core 가 없으면 이 서버 메모리에만 있다.
 */
public final class EmoteSlots {
    public static final int SLOTS = 8;
    static final List<String> DEFAULTS = List.of("player2:emote_wave", "player2:emote_angry",
            "player2:emote_handstand", "player2:emote_praise");

    /** 저장소: 칸 문자열 ("id,id,,...") 을 읽고 쓴다. */
    interface Store {
        @Nullable String load(UUID player) throws Exception;

        void save(UUID player, String slots) throws Exception;
    }

    private static final Map<UUID, String[]> CACHE = new ConcurrentHashMap<>();
    private static volatile @Nullable Store store;
    private static volatile @Nullable ExecutorService worker;
    private static volatile CoreUi plugin;

    private EmoteSlots() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Kokonut_UI emote slots");
            t.setDaemon(true);
            return t;
        });
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                Store mysql = MysqlEmoteStore.create(coreUi);
                if (mysql != null) {
                    worker.execute(() -> {
                        try {
                            ((MysqlEmoteStore) mysql).createTable();
                            store = mysql;
                        } catch (Exception failure) {
                            coreUi.getLogger().log(Level.WARNING, "감정표현 슬롯 표를 만들지 못했습니다 (이 서버 메모리에만 저장)", failure);
                        }
                    });
                    return;
                }
            } catch (LinkageError olderCore) {
                coreUi.getLogger().warning("Kokonut-Core 에 DB API 가 없어 감정표현 슬롯을 이 서버 메모리에만 저장합니다");
            }
        }
        coreUi.getLogger().warning("Kokonut-Core DB 가 없어 감정표현 슬롯을 이 서버 메모리에만 저장합니다");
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

    /** 칸 8개 (복사본). 읽은 적이 없으면 기본 칸. */
    public static String[] get(UUID player) {
        String[] slots = CACHE.get(player);
        return slots == null ? defaults() : slots.clone();
    }

    static String[] defaults() {
        String[] slots = new String[SLOTS];
        for (int i = 0; i < DEFAULTS.size(); i++) slots[i] = DEFAULTS.get(i);
        return slots;
    }

    /** DB 에서 읽어 캐시에 넣는다 (메인 스레드 금지: 접속 직전 이벤트 스레드에서). */
    public static String[] load(UUID player) {
        Store s = store;
        ExecutorService w = worker;
        if (s != null && w != null && !w.isShutdown()) {
            try {
                String text = w.submit(() -> s.load(player)).get(5, TimeUnit.SECONDS);
                if (text != null) CACHE.put(player, parse(text));
            } catch (Exception failure) {
                plugin.getLogger().log(Level.WARNING, "감정표현 슬롯을 읽지 못했어요: " + player, failure);
            }
        }
        return get(player);
    }

    /** 칸을 바꾸고 (메인 스레드) 뒤에서 저장한다. */
    public static void set(UUID player, String[] slots) {
        String[] copy = Arrays.copyOf(slots, SLOTS);
        CACHE.put(player, copy);
        Store s = store;
        ExecutorService w = worker;
        if (s == null || w == null || w.isShutdown()) return;
        String text = format(copy);
        w.execute(() -> {
            try {
                s.save(player, text);
            } catch (Exception failure) {
                plugin.getLogger().log(Level.WARNING, "감정표현 슬롯을 저장하지 못했어요: " + player, failure);
            }
        });
    }

    public static void forget(UUID player) {
        CACHE.remove(player);
    }

    static String[] parse(String text) {
        String[] slots = new String[SLOTS];
        String[] parts = text.split(",", -1);
        for (int i = 0; i < SLOTS && i < parts.length; i++) {
            slots[i] = EmoteCatalog.get(parts[i].strip()) == null ? null : parts[i].strip();
        }
        return slots;
    }

    static String format(String[] slots) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < SLOTS; i++) {
            if (i > 0) out.append(',');
            if (slots[i] != null) out.append(slots[i]);
        }
        return out.toString();
    }
}
