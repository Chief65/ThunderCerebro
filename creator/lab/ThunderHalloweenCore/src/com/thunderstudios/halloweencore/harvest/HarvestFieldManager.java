package com.thunderstudios.halloweencore.harvest;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class HarvestFieldManager {

    private final ThunderHalloweenCorePlugin plugin;
    private final File fieldsFile;
    private YamlConfiguration fieldsYaml;

    private final Map<String, HarvestZone> zones = new HashMap<>();
    private final Set<Location> growingBlocks = Collections.synchronizedSet(new HashSet<>());
    private BukkitTask scarecrowTask;

    public HarvestFieldManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.fieldsFile = new File(plugin.getDataFolder(), "harvest_fields.yml");
        loadZones();
    }

    public void startTasks() {
        stopTasks();
        boolean scarecrowOn = plugin.getConfig().getBoolean("harvest-fields.scarecrow.enabled", true);
        boolean crowOn = plugin.getConfig().getBoolean("harvest-fields.crow.enabled", true);
        if (!scarecrowOn && !crowOn) {
            return;
        }
        scarecrowTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickZoneMobs, 100L, 100L);
    }

    public void stopTasks() {
        if (scarecrowTask != null) {
            scarecrowTask.cancel();
            scarecrowTask = null;
        }
        restoreGrowingBlocks();
    }

    public void restoreGrowingBlocks() {
        synchronized (growingBlocks) {
            for (Location loc : growingBlocks) {
                if (loc.getWorld() == null) continue;
                HarvestZone zone = getZoneAt(loc);
                if (zone == null) continue;
                Block block = loc.getBlock();
                block.setType(zone.getCropMaterial(), false);
                if (block.getBlockData() instanceof Ageable ageable) {
                    ageable.setAge(ageable.getMaximumAge());
                    block.setBlockData(ageable, false);
                }
            }
            growingBlocks.clear();
        }
    }

    public void loadZones() {
        zones.clear();
        if (!fieldsFile.exists()) {
            try {
                if (fieldsFile.getParentFile() != null) fieldsFile.getParentFile().mkdirs();
                fieldsFile.createNewFile();
            } catch (IOException ignored) {}
        }
        this.fieldsYaml = YamlConfiguration.loadConfiguration(fieldsFile);
        ConfigurationSection section = fieldsYaml.getConfigurationSection("zones");
        if (section == null) return;

        Material defaultSoil = resolveMaterial(
                plugin.getConfig().getString("harvest-fields.soil-material", "FARMLAND"), Material.FARMLAND);
        Material defaultCrop = resolveMaterial(
                plugin.getConfig().getString("harvest-fields.crop-material", "CRIMSON_ROOTS"), Material.CRIMSON_ROOTS);
        List<String> defaultTargets = plugin.getConfig().getStringList("harvest-fields.target-blocks");
        if (defaultTargets.isEmpty()) defaultTargets = List.of("ORANGE_CONCRETE");
        int defaultRegen = plugin.getConfig().getInt("harvest-fields.regen-delay-seconds", 3);
        int defaultScarecrowCd = plugin.getConfig().getInt("harvest-fields.scarecrow.cooldown-seconds", 300);

        for (String key : section.getKeys(false)) {
            ConfigurationSection zSec = section.getConfigurationSection(key);
            if (zSec == null) continue;

            String world = zSec.getString("world", "world");
            int minX = zSec.getInt("min.x");
            int minY = zSec.getInt("min.y");
            int minZ = zSec.getInt("min.z");
            int maxX = zSec.getInt("max.x");
            int maxY = zSec.getInt("max.y");
            int maxZ = zSec.getInt("max.z");

            Material soil = zSec.contains("soil")
                    ? resolveMaterial(zSec.getString("soil"), defaultSoil) : defaultSoil;
            Material crop = zSec.contains("crop")
                    ? resolveMaterial(zSec.getString("crop"), defaultCrop) : defaultCrop;
            List<String> targets = zSec.isList("targets") ? zSec.getStringList("targets") : defaultTargets;
            int regen = zSec.getInt("regen-delay-seconds", defaultRegen);
            int scarecrowCd = zSec.getInt("scarecrow-cooldown-seconds", defaultScarecrowCd);

            HarvestZone zone = new HarvestZone(key, world, minX, minY, minZ, maxX, maxY, maxZ,
                    soil, crop, targets, regen, scarecrowCd);
            long now = System.currentTimeMillis();
            zone.setLastScarecrowSpawnMs(now);
            zone.setLastCrowSpawnMs(now);
            zones.put(key.toLowerCase(Locale.ROOT), zone);
        }
        plugin.getLogger().info("Cargadas " + zones.size() + " zonas de cultivo de Halloween.");
    }

    public void saveZone(String name, Location p1, Location p2) {
        String key = name.toLowerCase(Locale.ROOT);
        int minX = Math.min(p1.getBlockX(), p2.getBlockX());
        int minY = Math.min(p1.getBlockY(), p2.getBlockY());
        int minZ = Math.min(p1.getBlockZ(), p2.getBlockZ());
        int maxX = Math.max(p1.getBlockX(), p2.getBlockX());
        int maxY = Math.max(p1.getBlockY(), p2.getBlockY());
        int maxZ = Math.max(p1.getBlockZ(), p2.getBlockZ());

        String path = "zones." + key;
        fieldsYaml.set(path + ".world", p1.getWorld().getName());
        fieldsYaml.set(path + ".min.x", minX);
        fieldsYaml.set(path + ".min.y", minY);
        fieldsYaml.set(path + ".min.z", minZ);
        fieldsYaml.set(path + ".max.x", maxX);
        fieldsYaml.set(path + ".max.y", maxY);
        fieldsYaml.set(path + ".max.z", maxZ);
        saveYaml();
        loadZones();
    }

    public boolean removeZone(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!fieldsYaml.contains("zones." + key)) return false;
        fieldsYaml.set("zones." + key, null);
        saveYaml();
        zones.remove(key);
        return true;
    }

    private void saveYaml() {
        try {
            fieldsYaml.save(fieldsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar harvest_fields.yml: " + e.getMessage());
        }
    }

    public int setupZone(HarvestZone zone) {
        World world = Bukkit.getWorld(zone.getWorldName());
        if (world == null) return -1;

        int count = 0;
        for (int x = zone.getMinX(); x <= zone.getMaxX(); x++) {
            for (int y = zone.getMinY(); y <= zone.getMaxY(); y++) {
                for (int z = zone.getMinZ(); z <= zone.getMaxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (zone.getTargetMaterials().contains(block.getType()) || block.getType() == zone.getSoilMaterial()) {
                        block.setType(zone.getSoilMaterial(), false);
                        if (block.getBlockData() instanceof Farmland f) {
                            f.setMoisture(f.getMaximumMoisture());
                            block.setBlockData(f, false);
                        }

                        Block above = block.getRelative(BlockFace.UP);
                        if (above.getType().isAir() || above.getType() == zone.getCropMaterial()) {
                            above.setType(zone.getCropMaterial(), false);
                            if (above.getBlockData() instanceof Ageable a) {
                                a.setAge(a.getMaximumAge());
                                above.setBlockData(a, false);
                            }
                        }
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private void tickZoneMobs() {
        long now = System.currentTimeMillis();
        boolean scarecrowOn = plugin.getConfig().getBoolean("harvest-fields.scarecrow.enabled", true);
        boolean crowOn = plugin.getConfig().getBoolean("harvest-fields.crow.enabled", true);
        long crowCooldownMs = plugin.getConfig().getInt("harvest-fields.crow.cooldown-seconds", 60) * 1000L;
        double crowChance = plugin.getConfig().getDouble("harvest-fields.crow.chance", 0.65);
        double playerRadius = plugin.getConfig().getDouble("harvest-fields.scarecrow.activation-radius", 48.0);
        double radiusSq = playerRadius * playerRadius;

        for (HarvestZone zone : zones.values()) {
            World world = Bukkit.getWorld(zone.getWorldName());
            if (world == null) continue;

            // Comprobar si hay jugadores cerca de la región
            double centerX = (zone.getMinX() + zone.getMaxX()) / 2.0;
            double centerY = (zone.getMinY() + zone.getMaxY()) / 2.0;
            double centerZ = (zone.getMinZ() + zone.getMaxZ()) / 2.0;
            boolean playerNear = false;
            for (Player p : world.getPlayers()) {
                Location pl = p.getLocation();
                double dx = pl.getX() - centerX;
                double dy = pl.getY() - centerY;
                double dz = pl.getZ() - centerZ;
                if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                    playerNear = true;
                    break;
                }
            }

            if (scarecrowOn) {
                UUID activeId = zone.getActiveScarecrowUuid();
                boolean alive = false;
                if (activeId != null) {
                    Entity existing = Bukkit.getEntity(activeId);
                    if (existing != null && !existing.isDead() && existing.isValid()) {
                        zone.setLastScarecrowSpawnMs(now);
                        alive = true;
                    } else {
                        zone.setActiveScarecrowUuid(null);
                    }
                }
                if (!alive && playerNear && (now - zone.getLastScarecrowSpawnMs()) >= zone.getScarecrowCooldownSeconds() * 1000L) {
                    spawnScarecrowInZone(zone);
                }
            }

            if (crowOn) {
                UUID activeCrow = zone.getActiveCrowUuid();
                boolean crowAlive = false;
                if (activeCrow != null) {
                    Entity existing = Bukkit.getEntity(activeCrow);
                    if (existing != null && !existing.isDead() && existing.isValid()) {
                        zone.setLastCrowSpawnMs(now);
                        crowAlive = true;
                    } else {
                        zone.setActiveCrowUuid(null);
                    }
                }
                if (!crowAlive && playerNear && (now - zone.getLastCrowSpawnMs()) >= crowCooldownMs) {
                    zone.setLastCrowSpawnMs(now);
                    if (ThreadLocalRandom.current().nextDouble() < crowChance) {
                        spawnCrowInZone(zone);
                    }
                }
            }
        }
    }

    public boolean spawnCrowInZone(HarvestZone zone) {
        World world = Bukkit.getWorld(zone.getWorldName());
        if (world == null) return false;

        Location spawnLoc = findSafeLocationInZone(world, zone);
        if (spawnLoc == null) return false;
        spawnLoc = spawnLoc.clone().add(0, 1.5, 0);

        String mythicId = plugin.getConfig().getString("harvest-fields.crow.mythicmob-id", "Cuervoasesino");
        Entity spawned = spawnMythicOrFallback(mythicId, spawnLoc, EntityType.BAT, "<#E67E22>ᴄᴜᴇʀᴠᴏ ᴀꜱᴇꜱɪɴᴏ");
        if (spawned == null) return false;

        zone.setActiveCrowUuid(spawned.getUniqueId());
        zone.setLastCrowSpawnMs(System.currentTimeMillis());

        world.spawnParticle(Particle.SMOKE, spawnLoc, 12, 0.3, 0.3, 0.3, 0.03);
        world.playSound(spawnLoc, Sound.ENTITY_BAT_TAKEOFF, 0.9f, 0.9f);
        return true;
    }

    public boolean spawnScarecrowInZone(HarvestZone zone) {
        World world = Bukkit.getWorld(zone.getWorldName());
        if (world == null) return false;

        Location spawnLoc = findSafeLocationInZone(world, zone);
        if (spawnLoc == null) return false;

        String mythicId = plugin.getConfig().getString("harvest-fields.scarecrow.mythicmob-id", "Espantapajaros");
        Entity spawned = spawnMythicOrFallback(mythicId, spawnLoc, EntityType.HUSK, "&e🌾 &#E67E22ᴇꜱᴘᴀɴᴛᴀᴘᴀᴊᴀʀᴏꜱ &e🌾");
        if (spawned == null) return false;

        zone.setActiveScarecrowUuid(spawned.getUniqueId());
        zone.setLastScarecrowSpawnMs(System.currentTimeMillis());

        world.spawnParticle(Particle.FLAME, spawnLoc.clone().add(0, 1.0, 0), 25, 0.5, 0.7, 0.5, 0.04);
        world.playSound(spawnLoc, Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.4f);

        String announce = plugin.getConfig().getString("harvest-fields.scarecrow.spawn-message",
                "&#FF6A00🌾 &c¡Un &4&lEspantapájaros &cha aparecido en el campo de cosecha!");
        if (announce != null && !announce.isEmpty()) {
            for (Player p : world.getPlayers()) {
                if (p.getLocation().distanceSquared(spawnLoc) <= 48.0 * 48.0) {
                    p.sendMessage(ColorUtil.component(announce));
                }
            }
        }
        return true;
    }

    private Location findSafeLocationInZone(World world, HarvestZone zone) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 24; attempt++) {
            int x = rng.nextInt(zone.getMinX(), zone.getMaxX() + 1);
            int z = rng.nextInt(zone.getMinZ(), zone.getMaxZ() + 1);
            for (int y = zone.getMaxY() + 1; y >= zone.getMinY(); y--) {
                Block ground = world.getBlockAt(x, y - 1, z);
                Block feet = world.getBlockAt(x, y, z);
                Block head = world.getBlockAt(x, y + 1, z);
                if (ground.getType().isSolid() && !ground.isLiquid()
                        && !feet.getType().isSolid() && head.getType().isAir()) {
                    return new Location(world, x + 0.5, y, z + 0.5, rng.nextFloat() * 360f, 0f);
                }
            }
        }
        int cx = (zone.getMinX() + zone.getMaxX()) / 2;
        int cz = (zone.getMinZ() + zone.getMaxZ()) / 2;
        int cy = zone.getMaxY() + 1;
        return new Location(world, cx + 0.5, cy, cz + 0.5);
    }

    private Entity spawnMythicOrFallback(String mythicId, Location loc, EntityType fallbackType, String fallbackName) {
        Plugin mm = Bukkit.getPluginManager().getPlugin("MythicMobs");
        if (mm != null && mm.isEnabled() && mythicId != null && !mythicId.isEmpty()) {
            try {
                Class<?> mythicBukkitClass = Class.forName("io.lumine.mythic.bukkit.MythicBukkit");
                Object inst = mythicBukkitClass.getMethod("inst").invoke(null);
                Object mobManager = mythicBukkitClass.getMethod("getMobManager").invoke(inst);
                Method spawnMob = mobManager.getClass().getMethod("spawnMob", String.class, Location.class);
                Object activeMob = spawnMob.invoke(mobManager, mythicId, loc);
                if (activeMob != null) {
                    Object abstractEntity = activeMob.getClass().getMethod("getEntity").invoke(activeMob);
                    if (abstractEntity != null) {
                        Object bukkitEntity = abstractEntity.getClass().getMethod("getBukkitEntity").invoke(abstractEntity);
                        if (bukkitEntity instanceof Entity e) {
                            return e;
                        }
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("No se pudo invocar MythicMob '" + mythicId + "': " + t.getMessage());
            }
        }

        // Fallback vanilla si MythicMobs no está disponible
        LivingEntity fallback = (LivingEntity) loc.getWorld().spawnEntity(loc, fallbackType);
        fallback.customName(ColorUtil.component(fallbackName));
        fallback.setCustomNameVisible(true);
        return fallback;
    }

    private static Material resolveMaterial(String name, Material fallback) {
        if (name == null || name.isEmpty()) return fallback;
        Material m = Material.matchMaterial(name.trim());
        return (m != null) ? m : fallback;
    }

    public HarvestZone getZoneAt(Location loc) {
        for (HarvestZone zone : zones.values()) {
            if (zone.contains(loc)) {
                return zone;
            }
        }
        return null;
    }

    public boolean isSoilProtected(Location loc) {
        for (HarvestZone zone : zones.values()) {
            if (zone.containsOrSoil(loc)) {
                return true;
            }
        }
        return false;
    }

    public HarvestZone getZone(String name) {
        return zones.get(name.toLowerCase(Locale.ROOT));
    }

    public Collection<HarvestZone> getZones() {
        return Collections.unmodifiableCollection(zones.values());
    }

    public Set<String> getZoneNames() {
        return Collections.unmodifiableSet(zones.keySet());
    }

    public Set<Location> getGrowingBlocks() {
        return growingBlocks;
    }
}
