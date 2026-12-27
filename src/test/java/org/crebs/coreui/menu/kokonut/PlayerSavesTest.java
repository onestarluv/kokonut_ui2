package org.crebs.coreui.menu.kokonut;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;

import static org.junit.jupiter.api.Assertions.*;

class PlayerSavesTest {
    private static final class Db implements PlayerSaves.Store {
        final Map<UUID, String> rows = new ConcurrentHashMap<>();
        volatile boolean down;
        volatile int loads;

        @Override
        public String load(UUID player) throws Exception {
            loads++;
            if (down) throw new SQLException("down");
            return rows.get(player);
        }

        @Override
        public void save(UUID player, String text) throws Exception {
            if (down) throw new SQLException("down");
            rows.put(player, text);
        }
    }

    private static final String STORED = "sell_price=0,mob_health_bar=0";
    private final UUID id = UUID.randomUUID();
    private final Db db = new Db();
    private final Set<UUID> late = ConcurrentHashMap.newKeySet();
    private PlayerSaves<Map<Setting, Boolean>> saves = saves(20);

    private PlayerSaves<Map<Setting, Boolean>> saves(long retryMillis) {
        return new PlayerSaves<>("test", db, Map.of(), PlayerSettings::parse, PlayerSettings::format, (m, e) -> { }, late::add, retryMillis);
    }

    @AfterEach
    void close() {
        saves.close();
    }

    private void set(Setting setting, boolean on) {
        saves.edit(id, values -> {
            Map<Setting, Boolean> now = new java.util.EnumMap<>(Setting.class);
            now.putAll(values);
            now.put(setting, on);
            return now;
        });
    }

    private static void await(BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 400 && !done.getAsBoolean(); i++) Thread.sleep(5);
        assertTrue(done.getAsBoolean());
    }

    @Test
    void oldHealthBarSettingBecomesBoth() {
        for (boolean on : new boolean[]{true, false}) {
            var both = Map.of(Setting.MOB_HEALTH_BAR, on, Setting.PLAYER_HEALTH_BAR, on);
            assertEquals(both, PlayerSettings.parse("health_bar=" + (on ? 1 : 0)));
            assertEquals(both, PlayerSettings.parse(PlayerSettings.format(both)));
        }
        assertEquals(Map.of(Setting.MOB_HEALTH_BAR, true, Setting.PLAYER_HEALTH_BAR, false),
                PlayerSettings.parse("mob_health_bar=1,health_bar=0"), "the new value wins");
        assertEquals(Map.of(Setting.MOB_HEALTH_BAR, false), PlayerSettings.parse("mob_health_bar=0"), "one alone leaves the other at its default");
    }

    @Test
    void savesOnTopOfWhatWasStored() throws Exception {
        db.rows.put(id, STORED);
        saves.login(id);
        assertEquals(false, saves.get(id).get(Setting.SELL_PRICE));
        set(Setting.SKILL_HUD, false);
        await(() -> "sell_price=0,mob_health_bar=0,skill_hud=0".equals(db.rows.get(id)));
    }

    @Test
    void changeWhileTheDatabaseIsDownKeepsTheStoredValues() throws Exception {
        db.rows.put(id, STORED);
        db.down = true;
        saves.login(id);
        saves.ensure(id);
        set(Setting.SKILL_HUD, false);
        assertEquals(Map.of(Setting.SKILL_HUD, false), saves.get(id), "shown at once");
        Thread.sleep(60);
        assertEquals(STORED, db.rows.get(id));
        db.down = false;
        await(() -> "sell_price=0,mob_health_bar=0,skill_hud=0".equals(db.rows.get(id)));
        assertEquals(false, saves.get(id).get(Setting.SELL_PRICE));
        await(() -> late.contains(id));
    }

    @Test
    void changeWithoutAnyReadLoadsFirst() throws Exception {
        // A second login of the same account: the quit of the first drops what the second had read.
        db.rows.put(id, STORED);
        saves.login(id);
        saves.forget(id);
        set(Setting.SKILL_HUD, false);
        await(() -> "sell_price=0,mob_health_bar=0,skill_hud=0".equals(db.rows.get(id)));
    }

    @Test
    void quitTriesTheWaitingChangeOnceMore() throws Exception {
        saves.close();
        saves = saves(60_000);
        db.rows.put(id, STORED);
        db.down = true;
        set(Setting.SKILL_HUD, false);
        await(() -> db.loads == 1);
        db.down = false;
        saves.forget(id);
        await(() -> "sell_price=0,mob_health_bar=0,skill_hud=0".equals(db.rows.get(id)));
    }

    @Test
    void closeSavesWaitingChangesWithoutWaitingForTheRetry() throws Exception {
        saves.close();
        saves = saves(60_000);
        db.rows.put(id, STORED);
        db.down = true;
        set(Setting.SKILL_HUD, false);
        await(() -> db.loads == 1);
        db.down = false;
        long start = System.nanoTime();
        saves.close();
        assertEquals("sell_price=0,mob_health_bar=0,skill_hud=0", db.rows.get(id));
        assertTrue(System.nanoTime() - start < 4_000_000_000L);
    }

    @Test
    void retryStopsAfterThePlayerLeft() throws Exception {
        db.down = true;
        saves.ensure(id);
        await(() -> db.loads >= 2);
        saves.forget(id);
        Thread.sleep(60);
        int loads = db.loads;
        Thread.sleep(100);
        assertEquals(loads, db.loads);
    }

    @Test
    void memoryOnlyWithoutStore() {
        var memory = new PlayerSaves<>("test", null, "a", s -> s, s -> s, (m, e) -> { }, p -> { }, 20);
        memory.login(id);
        memory.edit(id, s -> s + "b");
        assertEquals("ab", memory.get(id));
        memory.close();
    }
}
