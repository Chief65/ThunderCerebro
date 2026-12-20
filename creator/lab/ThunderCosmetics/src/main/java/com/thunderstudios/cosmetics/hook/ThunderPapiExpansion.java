package com.thunderstudios.cosmetics.hook;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.modules.tag.Tag;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class ThunderPapiExpansion extends PlaceholderExpansion {

    private final ThunderCosmeticsPlugin plugin;

    public ThunderPapiExpansion(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "thunder";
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
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null) return "";
        Player player = offlinePlayer.getPlayer();
        var uuid = offlinePlayer.getUniqueId();

        String lower = params.toLowerCase();

        // Placeholders de Tags
        if (lower.equals("tag")) {
            String tag = plugin.getTagManager().getFormattedTag(uuid);
            return (tag == null || tag.isEmpty()) ? "" : " " + tag;
        }
        if (lower.equals("tag_id")) {
            String tagId = plugin.getTagManager().getActiveTagId(uuid);
            return tagId != null ? tagId : "";
        }
        if (lower.equals("tag_name")) {
            String tagId = plugin.getTagManager().getActiveTagId(uuid);
            if (tagId != null) {
                Tag tag = plugin.getTagManager().getTag(tagId);
                return tag != null ? tag.getDisplayName() : "";
            }
            return "";
        }
        if (lower.startsWith("has_tag_")) {
            String targetTagId = lower.substring("has_tag_".length());
            String active = plugin.getTagManager().getActiveTagId(uuid);
            return String.valueOf(targetTagId.equalsIgnoreCase(active));
        }

        // Placeholders de NickColor
        if (lower.equals("nickcolor")) {
            return plugin.getNickColorManager().getActiveColorRaw(uuid);
        }
        if (lower.equals("nickcolor_id")) {
            String key = plugin.getNickColorManager().getActiveColorKey(uuid);
            return key != null ? key : "none";
        }
        if (lower.equals("nick")) {
            String pName = player != null ? player.getName() : (offlinePlayer.getName() != null ? offlinePlayer.getName() : "");
            return plugin.getNickColorManager().getActiveColorRaw(uuid) + pName;
        }

        // Placeholders de ChatColor
        if (lower.equals("chatcolor")) {
            return plugin.getChatColorManager().getActiveColorRaw(uuid);
        }
        if (lower.equals("chatcolor_id")) {
            String key = plugin.getChatColorManager().getActiveColorKey(uuid);
            return key != null ? key : "none";
        }

        // Placeholders de Glow
        if (lower.equals("glow_color")) {
            String g = plugin.getGlowManager().getActiveGlow(uuid);
            return g != null ? g : "none";
        }
        if (lower.equals("is_glowing")) {
            return String.valueOf(plugin.getGlowManager().isGlowing(uuid));
        }

        // Placeholders de Mascotas
        if (lower.equals("pet")) {
            return plugin.getPetManager().getActivePetName(uuid);
        }
        if (lower.equals("pet_id")) {
            String pId = plugin.getPetManager().getActivePetId(uuid);
            return pId != null ? pId : "none";
        }
        if (lower.equals("has_pet")) {
            return String.valueOf(plugin.getPetManager().getActivePetId(uuid) != null);
        }

        // Placeholders de Trails
        if (lower.equals("trail")) {
            var trail = plugin.getTrailManager().getActiveTrail(uuid);
            return trail != null ? trail.getDisplayName() : "";
        }
        if (lower.equals("trail_id")) {
            String tId = plugin.getTrailManager().getActiveTrailId(uuid);
            return tId != null ? tId : "none";
        }

        // Placeholders de Auras (particulas) y Mensajes de Entrada
        if (lower.equals("aura_id")) {
            String aId = plugin.getAuraParticleManager().getActiveAuraId(uuid);
            return aId != null ? aId : "none";
        }
        if (lower.equals("join_message_id")) {
            String jId = plugin.getJoinMessageManager().getActiveMessageId(uuid);
            return jId != null ? jId : "none";
        }

        return null;
    }
}
