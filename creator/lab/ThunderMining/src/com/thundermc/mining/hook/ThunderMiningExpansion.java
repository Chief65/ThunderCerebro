package com.thundermc.mining.hook;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.config.MiningEventConfig;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ThunderMiningExpansion extends PlaceholderExpansion {

    private final ThunderMiningPlugin plugin;

    public ThunderMiningExpansion(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "thundermining";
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
    public @Nullable String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        String lower = params.toLowerCase();

        if (lower.equals("in_zone")) {
            if (!(offlinePlayer instanceof Player p)) return "false";
            return String.valueOf(plugin.getMiningManager().isInMiningZone(p));
        }

        MiningEventConfig active = plugin.getEventManager().getActiveEvent();

        if (lower.equals("event_active")) {
            return String.valueOf(active != null);
        }
        if (lower.equals("event_name")) {
            return active != null ? toMiniMessage(active.displayName()) : "";
        }
        if (lower.equals("event_remaining")) {
            long sec = plugin.getEventManager().getRemainingSeconds();
            return formatTime(sec);
        }
        if (lower.equals("event_remaining_seconds")) {
            return String.valueOf(plugin.getEventManager().getRemainingSeconds());
        }
        if (lower.equals("event_remaining_millis")) {
            return String.valueOf(plugin.getEventManager().getRemainingMillis());
        }
        if (lower.equals("event_duration_seconds")) {
            return active != null ? String.valueOf(active.durationSeconds()) : "0";
        }
        if (lower.equals("event_duration_millis")) {
            return active != null ? String.valueOf(active.durationSeconds() * 1000L) : "0";
        }
        if (lower.equals("event_progress")) {
            if (active == null || active.durationSeconds() <= 0) return "0";
            double pct = (plugin.getEventManager().getRemainingMillis() * 100.0) / (active.durationSeconds() * 1000.0);
            return String.valueOf((int) Math.max(0, Math.min(100, Math.round(pct))));
        }
        if (lower.equals("next_event_timer")) {
            long sec = plugin.getEventManager().getNextAutoEventSeconds();
            return sec >= 0 ? formatTime(sec) : "--:--";
        }

        return null;
    }

    private String formatTime(long totalSeconds) {
        long mins = totalSeconds / 60;
        long secs = totalSeconds % 60;
        return String.format("%02d:%02d", mins, secs);
    }

    private String toMiniMessage(String input) {
        if (input == null || input.isEmpty()) return "";
        String out = input.replaceAll("&#([A-Fa-f0-9]{6})", "<#$1>");
        return out
                .replace("&0", "<black>").replace("&1", "<dark_blue>")
                .replace("&2", "<dark_green>").replace("&3", "<dark_aqua>")
                .replace("&4", "<dark_red>").replace("&5", "<dark_purple>")
                .replace("&6", "<gold>").replace("&7", "<gray>")
                .replace("&8", "<dark_gray>").replace("&9", "<blue>")
                .replace("&a", "<green>").replace("&b", "<aqua>")
                .replace("&c", "<red>").replace("&d", "<light_purple>")
                .replace("&e", "<yellow>").replace("&f", "<white>")
                .replace("&l", "<bold>").replace("&r", "<reset>");
    }
}
