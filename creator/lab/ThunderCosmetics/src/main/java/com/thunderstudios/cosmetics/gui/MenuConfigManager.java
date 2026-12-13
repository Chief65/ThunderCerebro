package com.thunderstudios.cosmetics.gui;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatFormatOption;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Carga y gestiona los archivos <categoria>/menu.yml de cada categoria de cosmeticos.
 */
public class MenuConfigManager {

    private final ThunderCosmeticsPlugin plugin;
    private final Map<MenuCategory, YamlConfiguration> configs = new EnumMap<>(MenuCategory.class);
    private final Map<ChatFormatOption, FormatDisplayOverride> formatOverrides = new EnumMap<>(ChatFormatOption.class);

    public MenuConfigManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        configs.clear();
        formatOverrides.clear();

        YamlConfiguration tagsMenu = loadFile("etiquetas/menu.yml");
        YamlConfiguration glowsMenu = loadFile("glows/menu.yml");
        YamlConfiguration aurasMenu = loadFile("auras/menu.yml");
        YamlConfiguration minisMenu = loadFile("miniaturas/menu.yml");
        YamlConfiguration nickMenu = loadFile("nickcolor/menu.yml");
        YamlConfiguration chatMenu = loadFile("chatcolor/menu.yml");
        YamlConfiguration trailsMenu = loadFile("trails/menu.yml");
        YamlConfiguration mensajesMenu = loadFile("mensajes/menu.yml");

        configs.put(MenuCategory.TAGS, tagsMenu);
        configs.put(MenuCategory.GLOWS, glowsMenu);
        configs.put(MenuCategory.AURAS, aurasMenu);
        configs.put(MenuCategory.MINIATURES, minisMenu);
        configs.put(MenuCategory.NICKCOLOR, nickMenu);
        configs.put(MenuCategory.CHATCOLOR, chatMenu);
        configs.put(MenuCategory.CHAT_SHADOWS, chatMenu);
        configs.put(MenuCategory.CHAT_FORMATS, chatMenu);
        configs.put(MenuCategory.TRAILS, trailsMenu);
        configs.put(MenuCategory.JOIN_MESSAGES, mensajesMenu);

        ConfigurationSection fmtSec = chatMenu.getConfigurationSection("chat-formats");
        if (fmtSec != null) {
            for (ChatFormatOption opt : ChatFormatOption.values()) {
                ConfigurationSection sub = fmtSec.getConfigurationSection(opt.getId());
                if (sub != null) {
                    String name = sub.getString("name", opt.getDisplayName());
                    CosmeticQuality q = CosmeticQuality.fromString(sub.getString("quality", opt.getQuality().name()));
                    List<String> desc = sub.getStringList("description");
                    if (desc.isEmpty()) desc = opt.getDescription();
                    formatOverrides.put(opt, new FormatDisplayOverride(name, q, desc));
                }
            }
        }
    }

    private YamlConfiguration loadFile(String relativePath) {
        File file = new File(plugin.getDataFolder(), relativePath);
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource(relativePath, false);
        }
        return YamlConfiguration.loadConfiguration(file);
    }

    public YamlConfiguration getConfig(MenuCategory category) {
        return configs.get(category);
    }

    public String getTitle(MenuCategory category) {
        YamlConfiguration cfg = getConfig(category);
        if (cfg == null) return "&0&l|&r &0Cosmeticos » &8" + category.getTitleName();
        if (category == MenuCategory.CHAT_SHADOWS) {
            return cfg.getString("shadows-title", "&0&l|&r &0Cosmeticos » &8Sombras de Chat");
        }
        if (category == MenuCategory.CHAT_FORMATS) {
            return cfg.getString("formats-title", "&0&l|&r &0Cosmeticos » &8Formatos de Chat");
        }
        return cfg.getString("title", "&0&l|&r &0Cosmeticos » &8" + category.getTitleName());
    }

    public String getCategoryDisplayName(MenuCategory category) {
        YamlConfiguration cfg = getConfig(category);
        if (cfg == null) return category.getTitleName();
        if (category == MenuCategory.CHAT_SHADOWS) {
            return cfg.getString("shadows-category-name", category.getTitleName());
        }
        if (category == MenuCategory.CHAT_FORMATS) {
            return cfg.getString("formats-category-name", category.getTitleName());
        }
        return cfg.getString("category-name", category.getTitleName());
    }

    public String getString(MenuCategory category, String path, String def) {
        YamlConfiguration cfg = getConfig(category);
        return cfg != null ? cfg.getString(path, def) : def;
    }

    public List<String> getStringList(MenuCategory category, String path, List<String> def) {
        YamlConfiguration cfg = getConfig(category);
        if (cfg == null || !cfg.contains(path)) return def;
        List<String> list = cfg.getStringList(path);
        return list.isEmpty() ? def : list;
    }

    public FormatDisplayOverride getFormatOverride(ChatFormatOption opt) {
        return formatOverrides.getOrDefault(opt, new FormatDisplayOverride(opt.getDisplayName(), opt.getQuality(), opt.getDescription()));
    }

    public record FormatDisplayOverride(String name, CosmeticQuality quality, List<String> description) {}
}
