package com.thunderstudios.cosmetics.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ColorUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY_AMPERSAND = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer LEGACY_SECTION = LegacyComponentSerializer.legacySection();

    private ColorUtil() {}

    /**
     * Convierte códigos de color estándar (&a, &1, etc.) y hexadecimales (&#RRGGBB)
     * a códigos de formato nativos de Minecraft con §.
     */
    public static String colorize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        // Si contiene MiniMessage tags (<gradient: ...>, etc.), parsear con MiniMessage primero
        if (text.contains("<") && text.contains(">")) {
            try {
                Component comp = MINI_MESSAGE.deserialize(text);
                return LEGACY_SECTION.serialize(comp);
            } catch (Exception ignored) {
            }
        }

        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuffer buffer = new StringBuffer();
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
     * Convierte texto a Componente Adventure respetando MiniMessage o colores clásicos.
     */
    public static Component parseComponent(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        if (text.contains("<") && text.contains(">")) {
            try {
                return MINI_MESSAGE.deserialize(text);
            } catch (Exception ignored) {
            }
        }
        return LEGACY_SECTION.deserialize(colorize(text));
    }

    /**
     * Parsea un NamedTextColor a partir de un nombre estándar (red, yellow, gold, etc.).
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
