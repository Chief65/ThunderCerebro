package com.thundermc.levels.hook;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public class ThunderLevelsExpansion extends PlaceholderExpansion {

    private final ThunderLevelsPlugin plugin;

    public ThunderLevelsExpansion(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "thunderlevels";
    }

    @Override
    public @NotNull String getAuthor() {
        return "ThunderStudios";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        PlayerLevelData data = player.isOnline()
                ? plugin.getLevelManager().getPlayerData(player.getUniqueId())
                : plugin.getLevelManager().getCachedOrDefault(player.getUniqueId());
        int level = data.getLevel();
        Tier tier = plugin.getLevelManager().getTierForLevel(level);
        if (tier == null) return "";

        long req = plugin.getLevelManager().getXpRequired(level);
        double pct = req <= 0 ? 100.0 : Math.min(100.0, (data.getXp() * 100.0) / req);

        return switch (params.toLowerCase(Locale.ROOT)) {
            case "level" -> String.valueOf(level);
            case "max_level" -> String.valueOf(plugin.getLevelManager().getMaxLevel());
            case "tier_id" -> tier.id();
            case "tier_name" -> tier.name();
            case "tier_colored" -> tier.formatLegacy(tier.name());
            case "tier_stage_colored" -> "&f" + level;
            case "symbol" -> "⭐";
            case "stage_current" -> String.valueOf(level);
            case "stage_total" -> String.valueOf(plugin.getLevelManager().getMaxLevel());
            case "stage_progress" -> level + "/" + plugin.getLevelManager().getMaxLevel();
            case "formatted", "formatted_legacy" -> "&7⭐&7" + level;
            case "formatted_mm" -> "<gray>⭐" + level + "</gray>";
            case "xp" -> String.valueOf(data.getXp());
            case "xp_formatted" -> TextUtil.formatCompact(data.getXp());
            case "xp_required" -> String.valueOf(req);
            case "xp_required_formatted" -> TextUtil.formatCompact(req);
            case "vanilla_xp_formatted" -> TextUtil.formatCompact(
                    player.getPlayer() != null ? player.getPlayer().getTotalExperience() : 0L);
            case "xp_percent" -> String.format(Locale.US, "%.1f%%", pct);
            case "progress_bar" -> TextUtil.progressBar(pct / 100.0, 10);
            case "sb_bar" -> TextUtil.scoreboardBar(pct / 100.0, data.getXp(), req, tier.flatHex(), TextUtil.isBedrockPlayer(player));
            case "ascension_ready" -> String.valueOf(plugin.getLevelManager().isAscensionReady(data));
            case "next_cost" -> {
                Tier next = plugin.getLevelManager().getNextTier(tier);
                yield next == null ? "0" : plugin.getLevelManager().formatMoney(next.ascensionCost());
            }
            default -> null;
        };
    }
}
