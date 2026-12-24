package com.thundermc.holo.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

import java.util.List;

/**
 * Representa un holograma individual gestionado por ThunderHolo.
 * Los campos nullable heredan automáticamente del HoloGroup asignado.
 */
public class HoloEntry {

    private final String id;
    private String displayName;
    private String groupId;
    private String worldName;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private boolean visible = true;

    // Overrides opcionales (null = heredar del grupo)
    private List<String> lines;
    private Float scale;
    private Display.Billboard billboard;
    private TextDisplay.TextAlignment textAlignment;
    private String background;
    private Boolean textShadow;
    private Boolean seeThrough;
    private Integer visibilityDistance;
    private Integer updateInterval;
    private Boolean smallCaps;
    private Float translationY;

    public HoloEntry(String id, String displayName, String groupId, String worldName,
                     double x, double y, double z, float yaw, float pitch, boolean visible) {
        this.id = id;
        this.displayName = displayName;
        this.groupId = groupId;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.visible = visible;
    }

    public String getId() { return id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }

    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }

    public void setPosition(String worldName, double x, double y, double z, float yaw, float pitch) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public void setY(double y) { this.y = y; }

    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }

    public List<String> getLines() { return lines; }
    public void setLines(List<String> lines) { this.lines = lines; }

    public Float getScale() { return scale; }
    public void setScale(Float scale) { this.scale = scale; }

    public Display.Billboard getBillboard() { return billboard; }
    public void setBillboard(Display.Billboard billboard) { this.billboard = billboard; }

    public TextDisplay.TextAlignment getTextAlignment() { return textAlignment; }
    public void setTextAlignment(TextDisplay.TextAlignment textAlignment) { this.textAlignment = textAlignment; }

    public String getBackground() { return background; }
    public void setBackground(String background) { this.background = background; }

    public Boolean getTextShadow() { return textShadow; }
    public void setTextShadow(Boolean textShadow) { this.textShadow = textShadow; }

    public Boolean getSeeThrough() { return seeThrough; }
    public void setSeeThrough(Boolean seeThrough) { this.seeThrough = seeThrough; }

    public Integer getVisibilityDistance() { return visibilityDistance; }
    public void setVisibilityDistance(Integer visibilityDistance) { this.visibilityDistance = visibilityDistance; }

    public Integer getUpdateInterval() { return updateInterval; }
    public void setUpdateInterval(Integer updateInterval) { this.updateInterval = updateInterval; }

    public Boolean getSmallCaps() { return smallCaps; }
    public void setSmallCaps(Boolean smallCaps) { this.smallCaps = smallCaps; }

    public Float getTranslationY() { return translationY; }
    public void setTranslationY(Float translationY) { this.translationY = translationY; }

    public Location toLocation() {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, x, y, z, yaw, pitch);
    }
}
