package com.thunderstudios.camps.hook;

import com.thunderstudios.camps.ThunderCampsPlugin;
import com.thunderstudios.camps.manager.CampManager;
import com.thunderstudios.camps.model.CampModels.CampData;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

public class CampPlaceholderExpansion extends PlaceholderExpansion {

    private final ThunderCampsPlugin plugin;
    private final CampManager manager;

    public CampPlaceholderExpansion(ThunderCampsPlugin plugin, CampManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "thundercamps";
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
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (params.startsWith("countdown_")) {
            String id = params.substring("countdown_".length());
            CampData camp = manager.getCamp(id);
            return (camp != null) ? manager.getFormattedCountdown(camp) : "00:00";
        }
        if (params.startsWith("bar_")) {
            String id = params.substring("bar_".length());
            CampData camp = manager.getCamp(id);
            return (camp != null) ? manager.getProgressBar(camp) : "";
        }
        if (params.startsWith("percent_")) {
            String id = params.substring("percent_".length());
            CampData camp = manager.getCamp(id);
            return (camp != null) ? manager.getProgressPercent(camp) : "0%";
        }
        if (params.startsWith("state_")) {
            String id = params.substring("state_".length());
            CampData camp = manager.getCamp(id);
            return (camp != null) ? camp.state.getLabel() : "Desconocido";
        }
        return null;
    }
}
