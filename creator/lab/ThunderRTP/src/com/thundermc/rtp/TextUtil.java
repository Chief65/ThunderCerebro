package com.thundermc.rtp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.UUID;

public final class TextUtil {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexCharacter('#')
            .extractUrls()
            .build();

    private static volatile boolean floodgateChecked = false;
    private static volatile Method floodgateApi;
    private static volatile Method floodgateIsPlayer;

    private TextUtil() {}

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input);
    }

    public static Component legacyNoItalic(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static boolean isBedrockPlayer(Player player) {
        if (player == null) return false;
        if (!floodgateChecked) {
            floodgateChecked = true;
            try {
                Class<?> cls = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                floodgateApi = cls.getMethod("getInstance");
                floodgateIsPlayer = cls.getMethod("isFloodgatePlayer", UUID.class);
            } catch (Throwable ignored) {
                floodgateApi = null;
                floodgateIsPlayer = null;
            }
        }
        if (floodgateApi != null && floodgateIsPlayer != null) {
            try {
                Object api = floodgateApi.invoke(null);
                if (api != null) {
                    return Boolean.TRUE.equals(floodgateIsPlayer.invoke(api, player.getUniqueId()));
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public static Component centerGuiTitle(String bgGlyph, String text) {
        int textWidth = estimateMcTextWidth(text);
        int targetStartX = Math.max(8, 88 - (textWidth / 2));
        int backShift = Math.max(0, 177 - targetStartX);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(Component.text(text, NamedTextColor.DARK_GRAY));
    }

    private static String negSpace(int pixels) {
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

    private static int estimateMcTextWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case 'i', 'í', 'l', '!', '|', '.', ',', ':', ';', '\'', '·' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
        }
        return w;
    }
}
