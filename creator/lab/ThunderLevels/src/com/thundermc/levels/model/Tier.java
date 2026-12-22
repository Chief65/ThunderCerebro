package com.thundermc.levels.model;

import org.bukkit.Material;

import java.util.List;

public record Tier(
        String id,
        String name,
        int minLevel,
        int maxLevel,
        String colorStart,
        String colorEnd,
        String symbol,
        List<String> symbols,
        double ascensionCost,
        Material icon
) {
    /**
     * Devuelve el emblema correspondiente al nivel dentro de esta franja.
     * Si el tier define una lista 'symbols' (ej. 11 emblemas progresivos),
     * interpola proporcionalmente entre minLevel y maxLevel.
     */
    public String symbolForLevel(int level) {
        if (symbols == null || symbols.isEmpty()) {
            return symbol;
        }
        if (symbols.size() == 1 || maxLevel <= minLevel) {
            return symbols.get(0);
        }
        int clamped = Math.max(minLevel, Math.min(maxLevel, level));
        double ratio = (double) (clamped - minLevel) / (double) (maxLevel - minLevel);
        int idx = (int) Math.round(ratio * (symbols.size() - 1));
        idx = Math.max(0, Math.min(symbols.size() - 1, idx));
        return symbols.get(idx);
    }
    /**
     * Formato TAB: <#START>texto</#END>
     */
    public String formatTabGradient(String text) {
        return "<" + colorStart + ">" + text + "</" + colorEnd + ">";
    }

    public String flatHex() {
        String k = id == null ? "" : id.toLowerCase();
        return switch (k) {
            case "recluta" -> "#3CDB10";
            case "caballero" -> "#1DC8FF";
            case "paladin" -> "#9B5DE5";
            case "campeon" -> "#FF3B3B";
            case "supremo" -> "#FEEB00";
            case "bronce", "bronze" -> "#DE8D42";
            case "plata", "silver" -> "#BECADA";
            case "oro", "gold" -> "#FED814";
            case "diamante", "diamond" -> "#34B0F3";
            case "netherite" -> "#B86BB8";
            default -> colorStart != null && colorStart.startsWith("#") ? colorStart : "#FFFFFF";
        };
    }

    /**
     * Formato MiniMessage: <gradient:#START:#END>texto</gradient>
     */
    public String formatMiniMessage(String text) {
        return "<gradient:" + colorStart + ":" + colorEnd + ">" + text + "</gradient>";
    }

    /**
     * Formato Legacy Hex: &#STARTtexto
     */
    public String formatLegacy(String text) {
        return "&" + colorStart + text;
    }
}
