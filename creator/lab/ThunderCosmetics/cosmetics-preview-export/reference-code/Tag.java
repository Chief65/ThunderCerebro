package com.thunderstudios.cosmetics.modules.tag;

import com.thunderstudios.cosmetics.model.CosmeticQuality;

import java.util.Collections;
import java.util.List;

public class Tag {

    private final String id;
    private final String displayName;
    private final String tagFormat;
    private final String permission;
    private final String defaultColor;
    private final CosmeticQuality quality;
    private final List<String> description;
    private final String category;

    public Tag(String id, String displayName, String tagFormat, String permission,
               String defaultColor, CosmeticQuality quality, List<String> description, String category) {
        this.id = id;
        this.displayName = displayName;
        this.tagFormat = tagFormat;
        this.permission = permission;
        this.defaultColor = defaultColor != null ? defaultColor : "&7";
        this.quality = quality != null ? quality : CosmeticQuality.SUPER;
        this.description = description != null ? description : Collections.emptyList();
        this.category = (category != null && !category.isBlank()) ? category : "Especiales";
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getTagFormat() {
        return tagFormat;
    }

    public String getPermission() {
        return permission;
    }

    public String getDefaultColor() {
        return defaultColor;
    }

    public CosmeticQuality getQuality() {
        return quality;
    }

    public List<String> getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }
}
