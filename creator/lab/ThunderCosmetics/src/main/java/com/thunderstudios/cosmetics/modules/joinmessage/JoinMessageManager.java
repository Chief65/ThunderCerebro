package com.thunderstudios.cosmetics.modules.joinmessage;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class JoinMessageManager {

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, JoinMessageModel> registeredMessages = Collections.emptyMap();
    private final Map<UUID, String> activeMessages = new ConcurrentHashMap<>();

    public JoinMessageManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadMessages() {
        Map<String, JoinMessageModel> loaded = new LinkedHashMap<>();
        File file = new File(plugin.getDataFolder(), "mensajes/mensajes.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("mensajes/mensajes.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("messages");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String name = section.getString(key + ".name", key);
                String format = section.getString(key + ".format", "&a+ &f{player} &7ha entrado al servidor.");
                String perm = section.getString(key + ".permission", "thundercosmetics.joinmessage." + key.toLowerCase());
                CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".quality", "SUPER"));
                List<String> desc = section.getStringList(key + ".description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Anuncia tu llegada al servidor", "&7con un mensaje personalizado.");
                }
                loaded.put(key.toLowerCase(),
                        new JoinMessageModel(key.toLowerCase(), name, format, perm, quality, desc));
            }
        }
        this.registeredMessages = Collections.unmodifiableMap(loaded);
        plugin.getLogger().info("Cargados " + this.registeredMessages.size() + " mensajes de entrada.");
    }

    public Collection<JoinMessageModel> getAllMessages() {
        return Collections.unmodifiableCollection(registeredMessages.values());
    }

    public JoinMessageModel getMessage(String id) {
        if (id == null) return null;
        return registeredMessages.get(id.toLowerCase().trim());
    }

    public boolean hasPermission(Player player, JoinMessageModel model) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        if (model.getPermission().equalsIgnoreCase("none")) return true;
        return player.hasPermission(model.getPermission()) ||
               player.hasPermission("thundercosmetics.joinmessage." + model.getId().toLowerCase());
    }

    public boolean equipMessage(Player player, String msgId) {
        return equipMessage(player, msgId, false);
    }

    public boolean equipMessage(Player player, String msgId, boolean bypassPermission) {
        JoinMessageModel model = getMessage(msgId);
        if (model == null || (!bypassPermission && !hasPermission(player, model))) {
            return false;
        }
        activeMessages.put(player.getUniqueId(), model.getId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveJoinMessageId(model.getId());
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void clearMessage(Player player) {
        activeMessages.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveJoinMessageId(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void setCachedMessage(UUID uuid, String msgId) {
        if (msgId == null || msgId.isEmpty()) {
            activeMessages.remove(uuid);
        } else {
            activeMessages.put(uuid, msgId.toLowerCase());
        }
    }

    public void removePlayer(UUID uuid) {
        activeMessages.remove(uuid);
    }

    public String getActiveMessageId(UUID uuid) {
        return activeMessages.get(uuid);
    }

    public Component buildJoinBroadcast(Player player) {
        String id = activeMessages.get(player.getUniqueId());
        if (id == null) return null;
        JoinMessageModel model = getMessage(id);
        if (model == null || !hasPermission(player, model)) return null;

        String raw = model.getMessageFormat()
                .replace("{player}", player.getName());
        return ColorUtil.parseComponent(raw);
    }
}
