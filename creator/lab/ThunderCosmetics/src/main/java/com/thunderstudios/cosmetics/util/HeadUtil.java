package com.thunderstudios.cosmetics.util;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class HeadUtil {

    private HeadUtil() {}

    public static ItemStack createCustomHead(String base64) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (base64 == null || base64.trim().isEmpty()) {
            return head;
        }

        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta == null) return head;

        String cleanBase64 = base64.trim();
        UUID uuid = UUID.nameUUIDFromBytes(cleanBase64.getBytes(StandardCharsets.UTF_8));
        PlayerProfile profile = Bukkit.createProfile(uuid, "PetHead");
        profile.setProperty(new ProfileProperty("textures", cleanBase64));
        meta.setPlayerProfile(profile);
        head.setItemMeta(meta);

        return head;
    }
}
