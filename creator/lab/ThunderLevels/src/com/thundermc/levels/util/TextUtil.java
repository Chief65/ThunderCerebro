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
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        int filled = (int) Math.round(ratio * length);
        String startTag = normalizeHash(colorStart);
        String endTag = normalizeHash(colorEnd);
        final String seg = "\u2501";

        if (filled <= 0) {
            return "<shadow:#000000:1>&8[&7" + seg.repeat(length) + "&8]</shadow>";
        }
        if (filled >= length) {
            return "<shadow:#000000:1>&8[<" + startTag + ">" + seg.repeat(length) + "</" + endTag + ">&8]</shadow>";
        }
        String midTag = interpolateHex(startTag, endTag, (double) filled / length);
        return "<shadow:#000000:1>&8[<" + startTag + ">" + seg.repeat(filled) + "</" + midTag + ">"
                + "&7" + seg.repeat(length - filled) + "&8]</shadow>";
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
