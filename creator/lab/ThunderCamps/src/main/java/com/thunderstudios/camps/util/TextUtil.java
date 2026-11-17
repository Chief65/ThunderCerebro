package com.thunderstudios.camps.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer AMPERSAND = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.legacySection();
    private static final Pattern HEX_PATTERN = Pattern.compile("(?:&#|<#)([A-Fa-f0-9]{6})>?");

    private TextUtil() {}

    public static Component fromLegacySection(String sectionText) {
        if (sectionText == null || sectionText.isEmpty()) {
            return Component.empty();
        }
        return SECTION.deserialize(sectionText);
    }

    public static String color(String input) {
        if (input == null || input.isEmpty()) return "";
        Matcher matcher = HEX_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement.toString()));
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public static int countVisibleChars(String colored) {
        if (colored == null || colored.isEmpty()) return 0;
        int count = 0;
        int len = colored.length();
        for (int i = 0; i < len; i++) {
            char c = colored.charAt(i);
            if (c == '§' && i + 1 < len) {
                i++;
                continue;
            }
            count++;
        }
        return count;
    }

    public static String typewriterSlice(String colored, int visibleChars) {
        if (colored == null || colored.isEmpty() || visibleChars <= 0) return "";
        StringBuilder out = new StringBuilder(colored.length());
        int count = 0;
        int len = colored.length();
        for (int i = 0; i < len; i++) {
            char c = colored.charAt(i);
            if (c == '§' && i + 1 < len) {
                out.append(c).append(colored.charAt(i + 1));
                i++;
                continue;
            }
            if (count >= visibleChars) {
                break;
            }
            out.append(c);
            count++;
        }
        return out.toString();
    }

    public static Component parseMiniSafe(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        try {
            return MINI_MESSAGE.deserialize(input);
        } catch (Throwable t) {
            return Component.empty();
        }
    }

    public static Component parse(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        if (input.contains("<") && input.contains(">")) {
            return MINI_MESSAGE.deserialize(input);
        }
        return AMPERSAND.deserialize(input);
    }

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        return AMPERSAND.deserialize(input);
    }
}
