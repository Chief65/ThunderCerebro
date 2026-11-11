package com.thunderstudios.bosses.hook;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.WeeklyPlayerStats;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public class ThunderBossesExpansion extends PlaceholderExpansion {

    private final ThunderBossesPlugin plugin;

    public ThunderBossesExpansion(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "thunderbosses";
    }

    @Override
    public @NotNull String getAuthor() {
        return "ThunderStudios";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onPlaceholderRequest(Player player, @NotNull String params) {
        if (player == null) return "";

        int seasonId = plugin.getSeasonManager().getCurrentSeasonId();

        // %thunderbosses_my_top_kills_<bossId>% -> ej: 25º Dragonmil65 14 KILLS
        if (params.startsWith("my_top_kills_")) {
            String bossId = params.substring("my_top_kills_".length()).toLowerCase();
            WeeklyPlayerStats stats = plugin.getDatabaseManager().getPlayerStats(seasonId, bossId, player.getUniqueId());
            int rank = plugin.getDatabaseManager().getPlayerRankKills(seasonId, bossId, player.getUniqueId());

            if (rank > 0 && stats.getKills() > 0) {
                return "&e" + rank + "º &f" + player.getName() + " &a" + stats.getKills() + " KILLS";
            } else {
                return "&7--º &f" + player.getName() + " &80 KILLS";
            }
        }

        // %thunderbosses_my_top_damage_<bossId>% -> ej: 25º Dragonmil65 28,450 DMG
        if (params.startsWith("my_top_damage_")) {
            String bossId = params.substring("my_top_damage_".length()).toLowerCase();
            WeeklyPlayerStats stats = plugin.getDatabaseManager().getPlayerStats(seasonId, bossId, player.getUniqueId());
            int rank = plugin.getDatabaseManager().getPlayerRankDamage(seasonId, bossId, player.getUniqueId());

            if (rank > 0 && stats.getTotalDamage() > 0) {
                return "&e" + rank + "º &f" + player.getName() + " &c" + String.format(Locale.US, "%,.0f", stats.getTotalDamage()) + " DMG";
            } else {
                return "&7--º &f" + player.getName() + " &80 DMG";
            }
        }

        return null;
    }
}
