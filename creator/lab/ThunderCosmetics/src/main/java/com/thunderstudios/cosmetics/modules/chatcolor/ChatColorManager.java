package com.thunderstudios.cosmetics.modules.chatcolor;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatColorManager {

    private static final Pattern SHADOW_TAG_PATTERN = Pattern.compile("<shadow:[^>]+>");

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, ChatColorFormat> formats = Collections.emptyMap();
    private final Map<UUID, String> activeColors = new ConcurrentHashMap<>();
    private final Map<UUID, String> activeShadows = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> activeTextFormats = new ConcurrentHashMap<>();

    public ChatColorManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Constructor sin plugin para ejecucion offline de utilidades (ej. exportacion CLI).
     */
    public ChatColorManager() {
        this.plugin = null;
    }

    public void loadColors() {
        File file = new File(plugin.getDataFolder(), "chatcolor/chatcolors.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("chatcolor/chatcolors.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        loadColorsFromYaml(config);
        plugin.getLogger().info("Cargados " + formats.size() + " colores y gradientes de chat.");
    }

    /**
     * Carga definiciones de chatcolors desde un YamlConfiguration ya parseado.
     * Compartido entre el ciclo normal del plugin y la utilidad offline de exportacion.
     */
    public void loadColorsFromYaml(YamlConfiguration config) {
        Map<String, ChatColorFormat> loaded = new LinkedHashMap<>();
        if (config != null) {
            ConfigurationSection section = config.getConfigurationSection("colors");
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    String name = section.getString(key + ".name", key);
                    String code = section.getString(key + ".code", "&7");
                    String perm = section.getString(key + ".permission", "thundercosmetics.chatcolor." + key);
                    Material wool = parseMaterial(section.getString(key + ".wool", "WHITE_WOOL"));
                    CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".quality", "SUPER"));
                    List<String> desc = section.getStringList(key + ".description");
                    if (desc.isEmpty()) {
                        desc = List.of("&7Pinta todos tus mensajes del chat", "&7con este estilo personalizado.");
                    }
                    loaded.put(key.toLowerCase(), new ChatColorFormat(key, name, code, perm, wool, quality, desc));
                }
            }
        }
        this.formats = Collections.unmodifiableMap(loaded);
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
        return player.hasPermission("chatcolor.color." + colorKey.toLowerCase()) ||
               player.hasPermission("thundercosmetics.chatcolor." + colorKey.toLowerCase());
    }

    public boolean hasFormatPermission(Player player, ChatFormatOption option) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        return player.hasPermission(option.getPermission()) ||
               player.hasPermission(option.getLegacyCompatPermission());
    }

    public boolean equipColor(Player player, String colorKey) {
        return equipColor(player, colorKey, false);
    }

    public boolean equipColor(Player player, String colorKey, boolean bypassPermission) {
        ChatColorFormat fmt = getFormat(colorKey);
        if (fmt == null) {
            return false;
        }
        if (fmt.isShadow()) {
            return equipShadow(player, colorKey, bypassPermission);
        }
        if (!bypassPermission && !hasPermission(player, colorKey)) {
            return false;
        }
        String norm = fmt.getId().toLowerCase();
        activeColors.put(player.getUniqueId(), norm);
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveChatColor(norm);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public boolean equipShadow(Player player, String shadowKey) {
        return equipShadow(player, shadowKey, false);
    }

    public boolean equipShadow(Player player, String shadowKey, boolean bypassPermission) {
        ChatColorFormat fmt = getFormat(shadowKey);
        if (fmt == null || !fmt.isShadow()) {
            return false;
        }
        if (!bypassPermission && !hasPermission(player, shadowKey)) {
            return false;
        }
        String norm = fmt.getId().toLowerCase();
        activeShadows.put(player.getUniqueId(), norm);
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveChatShadow(norm);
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

    public void clearShadow(Player player) {
        activeShadows.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveChatShadow(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public boolean toggleTextFormat(Player player, ChatFormatOption option) {
        if (!hasFormatPermission(player, option)) return false;
        Set<String> set = activeTextFormats.computeIfAbsent(player.getUniqueId(), k -> ConcurrentHashMap.newKeySet());
        boolean enabled;
        if (set.contains(option.getId())) {
            set.remove(option.getId());
            enabled = false;
        } else {
            set.add(option.getId());
            enabled = true;
        }
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveChatFormats(set);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return enabled;
    }

    public void clearTextFormats(Player player) {
        activeTextFormats.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.clearChatFormats();
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public boolean isTextFormatActive(UUID uuid, ChatFormatOption option) {
        Set<String> set = activeTextFormats.get(uuid);
        return set != null && set.contains(option.getId());
    }

    public void setCachedColor(UUID uuid, String colorKey) {
        if (colorKey == null || colorKey.isEmpty()) {
            activeColors.remove(uuid);
        } else {
            activeColors.put(uuid, colorKey.toLowerCase());
        }
    }

    public void setCachedShadow(UUID uuid, String shadowKey) {
        if (shadowKey == null || shadowKey.isEmpty()) {
            activeShadows.remove(uuid);
        } else {
            activeShadows.put(uuid, shadowKey.toLowerCase());
        }
    }

    public void setCachedFormats(UUID uuid, Set<String> fmtSet) {
        if (fmtSet == null || fmtSet.isEmpty()) {
            activeTextFormats.remove(uuid);
        } else {
            Set<String> copy = ConcurrentHashMap.newKeySet();
            copy.addAll(fmtSet);
            activeTextFormats.put(uuid, copy);
        }
    }

    public void removePlayer(UUID uuid) {
        activeColors.remove(uuid);
        activeShadows.remove(uuid);
        activeTextFormats.remove(uuid);
    }

    public String getActiveColorKey(UUID uuid) {
        return activeColors.get(uuid);
    }

    public String getActiveShadowKey(UUID uuid) {
        return activeShadows.get(uuid);
    }

    public Set<String> getActiveTextFormats(UUID uuid) {
        Set<String> set = activeTextFormats.get(uuid);
        return set != null ? Collections.unmodifiableSet(set) : Collections.emptySet();
    }

    public String getActiveColorRaw(UUID uuid) {
        String key = activeColors.get(uuid);
        if (key == null) return "&7";
        ChatColorFormat format = getFormat(key);
        if (format != null) return format.getColorCode();
        if (key.length() == 1) return "&" + key;
        return key;
    }

    public String getActiveShadowRaw(UUID uuid) {
        String key = activeShadows.get(uuid);
        if (key == null) return null;
        ChatColorFormat format = getFormat(key);
        return format != null ? format.getColorCode() : null;
    }

    public boolean hasAnyChatCustomization(UUID uuid) {
        if (activeColors.containsKey(uuid) || activeShadows.containsKey(uuid)) return true;
        Set<String> set = activeTextFormats.get(uuid);
        return set != null && !set.isEmpty();
    }

    public Component formatMessage(Player player, String rawMessage) {
        String colorCode = getActiveColorRaw(player.getUniqueId());
        String shadowCode = getActiveShadowRaw(player.getUniqueId());
        Set<String> activeFmt = activeTextFormats.getOrDefault(player.getUniqueId(), Collections.emptySet());
        return formatMessage(colorCode, shadowCode, activeFmt, rawMessage);
    }

    public Component formatMessage(String colorCode, Set<String> activeFormats, String rawMessage) {
        return formatMessage(colorCode, null, activeFormats, rawMessage);
    }

    /**
     * Motor puro de formateo de mensajes de chat.
     * Combina color/gradiente + sombra opcional (<shadow:...>) + formatos de texto.
     */
    public Component formatMessage(String colorCode, String shadowCode, Set<String> activeFormats, String rawMessage) {
        String effectiveColor = (colorCode == null || colorCode.isEmpty()) ? "&7" : colorCode;
        String shadowTag = extractShadowTag(shadowCode);
        Set<String> effectiveFmt = activeFormats != null ? activeFormats : Collections.emptySet();
        String safeMessage = rawMessage != null ? rawMessage : "";

        boolean usesMini = effectiveColor.startsWith("<gradient:")
                || effectiveColor.startsWith("<rainbow>")
                || effectiveColor.contains("<shadow:")
                || shadowTag != null;

        // Sanitizar cualquier etiqueta MiniMessage del mensaje de usuario para evitar inyección (<click>, <hover>, <obf>, etc.)
        String escapedMessage = ColorUtil.escapeMiniMessage(safeMessage);

        if (usesMini) {
            StringBuilder open = new StringBuilder();
            StringBuilder close = new StringBuilder();
            if (shadowTag != null && !effectiveColor.contains("<shadow:")) {
                open.append(shadowTag);
                close.insert(0, "</shadow>");
            }
            for (ChatFormatOption opt : ChatFormatOption.values()) {
                if (effectiveFmt.contains(opt.getId())) {
                    open.append(opt.getMiniOpen());
                    close.insert(0, opt.getMiniClose());
                }
            }
            String tagEnd = "";
            if (effectiveColor.startsWith("<gradient:")) {
                tagEnd = "</gradient>";
            } else if (effectiveColor.startsWith("<rainbow>")) {
                tagEnd = "</rainbow>";
            }
            String wrapped = open + ColorUtil.legacyToMiniMessage(effectiveColor) + escapedMessage + tagEnd + close;
            return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(wrapped);
        } else {
            StringBuilder styleOpen = new StringBuilder(ColorUtil.legacyToMiniMessage(effectiveColor));
            for (ChatFormatOption opt : ChatFormatOption.values()) {
                if (effectiveFmt.contains(opt.getId())) {
                    styleOpen.append(opt.getMiniOpen());
                }
            }
            // Usar MiniMessage sobre el prefijo de estilo + mensaje escapado evita tanto inyección MiniMessage como & legacy no autorizado
            return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(styleOpen + escapedMessage);
        }
    }

    private String extractShadowTag(String shadowCode) {
        if (shadowCode == null || shadowCode.isEmpty()) return null;
        Matcher m = SHADOW_TAG_PATTERN.matcher(shadowCode);
        return m.find() ? m.group() : null;
    }

    private Material parseMaterial(String name) {
        try {
            return Material.valueOf(name.toUpperCase().trim());
        } catch (Exception e) {
            return Material.WHITE_WOOL;
        }
    }
}
