package com.thunderstudios.bosses.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

public class BossDefinition {

    private final String id;
    private final String displayName;
    private final String description;
    private final String mobType;
    private final double maxHealth;
    private final int spawnIntervalSeconds;
    private final int combatTimeLimitSeconds;
    private final String cinematicId;
    private final double cinematicRadius;
    private Location spawnLocation;

    private final Map<String, List<String>> fightRewardCommands = new HashMap<>();
    private final Map<String, String> fightRewardTitles = new HashMap<>();

    private final Map<String, List<String>> weeklyRewardCommands = new HashMap<>();
    private final Map<String, String> weeklyRewardTitles = new HashMap<>();

    public BossDefinition(String id, ConfigurationSection sec) {
        this.id = id.toLowerCase();
        this.displayName = sec.getString("display_name", "&c" + id);
        this.description = sec.getString("description", "&7Jefe de ThunderMC");
        this.mobType = sec.getString("mob_type", "native:WARDEN");
        this.maxHealth = sec.getDouble("max_health", 1000.0);
        this.spawnIntervalSeconds = sec.getInt("spawn_interval_seconds", 3600);
        this.combatTimeLimitSeconds = sec.getInt("combat_time_limit_seconds", 600);
        this.cinematicId = sec.getString("cinematic_id", "boss_summon");
        this.cinematicRadius = sec.getDouble("cinematic_radius", 35.0);

        ConfigurationSection locSec = sec.getConfigurationSection("spawn_location");
        if (locSec != null) {
            World w = Bukkit.getWorld(locSec.getString("world", "Builds"));
            double x = locSec.getDouble("x", 0.0);
            double y = locSec.getDouble("y", 100.0);
            double z = locSec.getDouble("z", 0.0);
            float yaw = (float) locSec.getDouble("yaw", 0.0);
            float pitch = (float) locSec.getDouble("pitch", 0.0);
            this.spawnLocation = new Location(w, x, y, z, yaw, pitch);
        } else {
            this.spawnLocation = null;
        }

        // Cargar recompensas de combate
        ConfigurationSection rewSec = sec.getConfigurationSection("rewards");
        if (rewSec != null) {
            for (String key : rewSec.getKeys(false)) {
                ConfigurationSection tierSec = rewSec.getConfigurationSection(key);
                if (tierSec != null) {
                    fightRewardTitles.put(key.toLowerCase(), tierSec.getString("title", "&aRecompensa"));
                    fightRewardCommands.put(key.toLowerCase(), tierSec.getStringList("commands"));
                }
            }
        }

        // Cargar recompensas semanales
        ConfigurationSection weekSec = sec.getConfigurationSection("weekly_rewards");
        if (weekSec != null) {
            for (String key : weekSec.getKeys(false)) {
                ConfigurationSection tierSec = weekSec.getConfigurationSection(key);
                if (tierSec != null) {
                    weeklyRewardTitles.put(key.toLowerCase(), tierSec.getString("title", "&6Recompensa Semanal"));
                    weeklyRewardCommands.put(key.toLowerCase(), tierSec.getStringList("commands"));
                }
            }
        }
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public String getMobType() {
        return mobType;
    }

    public double getMaxHealth() {
        return maxHealth;
    }

    public int getSpawnIntervalSeconds() {
        return spawnIntervalSeconds;
    }

    public int getCombatTimeLimitSeconds() {
        return combatTimeLimitSeconds;
    }

    public String getCinematicId() {
        return cinematicId;
    }

    public double getCinematicRadius() {
        return cinematicRadius;
    }

    public Location getSpawnLocation() {
        return spawnLocation;
    }

    public void setSpawnLocation(Location spawnLocation) {
        this.spawnLocation = spawnLocation;
    }

    public List<String> getFightRewardCommands(String tier) {
        return fightRewardCommands.getOrDefault(tier.toLowerCase(), Collections.emptyList());
    }

    public String getFightRewardTitle(String tier) {
        return fightRewardTitles.getOrDefault(tier.toLowerCase(), "&aRecompensa");
    }

    public List<String> getWeeklyRewardCommands(String tier) {
        return weeklyRewardCommands.getOrDefault(tier.toLowerCase(), Collections.emptyList());
    }

    public String getWeeklyRewardTitle(String tier) {
        return weeklyRewardTitles.getOrDefault(tier.toLowerCase(), "&6Recompensa Semanal");
    }
}
