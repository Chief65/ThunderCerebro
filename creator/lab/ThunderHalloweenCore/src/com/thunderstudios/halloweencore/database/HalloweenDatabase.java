package com.thunderstudios.halloweencore.database;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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
        public volatile long soulsRefundPending;
        public volatile double moneyDonated;
        public volatile int essencesCrafted;
        public volatile int keysCrafted;
        public volatile int trickOrTreatCount;
        public volatile int nightMarketBuys;
        public volatile int crateOpens;
        public volatile boolean valeriaIntroSeen;
        public volatile boolean dragonIntroSeen;
        public volatile boolean candiesCompleted;
        public volatile long lastTrickOrTreatMillis;
        public final Set<Integer> claimedTiers = ConcurrentHashMap.newKeySet();
        public final Set<String> claimedMissions = ConcurrentHashMap.newKeySet();
        public final Set<String> claimedCandies = ConcurrentHashMap.newKeySet();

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
    // Todas las modificaciones a SQLite se ordenan en un unico escritor.
    // Se agrupan las instantaneas de un mismo usuario para no abrir una conexion por kill.
    private final ExecutorService dbWriter = Executors.newSingleThreadExecutor(r -> {
        Thread worker = new Thread(r, "ThunderHalloweenCore-sqlite");
        worker.setDaemon(true);
        return worker;
    });
    private final Map<UUID, PlayerStats> pendingPlayerWrites = new ConcurrentHashMap<>();
    private final AtomicBoolean playerDrainScheduled = new AtomicBoolean();
    private final Map<String, ChestNode> chestCache = new ConcurrentHashMap<>();
    private final Map<String, MobZone> zoneCache = new ConcurrentHashMap<>();
    private final Map<String, ChestNode> candyCache = new ConcurrentHashMap<>();

    private volatile long globalMobsKilled = 0;
    private volatile long globalBossKills = 0;
    private volatile double globalMoneyDonated = 0.0;
    private volatile long globalSoulsDonated = 0;
    private volatile int unlockedCommunityTier = 0;
    private volatile long topsEndMillis = 0L;

    public HalloweenDatabase(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        File dbFile = new File(plugin.getDataFolder(), "halloween_event.db");
        this.jdbcUrl = "jdbc:sqlite:" + dbFile.getAbsolutePath();
        initTablesAndLoadCache();
    }

    private Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = conn.createStatement()) {
            statement.execute("PRAGMA busy_timeout=10000;");
        } catch (SQLException ex) {
            conn.close();
            throw ex;
        }
        return conn;
    }

    private void queueDatabaseWrite(Runnable write) {
        try {
            dbWriter.execute(() -> {
                try {
                    write.run();
                } catch (RuntimeException ex) {
                    plugin.getLogger().severe("Error inesperado escribiendo SQLite: " + ex.getMessage());
                }
            });
        } catch (RejectedExecutionException ex) {
            plugin.getLogger().warning("Escritura SQLite rechazada: el plugin se esta apagando.");
        }
    }

    private static PlayerStats copyStats(PlayerStats source) {
        PlayerStats copy = new PlayerStats(source.uuid, source.name);
        copy.points = source.points;
        copy.mobsKilled = source.mobsKilled;
        copy.bossKills = source.bossKills;
        copy.bossDamage = source.bossDamage;
        copy.chestsOpened = source.chestsOpened;
        copy.soulsDonated = source.soulsDonated;
        copy.moneyDonated = source.moneyDonated;
        copy.essencesCrafted = source.essencesCrafted;
        copy.keysCrafted = source.keysCrafted;
        copy.trickOrTreatCount = source.trickOrTreatCount;
        copy.nightMarketBuys = source.nightMarketBuys;
        copy.crateOpens = source.crateOpens;
        copy.valeriaIntroSeen = source.valeriaIntroSeen;
        copy.dragonIntroSeen = source.dragonIntroSeen;
        copy.candiesCompleted = source.candiesCompleted;
        copy.lastTrickOrTreatMillis = source.lastTrickOrTreatMillis;
        return copy;
    }

    private void drainPlayerSaves() {
        // El mapa retiene solo la version mas reciente de cada jugador.
        try {
            while (!pendingPlayerWrites.isEmpty()) {
                for (UUID id : new ArrayList<>(pendingPlayerWrites.keySet())) {
                    PlayerStats snapshot = pendingPlayerWrites.remove(id);
                    if (snapshot != null) savePlayerSync(snapshot);
                }
            }
        } finally {
            playerDrainScheduled.set(false);
            if (!pendingPlayerWrites.isEmpty() && playerDrainScheduled.compareAndSet(false, true)) {
                queueDatabaseWrite(this::drainPlayerSaves);
            }
        }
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
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN trick_or_treat_count INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN nightmarket_buys INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN crate_opens INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN dragon_intro_seen INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN candies_completed INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}
            try {
                st.execute("ALTER TABLE player_stats ADD COLUMN souls_refund_pending INTEGER DEFAULT 0;");
            } catch (SQLException ignored) {}

            st.execute("CREATE TABLE IF NOT EXISTS candy_nodes (" +
                    "id TEXT PRIMARY KEY," +
                    "world TEXT," +
                    "x INTEGER," +
                    "y INTEGER," +
                    "z INTEGER" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS player_candies (" +
                    "uuid TEXT," +
                    "candy_id TEXT," +
                    "PRIMARY KEY (uuid, candy_id)" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS player_claims (" +
                    "uuid TEXT," +
                    "tier_level INTEGER," +
                    "PRIMARY KEY (uuid, tier_level)" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS player_missions (" +
                    "uuid TEXT," +
                    "mission_id TEXT," +
                    "PRIMARY KEY (uuid, mission_id)" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS booster_state (" +
                    "booster_key TEXT PRIMARY KEY," +
                    "owner_uuid TEXT," +
                    "owner_name TEXT," +
                    "multiplier INTEGER," +
                    "expires_at INTEGER" +
                    ");");

            st.execute("CREATE TABLE IF NOT EXISTS community_progress (" +
                    "metric_key TEXT PRIMARY KEY," +
                    "metric_val REAL DEFAULT 0" +
                    ");");

            // Migración única: descontar puntos ganados por donar almas y preparar reembolso de almas
            boolean refundMigrated = false;
            try (ResultSet mrs = st.executeQuery("SELECT metric_val FROM community_progress WHERE metric_key = 'souls_refund_v1'")) {
                if (mrs.next() && mrs.getDouble("metric_val") >= 1.0) {
                    refundMigrated = true;
                }
            } catch (SQLException ignored) {}
            if (!refundMigrated) {
                boolean alreadyApplied = false;
                try (ResultSet crs = st.executeQuery("SELECT COUNT(*) FROM player_stats WHERE souls_refund_pending > 0")) {
                    if (crs.next() && crs.getInt(1) > 0) {
                        alreadyApplied = true;
                    }
                } catch (SQLException ignored) {}
                if (!alreadyApplied) {
                    st.execute("UPDATE player_stats SET souls_refund_pending = souls_donated, points = MAX(0, points - CAST(ROUND(souls_donated * 0.6) AS INTEGER)) WHERE souls_donated > 0;");
                }
                st.execute("INSERT OR REPLACE INTO community_progress (metric_key, metric_val) VALUES ('souls_refund_v1', 1.0);");
            }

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
                    ps.soulsRefundPending = rs.getLong("souls_refund_pending");
                    ps.moneyDonated = rs.getDouble("money_donated");
                    ps.essencesCrafted = rs.getInt("essences_crafted");
                    ps.keysCrafted = rs.getInt("keys_crafted");
                    ps.trickOrTreatCount = rs.getInt("trick_or_treat_count");
                    ps.nightMarketBuys = rs.getInt("nightmarket_buys");
                    ps.crateOpens = rs.getInt("crate_opens");
                    ps.valeriaIntroSeen = rs.getInt("valeria_intro_seen") == 1;
                    ps.dragonIntroSeen = rs.getInt("dragon_intro_seen") == 1;
                    ps.candiesCompleted = rs.getInt("candies_completed") == 1;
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

            // Load claimed missions
            try (ResultSet rs = st.executeQuery("SELECT * FROM player_missions")) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    String missionId = rs.getString("mission_id");
                    PlayerStats ps = statsCache.get(uuid);
                    if (ps != null && missionId != null) {
                        ps.claimedMissions.add(missionId);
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
                        case "tops_end_millis" -> topsEndMillis = (long) val;
                    }
                }
            }
            if (topsEndMillis <= 0L) {
                topsEndMillis = System.currentTimeMillis() + (14L * 86400_000L);
                try (PreparedStatement pst = conn.prepareStatement(
                        "INSERT OR REPLACE INTO community_progress (metric_key, metric_val) VALUES ('tops_end_millis', ?)")) {
                    pst.setDouble(1, (double) topsEndMillis);
                    pst.executeUpdate();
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

            // Load claimed candies
            try (ResultSet rs = st.executeQuery("SELECT * FROM player_candies")) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    String candyId = rs.getString("candy_id");
                    PlayerStats ps = statsCache.get(uuid);
                    if (ps != null && candyId != null) {
                        ps.claimedCandies.add(candyId);
                    }
                }
            }

            // Load candy nodes
            try (ResultSet rs = st.executeQuery("SELECT * FROM candy_nodes")) {
                while (rs.next()) {
                    ChestNode node = new ChestNode(
                            rs.getString("id"),
                            rs.getString("world"),
                            rs.getInt("x"),
                            rs.getInt("y"),
                            rs.getInt("z"),
                            0L
                    );
                    candyCache.put(blockKey(node.world, node.x, node.y, node.z), node);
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
        if (ps == null) return;
        pendingPlayerWrites.put(ps.uuid, copyStats(ps));
        if (playerDrainScheduled.compareAndSet(false, true)) {
            queueDatabaseWrite(this::drainPlayerSaves);
        }
    }

    public void savePlayerSync(PlayerStats ps) {
        String sql = "INSERT INTO player_stats (uuid, name, points, mobs_killed, boss_kills, boss_damage, chests_opened, " +
                "souls_donated, money_donated, essences_crafted, keys_crafted, trick_or_treat_count, nightmarket_buys, crate_opens, valeria_intro_seen, dragon_intro_seen, candies_completed, last_trick_or_treat) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT(uuid) DO UPDATE SET " +
                "name=excluded.name, points=excluded.points, mobs_killed=excluded.mobs_killed, " +
                "boss_kills=excluded.boss_kills, boss_damage=excluded.boss_damage, chests_opened=excluded.chests_opened, " +
                "souls_donated=excluded.souls_donated, money_donated=excluded.money_donated, " +
                "essences_crafted=excluded.essences_crafted, keys_crafted=excluded.keys_crafted, " +
                "trick_or_treat_count=excluded.trick_or_treat_count, nightmarket_buys=excluded.nightmarket_buys, crate_opens=excluded.crate_opens, " +
                "valeria_intro_seen=excluded.valeria_intro_seen, dragon_intro_seen=excluded.dragon_intro_seen, candies_completed=excluded.candies_completed, last_trick_or_treat=excluded.last_trick_or_treat;";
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
            pst.setInt(12, ps.trickOrTreatCount);
            pst.setInt(13, ps.nightMarketBuys);
            pst.setInt(14, ps.crateOpens);
            pst.setInt(15, ps.valeriaIntroSeen ? 1 : 0);
            pst.setInt(16, ps.dragonIntroSeen ? 1 : 0);
            pst.setInt(17, ps.candiesCompleted ? 1 : 0);
            pst.setLong(18, ps.lastTrickOrTreatMillis);
            pst.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando player_stats: " + e.getMessage());
        }
    }

    public void markMissionClaimed(UUID uuid, String name, String missionId) {
        PlayerStats ps = getOrCreateStats(uuid, name);
        ps.claimedMissions.add(missionId);
        queueDatabaseWrite(() -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("INSERT OR IGNORE INTO player_missions (uuid, mission_id) VALUES (?, ?)")) {
                pst.setString(1, uuid.toString());
                pst.setString(2, missionId);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando reclamo de mision: " + e.getMessage());
            }
        });
    }

    public static class StoredBooster {
        public final String boosterKey;
        public final UUID ownerUuid;
        public final String ownerName;
        public final int multiplier;
        public final long expiresAt;

        public StoredBooster(String boosterKey, UUID ownerUuid, String ownerName, int multiplier, long expiresAt) {
            this.boosterKey = boosterKey;
            this.ownerUuid = ownerUuid;
            this.ownerName = ownerName;
            this.multiplier = multiplier;
            this.expiresAt = expiresAt;
        }
    }

    public List<StoredBooster> loadActiveBoosters() {
        List<StoredBooster> list = new ArrayList<>();
        long now = System.currentTimeMillis();
        try (Connection conn = getConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM booster_state")) {
            while (rs.next()) {
                long expiresAt = rs.getLong("expires_at");
                if (expiresAt > now) {
                    String key = rs.getString("booster_key");
                    String uuidStr = rs.getString("owner_uuid");
                    UUID ownerUuid = uuidStr != null && !uuidStr.isEmpty() ? UUID.fromString(uuidStr) : null;
                    list.add(new StoredBooster(key, ownerUuid, rs.getString("owner_name"), rs.getInt("multiplier"), expiresAt));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error cargando booster_state: " + e.getMessage());
        }
        return list;
    }

    public void saveBoosterStateAsync(String key, UUID ownerUuid, String ownerName, int multiplier, long expiresAt) {
        queueDatabaseWrite(() -> {
            String sql = "INSERT INTO booster_state (booster_key, owner_uuid, owner_name, multiplier, expires_at) " +
                    "VALUES (?, ?, ?, ?, ?) ON CONFLICT(booster_key) DO UPDATE SET " +
                    "owner_uuid=excluded.owner_uuid, owner_name=excluded.owner_name, multiplier=excluded.multiplier, expires_at=excluded.expires_at;";
            try (Connection conn = getConnection(); PreparedStatement pst = conn.prepareStatement(sql)) {
                pst.setString(1, key);
                pst.setString(2, ownerUuid != null ? ownerUuid.toString() : "");
                pst.setString(3, ownerName != null ? ownerName : "");
                pst.setInt(4, multiplier);
                pst.setLong(5, expiresAt);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando booster_state: " + e.getMessage());
            }
        });
    }

    public void deleteBoosterStateAsync(String key) {
        queueDatabaseWrite(() -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("DELETE FROM booster_state WHERE booster_key = ?")) {
                pst.setString(1, key);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error eliminando booster_state: " + e.getMessage());
            }
        });
    }

    public long getTopsEndMillis() {
        return topsEndMillis;
    }

    public void markTierClaimed(UUID uuid, String name, int tier) {
        PlayerStats ps = getOrCreateStats(uuid, name);
        ps.claimedTiers.add(tier);
        queueDatabaseWrite(() -> {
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
        queueDatabaseWrite(this::saveCommunityProgressSync);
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

    public Collection<PlayerStats> getAllStats() {
        return statsCache.values();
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

    public synchronized long claimPendingSoulsRefund(UUID uuid) {
        if (uuid == null) return 0L;
        PlayerStats ps = statsCache.get(uuid);
        if (ps == null || ps.soulsRefundPending <= 0L) return 0L;
        long amount = ps.soulsRefundPending;
        ps.soulsRefundPending = 0L;
        try (Connection c = getConnection();
             PreparedStatement pst = c.prepareStatement(
                "UPDATE player_stats SET souls_refund_pending = 0 WHERE uuid = ?;")) {
            pst.setString(1, uuid.toString());
            pst.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error limpiando souls_refund_pending para " + uuid + ": " + e.getMessage());
        }
        return amount;
    }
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
        queueDatabaseWrite(() -> {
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
        queueDatabaseWrite(() -> {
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
        queueDatabaseWrite(() -> {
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
        queueDatabaseWrite(() -> {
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
        queueDatabaseWrite(() -> {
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

    public Collection<ChestNode> getAllCandies() {
        return candyCache.values();
    }

    public ChestNode getCandyAt(String world, int x, int y, int z) {
        return candyCache.get(blockKey(world, x, y, z));
    }

    public void addCandy(String id, String world, int x, int y, int z) {
        ChestNode node = new ChestNode(id, world, x, y, z, 0L);
        candyCache.put(blockKey(world, x, y, z), node);
        queueDatabaseWrite(() -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("INSERT OR REPLACE INTO candy_nodes (id, world, x, y, z) VALUES (?, ?, ?, ?, ?)")) {
                pst.setString(1, id);
                pst.setString(2, world);
                pst.setInt(3, x);
                pst.setInt(4, y);
                pst.setInt(5, z);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando caramelo: " + e.getMessage());
            }
        });
    }

    public boolean removeCandyAt(String world, int x, int y, int z) {
        ChestNode removed = candyCache.remove(blockKey(world, x, y, z));
        if (removed == null) return false;
        queueDatabaseWrite(() -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("DELETE FROM candy_nodes WHERE id = ?")) {
                pst.setString(1, removed.id);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error eliminando caramelo: " + e.getMessage());
            }
        });
        return true;
    }

    public void markCandyClaimed(UUID uuid, String name, String candyId) {
        PlayerStats ps = getOrCreateStats(uuid, name);
        ps.claimedCandies.add(candyId);
        queueDatabaseWrite(() -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("INSERT OR IGNORE INTO player_candies (uuid, candy_id) VALUES (?, ?)")) {
                pst.setString(1, uuid.toString());
                pst.setString(2, candyId);
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error guardando caramelo reclamado: " + e.getMessage());
            }
        });
    }

    public void reloadNodesFromDb() {
        chestCache.clear();
        candyCache.clear();
        zoneCache.clear();
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT * FROM halloween_chests")) {
                while (rs.next()) {
                    ChestNode node = new ChestNode(
                            rs.getString("id"), rs.getString("world"),
                            rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                            rs.getLong("last_opened")
                    );
                    chestCache.put(blockKey(node.world, node.x, node.y, node.z), node);
                }
            }
            try (ResultSet rs = st.executeQuery("SELECT * FROM candy_nodes")) {
                while (rs.next()) {
                    ChestNode node = new ChestNode(
                            rs.getString("id"), rs.getString("world"),
                            rs.getInt("x"), rs.getInt("y"), rs.getInt("z"), 0L
                    );
                    candyCache.put(blockKey(node.world, node.x, node.y, node.z), node);
                }
            }
            try (ResultSet rs = st.executeQuery("SELECT * FROM mob_zones")) {
                while (rs.next()) {
                    MobZone z = new MobZone(
                            rs.getString("id"), rs.getString("world"),
                            rs.getDouble("x"), rs.getDouble("y"), rs.getDouble("z"),
                            rs.getDouble("radius"), rs.getString("mythicmob_id"),
                            rs.getInt("max_mobs"), rs.getInt("interval_seconds")
                    );
                    zoneCache.put(z.id, z);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error recargando nodos desde SQLite: " + e.getMessage());
        }
    }

    public void resetPlayerCandies(UUID uuid, String name) {
        PlayerStats ps = getOrCreateStats(uuid, name);
        ps.claimedCandies.clear();
        ps.candiesCompleted = false;
        savePlayerAsync(ps);
        queueDatabaseWrite(() -> {
            try (Connection conn = getConnection();
                 PreparedStatement pst = conn.prepareStatement("DELETE FROM player_candies WHERE uuid = ?")) {
                pst.setString(1, uuid.toString());
                pst.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error reseteando caramelos de jugador: " + e.getMessage());
            }
        });
    }

    public void flushAllSync() {
        dbWriter.shutdown();
        try {
            if (!dbWriter.awaitTermination(30, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("La cola SQLite sigue ocupada durante el apagado.");
                dbWriter.shutdownNow();
                dbWriter.awaitTermination(5, TimeUnit.SECONDS);
            }
        } catch (InterruptedException ex) {
            dbWriter.shutdownNow();
            Thread.currentThread().interrupt();
        }
        // Fijar una ultima instantanea tras drenar la cola; no queda ningun
        // escritor asincrono que pueda revertir este estado.
        for (PlayerStats ps : statsCache.values()) {
            savePlayerSync(copyStats(ps));
        }
        saveCommunityProgressSync();
    }
}
