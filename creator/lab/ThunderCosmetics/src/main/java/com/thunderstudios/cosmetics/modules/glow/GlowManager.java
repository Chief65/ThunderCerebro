package com.thunderstudios.cosmetics.modules.glow;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class GlowManager {

    private final ThunderCosmeticsPlugin plugin;
    private final Map<UUID, String> activeGlows = new ConcurrentHashMap<>();

    private static final List<String> VALID_COLORS = Arrays.asList(
            "white", "yellow", "gold", "red", "dark_red", "blue", "dark_blue",
            "green", "dark_green", "aqua", "dark_aqua", "light_purple", "dark_purple",
            "gray", "dark_gray", "black"
    );

    public GlowManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isValidColor(String color) {
        if (color == null) return false;
        String normalized = color.toLowerCase().replace("-", "_").trim();
        return VALID_COLORS.contains(normalized);
    }

    public boolean hasPermission(Player player, String colorName) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        String norm = colorName.toLowerCase().replace("-", "_");
        return player.hasPermission("thundercosmetics.glow." + norm) ||
               player.hasPermission("fancyglow." + norm);
    }

    public boolean applyGlow(Player player, String colorName) {
        if (!isValidColor(colorName)) {
            return false;
        }
        if (!hasPermission(player, colorName)) {
            return false;
        }

        String norm = colorName.toLowerCase().replace("-", "_");
        setScoreboardTeamGlow(player, norm);
        player.setGlowing(true);

        activeGlows.put(player.getUniqueId(), norm);
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveGlowColor(norm);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void removeGlow(Player player) {
        player.setGlowing(false);
        removeScoreboardTeamGlow(player);
        activeGlows.remove(player.getUniqueId());

        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveGlowColor(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void restorePlayerGlow(Player player) {
        String color = activeGlows.get(player.getUniqueId());
        if (color != null && isValidColor(color)) {
            setScoreboardTeamGlow(player, color);
            player.setGlowing(true);
        }
    }

    private void setScoreboardTeamGlow(Player player, String colorName) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        removeScoreboardTeamGlow(player);

        String teamName = "tcg_" + colorName;
        if (teamName.length() > 16) {
            teamName = teamName.substring(0, 16);
        }

        Team team = scoreboard.getTeam(teamName);
        if (team == null) {
            team = scoreboard.registerNewTeam(teamName);
        }
        NamedTextColor nColor = ColorUtil.parseNamedColor(colorName);
        team.color(nColor);
        team.addEntry(player.getName());
    }

    private void removeScoreboardTeamGlow(Player player) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team team : scoreboard.getTeams()) {
            if (team.getName().startsWith("tcg_") && team.hasEntry(player.getName())) {
                team.removeEntry(player.getName());
            }
        }
    }

    public void setCachedGlow(UUID uuid, String color) {
        if (color == null || color.isEmpty()) {
            activeGlows.remove(uuid);
        } else {
            activeGlows.put(uuid, color.toLowerCase());
        }
    }

    public void removePlayer(UUID uuid) {
        activeGlows.remove(uuid);
    }

    public String getActiveGlow(UUID uuid) {
        return activeGlows.get(uuid);
    }

    public boolean isGlowing(UUID uuid) {
        return activeGlows.containsKey(uuid);
    }

    public void cleanupTeams() {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team team : new HashSet<>(scoreboard.getTeams())) {
            if (team.getName().startsWith("tcg_")) {
                team.unregister();
            }
        }
    }
}
