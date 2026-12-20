package com.thundermc.levels.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.OfflinePlayer;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private static final ThreadLocal<DecimalFormat> COMPACT_FMT = ThreadLocal.withInitial(() -> {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        return new DecimalFormat("0.##", sym);
    });

    // Cached Floodgate API handles + per-UUID lookup cache
    private static volatile boolean floodgateChecked = false;
    private static volatile Method floodgateGetInstance;
    private static volatile Method floodgateIsPlayer;
    private static final Map<UUID, Boolean> BEDROCK_CACHE = new ConcurrentHashMap<>();

    private TextUtil() {}

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input);
    }

    public static Component legacyNoItalic(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component mm(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return MM.deserialize(input);
    }

    public static boolean isBedrockPlayer(OfflinePlayer player) {
        if (player == null) return false;
        return isBedrockPlayer(player.getUniqueId(), player.getName());
    }

    public static boolean isBedrockPlayer(UUID uuid, String name) {
        if (uuid == null) return false;
        Boolean cached = BEDROCK_CACHE.get(uuid);
        if (cached != null) return cached;

        boolean bedrock = false;
        if (!floodgateChecked) {
            floodgateChecked = true;
            try {
                Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                floodgateGetInstance = apiClass.getMethod("getInstance");
                floodgateIsPlayer = apiClass.getMethod("isFloodgatePlayer", UUID.class);
            } catch (Throwable ignored) {
                floodgateGetInstance = null;
                floodgateIsPlayer = null;
            }
        }
        if (floodgateGetInstance != null && floodgateIsPlayer != null) {
            try {
                Object api = floodgateGetInstance.invoke(null);
                if (api != null) {
                    Object res = floodgateIsPlayer.invoke(api, uuid);
                    if (res instanceof Boolean b && b) {
                        bedrock = true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (!bedrock && name != null && name.startsWith(".")) {
            bedrock = true;
        }
        if (BEDROCK_CACHE.size() > 4096) {
            BEDROCK_CACHE.clear();
        }
        BEDROCK_CACHE.put(uuid, bedrock);
        return bedrock;
    }

    public static void clearBedrockCache(UUID uuid) {
        if (uuid != null) BEDROCK_CACHE.remove(uuid);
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
        return scoreboardBar(ratio, false);
    }

    public static String scoreboardBar(double ratio, boolean isBedrock) {
        return scoreboardBar(ratio, 0, 0, "#FEEB00", isBedrock);
    }

    public static String scoreboardBar(double ratio, long currentXp, long reqXp, String flatHex, boolean isBedrock) {
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        int length = 20;
        int filled = (int) Math.round(ratio * length);
        final String seg = "|";

        String fillCol = "&a";
        String emptyCol = "&7";
        String bar = "&8["
                + (filled > 0 ? fillCol + seg.repeat(filled) : "")
                + (length - filled > 0 ? emptyCol + seg.repeat(length - filled) : "")
                + "&8]";
        return "<shadow:#000000:1>" + bar + "</shadow>";
    }

    public static String toRoman(int number) {
        if (number <= 0) return String.valueOf(number);
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] numerals = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int n = number;
        for (int i = 0; i < values.length; i++) {
            while (n >= values[i]) {
                sb.append(numerals[i]);
                n -= values[i];
            }
        }
        return sb.toString();
    }

    public static String formatCompact(long value) {
        if (value < 1_000L) return String.valueOf(value);
        final String[] suffixes = {"k", "M", "B", "T"};
        double num = value;
        int idx = -1;
        while (num >= 1000.0 && idx < suffixes.length - 1) {
            num /= 1000.0;
            idx++;
        }
        return COMPACT_FMT.get().format(num) + suffixes[idx];
    }
}
