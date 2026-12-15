package com.thundermc.levels.hook;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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
        PlayerLevelData data = plugin.getLevelManager().getPlayerData(player.getUniqueId());
        int level = data.getLevel();
        Tier tier = plugin.getLevelManager().getTierForLevel(level);
        if (tier == null) return "";

        long req = plugin.getLevelManager().getXpRequired(level);
        double pct = req <= 0 ? 100.0 : Math.min(100.0, (data.getXp() * 100.0) / req);

        String sym = tier.symbolForLevel(level);
        boolean hasSym = sym != null && !sym.isEmpty();
        int stageCurrent = Math.max(1, (level - tier.minLevel()) + 1);
        int stageTotal = Math.max(1, (tier.maxLevel() - tier.minLevel()) + 1);
        return switch (params.toLowerCase()) {
            case "level" -> String.valueOf(level);
            case "max_level" -> String.valueOf(plugin.getLevelManager().getMaxLevel());
            case "tier_id" -> tier.id();
            case "tier_name" -> tier.name();
            case "tier_colored" -> "&" + tier.flatHex() + tier.name();
            case "tier_stage_colored" -> "&" + tier.flatHex() + tier.name() + " " + TextUtil.toRoman(stageCurrent);
            case "symbol" -> sym != null ? sym : "";
            case "stage_current" -> String.valueOf(stageCurrent);
            case "stage_total" -> String.valueOf(stageTotal);
            case "stage_progress" -> stageCurrent + "/" + stageTotal;
            case "formatted" -> tier.formatTabGradient(String.valueOf(level)) + (hasSym ? "&f" + sym : "");
            case "formatted_legacy" -> tier.formatLegacy(String.valueOf(level)) + (hasSym ? "&f" + sym : "");
            case "formatted_mm" -> tier.formatMiniMessage(String.valueOf(level)) + (hasSym ? "<shadow:#00000000><white>" + sym + "</white></shadow>" : "");
            case "xp" -> String.valueOf(data.getXp());
            case "xp_formatted" -> TextUtil.formatCompact(data.getXp());
            case "xp_required" -> String.valueOf(req);
            case "xp_required_formatted" -> TextUtil.formatCompact(req);
            case "vanilla_xp_formatted" -> TextUtil.formatCompact(
                    player.getPlayer() != null ? player.getPlayer().getTotalExperience() : 0L);
            case "xp_percent" -> String.format("%.1f%%", pct);
            case "progress_bar" -> TextUtil.progressBar(pct / 100.0, 10);
            case "sb_bar" -> TextUtil.scoreboardBar(pct / 100.0, data.getXp(), req, tier.flatHex(), isBedrockPlayer(player));
            case "ascension_ready" -> String.valueOf(plugin.getLevelManager().isAscensionReady(data));
            case "next_cost" -> {
                Tier next = plugin.getLevelManager().getNextTier(tier);
                yield next == null ? "0" : plugin.getLevelManager().formatMoney(next.ascensionCost());
            }
            default -> null;
        };
    }

    private static boolean isBedrockPlayer(OfflinePlayer player) {
        try {
            Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            if (api != null) {
                Object res = apiClass.getMethod("isFloodgatePlayer", java.util.UUID.class)
                        .invoke(api, player.getUniqueId());
                if (res instanceof Boolean b && b) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        String name = player.getName();
        return name != null && name.startsWith(".");
    }
}
