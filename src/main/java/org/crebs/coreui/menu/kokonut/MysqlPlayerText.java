package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.database.CoreDatabase;
import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

/**
 * 플레이어마다 문자열 하나를 담는 MySQL 표 (Kokonut-Core 의 {@link CoreDatabase}). Core 가 켜져 있을 때만 불러온다.
 * 표는 처음 쓸 때 만들고, 만들지 못했으면 다음에 쓸 때 다시 시도한다.
 */
public final class MysqlPlayerText implements PlayerSaves.Store {
    private final CoreDatabase database;
    private final String table, column;
    private final int length;
    private boolean created; // 작업자 스레드에서만

    private MysqlPlayerText(CoreDatabase database, String name, String column, int length) {
        this.database = database;
        this.table = database.tablePrefix() + name;
        this.column = column;
        this.length = length;
    }

    /** 표 {@code <접두사><name>} 의 {@code column} 칸, Core DB 가 없으면 null. */
    public static PlayerSaves.@Nullable Store create(CoreUi plugin, String name, String column, int length) {
        CoreDatabase database = plugin.getServer().getServicesManager().load(CoreDatabase.class);
        return database == null ? null : new MysqlPlayerText(database, name, column, length);
    }

    private Connection open() throws Exception {
        Connection c = database.openConnection();
        if (created) return c;
        try (Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid CHAR(36) NOT NULL PRIMARY KEY, "
                    + column + " VARCHAR(" + length + ") NOT NULL, "
                    + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP)");
            created = true;
            return c;
        } catch (Exception failure) {
            c.close();
            throw failure;
        }
    }

    @Override
    public @Nullable String load(UUID player) throws Exception {
        try (Connection c = open();
             PreparedStatement s = c.prepareStatement("SELECT " + column + " FROM " + table + " WHERE uuid = ?")) {
            s.setString(1, player.toString());
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getString(1) : null;
            }
        }
    }

    @Override
    public void save(UUID player, String text) throws Exception {
        try (Connection c = open();
             PreparedStatement s = c.prepareStatement("INSERT INTO " + table + " (uuid, " + column + ") VALUES (?, ?) "
                     + "ON DUPLICATE KEY UPDATE " + column + " = VALUES(" + column + ")")) {
            s.setString(1, player.toString());
            s.setString(2, text);
            s.executeUpdate();
        }
    }
}
