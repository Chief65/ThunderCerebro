package com.thunderstudios.cosmetics.hook;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;

/**
 * Expansion de compatibilidad para placeholders heredados de FancyGlow (%fancyglow_color%).
 */
public class FancyGlowCompatExpansion extends PlaceholderExpansion {

    private static final Map<String, String> LEGACY_CODES = Map.ofEntries(
            Map.entry("black", "&0"),
            Map.entry("dark_blue", "&1"),
            Map.entry("dark_green", "&2"),
            Map.entry("dark_aqua", "&3"),
            Map.entry("dark_red", "&4"),
            Map.entry("dark_purple", "&5"),
            Map.entry("gold", "&6"),
            Map.entry("gray", "&7"),
            Map.entry("dark_gray", "&8"),
            Map.entry("blue", "&9"),
            Map.entry("green", "&a"),
            Map.entry("aqua", "&b"),
            Map.entry("red", "&c"),
            Map.entry("light_purple", "&d"),
            Map.entry("yellow", "&e"),
            Map.entry("white", "&f")
    );

    private final ThunderCosmeticsPlugin plugin;

    public FancyGlowCompatExpansion(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "fancyglow";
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
        if (!params.equalsIgnoreCase("color") && !params.equalsIgnoreCase("color_code")) {
            return null;
        }
        UUID uuid = player.getUniqueId();
        String active = plugin.getGlowManager().getActiveGlow(uuid);
        if (active == null || active.isEmpty()) {
            return "";
        }
        String resolved = plugin.getGlowManager().resolveEffectiveColor(uuid, active);
        return LEGACY_CODES.getOrDefault(resolved.toLowerCase(), "");
    }
}
