package com.thunderstudios.tutorial.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ColorUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private ColorUtil() {}

    public static String color(String input) {
        if (input == null || input.isEmpty()) return "";
        Matcher matcher = HEX_PATTERN.matcher(input);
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
        return sb.toString().replace('&', '§');
    }

    /**
     * Convierte texto con códigos § (incluyendo §x§R§R§G§G§B§B) a Adventure Component
     * sin requerir adventure-text-serializer-legacy en tiempo de compilación.
     */
    public static Component component(String legacyOrHex) {
        if (legacyOrHex == null || legacyOrHex.isEmpty()) return Component.empty();
        String s = color(legacyOrHex);
        TextComponent.Builder root = Component.text();
        Style.Builder style = Style.style();
        StringBuilder buf = new StringBuilder();

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                if (!buf.isEmpty()) {
                    root.append(Component.text(buf.toString(), style.build()));
                    buf.setLength(0);
                }
                char code = Character.toLowerCase(s.charAt(i + 1));
                if (code == 'x' && i + 13 < s.length()) {
                    StringBuilder hex = new StringBuilder("#");
                    boolean valid = true;
                    for (int j = 2; j <= 12; j += 2) {
                        if (s.charAt(i + j) != '§') {
                            valid = false;
                            break;
                        }
                        hex.append(s.charAt(i + j + 1));
                    }
                    if (valid) {
                        TextColor tc = TextColor.fromHexString(hex.toString());
                        style = Style.style();
                        if (tc != null) style.color(tc);
                        i += 13;
                        continue;
                    }
                }
                applyLegacyCode(style, code);
                if (code == 'r') style = Style.style();
                i++;
            } else {
                buf.append(c);
            }
        }
        if (!buf.isEmpty()) {
            root.append(Component.text(buf.toString(), style.build()));
        }
        return root.build();
    }

    private static void applyLegacyCode(Style.Builder style, char code) {
        switch (code) {
            case '0' -> resetColor(style, NamedTextColor.BLACK);
            case '1' -> resetColor(style, NamedTextColor.DARK_BLUE);
            case '2' -> resetColor(style, NamedTextColor.DARK_GREEN);
            case '3' -> resetColor(style, NamedTextColor.DARK_AQUA);
            case '4' -> resetColor(style, NamedTextColor.DARK_RED);
            case '5' -> resetColor(style, NamedTextColor.DARK_PURPLE);
            case '6' -> resetColor(style, NamedTextColor.GOLD);
            case '7' -> resetColor(style, NamedTextColor.GRAY);
            case '8' -> resetColor(style, NamedTextColor.DARK_GRAY);
            case '9' -> resetColor(style, NamedTextColor.BLUE);
            case 'a' -> resetColor(style, NamedTextColor.GREEN);
            case 'b' -> resetColor(style, NamedTextColor.AQUA);
            case 'c' -> resetColor(style, NamedTextColor.RED);
            case 'd' -> resetColor(style, NamedTextColor.LIGHT_PURPLE);
            case 'e' -> resetColor(style, NamedTextColor.YELLOW);
            case 'f' -> resetColor(style, NamedTextColor.WHITE);
            case 'l' -> style.decoration(TextDecoration.BOLD, true);
            case 'o' -> style.decoration(TextDecoration.ITALIC, true);
            case 'n' -> style.decoration(TextDecoration.UNDERLINED, true);
            case 'm' -> style.decoration(TextDecoration.STRIKETHROUGH, true);
            case 'k' -> style.decoration(TextDecoration.OBFUSCATED, true);
        }
    }

    private static void resetColor(Style.Builder style, NamedTextColor color) {
        style.color(color);
        for (TextDecoration dec : TextDecoration.values()) {
            style.decoration(dec, TextDecoration.State.NOT_SET);
        }
    }

    public static int countVisibleChars(String coloredText) {
        if (coloredText == null || coloredText.isEmpty()) return 0;
        int visible = 0;
        for (int i = 0; i < coloredText.length(); i++) {
            char c = coloredText.charAt(i);
            if (c == '§' && i + 1 < coloredText.length()) {
                i++;
                continue;
            }
            visible++;
        }
        return visible;
    }

    public static String typewriterSlice(String coloredText, int maxVisible) {
        if (coloredText == null || coloredText.isEmpty() || maxVisible <= 0) return "";
        StringBuilder out = new StringBuilder();
        int visible = 0;
        for (int i = 0; i < coloredText.length(); i++) {
            char c = coloredText.charAt(i);
            if (c == '§' && i + 1 < coloredText.length()) {
                out.append(c).append(coloredText.charAt(i + 1));
                i++;
                continue;
            }
            if (visible >= maxVisible) {
                break;
            }
            out.append(c);
            visible++;
        }
        return out.toString();
    }
}
