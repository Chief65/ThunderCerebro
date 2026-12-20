package com.thundermc.atlas.model;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.List;

public class AtlasZone {

    private final String id;
    private String name;
    private String subtitle;
    private String hexColor;
    private Color particleColor;
    private String pinIaId;
    private String warpCardIaId;
    private String iconModelId;
    private Material fallbackMaterial;
    private int mapSlot;
    private int warpSlot;
    private final String soundName;
    private final float soundPitch;
    private boolean autoGround;

    private String worldName;
    private double warpX, warpY, warpZ;
    private float warpYaw, warpPitch;

    private double camStartX, camStartY, camStartZ;
    private double camEndX, camEndY, camEndZ;
    private double camFocusX, camFocusY, camFocusZ;

    private final List<String> description;
    private final List<String> narration;

    public AtlasZone(
            String id, String name, String subtitle, String hexColor, Color particleColor,
            String pinIaId, String warpCardIaId, String iconModelId, Material fallbackMaterial,
            int mapSlot, int warpSlot, String soundName, float soundPitch, boolean autoGround,
            String worldName, double warpX, double warpY, double warpZ, float warpYaw, float warpPitch,
            double camStartX, double camStartY, double camStartZ,
            double camEndX, double camEndY, double camEndZ,
            double camFocusX, double camFocusY, double camFocusZ,
            List<String> description, List<String> narration
    ) {
        this.id = id;
        this.name = name;
        this.subtitle = subtitle;
        this.hexColor = hexColor;
        this.particleColor = particleColor;
        this.pinIaId = pinIaId;
        this.warpCardIaId = warpCardIaId;
        this.iconModelId = iconModelId;
        this.fallbackMaterial = fallbackMaterial;
        this.mapSlot = mapSlot;
        this.warpSlot = warpSlot;
        this.soundName = soundName;
        this.soundPitch = soundPitch;
        this.autoGround = autoGround;
        this.worldName = worldName;
        this.warpX = warpX;
        this.warpY = warpY;
        this.warpZ = warpZ;
        this.warpYaw = warpYaw;
        this.warpPitch = warpPitch;
        this.camStartX = camStartX;
        this.camStartY = camStartY;
        this.camStartZ = camStartZ;
        this.camEndX = camEndX;
        this.camEndY = camEndY;
        this.camEndZ = camEndZ;
        this.camFocusX = camFocusX;
        this.camFocusY = camFocusY;
        this.camFocusZ = camFocusZ;
        this.description = description;
        this.narration = narration;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getSubtitle() { return subtitle; }
    public String getHexColor() { return hexColor; }
    public Color getParticleColor() { return particleColor; }
    public String getPinIaId() { return pinIaId; }
    public String getWarpCardIaId() { return warpCardIaId; }
    public String getIconModelId() { return iconModelId; }
    public Material getFallbackMaterial() { return fallbackMaterial; }
    public int getMapSlot() { return mapSlot; }
    public int getWarpSlot() { return warpSlot; }
    public String getSoundName() { return soundName; }
    public float getSoundPitch() { return soundPitch; }
    public boolean isAutoGround() { return autoGround; }
    public String getWorldName() { return worldName; }
    public double getWarpX() { return warpX; }
    public double getWarpY() { return warpY; }
    public double getWarpZ() { return warpZ; }
    public float getWarpYaw() { return warpYaw; }
    public float getWarpPitch() { return warpPitch; }

    public double getCamStartX() { return camStartX; }
    public double getCamStartY() { return camStartY; }
    public double getCamStartZ() { return camStartZ; }
    public double getCamEndX() { return camEndX; }
    public double getCamEndY() { return camEndY; }
    public double getCamEndZ() { return camEndZ; }
    public double getCamFocusX() { return camFocusX; }
    public double getCamFocusY() { return camFocusY; }
    public double getCamFocusZ() { return camFocusZ; }

    public List<String> getDescription() { return description; }
    public List<String> getNarration() { return narration; }

    public Location getWarpLocation() {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, warpX, warpY, warpZ, warpYaw, warpPitch);
    }

    public void setWarpLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        this.worldName = loc.getWorld().getName();
        this.warpX = loc.getX();
        this.warpY = loc.getY();
        this.warpZ = loc.getZ();
        this.warpYaw = loc.getYaw();
        this.warpPitch = loc.getPitch();
        this.autoGround = false;
    }

    public void setName(String name) { this.name = name; }
    public void setSubtitle(String subtitle) { this.subtitle = subtitle; }
    public void setColorTheme(String hexColor, Color particleColor, String pinIaId) {
        this.hexColor = hexColor;
        this.particleColor = particleColor;
        this.pinIaId = pinIaId;
    }
    public void setMapSlot(int mapSlot) { this.mapSlot = mapSlot; }
    public void setWarpSlot(int warpSlot) { this.warpSlot = warpSlot; }
    public void setAutoGround(boolean autoGround) { this.autoGround = autoGround; }

    public void setCameraStart(Location loc) {
        this.camStartX = loc.getX();
        this.camStartY = loc.getY();
        this.camStartZ = loc.getZ();
    }

    public void setCameraEnd(Location loc) {
        this.camEndX = loc.getX();
        this.camEndY = loc.getY();
        this.camEndZ = loc.getZ();
    }

    public void setCameraFocus(Location loc) {
        this.camFocusX = loc.getX();
        this.camFocusY = loc.getY();
        this.camFocusZ = loc.getZ();
    }
}
