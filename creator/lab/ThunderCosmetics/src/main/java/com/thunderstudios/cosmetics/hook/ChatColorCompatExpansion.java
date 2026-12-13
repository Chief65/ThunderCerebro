package com.thunderstudios.cosmetics.hook;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatFormatOption;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Set;
import java.util.UUID;

/**
 * Expansion de compatibilidad para placeholders heredados de ChatColor2 (%cc_full_color%, %cc_color%).
 */
public class ChatColorCompatExpansion extends PlaceholderExpansion {

    private final ThunderCosmeticsPlugin plugin;

    public ChatColorCompatExpansion(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "cc";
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
        String lower = params.toLowerCase();
        if (!lower.equals("full_color") && !lower.equals("color")) {
            return null;
        }

        UUID uuid = player.getUniqueId();
        String color = plugin.getChatColorManager().getActiveColorRaw(uuid);
        String shadow = plugin.getChatColorManager().getActiveShadowRaw(uuid);
        Set<String> formats = plugin.getChatColorManager().getActiveTextFormats(uuid);

        boolean hasColor = color != null && !color.isEmpty();
        boolean hasShadow = shadow != null && !shadow.isEmpty();
        boolean hasFormats = formats != null && !formats.isEmpty();

        if (!hasColor && !hasShadow && !hasFormats) {
            return "&7";
        }

        StringBuilder sb = new StringBuilder();
        if (hasShadow) {
            sb.append(shadow);
        }
        if (hasColor) {
            sb.append(color);
        } else {
            sb.append("&7");
        }
        if (hasFormats) {
            boolean usesMini = (hasColor && (color.startsWith("<gradient:") || color.startsWith("<rainbow>") || color.contains("<shadow:")))
                    || hasShadow;
            for (ChatFormatOption opt : ChatFormatOption.values()) {
                if (formats.contains(opt.getId())) {
                    sb.append(usesMini ? opt.getMiniOpen() : opt.getLegacyCode());
                }
            }
        }
        return sb.toString();
    }
}
