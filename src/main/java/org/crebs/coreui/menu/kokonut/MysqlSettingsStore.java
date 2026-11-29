package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.database.CoreDatabase;
import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

/** 플레이어 설정 MySQL 저장소 (Kokonut-Core 의 {@link CoreDatabase}). Core 가 켜져 있을 때만 불러온다. */
final class MysqlSettingsStore implements PlayerSettings.Store {
    private final CoreDatabase database;
    private final String table;

    private MysqlSettingsStore(CoreDatabase database) {
        this.database = database;
        this.table = database.tablePrefix() + "ui_settings";
    }

    static @Nullable MysqlSettingsStore create(CoreUi plugin) {
        CoreDatabase database = plugin.getServer().getServicesManager().load(CoreDatabase.class);
        return database == null ? null : new MysqlSettingsStore(database);
    }

    void createTable() throws Exception {
        try (Connection c = database.openConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid CHAR(36) NOT NULL PRIMARY KEY, "
                    + "settings VARCHAR(1024) NOT NULL, "
                    + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP)");
        }
    }

    @Override
    public @Nullable String load(UUID player) throws Exception {
        try (Connection c = database.openConnection();
             PreparedStatement s = c.prepareStatement("SELECT settings FROM " + table + " WHERE uuid = ?")) {
            s.setString(1, player.toString());
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getString(1) : null;
            }
        }
    }

    @Override
    public void save(UUID player, String values) throws Exception {
        try (Connection c = database.openConnection();
             PreparedStatement s = c.prepareStatement("INSERT INTO " + table + " (uuid, settings) VALUES (?, ?) "
                     + "ON DUPLICATE KEY UPDATE settings = VALUES(settings)")) {
            s.setString(1, player.toString());
            s.setString(2, values);
            s.executeUpdate();
        }
    }
}
