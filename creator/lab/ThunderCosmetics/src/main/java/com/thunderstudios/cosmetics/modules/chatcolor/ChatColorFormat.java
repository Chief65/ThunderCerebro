package com.thunderstudios.cosmetics.modules.chatcolor;

import com.thunderstudios.cosmetics.model.CosmeticQuality;
import org.bukkit.Material;

import java.util.Collections;
import java.util.List;

public class ChatColorFormat {

    private final String id;
    private final String displayName;
    private final String colorCode;
    private final String permission;
    private final Material woolMaterial;
    private final CosmeticQuality quality;
    private final List<String> description;

    public ChatColorFormat(String id, String displayName, String colorCode, String permission,
                           Material woolMaterial, CosmeticQuality quality, List<String> description) {
        this.id = id;
        this.displayName = displayName;
        this.colorCode = colorCode;
        this.permission = permission;
        this.woolMaterial = woolMaterial != null ? woolMaterial : Material.WHITE_WOOL;
        this.quality = quality != null ? quality : CosmeticQuality.SUPER;
        this.description = description != null ? description : Collections.emptyList();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getColorCode() { return colorCode; }
    public String getPermission() { return permission; }
    public Material getWoolMaterial() { return woolMaterial; }
    public CosmeticQuality getQuality() { return quality; }
    public List<String> getDescription() { return description; }
    public boolean isShadow() { return colorCode != null && colorCode.contains("<shadow:"); }
}
