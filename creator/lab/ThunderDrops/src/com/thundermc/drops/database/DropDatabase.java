package com.thundermc.drops.database;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.PlayerDropData;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class DropDatabase {

    public record PendingRecord(long id, UUID uuid, String tierId, String finalRarityId, String rewardId) {}
    public record HistoryEntry(String rarityId, String rewardName, long openedAt) {}

    private final ThunderDropsPlugin plugin;
    private Connection connection;

    public DropDatabase(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void init() throws SQLException {
        File dbFile = new File(plugin.getDataFolder(), "drops.db");
        if (!dbFile.getParentFile().exists()) {
            dbFile.getParentFile().mkdirs();
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");
            st.execute("PRAGMA busy_timeout=5000;");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS player_drops (
                        uuid TEXT PRIMARY KEY,
                        standard_count INTEGER NOT NULL DEFAULT 0,
                        rara_count INTEGER NOT NULL DEFAULT 0,
                        epic_count INTEGER NOT NULL DEFAULT 0,
                        mitica_count INTEGER NOT NULL DEFAULT 0,
                        divine_count INTEGER NOT NULL DEFAULT 0,
                        boss_count INTEGER NOT NULL DEFAULT 0,
                        total_opened INTEGER NOT NULL DEFAULT 0,
                        pity_epic INTEGER NOT NULL DEFAULT 0,
                        pity_mythic INTEGER NOT NULL DEFAULT 0,
                        super_won INTEGER NOT NULL DEFAULT 0,
                        rara_won INTEGER NOT NULL DEFAULT 0,
                        epica_won INTEGER NOT NULL DEFAULT 0,
                        mitica_won INTEGER NOT NULL DEFAULT 0,
                        divina_won INTEGER NOT NULL DEFAULT 0,
                        boss_won INTEGER NOT NULL DEFAULT 0,
                        fast_gui INTEGER NOT NULL DEFAULT 0
                    );
                    """);
            ensurePlayerDropsColumns(st);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS pending_drops (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        uuid TEXT NOT NULL,
                        tier TEXT NOT NULL,
                        final_rarity TEXT NOT NULL,
                        reward_id TEXT NOT NULL,
                        created_at INTEGER NOT NULL
                    );
                    """);
            st.execute("""
                    CREATE TABLE IF NOT EXISTS drop_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        uuid TEXT NOT NULL,
                        rarity TEXT NOT NULL,
                        reward_name TEXT NOT NULL,
                        opened_at INTEGER NOT NULL
                    );
                    """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_pending_uuid ON pending_drops(uuid);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_history_uuid ON drop_history(uuid, opened_at DESC);");
        }
    }

    private void ensurePlayerDropsColumns(Statement st) throws SQLException {
        Set<String> cols = new HashSet<>();
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(player_drops);")) {
            while (rs.next()) {
                cols.add(rs.getString("name").toLowerCase());
            }
        }
        String[] required = {"rara_count", "mitica_count", "boss_count", "boss_won"};
        for (String col : required) {
            if (!cols.contains(col)) {
                st.execute("ALTER TABLE player_drops ADD COLUMN " + col + " INTEGER NOT NULL DEFAULT 0;");
                plugin.getLogger().info("[Lootbox] Migración SQLite: columna '" + col + "' añadida a player_drops.");
            }
        }
    }

    public synchronized PlayerDropData loadPlayer(UUID uuid) {
        PlayerDropData data = new PlayerDropData(uuid);
        if (connection == null) return data;
        String sql = "SELECT * FROM player_drops WHERE uuid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    data.loadFromDb(
                            rs.getInt("standard_count"),
                            rs.getInt("rara_count"),
                            rs.getInt("epic_count"),
                            rs.getInt("mitica_count"),
                            rs.getInt("divine_count"),
                            rs.getInt("boss_count"),
                            rs.getInt("total_opened"),
                            rs.getInt("pity_epic"),
                            rs.getInt("pity_mythic"),
                            rs.getInt("super_won"),
                            rs.getInt("rara_won"),
                            rs.getInt("epica_won"),
                            rs.getInt("mitica_won"),
                            rs.getInt("divina_won"),
                            rs.getInt("boss_won"),
                            rs.getInt("fast_gui") != 0
                    );
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error cargando player_drops " + uuid + ": " + e.getMessage());
        }
        return data;
    }

    private static final String UPSERT_SQL = """
            INSERT INTO player_drops (
                uuid, standard_count, rara_count, epic_count, mitica_count, divine_count, boss_count,
                total_opened, pity_epic, pity_mythic,
                super_won, rara_won, epica_won, mitica_won, divina_won, boss_won, fast_gui
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                standard_count = excluded.standard_count,
                rara_count = excluded.rara_count,
                epic_count = excluded.epic_count,
                mitica_count = excluded.mitica_count,
                divine_count = excluded.divine_count,
                boss_count = excluded.boss_count,
                total_opened = excluded.total_opened,
                pity_epic = excluded.pity_epic,
                pity_mythic = excluded.pity_mythic,
                super_won = excluded.super_won,
                rara_won = excluded.rara_won,
                epica_won = excluded.epica_won,
                mitica_won = excluded.mitica_won,
                divina_won = excluded.divina_won,
                boss_won = excluded.boss_won,
                fast_gui = excluded.fast_gui;
            """;

    public synchronized void savePlayer(PlayerDropData data) {
        if (connection == null || data == null) return;
        try (PreparedStatement ps = connection.prepareStatement(UPSERT_SQL)) {
            bindPlayer(ps, data);
            ps.executeUpdate();
            data.clearDirty();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando player_drops " + data.getUuid() + ": " + e.getMessage());
        }
    }

    public synchronized void saveBatch(Collection<PlayerDropData> list) {
        if (connection == null || list == null || list.isEmpty()) return;
        List<PlayerDropData> dirtyList = new ArrayList<>();
        for (PlayerDropData d : list) {
            if (d != null && d.isDirty()) dirtyList.add(d);
        }
        if (dirtyList.isEmpty()) return;

        try {
            connection.setAutoCommit(false);
            try (PreparedStatement ps = connection.prepareStatement(UPSERT_SQL)) {
                for (PlayerDropData data : dirtyList) {
                    bindPlayer(ps, data);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            connection.commit();
            for (PlayerDropData data : dirtyList) data.clearDirty();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error en saveBatch drops: " + e.getMessage());
            try { connection.rollback(); } catch (SQLException ignored) {}
        } finally {
            try { connection.setAutoCommit(true); } catch (SQLException ignored) {}
        }
    }

    private void bindPlayer(PreparedStatement ps, PlayerDropData data) throws SQLException {
        ps.setString(1, data.getUuid().toString());
        ps.setInt(2, data.getSuperCount());
        ps.setInt(3, data.getRaraCount());
        ps.setInt(4, data.getEpicCount());
        ps.setInt(5, data.getMiticaCount());
        ps.setInt(6, data.getDivineCount());
        ps.setInt(7, data.getJefesCount());
        ps.setInt(8, data.getTotalOpened());
        ps.setInt(9, data.getPityEpic());
        ps.setInt(10, data.getPityMythic());
        ps.setInt(11, data.getSuperWon());
        ps.setInt(12, data.getRaraWon());
        ps.setInt(13, data.getEpicaWon());
        ps.setInt(14, data.getMiticaWon());
        ps.setInt(15, data.getDivinaWon());
        ps.setInt(16, data.getBossWon());
        ps.setInt(17, data.isFastGuiMode() ? 1 : 0);
    }

    public synchronized long insertPending(UUID uuid, String tierId, String finalRarityId, String rewardId) {
        if (connection == null) return -1L;
        String sql = "INSERT INTO pending_drops (uuid, tier, final_rarity, reward_id, created_at) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, tierId);
            ps.setString(3, finalRarityId);
            ps.setString(4, rewardId);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error insertando pending_drop: " + e.getMessage());
        }
        return -1L;
    }

    public synchronized void deletePending(long id) {
        if (connection == null || id <= 0) return;
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM pending_drops WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error eliminando pending_drop " + id + ": " + e.getMessage());
        }
    }

    public synchronized List<PendingRecord> loadPending(UUID uuid) {
        List<PendingRecord> out = new ArrayList<>();
        if (connection == null) return out;
        String sql = "SELECT id, tier, final_rarity, reward_id FROM pending_drops WHERE uuid = ? ORDER BY id ASC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new PendingRecord(
                            rs.getLong("id"),
                            uuid,
                            rs.getString("tier"),
                            rs.getString("final_rarity"),
                            rs.getString("reward_id")
                    ));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error leyendo pending_drops: " + e.getMessage());
        }
        return out;
    }

    public synchronized void insertHistory(UUID uuid, DropRarity rarity, String rewardName) {
        if (connection == null) return;
        String sql = "INSERT INTO drop_history (uuid, rarity, reward_name, opened_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, rarity.getId());
            ps.setString(3, rewardName);
            ps.setLong(4, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error insertando historial: " + e.getMessage());
        }
    }

    public synchronized List<HistoryEntry> loadRecentHistory(UUID uuid, int limit) {
        List<HistoryEntry> out = new ArrayList<>();
        if (connection == null) return out;
        String sql = "SELECT rarity, reward_name, opened_at FROM drop_history WHERE uuid = ? ORDER BY opened_at DESC LIMIT ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new HistoryEntry(
                            rs.getString("rarity"),
                            rs.getString("reward_name"),
                            rs.getLong("opened_at")
                    ));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error leyendo historial: " + e.getMessage());
        }
        return out;
    }

    public synchronized void close() {
        if (connection != null) {
            try { connection.close(); } catch (SQLException ignored) {}
            connection = null;
        }
    }
}
