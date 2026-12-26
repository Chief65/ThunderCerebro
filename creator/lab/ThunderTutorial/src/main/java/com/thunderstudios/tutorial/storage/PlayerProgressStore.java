package com.thunderstudios.tutorial.storage;

import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerProgressStore {

    public enum Stage {
        NEW,
        CINEMATIC,
        CRYPT_INTRO,
        CRYPT_COMBAT,
        REFUGE_ARRIVAL,
        REFUGE_MINE,
        REFUGE_FORGE_MONEY,
        REFUGE_FORGE_UPGRADE,
        REFUGE_PORTAL,
        COMPLETED
    }

    private final ThunderTutorialPlugin plugin;
    private final File file;
    private FileConfiguration data;
    private final Map<UUID, Stage> cache = new ConcurrentHashMap<>();

    public PlayerProgressStore(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("No se pudo crear players.yml: " + e.getMessage());
            }
        }
        this.data = YamlConfiguration.loadConfiguration(file);
        cache.clear();
    }

    public Stage getStage(UUID uuid) {
        return cache.computeIfAbsent(uuid, id -> {
            String raw = data.getString("players." + id + ".stage", Stage.NEW.name());
            try {
                return Stage.valueOf(raw);
            } catch (IllegalArgumentException e) {
                return Stage.NEW;
            }
        });
    }

    public void setStage(UUID uuid, Stage stage) {
        cache.put(uuid, stage);
        data.set("players." + uuid + ".stage", stage.name());
        saveAsync();
    }

    public void saveSync() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Error guardando players.yml: " + e.getMessage());
        }
    }

    private void saveAsync() {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::saveSync);
    }
}
