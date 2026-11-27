package com.thunderstudios.cosmetics.modules.trail;

import com.thunderstudios.cosmetics.model.CosmeticQuality;
import org.bukkit.Color;

import java.util.Collections;
import java.util.List;

/**
 * Representa un Trail de particulas DUST sutil al caminar, correr, planear con elytras o impulsarse con lanza/tridente.
 */
public class TrailModel {

    private final String id;
    private final String displayName;
    private final Color dustColor;
    private final float size;
    private final String permission;
    private final CosmeticQuality quality;
    private final List<String> description;

    public TrailModel(String id, String displayName, Color dustColor, float size,
                      String permission, CosmeticQuality quality, List<String> description) {
        this.id = id;
        this.displayName = displayName;
        this.dustColor = dustColor != null ? dustColor : Color.WHITE;
        this.size = size;
        this.permission = permission;
        this.quality = quality != null ? quality : CosmeticQuality.SUPER;
        this.description = description != null ? description : Collections.emptyList();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public Color getDustColor() { return dustColor; }
    public float getSize() { return size; }
    public String getPermission() { return permission; }
    public CosmeticQuality getQuality() { return quality; }
    public List<String> getDescription() { return description; }
}
