package com.thunderstudios.halloweencore.database;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class HalloweenDatabase {

    public static class PlayerStats {
        public final UUID uuid;
        public volatile String name;
        public volatile long points;
        public volatile int mobsKilled;
        public volatile int bossKills;
        public volatile double bossDamage;
        public volatile int chestsOpened;
        public volatile long soulsDonated;
        public volatile double moneyDonated;
        public volatile int essencesCrafted;
        public volatile int keysCrafted;
        public volatile boolean valeriaIntroSeen;
        public volatile long lastTrickOrTreatMillis;
        public final Set<Integer> claimedTiers = ConcurrentHashMap.newKeySet();

        public PlayerStats(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }
    }

    public static class ChestNode {
        public final String id;
        public final String world;
        public final int x, y, z;
        public volatile long lastOpenedMillis;

        public ChestNode(String id, String world, int x, int y, int z, long lastOpenedMillis) {
            this.id = id;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.lastOpenedMillis = lastOpenedMillis;
        }

        public Location toLocation() {
            World w = Bukkit.getWorld(world);
            return w != null ? new Location(w, x, y, z) : null;
        }
    }

    public static class MobZone {
        public final String id;
        public final String world;
        public final double x, y, z;
        public final double radius;
        public final String mythicMobId;
        public final int maxMobs;
        public final int intervalSeconds;

        public MobZone(String id, String world, double x, double y, double z, double radius, String mythicMobId, int maxMobs, int intervalSeconds) {
            this.id = id;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.mythicMobId = mythicMobId;
            this.maxMobs = maxMobs;
            this.intervalSeconds = intervalSeconds;
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final String jdbcUrl;

    private final Map<UUID, PlayerStats> statsCache = new ConcurrentHashMap<>();
    private final Map<String, ChestNode> chestCache = new ConcurrentHashMap<>();
    private final Map<String, MobZone> zoneCache = new ConcurrentHashMap<>();

    private volatile long globalMobsKilled = 0;
    private volatile long globalBossKills = 0;
    private volatile double globalMoneyDonated = 0.0;
    private volatile long globalSoulsDonated = 0;
    private volatile int unlockedCommunityTier = 0;

    public HalloweenDatabase(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        File dbFile = new File(plugin.getDataFolder(), "halloween_event.db");
        this.jdbcUrl = "jdbc:sqlite:" + dbFile.getAbsolutePath();
        initTablesAndLoadCache();
    }

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    private void initTablesAndLoadCache() {
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");

            st.execute("CREATE TABLE IF NOT EXISTS player_stats (" +
                    "uuid TEXT PRIMARY KEY," +
                    "name TEXT," +
                    "points INTEGER DEFAULT 0," +
                    "mobs_killed INTEGER DEFAULT 0," +
                    "boss_kills INTEGER DEFAULT 0," +
                    "boss_damage REAL DEFAULT 0," +
                    "chests_opened INTEGER DEFAULT 0," +
                    "souls_donated INTEGER DEFAULT 0," +
                    "money_donated REAL DEFAULT 0," +
                    "essences_crafted INTEGER DEFAULT 0," +
                    "keys_crafted INTEGER DEFAULT 0," +
                    "valeria_intro_seen INTEGER DEFAULT 0," +
                    "last_trick_or_treat INTEGER DEFAULT 0" +
                    ");");

            // Migración segura para bases de datos ya existentes
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN last_trick_or_treat INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}

            st.execute("CREATE TABLE IF NOT EXISTS player_claims (" +
                    "uuid TEXT," +
                    "tier_level INTEGER," +
                    "PRIMARY KEY (uuid, tier_level)" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS community_progress (" +
                    "metric_key TEXT PRIMARY KEY," +
                    "metric_val REAL DEFAULT 0" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS halloween_chests (" +
                    "id TEXT PRIMARY KEY," +
                    "world TEXT," +
                    "x INTEGER," +
                    "y INTEGER," +
                    "z INTEGER," +
                    "last_opened INTEGER DEFAULT 0" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS mob_zones (" +
                    "id TEXT PRIMARY KEY," +
                    "world TEXT," +
                    "x REAL," +
                    "y REAL," +
                    "z REAL," +
                    "radius REAL," +
                    "mythic_mob_id TEXT," +
                    "max_mobs INTEGER," +
                    "interval_sec INTEGER" +
                    ");");

            // Load player stats
            try (ResultSet rs = st.executeQuery("SELECT * FROM player_stats")) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    PlayerStats ps = new PlayerStats(uuid, rs.getString("name"));
                    ps.points = rs.getLong("points");
                    ps.mobsKilled = rs.getInt("mobs_killed");
                    ps.bossKills = rs.getInt("boss_kills");
                    ps.bossDamage = rs.getDouble("boss_damage");
                    ps.chestsOpened = rs.getInt("chests_opened");
                    ps.soulsDonated = rs.getLong("souls_donated");
                    ps.moneyDonated = rs.getDouble("money_donated");
                    ps.essencesCrafted = rs.getInt("essences_crafted");
                    ps.keysCrafted = rs.getInt("keys_crafted");
                    ps.valeriaIntroSeen = rs.getInt("valeria_intro_seen") == 1;
                    ps.lastTrickOrTreatMillis = rs.getLong("last_trick_or_treat");
                    statsCache.put(uuid, ps);
                }
            }

            // Load claims
            try (ResultSet rs = st.executeQuery("SELECT * FROM player_claims")) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    int tier = rs.getInt("tier_level");
                    PlayerStats ps = statsCache.get(uuid);
                    if (ps != null) {
                        ps.claimedTiers.add(tier);
                    }
                }
            }

            // Load community progress
            try (ResultSet rs = st.executeQuery("SELECT * FROM community_progress")) {
                while (rs.next()) {
                    String key = rs.getString("metric_key");
                    double val = rs.getDouble("metric_val");
                    switch (key) {
                        case "global_mobs_killed" -> globalMobsKilled = (long) val;
                        case "global_boss_kills" -> globalBossKills = (long) val;
                        case "global_money_donated" -> globalMoneyDonated = val;
                        case "global_souls_donated" -> globalSoulsDonated = (long) val;
                        case "unlocked_tier" -> unlockedCommunityTier = (int) val;
                    }
                }
            }

            // Load chests
            try (ResultSet rs = st.executeQuery("SELECT * FROM halloween_chests")) {
                while (rs.next()) {
                    ChestNode node = new ChestNode(
                            rs.getString("id"),
                            rs.getString("world"),
                            rs.getInt("x"),
                            rs.getInt("y"),
                            rs.getInt("z"),
                            rs.getLong("last_opened")
                    );
                    chestCache.put(blockKey(node.world, node.x, node.y, node.z), node);
                }
            }

            // Load zones
            try (ResultSet rs = st.executeQuery("SELECT * FROM mob_zones")) {
                while (rs.next()) {
                    MobZone z = new MobZone(
                            rs.getString("id"),
                            rs.getString("world"),
                            rs.getDouble("x"),
                            rs.getDouble("y"),
                            rs.getDouble("z"),
                            rs.getDouble("radius"),
                            rs.getString("mythic_mob_id"),
                            rs.getInt("max_mobs"),
                            rs.getInt("interval_sec")
                    );
                    zoneCache.put(z.id.toLowerCase(Locale.ROOT), z);
                }
            }

        } catch (SQLException e) {
            plugin.getLogger().severe("Error inicializando SQLite de ThunderHalloweenCore: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public static String blockKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    public PlayerStats getOrCreateStats(UUID uuid, String name) {
        PlayerStats ps = statsCache.computeIfAbsent(uuid, u -> new PlayerStats(u, name != null ? name : "Jugador"));
        if (name != null && !name.isEmpty() && !name.equals(ps.name)) {
            ps.name = name;
        }
        return ps;
    }

    public void savePlayerAsync(PlayerStats ps) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> savePlayerSync(ps));
    }

    public void savePlayerSync(PlayerStats ps) {
        String sql = "INSERT INTO player_stats (uuid, name, points, mobs_killed, boss_kills, boss_damage, chests_opened, " +
                "souls_donated, money_donated, essences_crafted, keys_crafted, valeria_intro_seen, last_trick_or_treat) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT(uuid) DO UPDATE SET " +
                "name=excluded.name, points=excluded.points, mobs_killed=excluded.mobs_killed, " +
                "boss_kills=excluded.boss_kills, boss_damage=excluded.boss_damage, chests_opened=excluded.chests_opened, " +
                "souls_donated=excluded.souls_donated, money_donated=excluded.money_donated, " +
                "essences_crafted=excluded.essences_crafted, keys_crafted=excluded.keys_crafted, " +
                "valeria_intro_seen=excluded.valeria_intro_seen, last_trick_or_treat=excluded.last_trick_or_treat;";
        try (Connection conn = getConnection(); PreparedStatement pst = conn.prepareStatement(sql)) {
            pst.setString(1, ps.uuid.toString());
            pst.setString(2, ps.name);
            pst.setLong(3, ps.points);
            pst.setInt(4, ps.mobsKilled);
            pst.setInt(5, ps.bossKills);
            pst.setDouble(6, ps.bossDamage);
            pst.setInt(7, ps.chestsOpened);
            pst.setLong(8, ps.soulsDonated);
            pst.setDouble(9, ps.moneyDonated);
            pst.setInt(10, ps.essencesCrafted);
            pst.setInt(11, ps.keysCrafted);
            pst.setInt(12, ps.valeriaIntroSeen ? 1 : 0);
            pst.setLong(13, ps.lastTrickOrTreatMillis);
            pst.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando player_stats: " + e.getMessage());
        }
    }

    public void markTierClaimed(UUID uuid, String name, int tier) {
        PlayerStats ps = getOrCreateStats(uuid, name);
        ps.claimedTiers.add(tier);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("INSERT OR IGNORE INTO player_claims (uuid, tier_level) VALUES (?, ?)")) {
                pst.setString(1, uuid.toString());
                pst.setInt(2, tier);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando reclamo de nivel comunitario: " + e.getMessage());
            }
        });
    }

    public void saveCommunityProgressAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::saveCommunityProgressSync);
    }

    public void saveCommunityProgressSync() {
        String sql = "INSERT INTO community_progress (metric_key, metric_val) VALUES (?, ?) " +
                "ON CONFLICT(metric_key) DO UPDATE SET metric_val=excluded.metric_val;";
        try (Connection conn = getConnection(); PreparedStatement pst = conn.prepareStatement(sql)) {
            upsertMetric(pst, "global_mobs_killed", globalMobsKilled);
            upsertMetric(pst, "global_boss_kills", globalBossKills);
            upsertMetric(pst, "global_money_donated", globalMoneyDonated);
            upsertMetric(pst, "global_souls_donated", globalSoulsDonated);
            upsertMetric(pst, "unlocked_tier", unlockedCommunityTier);
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando community_progress: " + e.getMessage());
        }
    }

    private void upsertMetric(PreparedStatement pst, String key, double val) throws SQLException {
        pst.setString(1, key);
        pst.setDouble(2, val);
        pst.executeUpdate();
    }

    public List<PlayerStats> getTopContributors(int limit) {
        List<PlayerStats> list = new ArrayList<>(statsCache.values());
        list.sort((a, b) -> Long.compare(b.points, a.points));
        if (list.size() > limit) {
            return list.subList(0, limit);
        }
        return list;
    }

    public int getPlayerRank(UUID uuid) {
        List<PlayerStats> list = new ArrayList<>(statsCache.values());
        list.sort((a, b) -> Long.compare(b.points, a.points));
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).uuid.equals(uuid)) {
                return i + 1;
            }
        }
        return list.size() + 1;
    }

    // Community getters & mutators
    public long getGlobalMobsKilled() { return globalMobsKilled; }
    public long getGlobalBossKills() { return globalBossKills; }
    public double getGlobalMoneyDonated() { return globalMoneyDonated; }
    public long getGlobalSoulsDonated() { return globalSoulsDonated; }
    public int getUnlockedCommunityTier() { return unlockedCommunityTier; }

    public void addGlobalMobsKilled(long delta) {
        this.globalMobsKilled += delta;
        saveCommunityProgressAsync();
    }

    public void addGlobalBossKills(long delta) {
        this.globalBossKills += delta;
        saveCommunityProgressAsync();
    }

    public void addGlobalMoneyDonated(double delta) {
        this.globalMoneyDonated += delta;
        saveCommunityProgressAsync();
    }

    public void addGlobalSoulsDonated(long delta) {
        this.globalSoulsDonated += delta;
        saveCommunityProgressAsync();
    }

    public void setUnlockedCommunityTier(int tier) {
        this.unlockedCommunityTier = tier;
        saveCommunityProgressAsync();
    }

    // Chests management
    public ChestNode getChestAt(String world, int x, int y, int z) {
        return chestCache.get(blockKey(world, x, y, z));
    }

    public Collection<ChestNode> getAllChests() {
        return chestCache.values();
    }

    public void addChest(String id, String world, int x, int y, int z) {
        ChestNode node = new ChestNode(id, world, x, y, z, 0L);
        chestCache.put(blockKey(world, x, y, z), node);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("INSERT OR REPLACE INTO halloween_chests (id, world, x, y, z, last_opened) VALUES (?, ?, ?, ?, ?, 0)")) {
                pst.setString(1, id);
                pst.setString(2, world);
                pst.setInt(3, x);
                pst.setInt(4, y);
                pst.setInt(5, z);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando cofre de Halloween: " + e.getMessage());
            }
        });
    }

    public boolean removeChestAt(String world, int x, int y, int z) {
        ChestNode removed = chestCache.remove(blockKey(world, x, y, z));
        if (removed == null) return false;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("DELETE FROM halloween_chests WHERE id = ?")) {
                pst.setString(1, removed.id);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error eliminando cofre de Halloween: " + e.getMessage());
            }
        });
        return true;
    }

    public void updateChestOpened(ChestNode node) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("UPDATE halloween_chests SET last_opened = ? WHERE id = ?")) {
                pst.setLong(1, node.lastOpenedMillis);
                pst.setString(2, node.id);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error actualizando cooldown de cofre: " + e.getMessage());
            }
        });
    }

    // Mob zones management
    public Collection<MobZone> getAllZones() {
        return zoneCache.values();
    }

    public void addZone(MobZone z) {
        zoneCache.put(z.id.toLowerCase(Locale.ROOT), z);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement(
                         "INSERT OR REPLACE INTO mob_zones (id, world, x, y, z, radius, mythic_mob_id, max_mobs, interval_sec) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                pst.setString(1, z.id);
                pst.setString(2, z.world);
                pst.setDouble(3, z.x);
                pst.setDouble(4, z.y);
                pst.setDouble(5, z.z);
                pst.setDouble(6, z.radius);
                pst.setString(7, z.mythicMobId);
                pst.setInt(8, z.maxMobs);
                pst.setInt(9, z.intervalSeconds);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando zona de mobs: " + e.getMessage());
            }
        });
    }

    public boolean removeZone(String id) {
        MobZone removed = zoneCache.remove(id.toLowerCase(Locale.ROOT));
        if (removed == null) return false;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("DELETE FROM mob_zones WHERE id = ?")) {
                pst.setString(1, removed.id);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error eliminando zona de mobs: " + e.getMessage());
            }
        });
        return true;
    }

    public void flushAllSync() {
        for (PlayerStats ps : statsCache.values()) {
            savePlayerSync(ps);
        }
        saveCommunityProgressSync();
    }
}
