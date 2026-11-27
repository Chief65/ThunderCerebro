package com.thunderstudios.cosmetics.modules.tag;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.ColorUtil;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class TagManager {

    private final ThunderCosmeticsPlugin plugin;
    private final Map<String, Tag> registeredTags = new LinkedHashMap<>();
    private final Map<UUID, String> activeTags = new ConcurrentHashMap<>();

    public TagManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadTags() {
        registeredTags.clear();
        File file = new File(plugin.getDataFolder(), "etiquetas/etiquetas.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("etiquetas/etiquetas.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("Tags");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String displayName = section.getString(key + ".Displayname", key);
                String tagFormat = section.getString(key + ".Tag", "[" + key + "]");
                String perm = section.getString(key + ".Permission", "none");
                String defColor = section.getString(key + ".Default-color", "&7");
                CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".Quality", "SUPER"));
                List<String> description = section.getStringList(key + ".Description");
                if (description.isEmpty()) {
                    description = List.of("&7Etiqueta cosmetica exclusiva", "&7para destacar en el chat.");
                }
                String category = section.getString(key + ".Category", "");
                if (category.isBlank()) {
                    category = inferCategory(key, perm);
                }

                Tag tag = new Tag(key, displayName, tagFormat, perm, defColor, quality, description, category);
                registeredTags.put(key.toLowerCase(), tag);
            }
        }
        plugin.getLogger().info("Cargados " + registeredTags.size() + " etiquetas cosmeticas.");
    }

    public Tag getTag(String id) {
        if (id == null) return null;
        return registeredTags.get(id.toLowerCase());
    }

    public Collection<Tag> getAllTags() {
        return Collections.unmodifiableCollection(registeredTags.values());
    }

    public boolean hasPermission(Player player, Tag tag) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        if (tag.getPermission().equalsIgnoreCase("none")) return true;
        return player.hasPermission(tag.getPermission()) ||
               player.hasPermission("thundercosmetics.tag." + tag.getId().toLowerCase()) ||
               player.hasPermission("alonsotags.tag." + tag.getId().toLowerCase());
    }

    public boolean equipTag(Player player, String tagId) {
        Tag tag = getTag(tagId);
        if (tag == null || !hasPermission(player, tag)) {
            return false;
        }

        activeTags.put(player.getUniqueId(), tag.getId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveTag(tag.getId());
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void clearTag(Player player) {
        activeTags.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveTag(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void setCachedTag(UUID uuid, String tagId) {
        if (tagId == null || tagId.isEmpty()) {
            activeTags.remove(uuid);
        } else {
            activeTags.put(uuid, tagId);
        }
    }

    public void removePlayer(UUID uuid) {
        activeTags.remove(uuid);
    }

    public String getActiveTagId(UUID uuid) {
        return activeTags.get(uuid);
    }

    public String getFormattedTag(UUID uuid) {
        String tagId = activeTags.get(uuid);
        if (tagId == null) return "";
        Tag tag = getTag(tagId);
        if (tag == null) return "";

        String rawFormat = tag.getTagFormat();
        rawFormat = rawFormat.replace("{COLOR}", tag.getDefaultColor());
        return ColorUtil.colorize(rawFormat);
    }

    public List<String> getAvailableCategories() {
        List<String> ordered = new ArrayList<>();
        ordered.add("Todas");
        Set<String> present = new LinkedHashSet<>();
        for (Tag tag : registeredTags.values()) {
            present.add(tag.getCategory());
        }
        for (String preferred : List.of("Pins", "Paises", "Eventos", "Especiales")) {
            if (present.remove(preferred)) {
                ordered.add(preferred);
            }
        }
        ordered.addAll(present);
        return ordered;
    }

    private String inferCategory(String key, String permission) {
        String p = permission != null ? permission.toLowerCase(Locale.ROOT) : "";
        String k = key != null ? key.toLowerCase(Locale.ROOT) : "";
        if (p.contains(".mundial.")) {
            return "Paises";
        }
        if (p.contains(".halloween.") || p.contains(".evento")) {
            return "Eventos";
        }
        if (p.contains(".pins.") || k.startsWith("pin")) {
            return "Pins";
        }
        return "Especiales";
    }
}
