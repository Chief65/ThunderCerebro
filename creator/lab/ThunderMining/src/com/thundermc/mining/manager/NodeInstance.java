package com.thundermc.mining.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public class NodeInstance {

    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private final String typeId;
    private volatile long cooldownEndMillis;

    public NodeInstance(String worldName, int x, int y, int z, String typeId) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.typeId = typeId;
        this.cooldownEndMillis = 0L;
    }

    public String getWorldName() {
        return worldName;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public String getTypeId() {
        return typeId;
    }

    public boolean isOnCooldown() {
        return cooldownEndMillis > System.currentTimeMillis();
    }

    public long getRemainingSeconds() {
        long diff = cooldownEndMillis - System.currentTimeMillis();
        return diff <= 0 ? 0L : (diff + 999L) / 1000L;
    }

    public void setCooldownEndMillis(long cooldownEndMillis) {
        this.cooldownEndMillis = cooldownEndMillis;
    }

    public Location toLocation() {
        World world = Bukkit.getWorld(worldName);
        return world != null ? new Location(world, x, y, z) : null;
    }

    public String key() {
        return worldName + ":" + x + ":" + y + ":" + z;
    }

    public static String keyOf(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    public static String keyOf(Location loc) {
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }
}
