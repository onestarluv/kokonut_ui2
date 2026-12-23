package org.crebs.coreui.menu.emote;

import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.kokonut.MysqlPlayerText;
import org.crebs.coreui.menu.kokonut.PlayerSaves;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * 플레이어마다 감정표현 휠 8칸에 넣은 감정표현 (칸마다 {@link EmoteCatalog} id, 빈 칸은 null).
 * <p>
 * Kokonut-Core 가 켜져 있으면 MySQL 표 {@code <접두사>emote_slots} 에 저장해 서버끼리 같다. 접속 직전
 * ({@code AsyncPlayerPreLoginEvent}) 에 읽어 두고, 바꾸면 바로 보이고 저장은 뒤에서 한다 ({@link PlayerSaves}: 읽지 못한 동안
 * 바꾼 칸은 읽은 뒤에 저장된 칸 위에 적용한다). Core 가 없으면 이 서버 메모리에만 있다.
 */
public final class EmoteSlots {
    public static final int SLOTS = 8;
    static final List<String> DEFAULTS = List.of("player2:emote_wave", "player2:emote_angry",
            "player2:emote_handstand", "player2:emote_praise");

    private static volatile @Nullable PlayerSaves<String[]> saves;

    private EmoteSlots() {
    }

    public static void enable(CoreUi coreUi) {
        PlayerSaves.Store store = null;
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                store = MysqlPlayerText.create(coreUi, "emote_slots", "slots", 2048);
            } catch (LinkageError olderCore) {
                // 아래 경고
            }
        }
        if (store == null) coreUi.getLogger().warning("Kokonut-Core DB 가 없어 감정표현 슬롯을 이 서버 메모리에만 저장합니다");
        saves = new PlayerSaves<>("Kokonut_UI emote slots", store, defaults(), EmoteSlots::parse, EmoteSlots::format,
                (message, failure) -> coreUi.getLogger().log(Level.WARNING, "감정표현 슬롯: " + message, failure), id -> { }, 10_000);
    }

    public static void disable() {
        PlayerSaves<String[]> s = saves;
        if (s != null) s.close();
    }

    /** 칸 8개 (복사본). 읽은 적이 없으면 기본 칸. */
    public static String[] get(UUID player) {
        PlayerSaves<String[]> s = saves;
        return s == null ? defaults() : s.get(player).clone();
    }

    static String[] defaults() {
        String[] slots = new String[SLOTS];
        for (int i = 0; i < DEFAULTS.size(); i++) slots[i] = DEFAULTS.get(i);
        return slots;
    }

    /** DB 에서 읽어 캐시에 넣는다 (메인 스레드 금지: 접속 직전 이벤트 스레드에서). */
    static String[] load(UUID player) {
        PlayerSaves<String[]> s = saves;
        if (s != null) s.login(player);
        return get(player);
    }

    /** 접속한 플레이어의 칸을 아직 읽지 못했으면 뒤에서 읽는다. */
    public static void ensure(UUID player) {
        PlayerSaves<String[]> s = saves;
        if (s != null) s.ensure(player);
    }

    /** {@code slot} 칸을 바꾸고 (메인 스레드) 뒤에서 저장한다. {@code emote} 가 null 이면 비운다. */
    static void put(UUID player, int slot, @Nullable String emote) {
        PlayerSaves<String[]> s = saves;
        if (s != null) s.edit(player, slots -> with(slots, slot, emote));
    }

    /** {@code slot} 칸에 넣은 새 배열. 다른 칸에 이미 있으면 두 칸을 맞바꾼다. */
    static String[] with(String[] slots, int slot, @Nullable String emote) {
        String[] now = slots.clone();
        int existing = emote == null ? -1 : EmoteEditMenu.indexOf(now, emote);
        if (existing >= 0) now[existing] = now[slot];
        now[slot] = emote;
        return now;
    }

    static void forget(UUID player) {
        PlayerSaves<String[]> s = saves;
        if (s != null) s.forget(player);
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
