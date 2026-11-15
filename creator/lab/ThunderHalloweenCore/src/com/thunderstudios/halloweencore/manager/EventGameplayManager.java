package com.thunderstudios.halloweencore.manager;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.util.ColorUtil;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class EventGameplayManager {

    private final ThunderHalloweenCorePlugin plugin;
    private final Map<UUID, Double> currentBossDamageMap = new ConcurrentHashMap<>();
    private final Map<String, Long> zoneLastSpawnMillis = new ConcurrentHashMap<>();

    private BukkitTask mainTimerTask;
    private long nextBossSpawnMillis;
    private boolean bossActiveNow = false;
    private long lastBossVictoryMillis = 0L;

    public EventGameplayManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        resetBossCountdown();
    }

    public void resetBossCountdown() {
        long intervalSec = plugin.getConfig().getLong("hourly-boss.interval-seconds", 3600L);
        this.nextBossSpawnMillis = System.currentTimeMillis() + (intervalSec * 1000L);
    }

    public long getSecondsUntilNextBoss() {
        long diff = (nextBossSpawnMillis - System.currentTimeMillis()) / 1000L;
        return Math.max(0L, diff);
    }

    public boolean isBossActiveNow() {
        return bossActiveNow;
    }

    public void startTasks() {
        stopTasks();
        recalculateCommunityTiers();

        // Main 1-second (20 ticks) heartbeat for hourly boss, chest particles & mob zones
        mainTimerTask = new BukkitRunnable() {
            int tickCounter = 0;

            @Override
            public void run() {
                tickCounter++;
                tickHourlyBoss();
                if (tickCounter % 2 == 0) {
                    tickChestParticles();
                }
                if (tickCounter % 5 == 0) {
                    tickMobZones();
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    public void stopTasks() {
        if (mainTimerTask != null) {
            mainTimerTask.cancel();
            mainTimerTask = null;
        }
    }

    // =========================================================================
    // 1. RECALCULO DE LOS 7 NIVELES COMUNITARIOS ("EL RESCATE DE BOSS")
    // =========================================================================
    public void recalculateCommunityTiers() {
        HalloweenDatabase db = plugin.getDatabase();
        long gMobs = db.getGlobalMobsKilled();
        long gBosses = db.getGlobalBossKills();
        double gMoney = db.getGlobalMoneyDonated();
        long gSouls = db.getGlobalSoulsDonated();
        int currentUnlocked = db.getUnlockedCommunityTier();

        int highestUnlocked = currentUnlocked;
        for (int level = 1; level <= 7; level++) {
            ConfigurationSection sec = plugin.getConfig().getConfigurationSection("community-rescue.levels." + level);
            if (sec == null) continue;
            long reqMobs = sec.getLong("req-mobs", 100L * level);
            long reqBosses = sec.getLong("req-bosses", level);
            double reqMoney = sec.getDouble("req-money", 50000.0 * level);
            long reqSouls = sec.getLong("req-souls", 250L * level);

            if (gMobs >= reqMobs && gBosses >= reqBosses && gMoney >= reqMoney && gSouls >= reqSouls) {
                if (level > highestUnlocked) {
                    highestUnlocked = level;
                }
            } else {
                break; // Levels unlock sequentially 1..7
            }
        }

        if (highestUnlocked > currentUnlocked) {
            db.setUnlockedCommunityTier(highestUnlocked);
            for (int lvl = currentUnlocked + 1; lvl <= highestUnlocked; lvl++) {
                broadcastCommunityTierUnlock(lvl);
            }
        }
    }

    private void broadcastCommunityTierUnlock(int level) {
        String lvlName = plugin.getConfig().getString("community-rescue.levels." + level + ".name", "&#FF6A00Nivel " + level);
        List<String> banner = List.of(
                "&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━",
                " &#FF6A00🎃 &6&l¡EL RESCATE DE BOSS — NIVEL " + level + " DESBLOQUEADO! &6🎃",
                " &7La comunidad ha superado la meta: " + lvlName,
                " &a¡Todos los jugadores ya pueden reclamar su recompensa",
                " &aen el menú de Valeria &8(&e/halloween rescate&8)&a!",
                "&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
        );
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (String line : banner) {
                p.sendMessage(ColorUtil.color(line));
            }
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_RESONATE, 1.0f, 1.2f);
        }
    }

    // =========================================================================
    // 2. MOBS DE ZONAS (1-3 FRAGMENTOS DE BOSS) Y SPAWNERS
    // =========================================================================
    public boolean isEventMythicMob(LivingEntity entity) {
        if (entity == null || entity instanceof Player) return false;
        if (isBossEntity(entity)) return false;

        List<String> validIds = plugin.getConfig().getStringList("mobs.event-mythicmob-ids");
        // Check MythicMobs PersistentDataContainer keys or scoreboard tags
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        for (NamespacedKey key : pdc.getKeys()) {
            if (key.getKey().equalsIgnoreCase("type") || key.getKey().contains("mythic") || key.getKey().equalsIgnoreCase("raid_boss_minion")) {
                if (key.getKey().equalsIgnoreCase("raid_boss_minion")) {
                    return true;
                }
                String val = pdc.get(key, PersistentDataType.STRING);
                if (val != null) {
                    for (String id : validIds) {
                        if (id.equalsIgnoreCase(val)) return true;
                    }
                }
            }
        }

        // Check custom name fallback for zone mobs
        String customName = entity.getCustomName();
        if (customName != null) {
            String stripped = ChatColor.stripColor(customName).toLowerCase(Locale.ROOT);
            if (stripped.contains("cripta") || stripped.contains("arquero caído") || stripped.contains("espadachín óseo")
                    || stripped.contains("guardián óseo") || stripped.contains("caballero errante")
                    || stripped.contains("caballero espectral") || stripped.contains("minion calabaza")
                    || stripped.contains("murciélago")) {
                return true;
            }
        }
        return false;
    }

    public void handleEventMobKill(Player killer, LivingEntity mob) {
        int min = plugin.getConfig().getInt("mobs.fragment-drop-min", 1);
        int max = Math.max(min, plugin.getConfig().getInt("mobs.fragment-drop-max", 3));
        double chance = plugin.getConfig().getDouble("mobs.fragment-drop-chance", 1.0);
        int pts = plugin.getConfig().getInt("points.mob-kill", 2);
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");

        int amount = 0;
        if (ThreadLocalRandom.current().nextDouble() <= chance) {
            amount = ThreadLocalRandom.current().nextInt(min, max + 1);
            plugin.getBridge().giveServerItem(killer, fragId, amount);
        }

        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(killer.getUniqueId(), killer.getName());
        stats.mobsKilled += 1;
        stats.points += pts;
        db.savePlayerAsync(stats);

        db.addGlobalMobsKilled(1);
        recalculateCommunityTiers();

        String actionMsg = amount > 0
                ? "&#FF6A00🎃 &6+" + amount + "x Fragmento de Boss &8┃ &e+" + pts + " Puntos &8(&7Mobs: &f" + stats.mobsKilled + "&8)"
                : "&#FF6A00🎃 &e+" + pts + " Puntos de Evento";
        killer.sendActionBar(ColorUtil.component(actionMsg));
        killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.5f);
    }

    private void tickMobZones() {
        long now = System.currentTimeMillis();
        for (HalloweenDatabase.MobZone zone : plugin.getDatabase().getAllZones()) {
            long last = zoneLastSpawnMillis.getOrDefault(zone.id, 0L);
            if ((now - last) < (zone.intervalSeconds * 1000L)) continue;
            zoneLastSpawnMillis.put(zone.id, now);

            World w = Bukkit.getWorld(zone.world);
            if (w == null) continue;
            Location center = new Location(w, zone.x, zone.y, zone.z);
            if (!center.isChunkLoaded()) continue;

            // Check nearby players within 48 blocks so we don't spawn in empty chunks
            boolean playerNear = false;
            for (Player p : w.getPlayers()) {
                if (p.getLocation().distanceSquared(center) <= (48.0 * 48.0)) {
                    playerNear = true;
                    break;
                }
            }
            if (!playerNear) continue;

            // Count living event mobs in radius
            int count = 0;
            for (LivingEntity le : center.getNearbyLivingEntities(zone.radius + 6.0)) {
                if (isEventMythicMob(le)) {
                    count++;
                }
            }
            if (count >= zone.maxMobs) continue;

            int toSpawn = Math.min(2, zone.maxMobs - count);
            for (int i = 0; i < toSpawn; i++) {
                double ox = (ThreadLocalRandom.current().nextDouble() - 0.5) * 2.0 * zone.radius;
                double oz = (ThreadLocalRandom.current().nextDouble() - 0.5) * 2.0 * zone.radius;
                int sx = (int) Math.round(zone.x + ox);
                int sz = (int) Math.round(zone.z + oz);
                int sy = (int) Math.round(zone.y);
                String locStr = zone.world + "," + sx + "," + sy + "," + sz;
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mm m spawn " + zone.mythicMobId + " 1 " + locStr);
            }
        }
    }

    // =========================================================================
    // 3. COFRES DE HALLOWEEN EN ZONAS
    // =========================================================================
    private void tickChestParticles() {
        long now = System.currentTimeMillis();
        long cooldownMs = plugin.getConfig().getLong("chests.cooldown-seconds", 600L) * 1000L;

        for (HalloweenDatabase.ChestNode node : plugin.getDatabase().getAllChests()) {
            Location loc = node.toLocation();
            if (loc == null || !loc.isChunkLoaded()) continue;
            boolean ready = (now - node.lastOpenedMillis) >= cooldownMs;
            Location pLoc = loc.clone().add(0.5, 0.85, 0.5);
            if (ready) {
                loc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, pLoc, 4, 0.25, 0.25, 0.25, 0.01);
                loc.getWorld().spawnParticle(Particle.WITCH, pLoc, 3, 0.2, 0.2, 0.2, 0.01);
            } else {
                loc.getWorld().spawnParticle(Particle.SMOKE, pLoc, 2, 0.2, 0.2, 0.2, 0.01);
            }
        }
    }

    public boolean handleChestInteract(Player player, Block block) {
        if (block == null) return false;
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.ChestNode node = db.getChestAt(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        if (node == null) return false;

        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
        long now = System.currentTimeMillis();
        long cooldownSec = plugin.getConfig().getLong("chests.cooldown-seconds", 600L);
        long elapsedSec = (now - node.lastOpenedMillis) / 1000L;

        if (elapsedSec < cooldownSec) {
            long rem = cooldownSec - elapsedSec;
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_LOCKED, 1.0f, 1.0f);
            player.sendActionBar(ColorUtil.component("&#FF6A00🎃 &cCofre vacío. Se regenera en &e" + (rem / 60) + "m " + (rem % 60) + "s&c."));
            return true;
        }

        node.lastOpenedMillis = now;
        db.updateChestOpened(node);

        int fMin = plugin.getConfig().getInt("chests.fragment-min", 2);
        int fMax = Math.max(fMin, plugin.getConfig().getInt("chests.fragment-max", 5));
        int frags = ThreadLocalRandom.current().nextInt(fMin, fMax + 1);

        int mMin = plugin.getConfig().getInt("chests.money-min", 250);
        int mMax = Math.max(mMin, plugin.getConfig().getInt("chests.money-max", 1000));
        int money = ThreadLocalRandom.current().nextInt(mMin, mMax + 1);

        double soulsChance = plugin.getConfig().getDouble("chests.souls-chance", 0.35);
        int souls = 0;
        if (ThreadLocalRandom.current().nextDouble() <= soulsChance) {
            int sMin = plugin.getConfig().getInt("chests.souls-min", 5);
            int sMax = Math.max(sMin, plugin.getConfig().getInt("chests.souls-max", 20));
            souls = ThreadLocalRandom.current().nextInt(sMin, sMax + 1);
        }

        int pts = plugin.getConfig().getInt("points.chest-open", 5);
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");

        IntegrationBridge bridge = plugin.getBridge();
        bridge.giveServerItem(player, fragId, frags);
        bridge.giveMoney(player, money);
        if (souls > 0) {
            bridge.giveSouls(player, souls);
        }

        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        stats.chestsOpened += 1;
        stats.points += pts;
        db.savePlayerAsync(stats);

        Location fxLoc = block.getLocation().add(0.5, 0.8, 0.5);
        block.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, fxLoc, 25, 0.35, 0.35, 0.35, 0.15);
        player.playSound(fxLoc, Sound.BLOCK_CHEST_OPEN, 1.0f, 0.9f);
        player.playSound(fxLoc, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);

        String soulsPart = souls > 0 ? " &7+ &3" + souls + " Almas" : "";
        player.sendMessage(ColorUtil.color(prefix + "&a¡Abierto Cofre de Halloween! &6+" + frags + " Fragmentos &7+ &a$" + money + soulsPart + " &8(&e+" + pts + " pts&8)"));
        return true;
    }

    // =========================================================================
    // 4. JEFE DE HALLOWEEN CADA HORA Y RECOMPENSAS POR TOP DE APORTE
    // =========================================================================
    private void tickHourlyBoss() {
        if (!plugin.getConfig().getBoolean("hourly-boss.enabled", true)) return;

        if (bossActiveNow) {
            // Check if RaidBoss finished or if boss entity is no longer present
            return;
        }

        long secs = getSecondsUntilNextBoss();
        if (secs == 1800 || secs == 600 || secs == 300 || secs == 60) {
            int mins = (int) (secs / 60);
            String msg = "&#FF6A00🎃 &8┃ &c&l¡ALERTA DE JEFE! &fEl &6Jinete Calabaza &fdespertará en &e" + mins + " minuto(s) &fen &6/warp halloween&f.";
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendMessage(ColorUtil.color(msg));
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1.0f, 0.8f);
            }
        } else if (secs >= 1 && secs <= 5) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendActionBar(ColorUtil.component("&#FF6A00🎃 &c¡El Jinete Calabaza aparece en &e" + secs + "s&c!"));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.9f, 1.0f + (5 - secs) * 0.15f);
            }
        } else if (secs <= 0) {
            spawnHourlyBossNow();
            resetBossCountdown();
        }
    }

    public void spawnHourlyBossNow() {
        currentBossDamageMap.clear();
        bossActiveNow = true;

        boolean useRaidBoss = plugin.getConfig().getBoolean("hourly-boss.use-raidboss-plugin", true)
                && Bukkit.getPluginManager().isPluginEnabled("ThunderRaidBoss");

        if (useRaidBoss) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "raidboss start");
        } else {
            String mobId = plugin.getConfig().getString("hourly-boss.mythicmob-boss-id", "JineteCalabaza");
            String wName = plugin.getConfig().getString("hourly-boss.spawn-location.world", "Builds");
            double bx = plugin.getConfig().getDouble("hourly-boss.spawn-location.x", 0.5);
            double by = plugin.getConfig().getDouble("hourly-boss.spawn-location.y", 86.0);
            double bz = plugin.getConfig().getDouble("hourly-boss.spawn-location.z", 376.5);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mm m spawn " + mobId + " 1 " + wName + "," + bx + "," + by + "," + bz);
        }
    }

    public boolean isBossEntity(Entity entity) {
        if (entity == null) return false;
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        for (NamespacedKey key : pdc.getKeys()) {
            String k = key.getKey().toLowerCase(Locale.ROOT);
            if (k.equals("raid_boss_entity") || k.equals("raid_boss_weakpoint")) {
                return true;
            }
        }
        String name = entity.getCustomName();
        if (name != null) {
            String stripped = ChatColor.stripColor(name).toLowerCase(Locale.ROOT);
            if (stripped.contains("jinete calabaza") || stripped.contains("calabaza de ritual")) {
                return true;
            }
        }
        return false;
    }

    public void recordBossDamage(Player attacker, double damage) {
        if (attacker == null || damage <= 0) return;
        bossActiveNow = true;
        currentBossDamageMap.merge(attacker.getUniqueId(), damage, Double::sum);

        HalloweenDatabase.PlayerStats stats = plugin.getDatabase().getOrCreateStats(attacker.getUniqueId(), attacker.getName());
        stats.bossDamage += damage;
    }

    public void handleBossVictory(Player finalBlowKiller) {
        long now = System.currentTimeMillis();
        // Debounce so it doesn't fire twice for the same boss fight
        if (now - lastBossVictoryMillis < 10000L) return;
        lastBossVictoryMillis = now;
        bossActiveNow = false;

        if (finalBlowKiller != null) {
            currentBossDamageMap.merge(finalBlowKiller.getUniqueId(), 150.0, Double::sum);
        }

        if (currentBossDamageMap.isEmpty() && finalBlowKiller == null) {
            return;
        }

        HalloweenDatabase db = plugin.getDatabase();
        db.addGlobalBossKills(1);
        recalculateCommunityTiers();

        // Sort participants by damage contribution descending
        List<Map.Entry<UUID, Double>> sorted = new ArrayList<>(currentBossDamageMap.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        double minDmg = plugin.getConfig().getDouble("hourly-boss.min-damage-for-reward", 25.0);
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
        String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        String packId = plugin.getConfig().getString("items.resource-pack-serveritem-id", "packrecursos");
        IntegrationBridge bridge = plugin.getBridge();

        List<String> broadcastLines = new ArrayList<>();
        broadcastLines.add("&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        broadcastLines.add(" &#FF6A00🎃 &6&l¡EL JINETE CALABAZA HA CAÍDO! &6🎃");
        broadcastLines.add(" &7Clasificación de Aporte y Recompensas del Combate:");

        for (int i = 0; i < sorted.size(); i++) {
            UUID uuid = sorted.get(i).getKey();
            double dmg = sorted.get(i).getValue();
            if (dmg < minDmg && i >= 3) continue;

            int rank = i + 1;
            OfflinePlayer off = Bukkit.getOfflinePlayer(uuid);
            String pName = off.getName() != null ? off.getName() : "Cazador";
            Player online = Bukkit.getPlayer(uuid);

            HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(uuid, pName);
            stats.bossKills += 1;

            int essences;
            int packs;
            int fragments;
            double money;
            int souls;
            int pts;

            if (rank == 1) {
                essences = plugin.getConfig().getInt("hourly-boss.rewards.top1.essences", 2);
                packs = plugin.getConfig().getInt("hourly-boss.rewards.top1.resource-packs", 1);
                fragments = plugin.getConfig().getInt("hourly-boss.rewards.top1.fragments", 16);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.top1.money", 15000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.top1.souls", 75);
                pts = plugin.getConfig().getInt("points.boss-top1", 150);
                broadcastLines.add("  &6🏆 #1 &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &6" + essences + "x Esencia &7+ &aPack &7+ &6" + fragments + " Frag.");
            } else if (rank == 2) {
                essences = plugin.getConfig().getInt("hourly-boss.rewards.top2.essences", 1);
                packs = plugin.getConfig().getInt("hourly-boss.rewards.top2.resource-packs", 1);
                fragments = plugin.getConfig().getInt("hourly-boss.rewards.top2.fragments", 12);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.top2.money", 10000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.top2.souls", 50);
                pts = plugin.getConfig().getInt("points.boss-top2", 100);
                broadcastLines.add("  &f🥈 #2 &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &6" + essences + "x Esencia &7+ &aPack &7+ &6" + fragments + " Frag.");
            } else if (rank == 3) {
                essences = plugin.getConfig().getInt("hourly-boss.rewards.top3.essences", 1);
                packs = plugin.getConfig().getInt("hourly-boss.rewards.top3.resource-packs", 1);
                fragments = plugin.getConfig().getInt("hourly-boss.rewards.top3.fragments", 8);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.top3.money", 5000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.top3.souls", 30);
                pts = plugin.getConfig().getInt("points.boss-top3", 75);
                broadcastLines.add("  &c🥉 #3 &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &6" + essences + "x Esencia &7+ &aPack &7+ &6" + fragments + " Frag.");
            } else {
                essences = plugin.getConfig().getInt("hourly-boss.rewards.participant.essences", 0);
                packs = plugin.getConfig().getInt("hourly-boss.rewards.participant.resource-packs", 1);
                int fMin = plugin.getConfig().getInt("hourly-boss.rewards.participant.fragments-min", 3);
                int fMax = Math.max(fMin, plugin.getConfig().getInt("hourly-boss.rewards.participant.fragments-max", 6));
                fragments = ThreadLocalRandom.current().nextInt(fMin, fMax + 1);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.participant.money", 2000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.participant.souls", 10);
                pts = plugin.getConfig().getInt("points.boss-participation", 40);
            }

            stats.points += pts;
            db.savePlayerAsync(stats);

            if (online != null) {
                if (essences > 0) bridge.giveServerItem(online, essId, essences);
                if (packs > 0) bridge.giveServerItem(online, packId, packs);
                if (fragments > 0) bridge.giveServerItem(online, fragId, fragments);
                if (money > 0) bridge.giveMoney(online, money);
                if (souls > 0) bridge.giveSouls(online, souls);

                online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.1f);
                online.sendMessage(ColorUtil.color("&#FF6A00🎃 &8┃ &a¡Recompensa de Jefe recibida! &8(&ePuesto #" + rank + " · +" + pts + " Puntos de Evento&8)"));
            }
        }

        broadcastLines.add("&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (String line : broadcastLines) {
                p.sendMessage(ColorUtil.color(line));
            }
        }

        currentBossDamageMap.clear();
        resetBossCountdown();
    }
}
