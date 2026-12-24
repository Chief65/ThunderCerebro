package com.thundermc.spawncore.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public class SpawnPoint {

    private final String id;
    private String displayName;
    private String hexColor; // Sin '#', ej: "FF6B35"
    private String gradientSpec; // Opcional: "RAINBOW" o "HEX1:HEX2[:HEX3...]"
    private String worldName;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private float scale;
    private boolean visible;

    public SpawnPoint(String id, String displayName, String hexColor, String worldName,
                      double x, double y, double z, float scale, boolean visible) {
        this(id, displayName, hexColor, worldName, x, y, z, 0f, 0f, scale, visible);
    }

    public SpawnPoint(String id, String displayName, String hexColor, String worldName,
                      double x, double y, double z, float yaw, float pitch, float scale, boolean visible) {
        this(id, displayName, hexColor, null, worldName, x, y, z, yaw, pitch, scale, visible);
    }

    public SpawnPoint(String id, String displayName, String hexColor, String gradientSpec, String worldName,
                      double x, double y, double z, float yaw, float pitch, float scale, boolean visible) {
        this.id = id;
        this.displayName = displayName;
        this.hexColor = hexColor;
        this.gradientSpec = gradientSpec;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.scale = scale;
        this.visible = visible;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getHexColor() { return hexColor; }
    public void setHexColor(String hexColor) { this.hexColor = hexColor; }

    public String getGradientSpec() { return gradientSpec; }
    public void setGradientSpec(String gradientSpec) { this.gradientSpec = gradientSpec; }

    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }

    public void setPosition(String worldName, double x, double y, double z) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void setPosition(String worldName, double x, double y, double z, float yaw, float pitch) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public void setY(double y) { this.y = y; }
    public void setYaw(float yaw) { this.yaw = yaw; }
    public void setPitch(float pitch) { this.pitch = pitch; }

    public float getScale() { return scale; }
    public void setScale(float scale) { this.scale = scale; }

    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }

    public Location toLocation() {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, x, y, z, yaw, pitch);
    }
}
