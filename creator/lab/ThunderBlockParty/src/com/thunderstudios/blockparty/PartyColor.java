package com.thunderstudios.blockparty;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;

public enum PartyColor {
    ROJO("ROJO", Material.RED_CONCRETE, NamedTextColor.RED, Color.fromRGB(230, 40, 40), "§c§lROJO"),
    AZUL("AZUL", Material.LIGHT_BLUE_CONCRETE, NamedTextColor.AQUA, Color.fromRGB(40, 170, 255), "§b§lAZUL"),
    VERDE("VERDE", Material.LIME_CONCRETE, NamedTextColor.GREEN, Color.fromRGB(70, 235, 70), "§a§lVERDE"),
    AMARILLO("AMARILLO", Material.YELLOW_CONCRETE, NamedTextColor.YELLOW, Color.fromRGB(255, 225, 40), "§e§lAMARILLO"),
    MAGENTA("ROSA", Material.MAGENTA_CONCRETE, NamedTextColor.LIGHT_PURPLE, Color.fromRGB(235, 70, 220), "§d§lROSA"),
    NARANJA("NARANJA", Material.ORANGE_CONCRETE, NamedTextColor.GOLD, Color.fromRGB(255, 145, 25), "§6§lNARANJA");

    private final String displayName;
    private final Material material;
    private final TextColor textColor;
    private final Color bukkitColor;
    private final String legacyFormatted;

    PartyColor(String displayName, Material material, TextColor textColor, Color bukkitColor, String legacyFormatted) {
        this.displayName = displayName;
        this.material = material;
        this.textColor = textColor;
        this.bukkitColor = bukkitColor;
        this.legacyFormatted = legacyFormatted;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getMaterial() {
        return material;
    }

    public TextColor getTextColor() {
        return textColor;
    }

    public Color getBukkitColor() {
        return bukkitColor;
    }

    public String getLegacyFormatted() {
        return legacyFormatted;
    }
}
