package com.thunderstudios.bosses.database;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.PlayerMailboxItem;
import com.thunderstudios.bosses.model.WeeklyPlayerStats;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DatabaseManager {

    private final ThunderBossesPlugin plugin;
    private Connection connection;
    private final Object lock = new Object();

    public DatabaseManager(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        try {
            File dataFolder = plugin.getDataFolder();
            if (!dataFolder.exists()) {
                dataFolder.mkdirs();
            }

            File dbFile = new File(dataFolder, plugin.getConfig().getString("settings.database_file", "bosses.db"));
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode = WAL;");
                st.execute("PRAGMA synchronous = NORMAL;");

                // 1. Temporadas
                st.execute("""
                    CREATE TABLE IF NOT EXISTS boss_season (
                        season_id INTEGER PRIMARY KEY,
                        start_time INTEGER NOT NULL,
                        end_time INTEGER NOT NULL,
                        status TEXT NOT NULL
                    );
                """);

                // 2. Estadisticas semanales
                st.execute("""
                    CREATE TABLE IF NOT EXISTS boss_weekly_stats (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        season_id INTEGER NOT NULL,
                        boss_id TEXT NOT NULL,
                        player_uuid TEXT NOT NULL,
                        player_name TEXT NOT NULL,
                        kills INTEGER DEFAULT 0,
                        damage REAL DEFAULT 0.0,
                        UNIQUE(season_id, boss_id, player_uuid)
                    );
                """);

                // 3. Buzon de recompensas
                st.execute("""
                    CREATE TABLE IF NOT EXISTS player_mailbox (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        player_uuid TEXT NOT NULL,
                        title TEXT NOT NULL,
                        commands TEXT NOT NULL,
                        claimed INTEGER DEFAULT 0,
                        created_at INTEGER NOT NULL
                    );
                """);

                // 4. Ubicacion de hologramas de Tops
                st.execute("""
                    CREATE TABLE IF NOT EXISTS boss_top_holograms (
                        boss_id TEXT PRIMARY KEY,
                        world TEXT NOT NULL,
                        x REAL NOT NULL,
                        y REAL NOT NULL,
                        z REAL NOT NULL,
                        hologram_name TEXT NOT NULL
                    );
                """);
            }
            plugin.getLogger().info("Base de datos SQLite inicializada exitosamente.");
        } catch (Exception e) {
            plugin.getLogger().severe("Error al conectar a SQLite: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void close() {
        synchronized (lock) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException ignored) {}
            }
        }
    }

    // --- TEMPORADAS ---

    public int getOrCreateCurrentSeason(long durationMillis) {
        synchronized (lock) {
            long now = System.currentTimeMillis();
            try (PreparedStatement ps = connection.prepareStatement("SELECT season_id, end_time FROM boss_season WHERE status = 'ACTIVE' ORDER BY season_id DESC LIMIT 1;")) {
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    long end = rs.getLong("end_time");
                    if (now < end) {
                        return rs.getInt("season_id");
                    } else {
                        // Expirada: marcar como finalizada
                        int oldSeason = rs.getInt("season_id");
                        try (PreparedStatement update = connection.prepareStatement("UPDATE boss_season SET status = 'FINISHED' WHERE season_id = ?;")) {
                            update.setInt(1, oldSeason);
                            update.executeUpdate();
                        }
                    }
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }

            // Crear nueva temporada
            int nextSeasonId = 1;
            try (Statement st = connection.createStatement();
                 ResultSet rs = st.executeQuery("SELECT MAX(season_id) FROM boss_season;")) {
                if (rs.next()) {
                    nextSeasonId = rs.getInt(1) + 1;
                }
            } catch (SQLException ignored) {}

            long start = now;
            long end = start + durationMillis;
            try (PreparedStatement ps = connection.prepareStatement("INSERT INTO boss_season (season_id, start_time, end_time, status) VALUES (?, ?, ?, 'ACTIVE');")) {
                ps.setInt(1, nextSeasonId);
                ps.setLong(2, start);
                ps.setLong(3, end);
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
            return nextSeasonId;
        }
    }

    public long getSeasonEndTime(int seasonId) {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement("SELECT end_time FROM boss_season WHERE season_id = ?;")) {
                ps.setInt(1, seasonId);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    return rs.getLong("end_time");
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
            return System.currentTimeMillis() + (7L * 24 * 3600 * 1000);
        }
    }

    // --- ESTADISTICAS SEMANALES ---

    public void addCombatStats(int seasonId, String bossId, UUID playerUuid, String playerName, boolean kill, double damage) {
        synchronized (lock) {
            String sql = """
                INSERT INTO boss_weekly_stats (season_id, boss_id, player_uuid, player_name, kills, damage)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT(season_id, boss_id, player_uuid) DO UPDATE SET
                    player_name = excluded.player_name,
                    kills = kills + excluded.kills,
                    damage = damage + excluded.damage;
            """;
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, seasonId);
                ps.setString(2, bossId.toLowerCase());
                ps.setString(3, playerUuid.toString());
                ps.setString(4, playerName);
                ps.setInt(5, kill ? 1 : 0);
                ps.setDouble(6, damage);
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    public List<WeeklyPlayerStats> getTopKills(int seasonId, String bossId, int limit) {
        List<WeeklyPlayerStats> result = new ArrayList<>();
        synchronized (lock) {
            String sql = "SELECT player_uuid, player_name, kills, damage FROM boss_weekly_stats WHERE season_id = ? AND boss_id = ? AND kills > 0 ORDER BY kills DESC, damage DESC LIMIT ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, seasonId);
                ps.setString(2, bossId.toLowerCase());
                ps.setInt(3, limit);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    result.add(new WeeklyPlayerStats(
                            UUID.fromString(rs.getString("player_uuid")),
                            rs.getString("player_name"),
                            rs.getInt("kills"),
                            rs.getDouble("damage")
                    ));
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public List<WeeklyPlayerStats> getTopDamage(int seasonId, String bossId, int limit) {
        List<WeeklyPlayerStats> result = new ArrayList<>();
        synchronized (lock) {
            String sql = "SELECT player_uuid, player_name, kills, damage FROM boss_weekly_stats WHERE season_id = ? AND boss_id = ? AND damage > 0 ORDER BY damage DESC LIMIT ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, seasonId);
                ps.setString(2, bossId.toLowerCase());
                ps.setInt(3, limit);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    result.add(new WeeklyPlayerStats(
                            UUID.fromString(rs.getString("player_uuid")),
                            rs.getString("player_name"),
                            rs.getInt("kills"),
                            rs.getDouble("damage")
                    ));
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public WeeklyPlayerStats getPlayerStats(int seasonId, String bossId, UUID uuid) {
        synchronized (lock) {
            String sql = "SELECT player_name, kills, damage FROM boss_weekly_stats WHERE season_id = ? AND boss_id = ? AND player_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, seasonId);
                ps.setString(2, bossId.toLowerCase());
                ps.setString(3, uuid.toString());
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    return new WeeklyPlayerStats(uuid, rs.getString("player_name"), rs.getInt("kills"), rs.getDouble("damage"));
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return new WeeklyPlayerStats(uuid, "Tú", 0, 0.0);
    }

    public int getPlayerRankKills(int seasonId, String bossId, UUID uuid) {
        synchronized (lock) {
            String sql = """
                SELECT COUNT(*) + 1 AS rank FROM boss_weekly_stats
                WHERE season_id = ? AND boss_id = ? AND kills > (
                    SELECT COALESCE(kills, 0) FROM boss_weekly_stats WHERE season_id = ? AND boss_id = ? AND player_uuid = ?
                );
            """;
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, seasonId);
                ps.setString(2, bossId.toLowerCase());
                ps.setInt(3, seasonId);
                ps.setString(4, bossId.toLowerCase());
                ps.setString(5, uuid.toString());
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    return rs.getInt("rank");
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return -1;
    }

    public int getPlayerRankDamage(int seasonId, String bossId, UUID uuid) {
        synchronized (lock) {
            String sql = """
                SELECT COUNT(*) + 1 AS rank FROM boss_weekly_stats
                WHERE season_id = ? AND boss_id = ? AND damage > (
                    SELECT COALESCE(damage, 0) FROM boss_weekly_stats WHERE season_id = ? AND boss_id = ? AND player_uuid = ?
                );
            """;
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, seasonId);
                ps.setString(2, bossId.toLowerCase());
                ps.setInt(3, seasonId);
                ps.setString(4, bossId.toLowerCase());
                ps.setString(5, uuid.toString());
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    return rs.getInt("rank");
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return -1;
    }

    // --- BUZÓN DE RECOMPENSAS ---

    public void addMailboxItem(UUID playerUuid, String title, List<String> commands) {
        synchronized (lock) {
            String cmdJoin = String.join(";;", commands);
            String sql = "INSERT INTO player_mailbox (player_uuid, title, commands, claimed, created_at) VALUES (?, ?, ?, 0, ?);";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUuid.toString());
                ps.setString(2, title);
                ps.setString(3, cmdJoin);
                ps.setLong(4, System.currentTimeMillis());
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    public List<PlayerMailboxItem> getUnclaimedMailboxItems(UUID playerUuid) {
        List<PlayerMailboxItem> list = new ArrayList<>();
        synchronized (lock) {
            String sql = "SELECT id, title, commands, created_at FROM player_mailbox WHERE player_uuid = ? AND claimed = 0 ORDER BY created_at ASC;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUuid.toString());
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    long id = rs.getLong("id");
                    String title = rs.getString("title");
                    String cmds = rs.getString("commands");
                    long created = rs.getLong("created_at");
                    List<String> commandList = cmds.isBlank() ? Collections.emptyList() : Arrays.asList(cmds.split(";;"));
                    list.add(new PlayerMailboxItem(id, playerUuid, title, commandList, false, created));
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return list;
    }

    public void markMailboxItemClaimed(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement("UPDATE player_mailbox SET claimed = 1 WHERE id = ?;")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    // --- HOLOGRAMAS TOP ---

    public void saveTopHologramLocation(String bossId, Location loc, String holoName) {
        synchronized (lock) {
            String sql = "INSERT OR REPLACE INTO boss_top_holograms (boss_id, world, x, y, z, hologram_name) VALUES (?, ?, ?, ?, ?, ?);";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, bossId.toLowerCase());
                ps.setString(2, loc.getWorld().getName());
                ps.setDouble(3, loc.getX());
                ps.setDouble(4, loc.getY());
                ps.setDouble(5, loc.getZ());
                ps.setString(6, holoName);
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    public Map<String, Location> getTopHologramLocations() {
        Map<String, Location> map = new ConcurrentHashMap<>();
        synchronized (lock) {
            try (Statement st = connection.createStatement();
                 ResultSet rs = st.executeQuery("SELECT boss_id, world, x, y, z FROM boss_top_holograms;")) {
                while (rs.next()) {
                    String bossId = rs.getString("boss_id");
                    String wName = rs.getString("world");
                    World w = Bukkit.getWorld(wName);
                    if (w != null) {
                        map.put(bossId, new Location(w, rs.getDouble("x"), rs.getDouble("y"), rs.getDouble("z")));
                    }
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
        return map;
    }
}
