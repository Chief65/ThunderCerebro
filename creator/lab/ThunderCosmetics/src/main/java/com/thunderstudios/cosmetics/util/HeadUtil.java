package com.thunderstudios.cosmetics.util;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HeadUtil {

    private static final Pattern SKIN_URL_PATTERN =
            Pattern.compile("textures\\.minecraft\\.net/texture/([0-9a-fA-F]+)");
    private static final java.util.Map<String, ItemStack> BASE64_HEAD_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private HeadUtil() {}

    public static void clearCache() {
        BASE64_HEAD_CACHE.clear();
    }

    /**
     * Extracts the Minecraft texture hash from a Base64-encoded skull value.
     * Returns null for PLAYER_SKIN, empty strings, or invalid payloads.
     */
    public static String extractSkinHash(String base64) {
        if (base64 == null) return null;
        String clean = base64.trim();
        if (clean.isEmpty() || clean.equalsIgnoreCase("PLAYER_SKIN")) {
            return null;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(clean);
            String json = new String(decoded, StandardCharsets.UTF_8);
            Matcher matcher = SKIN_URL_PATTERN.matcher(json);
            if (matcher.find()) {
                return matcher.group(1);
            }
        } catch (IllegalArgumentException ignored) {
            // Not valid Base64
        }
        return null;
    }

    public static ItemStack createCustomHead(String base64) {
        return createCustomHead(base64, null);
    }

    public static ItemStack createCustomHead(String base64, Player ownerFallback) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (base64 == null || base64.trim().isEmpty()) {
            return head;
        }

        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta == null) return head;

        String clean = base64.trim();
        if (clean.equalsIgnoreCase("PLAYER_SKIN")) {
            if (ownerFallback != null) {
                meta.setOwningPlayer(ownerFallback);
                head.setItemMeta(meta);
            }
            return head;
        }

        ItemStack cached = BASE64_HEAD_CACHE.computeIfAbsent(clean, texture -> {
            ItemStack item = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) item.getItemMeta();
            if (sm != null) {
                UUID uuid = UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8));
                PlayerProfile profile = Bukkit.createProfile(uuid, "PetHead");
                profile.setProperty(new ProfileProperty("textures", texture));
                sm.setPlayerProfile(profile);
                item.setItemMeta(sm);
            }
            return item;
        });

        return cached.clone();
    }
}
