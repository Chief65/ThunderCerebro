package com.thunderstudios.koth.config;

import com.thunderstudios.koth.ThunderKothPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Arrays;
import java.util.List;

public class KothConfig {

    private final ThunderKothPlugin plugin;

    private String kothName = "Colina Central";
    private Location centerLocation;
    private Location pos1;
    private Location pos2;
    private double captureRadius = 4.0;
    private int captureTimeSeconds = 60;
    private int maxDurationSeconds = 600;
    private String fancyHologramName = "koth_central";
    private String skinUrl = "https://www.minecraftskins.com/uploads/skins/2026/11/06/gladiator-24442302.png?v977";
    private List<String> rewardCommands;

    public KothConfig(ThunderKothPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        kothName = cfg.getString("koth.name", "Colina Central");
        captureRadius = cfg.getDouble("koth.radius", 4.0);
        captureTimeSeconds = cfg.getInt("koth.capture-time-seconds", 60);
        maxDurationSeconds = cfg.getInt("koth.max-duration-seconds", 600);
        fancyHologramName = cfg.getString("koth.fancyholograms-id", "koth_central");
        skinUrl = cfg.getString("koth.npc.skin-url", "https://www.minecraftskins.com/uploads/skins/2026/11/06/gladiator-24442302.png?v977");
        
        rewardCommands = cfg.getStringList("koth.rewards");
        if (rewardCommands.isEmpty()) {
            rewardCommands = Arrays.asList(
                    "eco give %player% 10000",
                    "thundergive %player% almas 100",
                    "title %player% title \"&#59E91F¡VICTORIA!\""
            );
        }

        // Cargar centro
        if (cfg.contains("koth.location.world")) {
            String worldName = cfg.getString("koth.location.world");
            World world = Bukkit.getWorld(worldName);
            if (world != null) {
                double x = cfg.getDouble("koth.location.x");
                double y = cfg.getDouble("koth.location.y");
                double z = cfg.getDouble("koth.location.z");
                float yaw = (float) cfg.getDouble("koth.location.yaw", 0.0);
                float pitch = (float) cfg.getDouble("koth.location.pitch", 0.0);
                centerLocation = new Location(world, x, y, z, yaw, pitch);
            }
        }

        // Cargar Pos1
        if (cfg.contains("koth.zone.pos1.world")) {
            World w1 = Bukkit.getWorld(cfg.getString("koth.zone.pos1.world"));
            if (w1 != null) {
                pos1 = new Location(
                        w1,
                        cfg.getDouble("koth.zone.pos1.x"),
                        cfg.getDouble("koth.zone.pos1.y"),
                        cfg.getDouble("koth.zone.pos1.z")
                );
            }
        }

        // Cargar Pos2
        if (cfg.contains("koth.zone.pos2.world")) {
            World w2 = Bukkit.getWorld(cfg.getString("koth.zone.pos2.world"));
            if (w2 != null) {
                pos2 = new Location(
                        w2,
                        cfg.getDouble("koth.zone.pos2.x"),
                        cfg.getDouble("koth.zone.pos2.y"),
                        cfg.getDouble("koth.zone.pos2.z")
                );
            }
        }

        // Si center no esta definido pero pos1 y pos2 si, calcular punto medio
        if (centerLocation == null && hasBoxZone()) {
            centerLocation = getMidpoint(pos1, pos2);
        } else if (centerLocation == null && !Bukkit.getWorlds().isEmpty()) {
            centerLocation = Bukkit.getWorlds().get(0).getSpawnLocation();
        }
    }

    public void setCenterLocation(Location loc) {
        this.centerLocation = loc;
        FileConfiguration cfg = plugin.getConfig();
        cfg.set("koth.location.world", loc.getWorld().getName());
        cfg.set("koth.location.x", loc.getX());
        cfg.set("koth.location.y", loc.getY());
        cfg.set("koth.location.z", loc.getZ());
        cfg.set("koth.location.yaw", loc.getYaw());
        cfg.set("koth.location.pitch", loc.getPitch());
        plugin.saveConfig();
    }

    public void setPos1(Location loc) {
        this.pos1 = loc;
        FileConfiguration cfg = plugin.getConfig();
        cfg.set("koth.zone.pos1.world", loc.getWorld().getName());
        cfg.set("koth.zone.pos1.x", loc.getBlockX());
        cfg.set("koth.zone.pos1.y", loc.getBlockY());
        cfg.set("koth.zone.pos1.z", loc.getBlockZ());
        plugin.saveConfig();

        if (centerLocation == null && pos2 != null && loc.getWorld().equals(pos2.getWorld())) {
            setCenterLocation(getMidpoint(pos1, pos2));
        }
    }

    public void setPos2(Location loc) {
        this.pos2 = loc;
        FileConfiguration cfg = plugin.getConfig();
        cfg.set("koth.zone.pos2.world", loc.getWorld().getName());
        cfg.set("koth.zone.pos2.x", loc.getBlockX());
        cfg.set("koth.zone.pos2.y", loc.getBlockY());
        cfg.set("koth.zone.pos2.z", loc.getBlockZ());
        plugin.saveConfig();

        if (centerLocation == null && pos1 != null && loc.getWorld().equals(pos1.getWorld())) {
            setCenterLocation(getMidpoint(pos1, pos2));
        }
    }

    public boolean hasBoxZone() {
        return pos1 != null && pos2 != null && pos1.getWorld() != null && pos1.getWorld().equals(pos2.getWorld());
    }

    public boolean isInside(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;

        if (hasBoxZone()) {
            if (!loc.getWorld().equals(pos1.getWorld())) return false;
            double minX = Math.min(pos1.getX(), pos2.getX());
            double maxX = Math.max(pos1.getX(), pos2.getX()) + 1.0;
            double minY = Math.min(pos1.getY(), pos2.getY());
            double maxY = Math.max(pos1.getY(), pos2.getY()) + 1.0;
            double minZ = Math.min(pos1.getZ(), pos2.getZ());
            double maxZ = Math.max(pos1.getZ(), pos2.getZ()) + 1.0;

            return loc.getX() >= minX && loc.getX() <= maxX
                    && loc.getY() >= (minY - 0.5) && loc.getY() <= (maxY + 1.5)
                    && loc.getZ() >= minZ && loc.getZ() <= maxZ;
        }

        if (centerLocation != null && loc.getWorld().equals(centerLocation.getWorld())) {
            double dx = loc.getX() - centerLocation.getX();
            double dz = loc.getZ() - centerLocation.getZ();
            double dy = Math.abs(loc.getY() - centerLocation.getY());
            return (dx * dx + dz * dz <= captureRadius * captureRadius) && dy <= 5.0;
        }

        return false;
    }

    private Location getMidpoint(Location a, Location b) {
        double midX = (a.getBlockX() + b.getBlockX()) / 2.0 + 0.5;
        double minY = Math.min(a.getBlockY(), b.getBlockY());
        double midZ = (a.getBlockZ() + b.getBlockZ()) / 2.0 + 0.5;
        return new Location(a.getWorld(), midX, minY, midZ);
    }

    public String getKothName() { return kothName; }
    public Location getCenterLocation() { return centerLocation; }
    public Location getPos1() { return pos1; }
    public Location getPos2() { return pos2; }
    public double getCaptureRadius() { return captureRadius; }
    public int getCaptureTimeSeconds() { return captureTimeSeconds; }
    public int getMaxDurationSeconds() { return maxDurationSeconds; }
    public String getFancyHologramName() { return fancyHologramName; }
    public String getSkinUrl() { return skinUrl; }
    public List<String> getRewardCommands() { return rewardCommands; }
}
