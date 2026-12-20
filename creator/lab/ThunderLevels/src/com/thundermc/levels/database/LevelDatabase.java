package com.thundermc.levels.database;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.model.PlayerLevelData;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public class LevelDatabase {

    private final ThunderLevelsPlugin plugin;
    private Connection connection;

    public LevelDatabase(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void init() throws SQLException {
        File dbFile = new File(plugin.getDataFolder(), "levels.db");
        if (!dbFile.getParentFile().exists()) {
            dbFile.getParentFile().mkdirs();
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");
            st.execute("PRAGMA busy_timeout=5000;");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS player_levels (
                        uuid TEXT PRIMARY KEY,
                        level INTEGER NOT NULL DEFAULT 1,
                        xp INTEGER NOT NULL DEFAULT 0
                    );
                    """);
        }
    }

    public synchronized PlayerLevelData loadPlayer(UUID uuid) {
        if (connection == null) return new PlayerLevelData(uuid, 1, 0L);
        String sql = "SELECT level, xp FROM player_levels WHERE uuid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new PlayerLevelData(uuid, rs.getInt("level"), rs.getLong("xp"));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error cargando jugador " + uuid + ": " + e.getMessage());
        }
        return new PlayerLevelData(uuid, 1, 0L);
    }

    public synchronized void savePlayer(PlayerLevelData data) {
        if (connection == null || data == null) return;
        String sql = "INSERT INTO player_levels (uuid, level, xp) VALUES (?, ?, ?) " +
                "ON CONFLICT(uuid) DO UPDATE SET level = excluded.level, xp = excluded.xp;";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, data.getUuid().toString());
            ps.setInt(2, data.getLevel());
            ps.setLong(3, data.getXp());
            ps.executeUpdate();
            data.clearDirty();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando jugador " + data.getUuid() + ": " + e.getMessage());
        }
    }

    public synchronized void saveBatch(Collection<PlayerLevelData> list) {
        if (connection == null || list == null || list.isEmpty()) return;
        List<PlayerLevelData> dirtyList = new ArrayList<>();
        for (PlayerLevelData data : list) {
            if (data != null && data.isDirty()) {
                dirtyList.add(data);
            }
        }
        if (dirtyList.isEmpty()) return;

        String sql = "INSERT INTO player_levels (uuid, level, xp) VALUES (?, ?, ?) " +
                "ON CONFLICT(uuid) DO UPDATE SET level = excluded.level, xp = excluded.xp;";
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                for (PlayerLevelData data : dirtyList) {
                    ps.setString(1, data.getUuid().toString());
                    ps.setInt(2, data.getLevel());
                    ps.setLong(3, data.getXp());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            connection.commit();
            for (PlayerLevelData data : dirtyList) {
                data.clearDirty();
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error en saveBatch: " + e.getMessage());
            try {
                connection.rollback();
            } catch (SQLException ignored) {
            }
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }
    }

    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
            connection = null;
        }
    }
}
