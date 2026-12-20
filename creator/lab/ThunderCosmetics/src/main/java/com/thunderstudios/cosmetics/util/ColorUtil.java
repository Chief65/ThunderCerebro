package com.thunderstudios.cosmetics.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ColorUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern MINI_TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern LEGACY_CODE_PATTERN = Pattern.compile("[&§][0-9a-fA-Fk-oK-OrRxX]");
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY_SECTION = LegacyComponentSerializer.legacySection();

    private ColorUtil() {}

    /**
     * Convierte codigos de color estandar (&a, &1, etc.) y hexadecimales (&#RRGGBB)
     * a codigos de formato nativos de Minecraft con §.
     */
    public static String colorize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        if (hasMiniMessageColorTag(text)) {
            try {
                Component comp = MINI_MESSAGE.deserialize(legacyToMiniMessage(text));
                return LEGACY_SECTION.serialize(comp);
            } catch (Exception ignored) {
            }
        }

        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder buffer = new StringBuilder(text.length() + 16);
        while (matcher.find()) {
            String hexCode = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hexCode.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(buffer, replacement.toString());
        }
        matcher.appendTail(buffer);

        return ChatColor.translateAlternateColorCodes('&', buffer.toString());
    }

    /**
     * Convierte texto a Componente Adventure respetando &, &#RRGGBB y MiniMessage (<gradient:>, <rainbow>).
     */
    public static Component parseComponent(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        if (hasMiniMessageColorTag(text)) {
            try {
                return MINI_MESSAGE.deserialize(legacyToMiniMessage(text));
            } catch (Exception ignored) {
            }
        }
        return LEGACY_SECTION.deserialize(colorize(text));
    }

    /**
     * Igual que parseComponent, pero desactiva la cursiva por defecto de nombres y lores de items.
     */
    public static Component parseItemComponent(String text) {
        return parseComponent(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static boolean hasMiniMessageColorTag(String text) {
        return text.contains("<gradient:") || text.contains("<rainbow>") || text.contains("<shadow:");
    }

    public static String legacyToMiniMessage(String text) {
        if (text == null || text.isEmpty()) return "";
        String out = HEX_PATTERN.matcher(text).replaceAll("<#$1>");
        StringBuilder sb = new StringBuilder(out.length() + 16);
        int len = out.length();
        for (int i = 0; i < len; i++) {
            char c = out.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < len) {
                String tag = switch (Character.toLowerCase(out.charAt(i + 1))) {
                    case '0' -> "<black>";
                    case '1' -> "<dark_blue>";
                    case '2' -> "<dark_green>";
                    case '3' -> "<dark_aqua>";
                    case '4' -> "<dark_red>";
                    case '5' -> "<dark_purple>";
                    case '6' -> "<gold>";
                    case '7' -> "<gray>";
                    case '8' -> "<dark_gray>";
                    case '9' -> "<blue>";
                    case 'a' -> "<green>";
                    case 'b' -> "<aqua>";
                    case 'c' -> "<red>";
                    case 'd' -> "<light_purple>";
                    case 'e' -> "<yellow>";
                    case 'f' -> "<white>";
                    case 'l' -> "<bold>";
                    case 'o' -> "<italic>";
                    case 'n' -> "<underlined>";
                    case 'm' -> "<strikethrough>";
                    case 'k' -> "<obfuscated>";
                    case 'r' -> "<reset>";
                    default -> null;
                };
                if (tag != null) {
                    sb.append(tag);
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public static String escapeMiniMessage(String text) {
        if (text == null || text.isEmpty()) return "";
        return MINI_MESSAGE.escapeTags(text);
    }

    public static String stripAll(String text) {
        if (text == null || text.isEmpty()) return "";
        String noHex = HEX_PATTERN.matcher(text).replaceAll("");
        String noMini = MINI_TAG_PATTERN.matcher(noHex).replaceAll("");
        String noLegacy = LEGACY_CODE_PATTERN.matcher(noMini).replaceAll("");
        return noLegacy.trim();
    }

    /**
     * Parsea un NamedTextColor a partir de un nombre estandar (red, yellow, gold, etc.).
     */
    public static NamedTextColor parseNamedColor(String name) {
        if (name == null) return NamedTextColor.WHITE;
        return switch (name.toLowerCase().trim().replace("_", "").replace("-", "")) {
            case "black", "negro" -> NamedTextColor.BLACK;
            case "darkblue", "azuloscuro" -> NamedTextColor.DARK_BLUE;
            case "darkgreen", "verdeoscuro" -> NamedTextColor.DARK_GREEN;
            case "darkaqua", "cianoscuro" -> NamedTextColor.DARK_AQUA;
            case "darkred", "rojooscuro" -> NamedTextColor.DARK_RED;
            case "darkpurple", "morado", "purple" -> NamedTextColor.DARK_PURPLE;
            case "gold", "dorado", "orange" -> NamedTextColor.GOLD;
            case "gray", "grey", "gris" -> NamedTextColor.GRAY;
            case "darkgray", "darkgrey", "grisoscuro" -> NamedTextColor.DARK_GRAY;
            case "blue", "azul" -> NamedTextColor.BLUE;
            case "green", "verde" -> NamedTextColor.GREEN;
            case "aqua", "celeste", "cyan" -> NamedTextColor.AQUA;
            case "red", "rojo" -> NamedTextColor.RED;
            case "lightpurple", "pink", "rosa", "magenta" -> NamedTextColor.LIGHT_PURPLE;
            case "yellow", "amarillo" -> NamedTextColor.YELLOW;
            case "white", "blanco" -> NamedTextColor.WHITE;
            default -> NamedTextColor.WHITE;
        };
    }
}
