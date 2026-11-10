package com.thunderstudios.cosmetics.modules.chatcolor;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ChatColorManager {

    private final ThunderCosmeticsPlugin plugin;
    private final Map<String, ChatColorFormat> formats = new HashMap<>();
    private final Map<UUID, String> activeColors = new ConcurrentHashMap<>();

    public ChatColorManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadColors() {
        formats.clear();
        File file = new File(plugin.getDataFolder(), "chatcolors.yml");
        if (!file.exists()) {
            plugin.saveResource("chatcolors.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("colors");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String name = section.getString(key + ".name", key);
                String code = section.getString(key + ".code", "&7");
                String perm = section.getString(key + ".permission", "thundercosmetics.chatcolor." + key);
                formats.put(key.toLowerCase(), new ChatColorFormat(key, name, code, perm));
            }
        }
        plugin.getLogger().info("Cargados " + formats.size() + " colores y gradientes de chat.");
    }

    public ChatColorFormat getFormat(String id) {
        if (id == null) return null;
        return formats.get(id.toLowerCase());
    }

    public boolean hasPermission(Player player, String colorKey) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        ChatColorFormat format = getFormat(colorKey);
        if (format != null && player.hasPermission(format.getPermission())) return true;
        // Compatibilidad con permisos ChatColor2 antiguos
        return player.hasPermission("chatcolor.color." + colorKey.toLowerCase()) ||
               player.hasPermission("thundercosmetics.chatcolor." + colorKey.toLowerCase());
    }

    public boolean equipColor(Player player, String colorKey) {
        if (!hasPermission(player, colorKey)) {
            return false;
        }

        activeColors.put(player.getUniqueId(), colorKey);
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveChatColor(colorKey);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void clearColor(Player player) {
        activeColors.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveChatColor(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void setCachedColor(UUID uuid, String colorKey) {
        if (colorKey == null || colorKey.isEmpty()) {
            activeColors.remove(uuid);
        } else {
            activeColors.put(uuid, colorKey);
        }
    }

    public void removePlayer(UUID uuid) {
        activeColors.remove(uuid);
    }

    public String getActiveColorKey(UUID uuid) {
        return activeColors.get(uuid);
    }

    public String getActiveColorRaw(UUID uuid) {
        String key = activeColors.get(uuid);
        if (key == null) return "&7";
        ChatColorFormat format = getFormat(key);
        if (format != null) return format.getColorCode();
        if (key.length() == 1) return "&" + key;
        return key;
    }

    /**
     * Aplica el color o gradiente activo al mensaje del jugador.
     */
    public Component formatMessage(Player player, String rawMessage) {
        String colorCode = getActiveColorRaw(player.getUniqueId());
        if (colorCode.startsWith("<gradient:") || colorCode.startsWith("<rainbow>")) {
            // Formato MiniMessage
            String tagEnd = colorCode.startsWith("<gradient:") ? "</gradient>" : "</rainbow>";
            String wrapped = colorCode + rawMessage + tagEnd;
            return ColorUtil.parseComponent(wrapped);
        } else {
            // Formato estándar con & o &#hex
            String colored = ColorUtil.colorize(colorCode + rawMessage);
            return ColorUtil.parseComponent(colored);
        }
    }
}
