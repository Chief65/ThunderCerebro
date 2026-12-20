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
    private volatile Map<String, Tag> registeredTags = Collections.emptyMap();
    private volatile Map<String, String> formattedTagCache = Collections.emptyMap();
    private final Map<UUID, String> activeTags = new ConcurrentHashMap<>();

    public TagManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadTags() {
        Map<String, Tag> loaded = new LinkedHashMap<>();
        Map<String, String> formatted = new HashMap<>();
        boolean bgEnabled = plugin.getConfig().getBoolean("tag-background.enabled", true);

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
                String idLower = key.toLowerCase();
                loaded.put(idLower, tag);

                String rawFmt = tag.getTagFormat().replace("{COLOR}", tag.getDefaultColor());
                String colorized = ColorUtil.colorize(rawFmt);
                formatted.put(idLower, bgEnabled ? wrapWithBackground(colorized) : colorized);
            }
        }
        this.registeredTags = Collections.unmodifiableMap(loaded);
        this.formattedTagCache = Collections.unmodifiableMap(formatted);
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
        return equipTag(player, tagId, false);
    }

    public boolean equipTag(Player player, String tagId, boolean bypassPermission) {
        Tag tag = getTag(tagId);
        if (tag == null || (!bypassPermission && !hasPermission(player, tag))) {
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
        return formattedTagCache.getOrDefault(tagId.toLowerCase(), "");
    }

    private String wrapWithBackground(String colorizedTag) {
        int totalAdvance = calculatePixelWidth(colorizedTag);
        if (totalAdvance <= 1) {
            return colorizedTag;
        }
        int innerWidth = Math.max(1, totalAdvance - 1);

        StringBuilder sb = new StringBuilder();
        // Blanco puro para que los glifos PNG del recuadro no se tinten con el color previo del chat
        sb.append("§f");
        // Borde izquierdo (2px) + -1px para anular la separacion automatica entre glifos
        sb.append("\uEA01\uEB01");

        // Relleno central de innerWidth pixeles
        appendMidSlices(sb, innerWidth);

        // Borde derecho (2px) + -1px
        sb.append("\uEA07\uEB01");

        // Retroceder (innerWidth + 2) px para posicionar el cursor tras el borde+padding izquierdo
        appendSpace(sb, -(innerWidth + 2));

        // Texto del tag con su formato original
        sb.append("§r").append(colorizedTag);

        // Saltar el borde derecho (1px) tras el trailing space del ultimo caracter
        sb.append("\uEB11");
        return sb.toString();
    }

    private static void appendMidSlices(StringBuilder sb, int width) {
        int rem = width;
        while (rem >= 16) { sb.append("\uEA06\uEB01"); rem -= 16; }
        while (rem >= 8)  { sb.append("\uEA05\uEB01"); rem -= 8; }
        while (rem >= 4)  { sb.append("\uEA04\uEB01"); rem -= 4; }
        while (rem >= 2)  { sb.append("\uEA03\uEB01"); rem -= 2; }
        while (rem >= 1)  { sb.append("\uEA02\uEB01"); rem -= 1; }
    }

    private static void appendSpace(StringBuilder sb, int pixels) {
        if (pixels < 0) {
            int rem = -pixels;
            while (rem >= 128) { sb.append("\uEB08"); rem -= 128; }
            while (rem >= 64)  { sb.append("\uEB07"); rem -= 64; }
            while (rem >= 32)  { sb.append("\uEB06"); rem -= 32; }
            while (rem >= 16)  { sb.append("\uEB05"); rem -= 16; }
            while (rem >= 8)   { sb.append("\uEB04"); rem -= 8; }
            while (rem >= 4)   { sb.append("\uEB03"); rem -= 4; }
            while (rem >= 2)   { sb.append("\uEB02"); rem -= 2; }
            while (rem >= 1)   { sb.append("\uEB01"); rem -= 1; }
        } else if (pixels > 0) {
            int rem = pixels;
            while (rem >= 4) { sb.append("\uEB13"); rem -= 4; }
            while (rem >= 2) { sb.append("\uEB12"); rem -= 2; }
            while (rem >= 1) { sb.append("\uEB11"); rem -= 1; }
        }
    }

    private static int calculatePixelWidth(String text) {
        int width = 0;
        boolean bold = false;
        int i = 0;
        int len = text.length();
        while (i < len) {
            char c = text.charAt(i);
            if ((c == '§' || c == '&') && i + 1 < len) {
                char next = Character.toLowerCase(text.charAt(i + 1));
                if (next == 'x' && i + 13 < len) {
                    bold = false;
                    i += 14;
                    continue;
                }
                if (next == '#' && i + 7 < len) {
                    bold = false;
                    i += 8;
                    continue;
                }
                if ((next >= '0' && next <= '9') || (next >= 'a' && next <= 'f') || next == 'r') {
                    bold = false;
                    i += 2;
                    continue;
                }
                if (next == 'l') {
                    bold = true;
                    i += 2;
                    continue;
                }
                if (next == 'k' || next == 'm' || next == 'n' || next == 'o') {
                    i += 2;
                    continue;
                }
            }
            int cp = text.codePointAt(i);
            int charCount = Character.charCount(cp);
            width += getCharAdvance(cp, bold);
            i += charCount;
        }
        return width;
    }

    private static int getCharAdvance(int cp, boolean bold) {
        if (cp > 0xFFFF) {
            return 9; // Emojis suplementarios (ej. calabaza, escudo)
        }
        char c = (char) cp;
        int base = switch (c) {
            case 'i', '!', '.', ',', ':', ';', '\'', '|', '¡' -> 2;
            case 'l', '`' -> 3;
            case 'I', '[', ']', 't', ' ', '"', '(', ')', '*' -> 4;
            case 'f', 'k', '<', '>', '{', '}' -> 5;
            case '@', '~' -> 7;
            case '\u26A1', '\u2694', '\u2620', '\u2726', '\u2605', '\u2764' -> 8;
            default -> 6;
        };
        if (bold && c != ' ') {
            base += 1;
        }
        return base;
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
