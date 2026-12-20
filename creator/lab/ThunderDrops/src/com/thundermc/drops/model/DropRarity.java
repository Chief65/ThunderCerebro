package com.thundermc.drops.model;

import org.bukkit.Color;
import org.bukkit.Material;

public enum DropRarity {

    SUPER(
            0,
            "SUPER",
            "Super",
            "&#3CDB10",
            "#3CDB10",
            "&8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐",
            "<gradient:#4BFD00:#3CDB10><bold>SUPER</bold></gradient>",
            "thunder_drops:drop_super",
            Material.LIME_DYE,
            Color.fromRGB(68, 232, 20),
            1.00f
    ),
    RARA(
            1,
            "RARA",
            "Rara",
            "&#1DC8FF",
            "#1DC8FF",
            "&8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐",
            "<gradient:#008DFF:#1DC8FF><bold>RARA</bold></gradient>",
            "thunder_drops:drop_rara",
            Material.LIGHT_BLUE_DYE,
            Color.fromRGB(29, 200, 255),
            1.12f
    ),
    EPICA(
            2,
            "EPICA",
            "Épica",
            "&#732AE2",
            "#A84EDE",
            "&8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐",
            "<gradient:#A84EDE:#732AE2><bold>ÉPICA</bold></gradient>",
            "thunder_drops:drop_epica",
            Material.PURPLE_DYE,
            Color.fromRGB(168, 78, 236),
            1.25f
    ),
    MITICA(
            3,
            "MITICA",
            "Mítica",
            "&#D02626",
            "#D02626",
            "&8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐",
            "<gradient:#B01111:#FF5544><bold>MÍTICA</bold></gradient>",
            "thunder_drops:drop_mitica",
            Material.RED_DYE,
            Color.fromRGB(222, 42, 38),
            1.38f
    ),
    DIVINA(
            4,
            "DIVINA",
            "Divina",
            "&#EFFF00",
            "#FFD010",
            "&8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐",
            "<gradient:#FD9A00:#EFFF00><bold>DIVINA</bold></gradient>",
            "thunder_drops:drop_divina",
            Material.NETHER_STAR,
            Color.fromRGB(255, 224, 32),
            1.54f
    );

    private final int index;
    private final String id;
    private final String displayName;
    private final String legacyColor;
    private final String flatHex;
    private final String canonicalLoreLine;
    private final String miniMessageTag;
    private final String iaOrbId;
    private final Material fallbackMaterial;
    private final Color particleColor;
    private final float orbScale;

    DropRarity(int index, String id, String displayName, String legacyColor, String flatHex,
               String canonicalLoreLine, String miniMessageTag, String iaOrbId,
               Material fallbackMaterial, Color particleColor, float orbScale) {
        this.index = index;
        this.id = id;
        this.displayName = displayName;
        this.legacyColor = legacyColor;
        this.flatHex = flatHex;
        this.canonicalLoreLine = canonicalLoreLine;
        this.miniMessageTag = miniMessageTag;
        this.iaOrbId = iaOrbId;
        this.fallbackMaterial = fallbackMaterial;
        this.particleColor = particleColor;
        this.orbScale = orbScale;
    }

    public int getIndex() { return index; }
    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getLegacyColor() { return legacyColor; }
    public String getFlatHex() { return flatHex; }
    public String getCanonicalLoreLine() { return canonicalLoreLine; }
    public String getMiniMessageTag() { return miniMessageTag; }
    public String getIaOrbId() { return iaOrbId; }
    public Material getFallbackMaterial() { return fallbackMaterial; }
    public Color getParticleColor() { return particleColor; }
    public float getOrbScale() { return orbScale; }

    public static DropRarity fromIndex(int idx) {
        DropRarity[] vals = values();
        return vals[Math.max(0, Math.min(vals.length - 1, idx))];
    }

    public static DropRarity fromId(String s) {
        if (s == null) return null;
        for (DropRarity r : values()) {
            if (r.id.equalsIgnoreCase(s.trim())) return r;
        }
        return null;
    }
}
