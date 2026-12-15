package com.thundermc.levels.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private TextUtil() {}

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        // Normalize &#RRGGBB to &x... or let LegacyComponentSerializer parse &#RRGGBB
        return LEGACY.deserialize(input);
    }

    public static Component mm(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return MM.deserialize(input);
    }

    public static String translateHex(String input) {
        if (input == null) return "";
        Matcher m = HEX_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String hex = m.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            m.appendReplacement(sb, rep.toString());
        }
        m.appendTail(sb);
        return sb.toString().replace('&', '§');
    }

    public static String progressBar(double ratio, int length) {
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        int filled = (int) Math.round(ratio * length);
        StringBuilder sb = new StringBuilder("&a");
        for (int i = 0; i < length; i++) {
            if (i == filled) sb.append("&8");
            sb.append("|");
        }
        return sb.toString();
    }

    public static String scoreboardBar(double ratio, int length, String colorStart, String colorEnd) {
        return scoreboardBar(ratio, false);
    }

    public static String scoreboardBar(double ratio, boolean isBedrock) {
        return scoreboardBar(ratio, 0, 0, "#FEEB00", isBedrock);
    }

    public static String scoreboardBar(double ratio, long currentXp, long reqXp, String flatHex, boolean isBedrock) {
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        int length = 10;
        int filled = (int) Math.round(ratio * length);
        final String seg = "|";

        String fillCol = isBedrock ? bedrockColorForHex(flatHex) : ("&" + normalizeHash(flatHex));
        String emptyCol = isBedrock ? "&8" : "&#5E6470";
        String bar = "&8["
                + (filled > 0 ? fillCol + seg.repeat(filled) : "")
                + (length - filled > 0 ? emptyCol + seg.repeat(length - filled) : "")
                + "&8]";
        return "<shadow:#000000:1>" + bar + "</shadow>";
    }

    private static String bedrockColorForHex(String hex) {
        if (hex == null) return "&e";
        return switch (hex.toUpperCase()) {
            case "#DE8D42" -> "&6";
            case "#BECADA" -> "&f";
            case "#FED814" -> "&e";
            case "#34B0F3" -> "&b";
            case "#B86BB8" -> "&d";
            default -> "&e";
        };
    }

    public static String toRoman(int number) {
        if (number <= 0) return String.valueOf(number);
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] numerals = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int n = number;
        for (int i = 0; i < values.length; i++) {
            while (n >= values[i]) {
                sb.append(numerals[i]);
                n -= values[i];
            }
        }
        return sb.toString();
    }

    public static String formatCompact(long value) {
        if (value < 1_000L) return String.valueOf(value);
        final String[] suffixes = {"k", "M", "B", "T"};
        double num = value;
        int idx = -1;
        while (num >= 1000.0 && idx < suffixes.length - 1) {
            num /= 1000.0;
            idx++;
        }
        java.text.DecimalFormat df = new java.text.DecimalFormat("0.##");
        return df.format(num).replace(',', '.') + suffixes[idx];
    }

    private static String normalizeHash(String hex) {
        if (hex == null || hex.isEmpty()) return "#FFFFFF";
        return hex.startsWith("#") ? hex : "#" + hex;
    }

    private static String interpolateHex(String startHex, String endHex, double t) {
        try {
            int s = Integer.parseInt(startHex.substring(1), 16);
            int e = Integer.parseInt(endHex.substring(1), 16);
            int r = (int) Math.round(((s >> 16) & 0xFF) * (1.0 - t) + ((e >> 16) & 0xFF) * t);
            int g = (int) Math.round(((s >> 8) & 0xFF) * (1.0 - t) + ((e >> 8) & 0xFF) * t);
            int b = (int) Math.round((s & 0xFF) * (1.0 - t) + (e & 0xFF) * t);
            return String.format("#%02X%02X%02X",
                    Math.max(0, Math.min(255, r)),
                    Math.max(0, Math.min(255, g)),
                    Math.max(0, Math.min(255, b)));
        } catch (Exception ignored) {
            return endHex;
        }
    }
}
