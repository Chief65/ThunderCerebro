package com.thunderstudios.halloweencore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ColorUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("(?:&#|<#)([A-Fa-f0-9]{6})>?");
    private static final DecimalFormat INT_FMT = new DecimalFormat("#,###", DecimalFormatSymbols.getInstance(Locale.US));

    private ColorUtil() {}

    public static String color(String input) {
        if (input == null || input.isEmpty()) return "";
        Matcher matcher = HEX_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement.toString()));
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public static List<String> colorList(List<String> lines) {
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(color(line));
        }
        return out;
    }

    public static Component component(String input) {
        String colored = color(input);
        if (colored.isEmpty()) return Component.empty();
        return LegacyComponentSerializer.legacySection().deserialize(colored);
    }

    public static String formatNum(long n) {
        return INT_FMT.format(n);
    }

    public static String formatMoney(double d) {
        return INT_FMT.format(Math.round(d));
    }

    public static String progressBar(double current, double max, int segments) {
        double ratio = max <= 0 ? 1.0 : Math.max(0.0, Math.min(1.0, current / max));
        int filled = (int) Math.round(ratio * segments);
        StringBuilder sb = new StringBuilder("&8[");
        for (int i = 0; i < segments; i++) {
            if (i < filled) {
                sb.append("&6■");
            } else {
                sb.append("&7□");
            }
        }
        sb.append("&8] &e").append((int) Math.floor(ratio * 100.0)).append("%");
        return color(sb.toString());
    }

    /**
     * Cuenta los caracteres visibles de un texto ya coloreado con códigos '§'.
     */
    public static int countVisibleChars(String colored) {
        if (colored == null || colored.isEmpty()) return 0;
        int count = 0;
        int len = colored.length();
        for (int i = 0; i < len; i++) {
            char c = colored.charAt(i);
            if (c == '§' && i + 1 < len) {
                i++; // Saltar el código de color/formato
                continue;
            }
            count++;
        }
        return count;
    }

    /**
     * Devuelve una subcadena con hasta {@code visibleChars} caracteres visibles,
     * preservando intactos todos los códigos de color '§' y hexadecimales '§x§R§R§G§G§B§B'.
     */
    public static String typewriterSlice(String colored, int visibleChars) {
        if (colored == null || colored.isEmpty() || visibleChars <= 0) return "";
        StringBuilder out = new StringBuilder(colored.length());
        int count = 0;
        int len = colored.length();
        for (int i = 0; i < len; i++) {
            char c = colored.charAt(i);
            if (c == '§' && i + 1 < len) {
                out.append(c).append(colored.charAt(i + 1));
                i++;
                continue;
            }
            if (count >= visibleChars) {
                break;
            }
            out.append(c);
            count++;
        }
        return out.toString();
    }

    public record HoloStyle(String text, float scale, int backgroundAlpha, boolean shadow) {}

    /**
     * Parsea etiquetas estilo ThunderMC (!scale:1.5, !fondo, !fondo:160, !sombra, !nosombra)
     * en una lista de líneas de holograma, devolviendo el texto limpio y los atributos resultantes.
     */
    public static HoloStyle parseHoloTags(List<String> lines, float defaultScale, int defaultAlpha, boolean defaultShadow) {
        float scale = defaultScale;
        int alpha = Math.max(0, Math.min(255, defaultAlpha));
        boolean shadow = defaultShadow;
        List<String> cleaned = new ArrayList<>(lines.size());

        for (String raw : lines) {
            if (raw == null) {
                cleaned.add("");
                continue;
            }
            String line = raw;
            java.util.regex.Matcher sm = java.util.regex.Pattern.compile("(?i)!scale:([0-9]+(?:\\.[0-9]+)?)").matcher(line);
            if (sm.find()) {
                try {
                    scale = Math.max(0.1f, Float.parseFloat(sm.group(1)));
                } catch (NumberFormatException ignored) {}
                line = sm.replaceAll("");
            }
            java.util.regex.Matcher fm = java.util.regex.Pattern.compile("(?i)!fondo:([0-9]+)").matcher(line);
            if (fm.find()) {
                try {
                    alpha = Math.max(0, Math.min(255, Integer.parseInt(fm.group(1))));
                } catch (NumberFormatException ignored) {}
                line = fm.replaceAll("");
            } else if (line.toLowerCase(java.util.Locale.ROOT).contains("!fondo")) {
                alpha = 160;
                line = line.replaceAll("(?i)!fondo", "");
            }
            if (line.toLowerCase(java.util.Locale.ROOT).contains("!nosombra")) {
                shadow = false;
                line = line.replaceAll("(?i)!nosombra", "");
            } else if (line.toLowerCase(java.util.Locale.ROOT).contains("!sombra")) {
                shadow = true;
                line = line.replaceAll("(?i)!sombra", "");
            }
            cleaned.add(line.trim());
        }
        return new HoloStyle(String.join("\n", cleaned), scale, alpha, shadow);
    }
}
