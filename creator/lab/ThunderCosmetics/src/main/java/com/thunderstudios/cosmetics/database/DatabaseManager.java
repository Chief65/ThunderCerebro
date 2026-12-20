package com.thunderstudios.cosmetics.database;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;

import java.io.File;
import java.sql.*;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class DatabaseManager {

    private final ThunderCosmeticsPlugin plugin;
    private final File dbFile;
    private final ExecutorService dbExecutor;
    private Connection connection;

    public DatabaseManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
        this.dbFile = new File(plugin.getDataFolder(), "cosmetics.db");
        this.dbExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ThunderCosmetics-SQLite");
            t.setDaemon(true);
            return t;
        });
    }

    public synchronized void initialize() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            Class.forName("org.sqlite.JDBC");
            this.connection = openConnection();

            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL;");
                statement.execute("PRAGMA synchronous=NORMAL;");
                statement.execute("PRAGMA busy_timeout=5000;");

                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS cosmetics_players (
                        uuid VARCHAR(36) PRIMARY KEY,
                        active_tag VARCHAR(64),
                        active_nickcolor VARCHAR(64),
                        active_chatcolor VARCHAR(64),
                        active_chat_shadow VARCHAR(64),
                        active_chat_formats VARCHAR(128),
                        active_glow VARCHAR(32),
                        active_aura VARCHAR(64),
                        active_pet VARCHAR(64),
                        active_trail VARCHAR(64),
                        active_join_message VARCHAR(64)
                    );
                """);

                addColumnIfMissing(statement, "active_chat_formats VARCHAR(128)");
                addColumnIfMissing(statement, "active_chat_shadow VARCHAR(64)");
                addColumnIfMissing(statement, "active_trail VARCHAR(64)");
                addColumnIfMissing(statement, "active_aura VARCHAR(64)");
                addColumnIfMissing(statement, "active_join_message VARCHAR(64)");
                addColumnIfMissing(statement, "active_nickcolor VARCHAR(64)");
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Error al inicializar la base de datos SQLite de cosmeticos", e);
        }
    }

    private void addColumnIfMissing(Statement statement, String columnDef) {
        try {
            statement.executeUpdate("ALTER TABLE cosmetics_players ADD COLUMN " + columnDef + ";");
        } catch (SQLException ignored) {
            // La columna ya existe
        }
    }

    private Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA busy_timeout=5000;");
        }
        return conn;
    }

    private synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = openConnection();
        }
        return connection;
    }

    public CompletableFuture<PlayerCosmetics> loadPlayerAsync(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> loadPlayerInternal(uuid), dbExecutor);
    }

    private synchronized PlayerCosmetics loadPlayerInternal(UUID uuid) {
        PlayerCosmetics cosmetics = new PlayerCosmetics(uuid);
        String query = "SELECT active_tag, active_nickcolor, active_chatcolor, active_chat_shadow, active_chat_formats, active_glow, active_aura, active_pet, active_trail, active_join_message FROM cosmetics_players WHERE uuid = ?";
        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement(query)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        cosmetics.setActiveTag(rs.getString("active_tag"));
                        cosmetics.setActiveNickColor(rs.getString("active_nickcolor"));
                        cosmetics.setActiveChatColor(rs.getString("active_chatcolor"));
                        cosmetics.setActiveChatShadow(rs.getString("active_chat_shadow"));
                        cosmetics.loadSerializedChatFormats(rs.getString("active_chat_formats"));
                        cosmetics.setActiveGlowColor(rs.getString("active_glow"));
                        cosmetics.setActiveAuraId(rs.getString("active_aura"));
                        cosmetics.setActivePetId(rs.getString("active_pet"));
                        cosmetics.setActiveTrailId(rs.getString("active_trail"));
                        cosmetics.setActiveJoinMessageId(rs.getString("active_join_message"));
                        cosmetics.setDirty(false);
                    }
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Error al cargar cosmeticos para " + uuid, e);
        }
        return cosmetics;
    }

    public CompletableFuture<Void> savePlayerAsync(PlayerCosmetics cosmetics) {
        if (cosmetics == null || !cosmetics.isDirty()) {
            return CompletableFuture.completedFuture(null);
        }
        // Capturar snapshot inmutable y limpiar dirty ANTES de despachar al hilo async para evitar lost-updates
        PlayerCosmetics.Snapshot snap = cosmetics.captureSnapshotAndResetDirty();
        return CompletableFuture.runAsync(() -> saveSnapshotInternal(snap), dbExecutor);
    }

    public synchronized void savePlayerSync(PlayerCosmetics cosmetics) {
        if (cosmetics == null || !cosmetics.isDirty()) return;
        PlayerCosmetics.Snapshot snap = cosmetics.captureSnapshotAndResetDirty();
        saveSnapshotInternal(snap);
    }

    private synchronized void saveSnapshotInternal(PlayerCosmetics.Snapshot snap) {
        String upsert = """
            INSERT INTO cosmetics_players (uuid, active_tag, active_nickcolor, active_chatcolor, active_chat_shadow, active_chat_formats, active_glow, active_aura, active_pet, active_trail, active_join_message)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                active_tag = excluded.active_tag,
                active_nickcolor = excluded.active_nickcolor,
                active_chatcolor = excluded.active_chatcolor,
                active_chat_shadow = excluded.active_chat_shadow,
                active_chat_formats = excluded.active_chat_formats,
                active_glow = excluded.active_glow,
                active_aura = excluded.active_aura,
                active_pet = excluded.active_pet,
                active_trail = excluded.active_trail,
                active_join_message = excluded.active_join_message;
        """;
        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement(upsert)) {
                ps.setString(1, snap.uuid().toString());
                ps.setString(2, snap.activeTag());
                ps.setString(3, snap.activeNickColor());
                ps.setString(4, snap.activeChatColor());
                ps.setString(5, snap.activeChatShadow());
                ps.setString(6, snap.serializedChatFormats());
                ps.setString(7, snap.activeGlowColor());
                ps.setString(8, snap.activeAuraId());
                ps.setString(9, snap.activePetId());
                ps.setString(10, snap.activeTrailId());
                ps.setString(11, snap.activeJoinMessageId());
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Error al guardar cosmeticos para " + snap.uuid(), e);
        }
    }

    public synchronized void close() {
        dbExecutor.shutdown();
        try {
            if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dbExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            dbExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException ignored) {
        }
    }
}
