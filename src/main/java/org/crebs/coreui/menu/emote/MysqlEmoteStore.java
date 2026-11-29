package org.crebs.coreui.menu.emote;

import kr.gomsv.kokonutCore.api.database.CoreDatabase;
import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

/** 감정표현 슬롯 MySQL 저장소 (Kokonut-Core 의 {@link CoreDatabase}). Core 가 켜져 있을 때만 불러온다. */
final class MysqlEmoteStore implements EmoteSlots.Store {
    private final CoreDatabase database;
    private final String table;

    private MysqlEmoteStore(CoreDatabase database) {
        this.database = database;
        this.table = database.tablePrefix() + "emote_slots";
    }

    static @Nullable MysqlEmoteStore create(CoreUi plugin) {
        CoreDatabase database = plugin.getServer().getServicesManager().load(CoreDatabase.class);
        return database == null ? null : new MysqlEmoteStore(database);
    }

    void createTable() throws Exception {
        try (Connection c = database.openConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid CHAR(36) NOT NULL PRIMARY KEY, "
                    + "slots VARCHAR(2048) NOT NULL, "
                    + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP)");
        }
    }

    @Override
    public @Nullable String load(UUID player) throws Exception {
        try (Connection c = database.openConnection();
             PreparedStatement s = c.prepareStatement("SELECT slots FROM " + table + " WHERE uuid = ?")) {
            s.setString(1, player.toString());
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getString(1) : null;
            }
        }
    }

    @Override
    public void save(UUID player, String slots) throws Exception {
        try (Connection c = database.openConnection();
             PreparedStatement s = c.prepareStatement("INSERT INTO " + table + " (uuid, slots) VALUES (?, ?) "
                     + "ON DUPLICATE KEY UPDATE slots = VALUES(slots)")) {
            s.setString(1, player.toString());
            s.setString(2, slots);
            s.executeUpdate();
        }
    }
}
