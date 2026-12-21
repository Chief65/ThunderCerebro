package com.thundermc.shields.hooks;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class WorldGuardHook {
    private static Boolean available;

    public static boolean isAvailable() {
        if (available == null) {
            available = Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
        }
        return available;
    }

    public static boolean isPvPOrResurrectAllowed(Player player) {
        if (!isAvailable() || player == null) return true;
        try {
            Location loc = player.getLocation();
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgClass.getMethod("getPlatform").invoke(wg);
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            Object query = container.getClass().getMethod("createQuery").invoke(container);
            Class<?> bukkitAdapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object wgLoc = bukkitAdapter.getMethod("adapt", Location.class).invoke(null, loc);
            Class<?> wgLocClass = Class.forName("com.sk89q.worldedit.util.Location");
            Object regions = query.getClass().getMethod("getApplicableRegions", wgLocClass).invoke(query, wgLoc);
            return regions != null;
        } catch (Throwable ignored) {
            return true;
        }
    }
}
