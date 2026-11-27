package com.thunderstudios.cosmetics.modules.glow;

import com.thunderstudios.cosmetics.model.CosmeticQuality;
import org.bukkit.Color;

import java.util.Collections;
import java.util.List;

/**
 * Representa un Aura cosmetica (antes Glow), renderizada en menu como botella de pocion del color del aura.
 */
public class AuraModel {

    private final String id;
    private final String displayName;
    private final String permission;
    private final Color potionColor;
    private final CosmeticQuality quality;
    private final List<String> description;
    private final boolean animated;

    public AuraModel(String id, String displayName, String permission, Color potionColor,
                     CosmeticQuality quality, List<String> description, boolean animated) {
        this.id = id;
        this.displayName = displayName;
        this.permission = permission;
        this.potionColor = potionColor != null ? potionColor : Color.WHITE;
        this.quality = quality != null ? quality : CosmeticQuality.SUPER;
        this.description = description != null ? description : Collections.emptyList();
        this.animated = animated;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getPermission() { return permission; }
    public Color getPotionColor() { return potionColor; }
    public CosmeticQuality getQuality() { return quality; }
    public List<String> getDescription() { return description; }
    public boolean isAnimated() { return animated; }
}
