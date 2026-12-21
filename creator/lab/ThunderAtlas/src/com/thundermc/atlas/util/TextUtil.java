package com.thundermc.atlas.util;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Color;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Key ROW0_FONT = Key.key("thunder_menu", "row4");
    private static final int BG_GLYPH_ADVANCE = 170;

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
        return centerGuiTitle(bgGlyph, text, NamedTextColor.BLACK, true);
    }

    public static Component centerGuiTitle(String bgGlyph, String text, NamedTextColor titleColor, boolean bold) {
        int textAdvance = estimateMcTextWidth(text, bold);
        int visualW = Math.max(0, textAdvance - 1);
        int targetStartX = Math.max(8, 88 - (visualW / 2));
        int backShift = Math.max(0, BG_GLYPH_ADVANCE - targetStartX);
        Component titleComp = bold
                ? Component.text(text, titleColor != null ? titleColor : NamedTextColor.BLACK, TextDecoration.BOLD)
                : Component.text(text, titleColor != null ? titleColor : NamedTextColor.BLACK);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(titleComp);
    }

    /**
     * Construye el encabezado superior en &0&l (centrado) + etiquetas en fuente real de Minecraft
     * (thunder_menu:row4, height=7, ascent=-10 -> centradas en Fila 0, color &8 sin negrita).
     */
    public static Component buildRow0LabelsTitle(String bgGlyph, String topTitle, int[] centers, String[] rawLabels) {
        int topAdvance = estimateMcTextWidth(topTitle, true);
        int topVisual = Math.max(0, topAdvance - 1);
        int topStartX = Math.max(8, 88 - (topVisual / 2));
        int backShift = Math.max(0, BG_GLYPH_ADVANCE - topStartX);

        TextComponent.Builder builder = Component.text()
                .append(Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE))
                .append(Component.text(topTitle, NamedTextColor.BLACK, TextDecoration.BOLD));

        int curX = topStartX + topAdvance;

        for (int i = 0; i < centers.length && i < rawLabels.length; i++) {
            String raw = rawLabels[i];
            if (raw == null || raw.isBlank()) continue;
            String lbl = toAsciiRow0(raw);
            int advW = estimateRow0Advance(lbl);
            int visualW = Math.max(0, advW - 1);
            int targetX = centers[i] - (visualW / 2);
            int delta = targetX - curX;
            if (delta != 0) {
                builder.append(Component.text(row0Shift(delta)).font(ROW0_FONT));
            }
            builder.append(Component.text(lbl, NamedTextColor.DARK_GRAY).font(ROW0_FONT));
            curX = targetX + advW;
        }

        return builder.build();
    }

    /**
     * Encabezado superior + cabeceras de Fila 0 estilo Lootbox (píldora teñida + texto blanco en negrita).
     */
    public static Component buildRow0PillTitle(String bgGlyph, String topTitle, int[] centers,
                                               String[] rawLabels, String[] hexColors) {
        int topAdvance = estimateMcTextWidth(topTitle, true);
        int topVisual = Math.max(0, topAdvance - 1);
        int topStartX = Math.max(8, 88 - (topVisual / 2));
        int backShift = Math.max(0, BG_GLYPH_ADVANCE - topStartX);

        TextComponent.Builder builder = Component.text()
                .append(Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE))
                .append(Component.text(topTitle, NamedTextColor.BLACK, TextDecoration.BOLD));

        int curX = topStartX + topAdvance;
        net.kyori.adventure.text.format.TextColor[] colors = new net.kyori.adventure.text.format.TextColor[rawLabels.length];
        for (int i = 0; i < rawLabels.length; i++) {
            colors[i] = TitlePills.hex(hexColors != null && i < hexColors.length ? hexColors[i] : null, null);
        }
        TitlePills.append(builder, curX, centers, rawLabels, colors);
        return builder.build();
    }

    private static String toAsciiRow0(String input) {
        String norm = Normalizer.normalize(input, Normalizer.Form.NFD);
        return DIACRITICS_PATTERN.matcher(norm).replaceAll("");
    }

    private static String row0Shift(int delta) {
        if (delta == 0) return "";
        boolean neg = delta < 0;
        int rem = Math.abs(delta);
        int[] vals = {128, 64, 32, 16, 8, 4, 2, 1};
        char[] posGlyphs = {'\uE080', '\uE040', '\uE020', '\uE010', '\uE008', '\uE004', '\uE002', '\uE001'};
        char[] negGlyphs = {'\uE180', '\uE140', '\uE120', '\uE110', '\uE108', '\uE104', '\uE102', '\uE101'};
        char[] table = neg ? negGlyphs : posGlyphs;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(table[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    private static int estimateRow0Advance(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case ' ' -> 3;
                case 'I', 't', '[', ']' -> 4;
                case 'l', '\'' -> 3;
                case 'i', '!', '.', ',', ':', ';', '|' -> 2;
                default -> 5;
            };
        }
        return w;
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
        return estimateMcTextWidth(s, false);
    }

    public static int estimateMcTextWidth(String s, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int base = switch (ch) {
                case 'i', 'í', 'l', '!', '|', '.', ',', ':', ';', '\'' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
            w += (bold && ch != ' ') ? (base + 1) : base;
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
