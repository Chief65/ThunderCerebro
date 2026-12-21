package com.thundermc.atlas.util;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Cabeceras de Fila 0 estilo Lootbox: píldora teñida con el color de la categoría + texto BLANCO en negrita
 * con sombra 1px del tono profundo de la categoría.
 *
 * Recursos (pack thunder_menu):
 *  - thunder_menu:row4  -> ascii h7 ascent -10 + espacios E0xx/E1xx + píldora U+E200 (52x15, h15, ascent -5)
 *  - thunder_menu:row4s -> ascii h7 ascent -11 (sombra desplazada 1px abajo)
 * La píldora es un bitmap en escala de grises: el color del componente lo multiplica (tinte dinámico).
 */
public final class TitlePills {

    private static final Key ROW = Key.key("thunder_menu", "row4");
    private static final Key ROW_SHADOW = Key.key("thunder_menu", "row4s");
    private static final String PILL = "\uE200";
    private static final int PILL_HALF = 25;   // píldora x = centro - 25 -> 52px (8..59 / 62..113 / 116..167)
    private static final int PILL_ADVANCE = 53;
    private static final int MAX_BOLD_VISUAL = 48;
    private static final int MAX_REGULAR_VISUAL = 50;

    private TitlePills() {}

    /** Añade píldoras + etiquetas al builder. Devuelve la nueva posición X del cursor. */
    public static int append(TextComponent.Builder b, int curX, int[] centers, String[] labels, TextColor[] colors) {
        for (int i = 0; i < centers.length && i < labels.length; i++) {
            String raw = labels[i];
            if (raw == null || raw.isBlank()) continue;
            String lbl = toAsciiUpper(raw);
            TextColor base = pillColor(colors != null && i < colors.length ? colors[i] : null);
            TextColor shadow = scale(base, 0.32);

            int pillX = centers[i] - PILL_HALF;
            curX = shift(b, curX, pillX);
            b.append(Component.text(PILL, base).font(ROW).decoration(TextDecoration.BOLD, false));
            curX = pillX + PILL_ADVANCE;

            boolean bold = advance(lbl, true) - 1 <= MAX_BOLD_VISUAL;
            if (!bold) {
                while (lbl.length() > 1 && advance(lbl, false) - 1 > MAX_REGULAR_VISUAL) {
                    lbl = lbl.substring(0, lbl.length() - 1).stripTrailing();
                }
            }
            int adv = advance(lbl, bold);
            int textX = centers[i] - ((adv - 1) / 2);

            curX = shift(b, curX, textX + 1);
            b.append(Component.text(lbl, shadow).font(ROW_SHADOW).decoration(TextDecoration.BOLD, bold));
            curX = textX + 1 + adv;

            curX = shift(b, curX, textX);
            b.append(Component.text(lbl, NamedTextColor.WHITE).font(ROW).decoration(TextDecoration.BOLD, bold));
            curX = textX + adv;
        }
        return curX;
    }

    public static TextColor hex(String hex, TextColor fallback) {
        if (hex == null) return fallback;
        String h = hex.trim();
        if (!h.startsWith("#")) h = "#" + h;
        TextColor c = TextColor.fromHexString(h);
        return c != null ? c : fallback;
    }

    /** Normaliza el color para que el texto blanco tenga contraste (estilo cabeceras Lootbox). */
    private static TextColor pillColor(TextColor in) {
        if (in == null) in = TextColor.color(0x5A6472);
        float[] hsv = java.awt.Color.RGBtoHSB(in.red(), in.green(), in.blue(), null);
        float h = hsv[0] * 360f, s = hsv[1], v = hsv[2];
        if (s < 0.25f) {
            v = Math.min(v, 0.58f);
        } else {
            if (h > 42f && h < 70f) h = 40f; // amarillos -> ámbar dorado (como DIVINA)
            s = Math.max(s, 0.82f);
            v = Math.min(v, 0.90f);
        }
        int rgb = java.awt.Color.HSBtoRGB(h / 360f, s, v);
        return TextColor.color(rgb & 0xFFFFFF);
    }

    private static TextColor scale(TextColor c, double f) {
        return TextColor.color((int) (c.red() * f), (int) (c.green() * f), (int) (c.blue() * f));
    }

    private static int shift(TextComponent.Builder b, int curX, int targetX) {
        int delta = targetX - curX;
        if (delta != 0) b.append(Component.text(spaces(delta)).font(ROW).decoration(TextDecoration.BOLD, false));
        return targetX;
    }

    private static String spaces(int delta) {
        boolean neg = delta < 0;
        int rem = Math.abs(delta);
        int[] vals = {128, 64, 32, 16, 8, 4, 2, 1};
        char[] pos = {'\uE080', '\uE040', '\uE020', '\uE010', '\uE008', '\uE004', '\uE002', '\uE001'};
        char[] negc = {'\uE180', '\uE140', '\uE120', '\uE110', '\uE108', '\uE104', '\uE102', '\uE101'};
        char[] t = neg ? negc : pos;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(t[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    private static int advance(String s, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int a = switch (ch) {
                case ' ' -> 3;
                case 'I', 't', '[', ']' -> 4;
                case 'l', '\'' -> 3;
                case 'i', '!', '.', ',', ':', ';', '|' -> 2;
                default -> 5;
            };
            w += bold ? a + 1 : a;
        }
        return w;
    }

    private static String toAsciiUpper(String in) {
        String n = Normalizer.normalize(in, Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return n.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "").toUpperCase(Locale.ROOT);
    }
}
