package com.thundermc.mounts.model;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

/**
 * Curva de progresion del corcel base: Niveles 1 a 30.
 * Las mejoras aumentan Velocidad, Vida (HP) y Salto, representadas visualmente por armaduras mejores.
 */
public enum MountTier {

    NOVATO(1, 5, "Novato", "&7Sin Armadura", "#B0B8C4", Material.SADDLE, false),
    EXPLORADOR(6, 11, "Explorador", "&6Armadura de Cuero", "#C67D3B", Material.LEATHER_HORSE_ARMOR, false),
    CABALLERO(12, 17, "Caballero", "&fArmadura de Hierro", "#E2E8F0", Material.IRON_HORSE_ARMOR, false),
    REAL(18, 23, "Real", "&eArmadura de Oro", "#FEEB00", Material.GOLDEN_HORSE_ARMOR, false),
    CAMPEON(24, 29, "Campeón", "&bArmadura de Diamante", "#38E4FF", Material.DIAMOND_HORSE_ARMOR, false),
    LEYENDA(30, 30, "Leyenda", "&#FEEB00&lDiamante Divino", "#FF6BFF", Material.DIAMOND_HORSE_ARMOR, true);

    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 30;

    private final int minLevel;
    private final int maxLevel;
    private final String title;
    private final String armorLabel;
    private final String hexColor;
    private final Material armorMaterial;
    private final boolean enchantedGlow;

    MountTier(int minLevel, int maxLevel, String title, String armorLabel, String hexColor, Material armorMaterial, boolean enchantedGlow) {
        this.minLevel = minLevel;
        this.maxLevel = maxLevel;
        this.title = title;
        this.armorLabel = armorLabel;
        this.hexColor = hexColor;
        this.armorMaterial = armorMaterial;
        this.enchantedGlow = enchantedGlow;
    }

    public int getMinLevel() { return minLevel; }
    public int getMaxLevel() { return maxLevel; }
    public String getTitle() { return title; }
    public String getArmorLabel() { return armorLabel; }
    public String getHexColor() { return hexColor; }
    public Material getArmorMaterial() { return armorMaterial; }
    public boolean isEnchantedGlow() { return enchantedGlow; }

    public ItemStack createArmorStack() {
        if (this == NOVATO) return null;
        ItemStack stack = new ItemStack(armorMaterial);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (meta instanceof LeatherArmorMeta leather) {
                leather.setColor(Color.fromRGB(165, 96, 46));
            }
            if (enchantedGlow) {
                meta.setEnchantmentGlintOverride(true);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static MountTier forLevel(int level) {
        int clamped = clampLevel(level);
        for (MountTier t : values()) {
            if (clamped >= t.minLevel && clamped <= t.maxLevel) return t;
        }
        return NOVATO;
    }

    public static int clampLevel(int level) {
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
    }

    /** Velocidad de movimiento del caballo: 0.21 (Nv.1) -> 0.36 (Nv.30) */
    public static double speedForLevel(int level) {
        int lvl = clampLevel(level);
        double ratio = (lvl - 1) / (double) (MAX_LEVEL - 1);
        return Math.round((0.21 + ratio * 0.15) * 1000.0) / 1000.0;
    }

    /** Vida maxima del caballo (HP): 20 (10 corazones, Nv.1) -> 60 (30 corazones, Nv.30) */
    public static double healthForLevel(int level) {
        int lvl = clampLevel(level);
        double ratio = (lvl - 1) / (double) (MAX_LEVEL - 1);
        return Math.round((20.0 + ratio * 40.0) * 2.0) / 2.0;
    }

    /** Fuerza de salto: 0.58 (Nv.1) -> 0.96 (Nv.30) */
    public static double jumpForLevel(int level) {
        int lvl = clampLevel(level);
        double ratio = (lvl - 1) / (double) (MAX_LEVEL - 1);
        return Math.round((0.58 + ratio * 0.38) * 1000.0) / 1000.0;
    }

    /** Coste de subir del nivel 'currentLevel' a 'currentLevel + 1' en monedas (Vault) */
    public static double upgradeCost(int currentLevel, double baseCost, double stepCost, double quadFactor) {
        int n = clampLevel(currentLevel);
        return Math.round((baseCost + (n - 1) * stepCost + (n - 1) * (n - 1) * quadFactor) / 50.0) * 50.0;
    }

    /** Velocidad legible en bloques/segundo aproximados para la UI */
    public static String formatBlocksPerSecond(double attrSpeed) {
        double bps = attrSpeed * 42.16;
        return String.format(java.util.Locale.US, "%.1f b/s", bps);
    }
}
