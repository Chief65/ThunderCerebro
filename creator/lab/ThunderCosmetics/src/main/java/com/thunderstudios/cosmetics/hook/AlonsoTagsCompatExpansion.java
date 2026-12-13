package com.thunderstudios.cosmetics.hook;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

public class AlonsoTagsCompatExpansion extends PlaceholderExpansion {

    private final ThunderCosmeticsPlugin plugin;

    public AlonsoTagsCompatExpansion(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "alonsotags";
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
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        if (params.equalsIgnoreCase("tag")) {
            return plugin.getTagManager().getFormattedTag(player.getUniqueId());
        }
        if (params.equalsIgnoreCase("tag_chat")) {
            String formatted = plugin.getTagManager().getFormattedTag(player.getUniqueId());
            return (formatted != null && !formatted.isEmpty()) ? formatted + " " : "";
        }
        if (params.equalsIgnoreCase("tag_identifier") || params.equalsIgnoreCase("tag_id")) {
            String tag = plugin.getTagManager().getActiveTagId(player.getUniqueId());
            return tag != null ? tag : "";
        }
        return null;
    }
}
