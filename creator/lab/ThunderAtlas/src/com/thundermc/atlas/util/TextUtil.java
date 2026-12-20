package com.thundermc.atlas.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Color;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('§')
            .hexColors()
            .build();

    private TextUtil() {}

    public static String color(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            matcher.appendReplacement(sb, rep.toString());
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public static Component component(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        return LEGACY.deserialize(color(text));
    }

    /**
     * Corta una cadena ya coloreada (§) mostrando exactamente 'visibleChars' caracteres visibles
     * sin romper secuencias de color §x§R§R§G§G§B§B ni §c.
     */
    public static String typewriterSlice(String colored, int visibleChars) {
        if (colored == null || colored.isEmpty() || visibleChars <= 0) return "";
        StringBuilder out = new StringBuilder();
        int shown = 0;
        int i = 0;
        int len = colored.length();
        while (i < len && shown < visibleChars) {
            char c = colored.charAt(i);
            if (c == '§' && i + 1 < len) {
                out.append(c).append(colored.charAt(i + 1));
                i += 2;
                continue;
            }
            out.append(c);
            shown++;
            i++;
        }
        return out.toString();
    }

    public static int visibleLength(String colored) {
        if (colored == null) return 0;
        int count = 0;
        for (int i = 0; i < colored.length(); i++) {
            if (colored.charAt(i) == '§' && i + 1 < colored.length()) {
                i++;
                continue;
            }
            count++;
        }
        return count;
    }

    public static Component centerGuiTitle(String bgGlyph, String text) {
        int textWidth = estimateMcTextWidth(text);
        int targetStartX = Math.max(8, 88 - (textWidth / 2));
        int backShift = Math.max(0, 176 - targetStartX);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(Component.text(text, NamedTextColor.DARK_GRAY));
    }

    public static String negSpace(int pixels) {
        StringBuilder sb = new StringBuilder();
        int[] vals = {64, 32, 16, 8, 4, 2, 1};
        char[] glyphs = {'\uED26', '\uED25', '\uED24', '\uED23', '\uED22', '\uED21', '\uED20'};
        int rem = pixels;
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(glyphs[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    public static int estimateMcTextWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case 'i', 'l', '!', '|', '.', ',', ':', ';', '\'' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
        }
        return w;
    }

    public static Color parseRgb(String csv, Color fallback) {
        if (csv == null || csv.isEmpty()) return fallback;
        String[] parts = csv.split(",");
        if (parts.length != 3) return fallback;
        try {
            int r = Math.max(0, Math.min(255, Integer.parseInt(parts[0].trim())));
            int g = Math.max(0, Math.min(255, Integer.parseInt(parts[1].trim())));
            int b = Math.max(0, Math.min(255, Integer.parseInt(parts[2].trim())));
            return Color.fromRGB(r, g, b);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
