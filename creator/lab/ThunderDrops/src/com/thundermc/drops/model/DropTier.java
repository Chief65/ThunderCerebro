package com.thundermc.drops.model;

/**
 * Los 6 tipos de Lootbox acumulables en la Bóveda (2 páginas de 3 tarjetas grandes 3x3):
 * - Página 1: SUPER | RARA | EPICA
 * - Página 2: MITICA | DIVINA | JEFES (3 niveles de mejora)
 */
public enum DropTier {
    SUPER("super", "Lootbox Super", "&#3CDB10", DropRarity.SUPER, 4, 1, 0),
    RARA("rara", "Lootbox Rara", "&#1DC8FF", DropRarity.RARA, 4, 1, 1),
    EPICA("epica", "Lootbox Épica", "&#732AE2", DropRarity.EPICA, 4, 1, 2),
    MITICA("mitica", "Lootbox Mítica", "&#D02626", DropRarity.MITICA, 4, 2, 0),
    DIVINA("divina", "Lootbox Divina", "&#EFFF00", DropRarity.DIVINA, 4, 2, 1),
    JEFES("jefes", "Lootbox de Jefes", "&#FF6A1A", DropRarity.BOSS_1, 3, 2, 2);

    private static final DropTier[] PAGE_1 = {SUPER, RARA, EPICA};
    private static final DropTier[] PAGE_2 = {MITICA, DIVINA, JEFES};

    private final String id;
    private final String displayName;
    private final String color;
    private final DropRarity baseRarity;
    private final int totalTaps;
    private final int vaultPage;
    private final int pageSlotIndex;

    DropTier(String id, String displayName, String color, DropRarity baseRarity,
             int totalTaps, int vaultPage, int pageSlotIndex) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.baseRarity = baseRarity;
        this.totalTaps = totalTaps;
        this.vaultPage = vaultPage;
        this.pageSlotIndex = pageSlotIndex;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getColor() { return color; }
    public DropRarity getBaseRarity() { return baseRarity; }
    public DropRarity getMinRarity() { return baseRarity; }
    public int getTotalTaps() { return totalTaps; }
    public int getVaultPage() { return vaultPage; }
    public int getPageSlotIndex() { return pageSlotIndex; }
    public boolean isBoss() { return this == JEFES; }

    public String getBigIaId() { return baseRarity.getBigIaOrbId(); }
    public String getSmallIaId() { return baseRarity.getIaChestId(); }
    public String getTotemIaId() { return baseRarity.getTotemIaId(); }

    public static DropTier[] forPage(int page) {
        return page == 2 ? PAGE_2 : PAGE_1;
    }

    public static DropTier fromRarity(DropRarity rarity) {
        if (rarity == null) return SUPER;
        return switch (rarity) {
            case SUPER -> SUPER;
            case RARA -> RARA;
            case EPICA -> EPICA;
            case MITICA -> MITICA;
            case DIVINA -> DIVINA;
            case BOSS_1, BOSS_2, BOSS_3 -> JEFES;
        };
    }

    public static DropTier fromId(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase()) {
            case "standard", "estandar", "normal", "super" -> SUPER;
            case "rara", "raro", "rare" -> RARA;
            case "epic", "epico", "epica", "épica", "epic_plus", "epico+" -> EPICA;
            case "mitica", "mítica", "mitico", "mythic" -> MITICA;
            case "divine", "divino", "divina" -> DIVINA;
            case "jefes", "jefe", "boss", "bosses", "boss_1", "boss_2", "boss_3" -> JEFES;
            default -> null;
        };
    }
}
