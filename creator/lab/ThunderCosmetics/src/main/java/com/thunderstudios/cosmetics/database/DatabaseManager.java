package com.thunderstudios.cosmetics.database;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;

import java.io.File;
import java.sql.*;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

public class DatabaseManager {

    private final ThunderCosmeticsPlugin plugin;
    private final File dbFile;
    private Connection connection;

    public DatabaseManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
        this.dbFile = new File(plugin.getDataFolder(), "cosmetics.db");
    }

    public synchronized void initialize() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            Class.forName("org.sqlite.JDBC");
            this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS cosmetics_players (
                        uuid VARCHAR(36) PRIMARY KEY,
                        active_tag VARCHAR(64),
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

                try {
                    statement.executeUpdate("ALTER TABLE cosmetics_players ADD COLUMN active_chat_formats VARCHAR(128);");
                } catch (SQLException ignored) {
                }
                try {
                    statement.executeUpdate("ALTER TABLE cosmetics_players ADD COLUMN active_chat_shadow VARCHAR(64);");
                } catch (SQLException ignored) {
                }
                try {
                    statement.executeUpdate("ALTER TABLE cosmetics_players ADD COLUMN active_trail VARCHAR(64);");
                } catch (SQLException ignored) {
                }
                try {
                    statement.executeUpdate("ALTER TABLE cosmetics_players ADD COLUMN active_aura VARCHAR(64);");
                } catch (SQLException ignored) {
                }
                try {
                    statement.executeUpdate("ALTER TABLE cosmetics_players ADD COLUMN active_join_message VARCHAR(64);");
                } catch (SQLException ignored) {
                }
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Error al inicializar la base de datos SQLite de cosmeticos", e);
        }
    }

    private synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        }
        return connection;
    }

    public CompletableFuture<PlayerCosmetics> loadPlayerAsync(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> {
            PlayerCosmetics cosmetics = new PlayerCosmetics(uuid);
            String query = "SELECT active_tag, active_chatcolor, active_chat_shadow, active_chat_formats, active_glow, active_aura, active_pet, active_trail, active_join_message FROM cosmetics_players WHERE uuid = ?";
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(query)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        cosmetics.setActiveTag(rs.getString("active_tag"));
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
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error al cargar cosmeticos para " + uuid, e);
            }
            return cosmetics;
        });
    }

    public CompletableFuture<Void> savePlayerAsync(PlayerCosmetics cosmetics) {
        if (cosmetics == null || !cosmetics.isDirty()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.runAsync(() -> savePlayerInternal(cosmetics));
    }

    public synchronized void savePlayerSync(PlayerCosmetics cosmetics) {
        if (cosmetics == null) return;
        savePlayerInternal(cosmetics);
    }

    private synchronized void savePlayerInternal(PlayerCosmetics cosmetics) {
        String upsert = """
            INSERT INTO cosmetics_players (uuid, active_tag, active_chatcolor, active_chat_shadow, active_chat_formats, active_glow, active_aura, active_pet, active_trail, active_join_message)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                active_tag = excluded.active_tag,
                active_chatcolor = excluded.active_chatcolor,
                active_chat_shadow = excluded.active_chat_shadow,
                active_chat_formats = excluded.active_chat_formats,
                active_glow = excluded.active_glow,
                active_aura = excluded.active_aura,
                active_pet = excluded.active_pet,
                active_trail = excluded.active_trail,
                active_join_message = excluded.active_join_message;
        """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(upsert)) {
            ps.setString(1, cosmetics.getUuid().toString());
            ps.setString(2, cosmetics.getActiveTag());
            ps.setString(3, cosmetics.getActiveChatColor());
            ps.setString(4, cosmetics.getActiveChatShadow());
            ps.setString(5, cosmetics.getSerializedChatFormats());
            ps.setString(6, cosmetics.getActiveGlowColor());
            ps.setString(7, cosmetics.getActiveAuraId());
            ps.setString(8, cosmetics.getActivePetId());
            ps.setString(9, cosmetics.getActiveTrailId());
            ps.setString(10, cosmetics.getActiveJoinMessageId());
            ps.executeUpdate();
            cosmetics.setDirty(false);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Error al guardar cosmeticos para " + cosmetics.getUuid(), e);
        }
    }

    public synchronized void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException ignored) {
        }
    }
}
