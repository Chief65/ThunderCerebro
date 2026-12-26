package com.thunderstudios.tutorial.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.UUID;

public final class BedrockCompat {

    private static Boolean floodgatePresent;
    private static Object floodgateApi;
    private static Method isFloodgatePlayerMethod;

    private BedrockCompat() {}

    public static boolean isBedrock(Player player) {
        if (player == null) return false;
        if (floodgatePresent == null) {
            try {
                if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
                    Class<?> apiCls = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                    floodgateApi = apiCls.getMethod("getInstance").invoke(null);
                    isFloodgatePlayerMethod = apiCls.getMethod("isFloodgatePlayer", UUID.class);
                    floodgatePresent = true;
                } else {
                    floodgatePresent = false;
                }
            } catch (Throwable ignored) {
                floodgatePresent = false;
            }
        }
        if (Boolean.TRUE.equals(floodgatePresent) && floodgateApi != null && isFloodgatePlayerMethod != null) {
            try {
                return (boolean) isFloodgatePlayerMethod.invoke(floodgateApi, player.getUniqueId());
            } catch (Throwable ignored) {
            }
        }
        return player.getName().startsWith(".");
    }
}
