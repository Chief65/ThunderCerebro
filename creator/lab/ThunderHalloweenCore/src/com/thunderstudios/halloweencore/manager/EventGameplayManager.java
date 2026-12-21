package com.thunderstudios.halloweencore.manager;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.util.BedrockCompat;
import com.thunderstudios.halloweencore.util.ColorUtil;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;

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
    private long lastBossSpawnCmdMillis = 0L;
    private UUID bossSkyHologramUuid;
    private UUID bedrockHoloLine1Uuid;
    private UUID bedrockHoloLine2Uuid;
    private BossBar bedrockBossCountdownBar;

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
        cleanupBossSkyHolograms();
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
        cleanupBossSkyHolograms();
    }

    // =========================================================================
    // 1. RECALCULO DE LOS 7 NIVELES COMUNITARIOS ("EL RESCATE DE BOSS")
    // =========================================================================
    public void recalculateCommunityTiers() {
        HalloweenDatabase db = plugin.getDatabase();
        long gMobs = db.getGlobalMobsKilled();
        long gBosses = db.getGlobalBossKills();
        long gSouls = db.getGlobalSoulsDonated();
        int currentUnlocked = db.getUnlockedCommunityTier();

        int highestUnlocked = currentUnlocked;
        for (int level = 1; level <= 7; level++) {
            ConfigurationSection sec = plugin.getConfig().getConfigurationSection("community-rescue.levels." + level);
            if (sec == null) continue;
            long reqMobs = sec.getLong("req-mobs", 100L * level);
            long reqBosses = sec.getLong("req-bosses", level);
            long reqSouls = sec.getLong("req-souls", 250L * level);

            if (gMobs >= reqMobs && gBosses >= reqBosses && gSouls >= reqSouls) {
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
        String mythicId = resolveMythicMobId(entity);
        if (mythicId != null) {
            for (String id : validIds) {
                if (id.equalsIgnoreCase(mythicId)) return true;
            }
        }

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

        // Check custom name fallback for zone mobs (incluye Small Caps Unicode)
        String customName = entity.getCustomName();
        if (customName != null) {
            String stripped = ChatColor.stripColor(customName).toLowerCase(Locale.ROOT);
            if (stripped.contains("cripta") || stripped.contains("arquero caído") || stripped.contains("espadachín óseo")
                    || stripped.contains("guardián óseo") || stripped.contains("caballero errante")
                    || stripped.contains("caballero espectral") || stripped.contains("minion calabaza")
                    || stripped.contains("murciélago") || stripped.contains("calabaza arrastrada")
                    || stripped.contains("espantapajaros") || stripped.contains("espantapájaros")
                    || stripped.contains("ᴇꜱᴘᴀɴᴛᴀᴘᴀᴊᴀʀᴏꜱ") || stripped.contains("ᴄᴀʟᴀʙᴀᴢᴀ")) {
                return true;
            }
        }
        return false;
    }

    private String resolveMythicMobId(LivingEntity entity) {
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) {
                var am = io.lumine.mythic.bukkit.MythicBukkit.inst().getMobManager().getMythicMobInstance(entity);
                if (am != null && am.getType() != null) {
                    return am.getType().getInternalName();
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private boolean isMinibossMob(LivingEntity entity) {
        String id = resolveMythicMobId(entity);
        if (id != null && id.equalsIgnoreCase("Espantapajaros")) {
            return true;
        }
        String customName = entity.getCustomName();
        if (customName != null) {
            String stripped = ChatColor.stripColor(customName).toLowerCase(Locale.ROOT);
            return stripped.contains("espantapajaros") || stripped.contains("espantapájaros")
                    || stripped.contains("ᴇꜱᴘᴀɴᴛᴀᴘᴀᴊᴀʀᴏꜱ");
        }
        return false;
    }

    public void handleEventMobKill(Player killer, LivingEntity mob) {
        boolean isMiniboss = isMinibossMob(mob);
        int min = isMiniboss ? 8 : plugin.getConfig().getInt("mobs.fragment-drop-min", 1);
        int max = isMiniboss ? 12 : Math.max(min, plugin.getConfig().getInt("mobs.fragment-drop-max", 3));
        double chance = isMiniboss ? 1.0 : plugin.getConfig().getDouble("mobs.fragment-drop-chance", 1.0);
        int pts = isMiniboss ? 15 : plugin.getConfig().getInt("points.mob-kill", 2);
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");

        int mult = plugin.getBoosterManager() != null
                ? plugin.getBoosterManager().getEffectiveMultiplier(killer.getUniqueId())
                : 1;
        int amount = 0;
        if (ThreadLocalRandom.current().nextDouble() <= chance) {
            amount = ThreadLocalRandom.current().nextInt(min, max + 1) * mult;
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

        double soulsChance = plugin.getConfig().getDouble("chests.souls-chance", 0.40);
        int souls = 0;
        if (ThreadLocalRandom.current().nextDouble() <= soulsChance) {
            int sMin = plugin.getConfig().getInt("chests.souls-min", 5);
            int sMax = Math.max(sMin, plugin.getConfig().getInt("chests.souls-max", 20));
            souls = ThreadLocalRandom.current().nextInt(sMin, sMax + 1);
        }

        int pts = plugin.getConfig().getInt("points.chest-open", 5);
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
        String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");

        int mult = plugin.getBoosterManager() != null
                ? plugin.getBoosterManager().getEffectiveMultiplier(player.getUniqueId())
                : 1;
        frags *= mult;

        IntegrationBridge bridge = plugin.getBridge();
        bridge.giveServerItem(player, fragId, frags);
        bridge.giveMoney(player, money);
        if (souls > 0) {
            bridge.giveSouls(player, souls);
        }

        List<String> bonusNotes = new ArrayList<>();

        // Esencia de Boss ocasional (12%)
        if (ThreadLocalRandom.current().nextDouble() < 0.12) {
            bridge.giveServerItem(player, essId, 1);
            bonusNotes.add("&61x Esencia");
        }

        // Llaves de crate con bajas probabilidades (Super 6%, Rara 3.5%, Mítica 1.5%)
        double keyRoll = ThreadLocalRandom.current().nextDouble();
        if (keyRoll < 0.015) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " mitica 1");
            bonusNotes.add("&d1x Llave Mítica");
        } else if (keyRoll < 0.050) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " rara 1");
            bonusNotes.add("&b1x Llave Rara");
        } else if (keyRoll < 0.110) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " super 1");
            bonusNotes.add("&a1x Llave Super");
        }

        // XP normal directa muy rara (7%)
        if (ThreadLocalRandom.current().nextDouble() < 0.07) {
            int xp = ThreadLocalRandom.current().nextInt(150, 351);
            player.giveExp(xp);
            bonusNotes.add("&a+" + xp + " XP");
        }

        // Suministros variados (1-2 tiradas: manzanas de oro, botellas XP, wind charges, etc.)
        int supplyRolls = ThreadLocalRandom.current().nextDouble() < 0.55 ? 2 : 1;
        for (int i = 0; i < supplyRolls; i++) {
            String note = giveRandomCampSupply(player, block.getLocation());
            if (note != null) bonusNotes.add(note);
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
        String bonusPart = bonusNotes.isEmpty() ? "" : " &7+ " + String.join(" &7+ ", bonusNotes);
        player.sendMessage(ColorUtil.color(prefix + "&a¡Abierto Cofre de Halloween! &6+" + frags + " Fragmentos &7+ &a$" + money + soulsPart + bonusPart + " &8(&e+" + pts + " pts&8)"));
        return true;
    }

    /**
     * Registra la apertura de un cofre de campamento de ThunderCamps para
     * sumarlo al Top de cofres abiertos y al progreso de misiones.
     */
    public void recordCampChestOpened(Player player) {
        if (player == null) return;
        HalloweenDatabase db = plugin.getDatabase();
        if (db == null) return;
        int pts = plugin.getConfig().getInt("points.chest-open", 5);
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        stats.chestsOpened += 1;
        stats.points += pts;
        db.savePlayerAsync(stats);
    }

    private String giveRandomCampSupply(Player player, Location chestLoc) {
        int roll = ThreadLocalRandom.current().nextInt(100);
        ItemStack item;
        String label;
        if (roll < 24) {
            int amt = ThreadLocalRandom.current().nextInt(4, 13);
            item = new ItemStack(Material.EXPERIENCE_BOTTLE, amt);
            label = "&e" + amt + "x Botella XP";
        } else if (roll < 46) {
            int amt = ThreadLocalRandom.current().nextInt(1, 3);
            item = new ItemStack(Material.GOLDEN_APPLE, amt);
            label = "&6" + amt + "x Manzana Dorada";
        } else if (roll < 68) {
            int amt = ThreadLocalRandom.current().nextInt(4, 11);
            item = new ItemStack(Material.WIND_CHARGE, amt);
            label = "&f" + amt + "x Wind Charge";
        } else if (roll < 83) {
            int amt = ThreadLocalRandom.current().nextInt(2, 5);
            item = new ItemStack(Material.ENDER_PEARL, amt);
            label = "&3" + amt + "x Perla Ender";
        } else if (roll < 97) {
            int amt = ThreadLocalRandom.current().nextInt(8, 17);
            item = new ItemStack(Material.ARROW, amt);
            label = "&7" + amt + "x Flechas";
        } else {
            item = new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 1);
            label = "&d1x Manzana Encantada";
        }

        Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        for (ItemStack drop : overflow.values()) {
            player.getWorld().dropItemNaturally(chestLoc.clone().add(0.5, 1.0, 0.5), drop);
        }
        return label;
    }

    // =========================================================================
    // 4. JEFE DE HALLOWEEN CADA HORA Y RECOMPENSAS POR TOP DE APORTE
    // =========================================================================
    private void tickHourlyBoss() {
        if (!plugin.getConfig().getBoolean("hourly-boss.enabled", true)) return;

        syncBossActiveWithRaidBoss();
        updateBossCountdownBar();
        updateBossSkyHologram();

        if (bossActiveNow) {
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

    private void cleanupBossSkyHolograms() {
        if (bossSkyHologramUuid != null) {
            Entity existing = Bukkit.getEntity(bossSkyHologramUuid);
            if (existing != null && existing.isValid()) {
                existing.remove();
            }
            bossSkyHologramUuid = null;
        }
        NamespacedKey holoKey = new NamespacedKey(plugin, "thc_boss_sky_holo");
        NamespacedKey brHoloKey = new NamespacedKey(plugin, "thc_boss_sky_holo_br");
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay td : w.getEntitiesByClass(TextDisplay.class)) {
                if (td.getPersistentDataContainer().has(holoKey, PersistentDataType.BYTE)) {
                    td.remove();
                }
            }
            for (ArmorStand as : w.getEntitiesByClass(ArmorStand.class)) {
                if (as.getPersistentDataContainer().has(brHoloKey, PersistentDataType.BYTE)) {
                    as.remove();
                }
            }
        }
        bedrockHoloLine1Uuid = null;
        bedrockHoloLine2Uuid = null;
        if (bedrockBossCountdownBar != null) {
            bedrockBossCountdownBar.removeAll();
            bedrockBossCountdownBar = null;
        }
    }

    private void updateBossSkyHologram() {
        String worldName = plugin.getConfig().getString("hourly-boss.sky-hologram.world", "Builds");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return;

        double x = plugin.getConfig().getDouble("hourly-boss.sky-hologram.x", -948.55);
        double y = plugin.getConfig().getDouble("hourly-boss.sky-hologram.y", 151.0);
        double z = plugin.getConfig().getDouble("hourly-boss.sky-hologram.z", 1015.45);
        float scale = (float) plugin.getConfig().getDouble("hourly-boss.sky-hologram.scale", 10.0);

        int cx = ((int) Math.floor(x)) >> 4;
        int cz = ((int) Math.floor(z)) >> 4;
        if (!world.isChunkLoaded(cx, cz)) return;

        Location holoLoc = new Location(world, x, y, z);
        NamespacedKey holoKey = new NamespacedKey(plugin, "thc_boss_sky_holo");

        TextDisplay display = null;
        if (bossSkyHologramUuid != null) {
            Entity existing = Bukkit.getEntity(bossSkyHologramUuid);
            if (existing instanceof TextDisplay td && td.isValid()) {
                display = td;
            }
        }

        if (display == null) {
            for (Entity nearby : world.getNearbyEntities(holoLoc, 3.0, 3.0, 3.0)) {
                if (nearby instanceof TextDisplay td && td.isValid()
                        && td.getPersistentDataContainer().has(holoKey, PersistentDataType.BYTE)) {
                    if (display == null) {
                        display = td;
                        bossSkyHologramUuid = td.getUniqueId();
                    } else {
                        td.remove();
                    }
                }
            }
        }

        if (display == null) {
            display = world.spawn(holoLoc, TextDisplay.class, td -> {
                td.setBillboard(Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(160, 15, 15, 20));
                td.setSeeThrough(false);
                td.setShadowed(true);
                td.setPersistent(false);
                td.setViewRange(3.0f);
                td.setAlignment(TextDisplay.TextAlignment.CENTER);
                Transformation tr = td.getTransformation();
                td.setTransformation(new Transformation(
                        tr.getTranslation(),
                        tr.getLeftRotation(),
                        new Vector3f(scale, scale, scale),
                        tr.getRightRotation()
                ));
                td.getPersistentDataContainer().set(holoKey, PersistentDataType.BYTE, (byte) 1);
            });
            bossSkyHologramUuid = display.getUniqueId();
        }

        String line1;
        String line2;
        if (bossActiveNow) {
            line1 = "&7Jefe Actual: &6🎃 &c&lJack Calabaza";
            line2 = "&c⚔ ¡ACTIVO AHORA EN LA ARENA!";
        } else {
            long total = Math.max(1L, plugin.getConfig().getLong("hourly-boss.interval-seconds", 3600L));
            long secs = Math.max(0L, getSecondsUntilNextBoss());
            double ratio = Math.max(0.0, Math.min(1.0, (double) (total - secs) / (double) total));
            int filled = (int) Math.round(ratio * 10.0);
            StringBuilder bar = new StringBuilder("&a");
            for (int i = 0; i < 10; i++) {
                if (i == filled) bar.append("&7");
                bar.append("█");
            }
            long h = secs / 3600L;
            long m = (secs % 3600L) / 60L;
            long s = secs % 60L;
            String timeStr = h > 0
                    ? String.format("%dh %02dm %02ds", h, m, s)
                    : String.format("%02dm %02ds", m, s);

            line1 = "&7Próximo Jefe: &6🎃 &c&lJack Calabaza";
            line2 = "&e⌛ " + bar + " &8| &e" + timeStr;
        }

        display.text(ColorUtil.component(line1 + "\n" + line2));

        updateBedrockBossDisplays(world, x, y, z, display, line1, line2);
    }

    private void syncBossActiveWithRaidBoss() {
        try {
            org.bukkit.plugin.Plugin rb = Bukkit.getPluginManager().getPlugin("ThunderRaidBoss");
            if (rb != null && rb.isEnabled()) {
                Object mgr = rb.getClass().getMethod("getManager").invoke(rb);
                if (mgr != null) {
                    boolean active = (boolean) mgr.getClass().getMethod("isActive").invoke(mgr);
                    if (this.bossActiveNow && !active) {
                        // Esperar al menos 3s tras lanzar el comando de spawn por si ThunderRaidBoss tarda 1-2 ticks en activarse
                        if (System.currentTimeMillis() - lastBossSpawnCmdMillis > 3000L) {
                            this.bossActiveNow = false;
                            resetBossCountdown();
                        }
                    } else if (!this.bossActiveNow && active) {
                        this.bossActiveNow = true;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private void updateBedrockBossDisplays(World world, double x, double skyY, double z, TextDisplay javaDisplay, String line1, String line2) {
        String brLine1 = BedrockCompat.sanitize(line1);
        String brLine2 = BedrockCompat.sanitize(line2);
        double brY = Math.max(world.getMinHeight() + 2, skyY - 17.5);
        Location brLoc1 = new Location(world, x, brY, z);
        Location brLoc2 = new Location(world, x, brY - 0.65, z);

        List<Player> bedrockNearby = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(world)) continue;
            double distSq = p.getLocation().distanceSquared(brLoc1);
            boolean inHoloRange = distSq <= 75.0 * 75.0;
            if (BedrockCompat.isBedrock(p)) {
                p.hideEntity(plugin, javaDisplay);
                if (inHoloRange) {
                    bedrockNearby.add(p);
                }
            }
        }

        if (!bedrockNearby.isEmpty()) {
            ArmorStand as1 = getOrCreateBedrockHoloStand(world, brLoc1, bedrockHoloLine1Uuid, "line1");
            ArmorStand as2 = getOrCreateBedrockHoloStand(world, brLoc2, bedrockHoloLine2Uuid, "line2");
            bedrockHoloLine1Uuid = as1.getUniqueId();
            bedrockHoloLine2Uuid = as2.getUniqueId();

            as1.customName(ColorUtil.component(brLine1));
            as2.customName(ColorUtil.component(brLine2));

            for (Player p : bedrockNearby) {
                p.showEntity(plugin, as1);
                p.showEntity(plugin, as2);
            }
        }

        if (!bossActiveNow) {
            return;
        }
        // Limpiar barra de cuenta atrás mientras el jefe está activo
        if (bedrockBossCountdownBar != null) {
            bedrockBossCountdownBar.removeAll();
        }
    }

    private void updateBossCountdownBar() {
        String worldName = plugin.getConfig().getString("hourly-boss.sky-hologram.world", "Builds");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return;

        double x = plugin.getConfig().getDouble("hourly-boss.sky-hologram.x", -948.55);
        double y = plugin.getConfig().getDouble("hourly-boss.sky-hologram.y", 151.0);
        double z = plugin.getConfig().getDouble("hourly-boss.sky-hologram.z", 1015.45);
        Location refLoc = new Location(world, x, y, z);

        double barRadius = plugin.getConfig().getDouble("hourly-boss.bossbar-radius", 0.0);
        List<Player> bossBarPlayers = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(world)) continue;
            if (barRadius <= 0.0 || p.getLocation().distanceSquared(refLoc) <= barRadius * barRadius) {
                bossBarPlayers.add(p);
            }
        }

        if (!bossBarPlayers.isEmpty()) {
            if (bedrockBossCountdownBar == null) {
                bedrockBossCountdownBar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SEGMENTED_10);
            }
            if (bossActiveNow) {
                bedrockBossCountdownBar.setColor(BarColor.RED);
                bedrockBossCountdownBar.setStyle(BarStyle.SOLID);
                bedrockBossCountdownBar.setTitle(ColorUtil.color("&#FF6A00⚔ &c&lJack Calabaza &8| &e¡ACTIVO EN LA ARENA! &7(/warp halloween)"));
                bedrockBossCountdownBar.setProgress(1.0);
            } else {
                long total = Math.max(1L, plugin.getConfig().getLong("hourly-boss.interval-seconds", 3600L));
                long secs = Math.max(0L, getSecondsUntilNextBoss());
                double progress = Math.max(0.0, Math.min(1.0, (double) (total - secs) / (double) total));
                long h = secs / 3600L;
                long m = (secs % 3600L) / 60L;
                long s = secs % 60L;
                String timeStr = h > 0 ? String.format("%dh %02dm %02ds", h, m, s) : String.format("%02dm %02ds", m, s);

                bedrockBossCountdownBar.setColor(BarColor.YELLOW);
                bedrockBossCountdownBar.setStyle(BarStyle.SEGMENTED_10);
                bedrockBossCountdownBar.setTitle(ColorUtil.color("&6&lJack Calabaza &8| &ePróximo Jefe en: &f" + timeStr));
                bedrockBossCountdownBar.setProgress(progress);
            }

            Set<UUID> keep = new HashSet<>();
            for (Player p : bossBarPlayers) {
                keep.add(p.getUniqueId());
                if (!bedrockBossCountdownBar.getPlayers().contains(p)) {
                    bedrockBossCountdownBar.addPlayer(p);
                }
            }
            for (Player existing : new ArrayList<>(bedrockBossCountdownBar.getPlayers())) {
                if (!keep.contains(existing.getUniqueId())) {
                    bedrockBossCountdownBar.removePlayer(existing);
                }
            }
        } else if (bedrockBossCountdownBar != null) {
            bedrockBossCountdownBar.removeAll();
        }
    }

    private ArmorStand getOrCreateBedrockHoloStand(World world, Location loc, UUID cachedUuid, String tag) {
        if (cachedUuid != null) {
            Entity existing = Bukkit.getEntity(cachedUuid);
            if (existing instanceof ArmorStand as && as.isValid()) {
                return as;
            }
        }
        NamespacedKey brHoloKey = new NamespacedKey(plugin, "thc_boss_sky_holo_br");
        ArmorStand stand = world.spawn(loc, ArmorStand.class, as -> {
            as.setVisible(false);
            as.setInvisible(true);
            as.setMarker(true);
            as.setGravity(false);
            as.setBasePlate(false);
            as.setSmall(true);
            as.setCustomNameVisible(true);
            as.setPersistent(false);
            as.setVisibleByDefault(false);
            as.getPersistentDataContainer().set(brHoloKey, PersistentDataType.STRING, tag);
        });
        return stand;
    }

    public void spawnHourlyBossNow() {
        currentBossDamageMap.clear();
        bossActiveNow = true;
        lastBossSpawnCmdMillis = System.currentTimeMillis();

        boolean useRaidBoss = plugin.getConfig().getBoolean("hourly-boss.use-raidboss-plugin", true)
                && Bukkit.getPluginManager().isPluginEnabled("ThunderRaidBoss");

        if (useRaidBoss) {
            boolean started = false;
            try {
                org.bukkit.plugin.Plugin rb = Bukkit.getPluginManager().getPlugin("ThunderRaidBoss");
                if (rb != null && rb.isEnabled()) {
                    Object mgr = rb.getClass().getMethod("getManager").invoke(rb);
                    if (mgr != null) {
                        started = (boolean) mgr.getClass()
                                .getMethod("startEncounter", org.bukkit.command.CommandSender.class)
                                .invoke(mgr, Bukkit.getConsoleSender());
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("[HourlyBoss] Error iniciando encuentro en ThunderRaidBoss: " + t.getMessage());
            }
            if (!started) {
                bossActiveNow = false;
                plugin.getLogger().warning("[HourlyBoss] ThunderRaidBoss no pudo iniciar el encuentro (revisa pos1/pos2 o si ya estaba activo).");
            }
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
        resetBossCountdown();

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
            int xpReward;
            int pts;
            List<String> crateKeys = new ArrayList<>();

            if (rank == 1) {
                essences = Math.max(4, plugin.getConfig().getInt("hourly-boss.rewards.top1.essences", 4));
                packs = plugin.getConfig().getInt("hourly-boss.rewards.top1.resource-packs", 0);
                fragments = plugin.getConfig().getInt("hourly-boss.rewards.top1.fragments", 16);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.top1.money", 15000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.top1.souls", 75);
                xpReward = 500;
                pts = plugin.getConfig().getInt("points.boss-top1", 150);
                crateKeys.add("mitica 2");
                crateKeys.add("rara 1");
                crateKeys.add("super 1");
                String packTxt = packs > 0 ? " &7+ &aPack" : "";
                broadcastLines.add("  &6🏆 #1 &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &6" + essences + "x Esencia &7+ &d2x Mítica &b1x Rara &a1x Super" + packTxt + " &7+ &6" + fragments + " Frag.");
            } else if (rank == 2) {
                essences = Math.max(3, plugin.getConfig().getInt("hourly-boss.rewards.top2.essences", 3));
                packs = plugin.getConfig().getInt("hourly-boss.rewards.top2.resource-packs", 0);
                fragments = plugin.getConfig().getInt("hourly-boss.rewards.top2.fragments", 12);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.top2.money", 10000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.top2.souls", 50);
                xpReward = 350;
                pts = plugin.getConfig().getInt("points.boss-top2", 100);
                crateKeys.add("mitica 1");
                crateKeys.add("rara 1");
                crateKeys.add("super 1");
                String packTxt = packs > 0 ? " &7+ &aPack" : "";
                broadcastLines.add("  &f🥈 #2 &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &6" + essences + "x Esencia &7+ &d1x Mítica &b1x Rara &a1x Super" + packTxt + " &7+ &6" + fragments + " Frag.");
            } else if (rank == 3) {
                essences = Math.max(2, plugin.getConfig().getInt("hourly-boss.rewards.top3.essences", 2));
                packs = plugin.getConfig().getInt("hourly-boss.rewards.top3.resource-packs", 0);
                fragments = plugin.getConfig().getInt("hourly-boss.rewards.top3.fragments", 8);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.top3.money", 5000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.top3.souls", 30);
                xpReward = 250;
                pts = plugin.getConfig().getInt("points.boss-top3", 75);
                crateKeys.add("rara 1");
                crateKeys.add("super 2");
                String packTxt = packs > 0 ? " &7+ &aPack" : "";
                broadcastLines.add("  &c🥉 #3 &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &6" + essences + "x Esencia &7+ &b1x Rara &a2x Super" + packTxt + " &7+ &6" + fragments + " Frag.");
            } else if (rank <= 10) {
                essences = 2;
                packs = plugin.getConfig().getInt("hourly-boss.rewards.participant.resource-packs", 0);
                fragments = 6;
                money = 3000.0;
                souls = 15;
                xpReward = 150;
                pts = plugin.getConfig().getInt("points.boss-participation", 40) + 15;
                if (rank <= 5) {
                    crateKeys.add("super 1");
                }
                broadcastLines.add("  &7#" + rank + " &f" + pName + " &8(&c" + ColorUtil.formatMoney(dmg) + " ❤&8) &7▶ &62x Esencia &7+ &6" + fragments + " Frag. &7+ &a+" + xpReward + " XP");
            } else {
                essences = Math.max(1, plugin.getConfig().getInt("hourly-boss.rewards.participant.essences", 1));
                packs = plugin.getConfig().getInt("hourly-boss.rewards.participant.resource-packs", 0);
                int fMin = plugin.getConfig().getInt("hourly-boss.rewards.participant.fragments-min", 3);
                int fMax = Math.max(fMin, plugin.getConfig().getInt("hourly-boss.rewards.participant.fragments-max", 6));
                fragments = ThreadLocalRandom.current().nextInt(fMin, fMax + 1);
                money = plugin.getConfig().getDouble("hourly-boss.rewards.participant.money", 2000.0);
                souls = plugin.getConfig().getInt("hourly-boss.rewards.participant.souls", 10);
                xpReward = 100;
                pts = plugin.getConfig().getInt("points.boss-participation", 40);
            }

            stats.points += pts;
            db.savePlayerAsync(stats);

            if (online != null) {
                int mult = plugin.getBoosterManager() != null
                        ? plugin.getBoosterManager().getEffectiveMultiplier(online.getUniqueId())
                        : 1;
                int finalFrags = fragments * mult;
                if (essences > 0) bridge.giveServerItem(online, essId, essences);
                if (packs > 0) bridge.giveServerItem(online, packId, packs);
                if (finalFrags > 0) bridge.giveServerItem(online, fragId, finalFrags);
                if (money > 0) bridge.giveMoney(online, money);
                if (souls > 0) bridge.giveSouls(online, souls);
                if (xpReward > 0) online.giveExp(xpReward);
                for (String keyCmd : crateKeys) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + online.getName() + " " + keyCmd);
                }

                BedrockCompat.playRewardSound(online, online.getLocation(), 1.0f, 1.1f);
                BedrockCompat.sendMessage(online, "&#FF6A00🎃 &8┃ &a¡Recompensa de Jefe recibida! &8(&ePuesto #" + rank + " · +" + essences + " Esencias · +" + xpReward + " XP · +" + pts + " pts&8)");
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
