package com.thundermc.spawncore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class SmallCapsUtil {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    // Font custom canónica de ThunderMC (Unicode Small Caps)
    private static final String NORMAL_CHARS = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL_CAPS   = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private SmallCapsUtil() {}

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input);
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
     * Calcula el ancho visual exacto en píxeles (Minecraft 1.21.11 default font)
     * del texto convertido a Small Caps, descontando el 1px de avance final sin tinta.
     */
    public static int measureSmallCapsVisualWidthPx(String displayName) {
        String sc = toSmallCaps(displayName);
        if (sc.isEmpty()) return 4;
        int total = 0;
        for (int i = 0; i < sc.length(); i++) {
            char c = sc.charAt(i);
            if (c == ' ' || c == 'ɪ' || c == 'i' || c == 'l' || c == '(' || c == ')' || c == '[' || c == ']') {
                total += 4;
            } else if (c == '!' || c == '.' || c == ',' || c == ':' || c == ';' || c == '|' || c == '\'') {
                total += 2;
            } else {
                total += 6;
            }
        }
        return Math.max(4, total - 1);
    }

    public static String slugify(String input) {
        if (input == null) return "punto";
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        String slug = normalized.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.isEmpty()) return "punto";
        return slug.length() > 28 ? slug.substring(0, 28) : slug;
    }

    /**
     * Genera un color hexadecimal vibrante y luminoso, maximizando la distancia cromática
     * respecto a los colores ya utilizados en otros puntos del Spawn.
     */
    public static String generateDistinctVibrantHex(Collection<String> existingHexes) {
        List<Float> existingHues = new ArrayList<>();
        if (existingHexes != null) {
            for (String h : existingHexes) {
                Float hue = hexToHue(h);
                if (hue != null) existingHues.add(hue);
            }
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        float bestHue = rng.nextFloat();
        float bestMinDist = -1f;

        // Evaluar 16 candidatos aleatorios y elegir el de mayor separación angular en rueda HSV
        for (int i = 0; i < 16; i++) {
            float candidate = rng.nextFloat();
            float minDist = 1.0f;
            for (float eh : existingHues) {
                float d = Math.abs(candidate - eh);
                d = Math.min(d, 1.0f - d);
                if (d < minDist) minDist = d;
            }
            if (minDist > bestMinDist) {
                bestMinDist = minDist;
                bestHue = candidate;
            }
        }

        float sat = 0.78f + rng.nextFloat() * 0.22f; // 0.78..1.00 (muy vivo)
        float val = 0.90f + rng.nextFloat() * 0.10f; // 0.90..1.00 (luminoso y legible)
        return hsvToHex(bestHue, sat, val);
    }

    public static String normalizeHex(String raw) {
        if (raw == null) return null;
        String clean = raw.trim().toUpperCase(Locale.ROOT);
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (!clean.matches("^[0-9A-F]{6}$")) return null;
        return clean;
    }

    /**
     * Normaliza una especificación de degradado: "RAINBOW" o lista de hex separados por ':' o ','.
     * Devuelve null si no es válida.
     */
    public static String normalizeGradientSpec(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        if (trimmed.equals("RAINBOW") || trimmed.equals("ARCOIRIS")) {
            return "RAINBOW";
        }
        String[] parts = trimmed.split("[:,]");
        if (parts.length < 2) return null;
        List<String> valid = new ArrayList<>(parts.length);
        for (String p : parts) {
            String h = normalizeHex(p);
            if (h == null) return null;
            valid.add(h);
        }
        return String.join(":", valid);
    }

    /**
     * Convierte texto + tag MiniMessage (ej. "st" o "b") en un degradado continuo MiniMessage
     * compatible nativamente con FancyHolograms (<gradient:#A:#B> o <rainbow>).
     */
    public static String toMiniMessageGradient(String content, String wrapTag, String gradientSpec) {
        if (content == null || content.isEmpty()) return "";
        String norm = normalizeGradientSpec(gradientSpec);
        String inner = (wrapTag != null && !wrapTag.isEmpty())
                ? "<" + wrapTag + ">" + content + "</" + wrapTag + ">"
                : content;
        if (norm == null) return inner;
        if ("RAINBOW".equals(norm)) {
            return "<rainbow>" + inner + "</rainbow>";
        }
        String[] stops = norm.split(":");
        StringBuilder tags = new StringBuilder();
        for (String s : stops) {
            tags.append(":#").append(s);
        }
        return "<gradient" + tags + ">" + inner + "</gradient>";
    }

    /**
     * Aplica un degradado carácter a carácter usando formato legacy hex (&#RRGGBB + formatCodes + char).
     */
    public static String applyHexGradient(String chars, String formatCodes, String gradientSpec) {
        if (chars == null || chars.isEmpty()) return "";
        String norm = normalizeGradientSpec(gradientSpec);
        if (norm == null) return formatCodes + chars;

        int len = chars.length();
        StringBuilder sb = new StringBuilder(len * 14);
        String fmt = formatCodes != null ? formatCodes : "";

        if ("RAINBOW".equals(norm)) {
            for (int i = 0; i < len; i++) {
                float t = len == 1 ? 0f : (float) i / (float) (len - 1);
                float hue = t * 0.85f;
                sb.append("&#").append(hsvToHex(hue, 0.95f, 1.0f)).append(fmt).append(chars.charAt(i));
            }
            return sb.toString();
        }

        String[] stops = norm.split(":");
        int[][] rgbStops = new int[stops.length][3];
        for (int i = 0; i < stops.length; i++) {
            rgbStops[i][0] = Integer.parseInt(stops[i].substring(0, 2), 16);
            rgbStops[i][1] = Integer.parseInt(stops[i].substring(2, 4), 16);
            rgbStops[i][2] = Integer.parseInt(stops[i].substring(4, 6), 16);
        }

        for (int i = 0; i < len; i++) {
            float t = len == 1 ? 0f : (float) i / (float) (len - 1);
            float scaled = t * (stops.length - 1);
            int idx = Math.min(stops.length - 2, (int) Math.floor(scaled));
            float localT = scaled - idx;
            int r = Math.round(rgbStops[idx][0] + (rgbStops[idx + 1][0] - rgbStops[idx][0]) * localT);
            int g = Math.round(rgbStops[idx][1] + (rgbStops[idx + 1][1] - rgbStops[idx][1]) * localT);
            int b = Math.round(rgbStops[idx][2] + (rgbStops[idx + 1][2] - rgbStops[idx][2]) * localT);
            String hex = String.format(Locale.ROOT, "%02X%02X%02X",
                    Math.max(0, Math.min(255, r)),
                    Math.max(0, Math.min(255, g)),
                    Math.max(0, Math.min(255, b)));
            sb.append("&#").append(hex).append(fmt).append(chars.charAt(i));
        }
        return sb.toString();
    }

    private static Float hexToHue(String hex) {
        String clean = normalizeHex(hex);
        if (clean == null) return null;
        int r = Integer.parseInt(clean.substring(0, 2), 16);
        int g = Integer.parseInt(clean.substring(2, 4), 16);
        int b = Integer.parseInt(clean.substring(4, 6), 16);
        float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
        return hsb[0];
    }

    private static String hsvToHex(float h, float s, float v) {
        int rgb = java.awt.Color.HSBtoRGB(h, s, v);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return String.format(Locale.ROOT, "%02X%02X%02X", r, g, b);
    }
}
