package com.thundermc.drops.model;

public enum DropTier {
    STANDARD("standard", "ThunderDrop Estándar", "&#3CDB10", DropRarity.SUPER, "thunder_drops:big_drop_super", "thunder_drops:drop_super"),
    EPIC_PLUS("epic", "ThunderDrop Épico+", "&#732AE2", DropRarity.EPICA, "thunder_drops:big_drop_epica", "thunder_drops:drop_epica"),
    DIVINE("divine", "ThunderDrop Divino", "&#EFFF00", DropRarity.DIVINA, "thunder_drops:big_drop_divina", "thunder_drops:drop_divina");

    private final String id;
    private final String displayName;
    private final String color;
    private final DropRarity minRarity;
    private final String bigIaId;
    private final String smallIaId;

    DropTier(String id, String displayName, String color, DropRarity minRarity, String bigIaId, String smallIaId) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.minRarity = minRarity;
        this.bigIaId = bigIaId;
        this.smallIaId = smallIaId;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getColor() { return color; }
    public DropRarity getMinRarity() { return minRarity; }
    public String getBigIaId() { return bigIaId; }
    public String getSmallIaId() { return smallIaId; }

    public static DropTier fromId(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase()) {
            case "standard", "estandar", "normal", "super" -> STANDARD;
            case "epic", "epico", "epica", "epic_plus", "epico+" -> EPIC_PLUS;
            case "divine", "divino", "divina" -> DIVINE;
            default -> null;
        };
    }
}
