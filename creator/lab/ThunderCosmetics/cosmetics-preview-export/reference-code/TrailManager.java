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

    private final ThunderCosmeticsPlugin plugin;
    private final Map<String, TrailModel> registeredTrails = new LinkedHashMap<>();
    private final Map<UUID, String> activeTrails = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastLocations = new ConcurrentHashMap<>();
    private BukkitTask trailTask;

    public TrailManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadTrails() {
        registeredTrails.clear();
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
                registeredTrails.put(key.toLowerCase(),
                        new TrailModel(key.toLowerCase(), name, parseHexColor(hex), size, perm, quality, desc));
            }
        }
        startTask();
        plugin.getLogger().info("Cargados " + registeredTrails.size() + " trails cosmeticos.");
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

        for (Map.Entry<UUID, String> entry : activeTrails.entrySet()) {
            UUID uuid = entry.getKey();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) continue;
            if (player.getGameMode() == GameMode.SPECTATOR || player.isInvisible()) continue;

            TrailModel trail = getTrail(entry.getValue());
            if (trail == null) continue;

            Location current = player.getLocation();
            Location prev = lastLocations.get(uuid);
            lastLocations.put(uuid, current.clone());

            boolean gliding = player.isGliding();
            boolean riptiding = player.isRiptiding();
            boolean moving = prev != null
                    && prev.getWorld() == current.getWorld()
                    && prev.distanceSquared(current) > 0.015;

            if (!moving && !gliding && !riptiding) continue;

            Vector back = current.getDirection().setY(0);
            if (back.lengthSquared() > 0.001) {
                back.normalize().multiply(-0.28);
            } else {
                back.zero();
            }

            if (gliding || riptiding) {
                // Estela adaptada al vuelo con elytras o impulso con tridente/lanza
                Vector vel = player.getVelocity();
                Vector flightBack = vel.lengthSquared() > 0.01
                        ? vel.clone().normalize().multiply(-0.45)
                        : back;
                Location spawnLoc = current.clone().add(0, 0.55, 0).add(flightBack);
                Particle.DustOptions dust = new Particle.DustOptions(trail.getDustColor(), Math.min(1.25f, trail.getSize() + 0.2f));
                player.getWorld().spawnParticle(Particle.DUST, spawnLoc, 2, 0.16, 0.12, 0.16, 0.0, dust, false);
            } else {
                // Estela sutil al caminar o correr
                Location spawnLoc = current.clone().add(0, 0.14, 0).add(back);
                int count = player.isSprinting() ? 2 : 1;
                Particle.DustOptions dust = new Particle.DustOptions(trail.getDustColor(), trail.getSize());
                player.getWorld().spawnParticle(Particle.DUST, spawnLoc, count, 0.10, 0.04, 0.10, 0.0, dust, false);
            }
        }
    }

    public void shutdown() {
        if (trailTask != null) {
            trailTask.cancel();
            trailTask = null;
        }
        lastLocations.clear();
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
        lastLocations.remove(player.getUniqueId());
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
        lastLocations.remove(uuid);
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
