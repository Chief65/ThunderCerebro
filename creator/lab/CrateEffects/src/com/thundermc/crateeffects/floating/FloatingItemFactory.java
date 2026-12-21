package com.thundermc.crateeffects.floating;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Construye el ItemStack visual para una caja flotante:
 * - HEAD: PLAYER_HEAD con textura Base64, URL textures.minecraft.net o hash hexadecimal corto.
 * - ITEMSADDER: CustomStack.getInstance(id).getItemStack() via reflection segura (sin dependencia dura).
 * - MATERIAL: Material vanilla con CustomModelData opcional.
 */
public final class FloatingItemFactory {

    private FloatingItemFactory() {}

    /**
     * Construye el ItemStack del spec. Devuelve null si es modo ITEMSADDER y el item aún no está cargado.
     */
    public static ItemStack buildItem(FloatingCrateSpec spec, Logger logger) {
        if (spec == null) return new ItemStack(Material.ENDER_CHEST);

        return switch (spec.type) {
            case HEAD -> buildHead(spec.value, logger);
            case ITEMSADDER -> buildItemsAdderItem(spec.value, logger);
            case MATERIAL -> buildVanillaMaterial(spec.value, spec.customModelData);
        };
    }

    public static ItemStack buildHead(String rawTexture, Logger logger) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (rawTexture == null || rawTexture.isBlank()) {
            return head;
        }

        String base64 = normalizeToBase64Texture(rawTexture.trim());
        try {
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            if (meta != null) {
                UUID deterministicUuid = UUID.nameUUIDFromBytes(("thundermc_crate_" + base64).getBytes(StandardCharsets.UTF_8));
                PlayerProfile profile = Bukkit.createProfile(deterministicUuid, "ThunderCrate");
                profile.setProperty(new ProfileProperty("textures", base64));
                meta.setPlayerProfile(profile);
                head.setItemMeta(meta);
            }
        } catch (Throwable t) {
            if (logger != null) {
                logger.warning("[FloatingCrates] Error aplicando textura Base64 a cabeza: " + t.getMessage());
            }
        }
        return head;
    }

    /**
     * Acepta:
     * 1) Base64 directo (empieza por "eyJ" o decodifica a JSON de textures)
     * 2) URL completa (http://textures.minecraft.net/texture/...)
     * 3) Hash hexadecimal corto de Minecraft-Heads (ej. 2705fd94a0c43192...)
     */
    public static String normalizeToBase64Texture(String input) {
        if (input.startsWith("http://") || input.startsWith("https://")) {
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + input + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }

        // Si es hash hexadecimal puro (sin '=' ni letras > 'f' y longitud >= 32)
        if (input.matches("^[0-9a-fA-F]{32,128}$")) {
            String url = "http://textures.minecraft.net/texture/" + input;
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }

        // Asumir Base64 ya codificado
        return input;
    }

    public static ItemStack buildItemsAdderItem(String namespacedId, Logger logger) {
        if (namespacedId == null || namespacedId.isBlank()) return null;
        if (!Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")) {
            return null;
        }

        try {
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Method getInstance = customStackClass.getMethod("getInstance", String.class);
            Object customStack = getInstance.invoke(null, namespacedId.trim());
            if (customStack == null) {
                return null;
            }
            Method getItemStack = customStackClass.getMethod("getItemStack");
            Object result = getItemStack.invoke(customStack);
            if (result instanceof ItemStack stack && !stack.getType().isAir()) {
                ItemStack clone = stack.clone();
                clone.setAmount(1);
                return clone;
            }
        } catch (Throwable t) {
            if (logger != null) {
                logger.warning("[FloatingCrates] Error obteniendo item ItemsAdder '" + namespacedId + "': " + t.getMessage());
            }
        }
        return null;
    }

    public static ItemStack buildVanillaMaterial(String materialName, int customModelData) {
        Material mat = null;
        if (materialName != null && !materialName.isBlank()) {
            mat = Material.matchMaterial(materialName.trim().toUpperCase(Locale.ROOT));
        }
        if (mat == null || !mat.isItem() || mat.isAir()) {
            mat = Material.ENDER_CHEST;
        }
        ItemStack stack = new ItemStack(mat);
        if (customModelData > 0) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.setCustomModelData(customModelData);
                stack.setItemMeta(meta);
            }
        }
        return stack;
    }
}
