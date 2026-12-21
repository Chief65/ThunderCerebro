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
            1.00f,
            false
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
            1.12f,
            false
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
            1.25f,
            false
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
            1.38f,
            false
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
            1.54f,
            false
    ),
    BOSS_1(
            5,
            "BOSS_1",
            "Jefes · Nv. I",
            "&#FF6A1A",
            "#FF6A1A",
            "&8⁂ &#FF4D00&lJ&#FF5E0D&lE&#FF6F1A&lF&#FF8027&lE&#FF9134&lS &6★&7★★ &8(Guardián)",
            "<gradient:#FF4D00:#FF9134><bold>JEFES · NIVEL I</bold></gradient>",
            "thunder_drops:drop_boss_1",
            Material.ORANGE_DYE,
            Color.fromRGB(245, 92, 22),
            1.15f,
            true
    ),
    BOSS_2(
            6,
            "BOSS_2",
            "Jefes · Nv. II",
            "&#E61C5D",
            "#E61C5D",
            "&8⁂ &#C8104B&lJ&#D61654&lE&#E61C5D&lF&#F02568&lE&#FF3478&lS &6★★&7★ &8(Señor de Guerra)",
            "<gradient:#C8104B:#FF3E7F><bold>JEFES · NIVEL II</bold></gradient>",
            "thunder_drops:drop_boss_2",
            Material.MAGENTA_DYE,
            Color.fromRGB(228, 24, 92),
            1.32f,
            true
    ),
    BOSS_3(
            7,
            "BOSS_3",
            "Jefes · Nv. III",
            "&#FFB800",
            "#FFB800",
            "&8⁂ &#FF8800&lJ&#FF9E00&lE&#FFB800&lF&#FFD000&lE&#FFE840&lS &6★★★ &8(Soberano)",
            "<gradient:#FF8800:#FFE840><bold>JEFES · NIVEL III</bold></gradient>",
            "thunder_drops:drop_boss_3",
            Material.NETHER_STAR,
            Color.fromRGB(255, 184, 0),
            1.54f,
            true
    );

    private static final DropRarity[] STANDARD_LIST = {SUPER, RARA, EPICA, MITICA, DIVINA};
    private static final DropRarity[] BOSS_LIST = {BOSS_1, BOSS_2, BOSS_3};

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
    private final boolean boss;

    DropRarity(int index, String id, String displayName, String legacyColor, String flatHex,
               String canonicalLoreLine, String miniMessageTag, String iaOrbId,
               Material fallbackMaterial, Color particleColor, float orbScale, boolean boss) {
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
        this.boss = boss;
    }

    public int getIndex() { return index; }
    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getLegacyColor() { return legacyColor; }
    public String getFlatHex() { return flatHex; }
    public String getCanonicalLoreLine() { return canonicalLoreLine; }
    public String getMiniMessageTag() { return miniMessageTag; }
    public boolean isBoss() { return boss; }
    public boolean isJackpot() { return this == MITICA || this == DIVINA || this == BOSS_3; }

    public String getIaOrbId() { return iaOrbId; }
    public String getIaChestId() { return iaOrbId; }
    public String getIaOpenChestId() { return "thunder_drops:lootbox_open_" + id.toLowerCase(); }
    public String getBigIaOrbId() { return "thunder_drops:big_drop_" + id.toLowerCase(); }
    public String getBigIaHitId() { return "thunder_drops:big_drop_" + id.toLowerCase() + "_hit"; }
    public String getBigIaPopId() { return "thunder_drops:big_drop_" + id.toLowerCase() + "_pop"; }
    public String getBigIaOpenId() { return "thunder_drops:big_lootbox_open_" + id.toLowerCase(); }
    public String getBigIaOpenPeakId() { return "thunder_drops:big_lootbox_open_" + id.toLowerCase() + "_peak"; }
    public String getTotemIaId() { return "thunder_drops:lootbox_totem_" + id.toLowerCase(); }
    public String getTotemOpenIaId() {
        if (this == MITICA || this == DIVINA || this == BOSS_3) {
            return "thunder_drops:lootbox_totem_open_" + id.toLowerCase();
        }
        return getTotemIaId();
    }

    public Material getFallbackMaterial() { return fallbackMaterial; }
    public Color getParticleColor() { return particleColor; }
    public float getOrbScale() { return orbScale; }

    public Material getPrimaryGlass() {
        return switch (this) {
            case SUPER -> Material.LIME_STAINED_GLASS_PANE;
            case RARA -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case EPICA -> Material.PURPLE_STAINED_GLASS_PANE;
            case MITICA -> Material.RED_STAINED_GLASS_PANE;
            case DIVINA -> Material.YELLOW_STAINED_GLASS_PANE;
            case BOSS_1 -> Material.ORANGE_STAINED_GLASS_PANE;
            case BOSS_2 -> Material.MAGENTA_STAINED_GLASS_PANE;
            case BOSS_3 -> Material.YELLOW_STAINED_GLASS_PANE;
        };
    }

    public Material getSecondaryGlass() {
        return switch (this) {
            case SUPER -> Material.GREEN_STAINED_GLASS_PANE;
            case RARA -> Material.CYAN_STAINED_GLASS_PANE;
            case EPICA -> Material.MAGENTA_STAINED_GLASS_PANE;
            case MITICA -> Material.ORANGE_STAINED_GLASS_PANE;
            case DIVINA -> Material.ORANGE_STAINED_GLASS_PANE;
            case BOSS_1 -> Material.RED_STAINED_GLASS_PANE;
            case BOSS_2 -> Material.RED_STAINED_GLASS_PANE;
            case BOSS_3 -> Material.RED_STAINED_GLASS_PANE;
        };
    }

    public static DropRarity[] standardValues() {
        return STANDARD_LIST;
    }

    public static DropRarity[] bossValues() {
        return BOSS_LIST;
    }

    public static DropRarity fromStandardIndex(int idx) {
        return STANDARD_LIST[Math.max(0, Math.min(STANDARD_LIST.length - 1, idx))];
    }

    public static DropRarity fromBossLevel(int levelIndex) {
        return BOSS_LIST[Math.max(0, Math.min(BOSS_LIST.length - 1, levelIndex))];
    }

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
