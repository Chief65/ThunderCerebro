package com.thunderstudios.cosmetics.modules.trail;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor de Trails sutiles con particulas DUST adaptadas al movimiento (caminar, correr, elytras o tridente/lanza).
 */
public class TrailManager {

    private static final double VIEW_DISTANCE_SQ = 24.0 * 24.0;

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, TrailModel> registeredTrails = Collections.emptyMap();
    private final Map<String, Particle.DustOptions> cachedWalkDust = new ConcurrentHashMap<>();
    private final Map<String, Particle.DustOptions> cachedFlightDust = new ConcurrentHashMap<>();
    private final Map<UUID, String> activeTrails = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerPos> lastPositions = new ConcurrentHashMap<>();
    private final Location tempSpawnLoc = new Location(null, 0, 0, 0);
    private final Location tempPlayerLoc = new Location(null, 0, 0, 0);
    private final Location tempViewerLoc = new Location(null, 0, 0, 0);
    private BukkitTask trailTask;
    private long tickStep = 0L;

    private static final class PlayerPos {
        org.bukkit.World world;
        double x, y, z;

        void update(org.bukkit.World world, double x, double y, double z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        double distanceSq(double ox, double oy, double oz) {
            double dx = this.x - ox;
            double dy = this.y - oy;
            double dz = this.z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public TrailManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadTrails() {
        Map<String, TrailModel> loaded = new LinkedHashMap<>();
        cachedWalkDust.clear();
        cachedFlightDust.clear();
        File file = new File(plugin.getDataFolder(), "trails/trails.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("trails/trails.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("trails");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String name = section.getString(key + ".name", key);
                String hex = section.getString(key + ".color", "#FFFFFF");
                float size = (float) section.getDouble(key + ".size", 0.85);
                String perm = section.getString(key + ".permission", "thundercosmetics.trail." + key.toLowerCase());
                CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".quality", "SUPER"));
                List<String> desc = section.getStringList(key + ".description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Deja una estela sutil de particulas", "&7al caminar o surcar los cielos.");
                }
                TrailModel model = new TrailModel(key.toLowerCase(), name, parseHexColor(hex), size, perm, quality, desc);
                loaded.put(key.toLowerCase(), model);
                cachedWalkDust.put(key.toLowerCase(), new Particle.DustOptions(model.getDustColor(), model.getSize()));
                cachedFlightDust.put(key.toLowerCase(), new Particle.DustOptions(model.getDustColor(), Math.min(1.25f, model.getSize() + 0.2f)));
            }
        }
        this.registeredTrails = Collections.unmodifiableMap(loaded);
        startTask();
        plugin.getLogger().info("Cargados " + registeredTrails.size() + " trails cosmeticos.");
    }

    private boolean isVanished(Player player) {
        for (org.bukkit.metadata.MetadataValue meta : player.getMetadata("vanished")) {
            if (meta.asBoolean()) return true;
        }
        return false;
    }

    private void spawnForViewers(Player source, org.bukkit.World world, Location loc, int count,
                                 double dx, double dy, double dz, Particle.DustOptions dust) {
        for (Player viewer : world.getPlayers()) {
            if (viewer != source) {
                if (plugin.isHidingOtherParticles(viewer.getUniqueId())) continue;
                if (plugin.isBedrockPlayer(viewer.getUniqueId()) && (tickStep & 1L) != 0L) continue;
            }
            if (viewer.getLocation(tempViewerLoc).distanceSquared(loc) <= VIEW_DISTANCE_SQ) {
                viewer.spawnParticle(Particle.DUST, loc, count, dx, dy, dz, 0.0, dust);
            }
        }
    }

    private void startTask() {
        if (trailTask != null) {
            trailTask.cancel();
            trailTask = null;
        }
        trailTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickTrails, 2L, 2L);
    }

    private void tickTrails() {
        if (activeTrails.isEmpty()) return;
        tickStep++;

        for (Map.Entry<UUID, String> entry : activeTrails.entrySet()) {
            UUID uuid = entry.getKey();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) continue;
            if (player.getGameMode() == GameMode.SPECTATOR || player.isInvisible() || isVanished(player)) continue;

            TrailModel trail = registeredTrails.get(entry.getValue());
            if (trail == null) continue;

            Location current = player.getLocation(tempPlayerLoc);
            org.bukkit.World world = current.getWorld();
            if (world == null) continue;

            PlayerPos prev = lastPositions.get(uuid);
            boolean moving = prev != null
                    && prev.world == world
                    && prev.distanceSq(current.getX(), current.getY(), current.getZ()) > 0.015;

            if (prev == null) {
                prev = new PlayerPos();
                lastPositions.put(uuid, prev);
            }
            prev.update(world, current.getX(), current.getY(), current.getZ());

            boolean gliding = player.isGliding();
            boolean riptiding = player.isRiptiding();

            if (!moving && !gliding && !riptiding) continue;

            Vector back = current.getDirection().setY(0);
            if (back.lengthSquared() > 0.001) {
                back.normalize().multiply(-0.28);
            } else {
                back.zero();
            }

            tempSpawnLoc.setWorld(world);
            if (gliding || riptiding) {
                Vector vel = player.getVelocity();
                double bx = back.getX();
                double by = 0.0;
                double bz = back.getZ();
                double lenSq = vel.lengthSquared();
                if (lenSq > 0.01) {
                    double invLen = -0.45 / Math.sqrt(lenSq);
                    bx = vel.getX() * invLen;
                    by = vel.getY() * invLen;
                    bz = vel.getZ() * invLen;
                }
                tempSpawnLoc.setX(current.getX() + bx);
                tempSpawnLoc.setY(current.getY() + 0.55 + by);
                tempSpawnLoc.setZ(current.getZ() + bz);
                Particle.DustOptions dust = cachedFlightDust.computeIfAbsent(
                        trail.getId(), k -> new Particle.DustOptions(trail.getDustColor(), Math.min(1.25f, trail.getSize() + 0.2f)));
                spawnForViewers(player, world, tempSpawnLoc, 2, 0.16, 0.12, 0.16, dust);
            } else {
                tempSpawnLoc.setX(current.getX() + back.getX());
                tempSpawnLoc.setY(current.getY() + 0.14);
                tempSpawnLoc.setZ(current.getZ() + back.getZ());
                int count = player.isSprinting() ? 2 : 1;
                Particle.DustOptions dust = cachedWalkDust.computeIfAbsent(
                        trail.getId(), k -> new Particle.DustOptions(trail.getDustColor(), trail.getSize()));
                spawnForViewers(player, world, tempSpawnLoc, count, 0.10, 0.04, 0.10, dust);
            }
        }
    }

    public void shutdown() {
        if (trailTask != null) {
            trailTask.cancel();
            trailTask = null;
        }
        lastPositions.clear();
    }

    public Collection<TrailModel> getAllTrails() {
        return Collections.unmodifiableCollection(registeredTrails.values());
    }

    public TrailModel getTrail(String id) {
        if (id == null) return null;
        return registeredTrails.get(id.toLowerCase().trim());
    }

    public boolean hasPermission(Player player, TrailModel trail) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        if (trail.getPermission().equalsIgnoreCase("none")) return true;
        return player.hasPermission(trail.getPermission()) ||
               player.hasPermission("thundercosmetics.trail." + trail.getId().toLowerCase());
    }

    public boolean equipTrail(Player player, String trailId) {
        TrailModel trail = getTrail(trailId);
        if (trail == null || !hasPermission(player, trail)) {
            return false;
        }
        activeTrails.put(player.getUniqueId(), trail.getId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveTrailId(trail.getId());
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void clearTrail(Player player) {
        activeTrails.remove(player.getUniqueId());
        lastPositions.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveTrailId(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void setCachedTrail(UUID uuid, String trailId) {
        if (trailId == null || trailId.isEmpty()) {
            activeTrails.remove(uuid);
        } else {
            activeTrails.put(uuid, trailId.toLowerCase());
        }
    }

    public void removePlayer(UUID uuid) {
        activeTrails.remove(uuid);
        lastPositions.remove(uuid);
    }

    public String getActiveTrailId(UUID uuid) {
        return activeTrails.get(uuid);
    }

    public TrailModel getActiveTrail(UUID uuid) {
        return getTrail(activeTrails.get(uuid));
    }

    private Color parseHexColor(String hex) {
        try {
            return Color.fromRGB(Integer.parseInt(hex.replace("#", "").trim(), 16));
        } catch (Exception e) {
            return Color.WHITE;
        }
    }
}
