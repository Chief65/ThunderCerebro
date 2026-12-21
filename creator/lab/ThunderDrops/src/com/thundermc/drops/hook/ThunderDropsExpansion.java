package com.thundermc.drops.hook;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.model.PlayerDropData;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public class ThunderDropsExpansion extends PlaceholderExpansion {

    private final ThunderDropsPlugin plugin;
    private final String identifier;

    public ThunderDropsExpansion(ThunderDropsPlugin plugin) {
        this(plugin, "thunderdrops");
    }

    public ThunderDropsExpansion(ThunderDropsPlugin plugin, String identifier) {
        this.plugin = plugin;
        this.identifier = identifier;
    }

    @Override
    public @NotNull String getIdentifier() { return identifier; }

    @Override
    public @NotNull String getAuthor() { return "ThunderStudios"; }

    @Override
    public @NotNull String getVersion() { return plugin.getDescription().getVersion(); }

    @Override
    public boolean persist() { return true; }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        PlayerDropData data = player.isOnline()
                ? plugin.getDropManager().getPlayerData(player.getUniqueId())
                : plugin.getDropManager().getCachedOrDefault(player.getUniqueId());

        return switch (params.toLowerCase(Locale.ROOT)) {
            case "count", "total" -> String.valueOf(data.getTotalDrops());
            case "standard", "super" -> String.valueOf(data.getSuperCount());
            case "rara" -> String.valueOf(data.getRaraCount());
            case "epica", "epic" -> String.valueOf(data.getEpicCount());
            case "mitica", "mythic" -> String.valueOf(data.getMiticaCount());
            case "divina", "divine" -> String.valueOf(data.getDivineCount());
            case "jefes", "boss" -> String.valueOf(data.getJefesCount());
            case "opened" -> String.valueOf(data.getTotalOpened());
            case "pity_epic" -> String.valueOf(data.getPityEpic());
            case "pity_epic_max" -> String.valueOf(plugin.getDropManager().getEpicPityThreshold());
            case "pity_mythic" -> String.valueOf(data.getPityMythic());
            case "pity_mythic_max" -> String.valueOf(plugin.getDropManager().getMythicPityThreshold());
            case "divines_won" -> String.valueOf(data.getDivinaWon());
            case "mythics_won" -> String.valueOf(data.getMiticaWon());
            case "boss_won" -> String.valueOf(data.getBossWon());
            default -> null;
        };
    }
}
