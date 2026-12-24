package com.thundermc.holo.util;

import de.oliver.fancyholograms.api.hologram.Hologram;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;

import java.text.Normalizer;
import java.util.Locale;

public final class HoloTextUtil {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private static final String NORMAL_CHARS = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL_CAPS   = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private HoloTextUtil() {}

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input);
    }

    public static String slugify(String input, String fallback) {
        if (input == null) return fallback;
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        String slug = normalized.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.isEmpty()) return fallback;
        return slug.length() > 32 ? slug.substring(0, 32) : slug;
    }

    public static String toSmallCaps(String input) {
        if (input == null || input.isEmpty()) return "";
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        String lower = normalized.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            int idx = NORMAL_CHARS.indexOf(c);
            sb.append(idx >= 0 ? SMALL_CAPS.charAt(idx) : c);
        }
        return sb.toString();
    }

    /**
     * Convierte un string de fondo ("TRANSPARENT", "DEFAULT", "#RRGGBB", "#AARRGGBB")
     * a un org.bukkit.Color compatible con FancyHolograms.
     */
    public static Color parseBackground(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("TRANSPARENT")) {
            return Hologram.TRANSPARENT;
        }
        if (raw.equalsIgnoreCase("DEFAULT")) {
            return null;
        }
        String clean = raw.trim().replace("#", "");
        try {
            if (clean.length() == 6) {
                int rgb = Integer.parseInt(clean, 16);
                return Color.fromARGB(0x66, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
            }
            if (clean.length() == 8) {
                long argb = Long.parseLong(clean, 16);
                return Color.fromARGB(
                        (int) ((argb >> 24) & 0xFF),
                        (int) ((argb >> 16) & 0xFF),
                        (int) ((argb >> 8) & 0xFF),
                        (int) (argb & 0xFF)
                );
            }
        } catch (NumberFormatException ignored) {
        }
        return Hologram.TRANSPARENT;
    }
}
