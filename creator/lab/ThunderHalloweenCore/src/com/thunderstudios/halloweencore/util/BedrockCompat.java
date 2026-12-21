package com.thunderstudios.halloweencore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.UUID;

/**
 * Utilidades de compatibilidad total con jugadores de Minecraft Bedrock (Geyser / Floodgate).
 */
public final class BedrockCompat {

    private static boolean floodgateChecked = false;
    private static Object floodgateApi = null;
    private static Method isFloodgatePlayerMethod = null;

    private BedrockCompat() {}

    public static boolean isBedrock(Player player) {
        if (player == null) return false;
        initFloodgate();
        if (floodgateApi != null && isFloodgatePlayerMethod != null) {
            try {
                Object res = isFloodgatePlayerMethod.invoke(floodgateApi, player.getUniqueId());
                if (res instanceof Boolean b && b) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        if (player.getUniqueId().getMostSignificantBits() == 0L) {
            return true;
        }
        try {
            String brand = player.getClientBrandName();
            if (brand != null && brand.toLowerCase(java.util.Locale.ROOT).contains("geyser")) {
                return true;
            }
        } catch (Throwable ignored) {}
        return player.getName().startsWith(".");
    }

    private static void initFloodgate() {
        if (floodgateChecked) return;
        floodgateChecked = true;
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
                Class<?> apiCls = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                Method getInstance = apiCls.getMethod("getInstance");
                floodgateApi = getInstance.invoke(null);
                if (floodgateApi != null) {
                    isFloodgatePlayerMethod = apiCls.getMethod("isFloodgatePlayer", UUID.class);
                }
            }
        } catch (Throwable ignored) {
            floodgateApi = null;
            isFloodgatePlayerMethod = null;
        }
    }

    /**
     * Reemplaza emojis y glifos Unicode que en clientes Bedrock suelen renderizarse como cuadros vacíos.
     */
    public static String sanitize(String input) {
        if (input == null || input.isEmpty()) return "";
        return input
                .replace("🎃", "*")
                .replace("👻", "!")
                .replace("🍬", "*")
                .replace("⌛", "[T]")
                .replace("⏳", "[T]")
                .replace("⚔", "[!]")
                .replace("🔑", "[Llave]")
                .replace("🏆", "#1")
                .replace("🥈", "#2")
                .replace("🥉", "#3")
                .replace("🔒", "[X]")
                .replace("🎁", "[+]")
                .replace("💰", "$")
                .replace("✨", "*")
                .replace("⚡", "!")
                .replace("🔥", "*")
                .replace("💀", "X")
                .replace("🩸", "*")
                .replace("❤", "HP")
                .replace("✔", "OK")
                .replace("✖", "X")
                .replace("▶", ">")
                .replace("➜", "->")
                .replace("»", ">>")
                .replace("┃", "|")
                .replace("━", "-")
                .replace("█", "|")
                .replace("▌", "|")
                .replace("■", "#")
                .replace("□", "-")
                .replace("▪", "-")
                .replace("●", "-")
                .replace("★", "*")
                .replace("☆", "*");
    }

    public static String adaptFor(Player player, String input) {
        if (input == null) return "";
        return isBedrock(player) ? sanitize(input) : input;
    }

    public static Component componentFor(Player player, String input) {
        return ColorUtil.component(adaptFor(player, input));
    }

    public static void sendActionBar(Player player, String input) {
        if (player == null) return;
        player.sendActionBar(componentFor(player, input));
    }

    public static void sendMessage(Player player, String input) {
        if (player == null) return;
        player.sendMessage(ColorUtil.color(adaptFor(player, input)));
    }

    public static void sendTitle(Player player, String title, String subtitle, long fadeInMs, long stayMs, long fadeOutMs) {
        if (player == null) return;
        player.showTitle(Title.title(
                componentFor(player, title),
                componentFor(player, subtitle),
                Title.Times.times(
                        Duration.ofMillis(fadeInMs),
                        Duration.ofMillis(stayMs),
                        Duration.ofMillis(fadeOutMs)
                )
        ));
    }

    public static void playRewardSound(Player player, Location loc, float volume, float pitch) {
        if (player == null || loc == null) return;
        Sound s = isBedrock(player) ? Sound.ENTITY_PLAYER_LEVELUP : Sound.UI_TOAST_CHALLENGE_COMPLETE;
        player.playSound(loc, s, volume, pitch);
    }
}
