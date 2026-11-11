package com.thunderstudios.bosses.config;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.BossDefinition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;

public class BossConfigManager {

    private final ThunderBossesPlugin plugin;
    private final Map<String, BossDefinition> bosses = new HashMap<>();
    private int weeklySeasonDays = 7;

    public BossConfigManager(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();

        weeklySeasonDays = config.getInt("settings.weekly_season_days", 7);

        bosses.clear();
        ConfigurationSection bossSec = config.getConfigurationSection("bosses");
        if (bossSec != null) {
            for (String key : bossSec.getKeys(false)) {
                ConfigurationSection sec = bossSec.getConfigurationSection(key);
                if (sec != null) {
                    BossDefinition def = new BossDefinition(key, sec);
                    bosses.put(key.toLowerCase(), def);
                }
            }
        }
        plugin.getLogger().info("Cargadas " + bosses.size() + " definiciones de jefes.");
    }

    public BossDefinition getBoss(String id) {
        if (id == null) return null;
        return bosses.get(id.toLowerCase());
    }

    public Collection<BossDefinition> getAllBosses() {
        return Collections.unmodifiableCollection(bosses.values());
    }

    public int getWeeklySeasonDays() {
        return weeklySeasonDays;
    }
}
