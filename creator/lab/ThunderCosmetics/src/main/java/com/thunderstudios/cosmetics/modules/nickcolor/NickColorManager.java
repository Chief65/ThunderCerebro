package com.thunderstudios.cosmetics.modules.nickcolor;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorFormat;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor de colores y efectos animados para el nick del jugador.
 * Reutiliza el modelo ChatColorFormat y guarda su configuracion en nickcolor/nickcolors.yml.
 */
public class NickColorManager {

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, ChatColorFormat> formats = Collections.emptyMap();
    private final Map<UUID, String> activeColors = new ConcurrentHashMap<>();

    public NickColorManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadNickColors() {
        Map<String, ChatColorFormat> loaded = new LinkedHashMap<>();
        File folder = new File(plugin.getDataFolder(), "nickcolor");
        if (!folder.exists()) {
            folder.mkdirs();
        }
        File file = new File(folder, "nickcolors.yml");
        if (!file.exists()) {
            plugin.saveResource("nickcolor/nickcolors.yml", false);
        }
        FileConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("colors");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection cSec = section.getConfigurationSection(key);
                if (cSec == null) continue;

                String name = cSec.getString("name", key);
                String code = cSec.getString("code", "&f");
                String woolName = cSec.getString("wool", "WHITE_DYE");
                Material wool = Material.matchMaterial(woolName.toUpperCase());
                if (wool == null) wool = Material.WHITE_DYE;
                CosmeticQuality quality = CosmeticQuality.fromString(cSec.getString("quality", "SUPER"));
                String permission = cSec.getString("permission", "thundercosmetics.nickcolor." + key.toLowerCase());
                List<String> description = cSec.getStringList("description");
                if (description.isEmpty()) {
                    String single = cSec.getString("description", "");
                    if (!single.isEmpty()) {
                        description = List.of(single);
                    } else {
                        description = List.of("&7Personaliza el color de tu nombre", "&7en el chat de ThunderMC.");
                    }
                }

                ChatColorFormat format = new ChatColorFormat(key.toLowerCase(), name, code, permission, wool, quality, description);
                loaded.put(key.toLowerCase(), format);
            }
        }
        this.formats = Collections.unmodifiableMap(loaded);
        plugin.getLogger().info("Cargados " + formats.size() + " colores de nick desde nickcolor/nickcolors.yml");
    }

    public Collection<ChatColorFormat> getAllColors() {
        return Collections.unmodifiableCollection(formats.values());
    }

    public ChatColorFormat getFormat(String id) {
        if (id == null) return null;
        return formats.get(id.toLowerCase());
    }

    public boolean hasPermission(Player player, String colorKey) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        ChatColorFormat format = getFormat(colorKey);
        if (format != null && player.hasPermission(format.getPermission())) return true;
        return player.hasPermission("nickcolor.color." + colorKey.toLowerCase()) ||
               player.hasPermission("thundercosmetics.nickcolor." + colorKey.toLowerCase());
    }

    public boolean equipColor(Player player, String colorKey) {
        return equipColor(player, colorKey, false);
    }

    public boolean equipColor(Player player, String colorKey, boolean bypassPermission) {
        if (colorKey == null || getFormat(colorKey) == null) {
            return false;
        }
        if (!bypassPermission && !hasPermission(player, colorKey)) {
            return false;
        }
        String norm = colorKey.toLowerCase();
        activeColors.put(player.getUniqueId(), norm);
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveNickColor(norm);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void clearColor(Player player) {
        activeColors.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveNickColor(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void setCachedColor(UUID uuid, String colorKey) {
        if (colorKey == null || colorKey.isEmpty()) {
            activeColors.remove(uuid);
        } else {
            activeColors.put(uuid, colorKey.toLowerCase());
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
        if (key == null) return "&f";
        ChatColorFormat format = getFormat(key);
        if (format != null) return format.getColorCode();
        if (key.length() == 1) return "&" + key;
        return key;
    }
}
