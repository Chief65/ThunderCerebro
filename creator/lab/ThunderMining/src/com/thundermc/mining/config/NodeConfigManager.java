package com.thundermc.mining.config;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public class NodeConfigManager {

    private final ThunderMiningPlugin plugin;
    private final Map<String, MiningNodeType> nodeTypes = new LinkedHashMap<>();
    private final Map<String, MiningEventConfig> events = new LinkedHashMap<>();

    private int particleViewDistance = 28;
    private int particleIntervalTicks = 10;
    private String actionbarDrop = "";
    private String actionbarCooldown = "";
    private String inventoryFullMessage = "";

    public NodeConfigManager(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();
        nodeTypes.clear();

        particleViewDistance = Math.max(8, cfg.getInt("settings.particle-view-distance", 28));
        particleIntervalTicks = Math.max(2, cfg.getInt("settings.particle-interval-ticks", 10));
        actionbarDrop = cfg.getString("settings.actionbar-drop", "");
        actionbarCooldown = cfg.getString("settings.actionbar-cooldown", "");
        inventoryFullMessage = cfg.getString("settings.inventory-full-message", "");

        ConfigurationSection typesSec = cfg.getConfigurationSection("node-types");
        if (typesSec == null) return;

        for (String id : typesSec.getKeys(false)) {
            ConfigurationSection sec = typesSec.getConfigurationSection(id);
            if (sec == null) continue;

            Material sourceMat = parseMaterial(sec.getString("source-material", "EMERALD_BLOCK"), Material.EMERALD_BLOCK);
            Material blockMat = parseMaterial(sec.getString("block-material", "COAL_BLOCK"), Material.COAL_BLOCK);
            Material cooldownMat = parseMaterial(sec.getString("cooldown-material", "BEDROCK"), Material.BEDROCK);

            int cooldownSec = Math.max(1, sec.getInt("cooldown-seconds", 15));
            int minAmt = Math.max(1, sec.getInt("min-amount", 1));
            int maxAmt = Math.max(minAmt, sec.getInt("max-amount", minAmt));

            List<MiningNodeType.SoundSpec> sounds = new ArrayList<>();
            for (Map<?, ?> map : sec.getMapList("sounds")) {
                Object sObj = map.get("sound");
                if (sObj == null) continue;
                Sound sound = parseSound(String.valueOf(sObj));
                if (sound == null) continue;
                float vol = toFloat(map.get("volume"), 1.0f);
                float pMin = toFloat(map.get("pitch-min"), 1.0f);
                float pMax = Math.max(pMin, toFloat(map.get("pitch-max"), pMin));
                sounds.add(new MiningNodeType.SoundSpec(sound, vol, pMin, pMax));
            }

            boolean pEnabled = sec.getBoolean("particles.enabled", true);
            List<MiningNodeType.ParticleSpec> particles = new ArrayList<>();
            List<Map<?, ?>> effectList = sec.getMapList("particles.effects");
            if (!effectList.isEmpty()) {
                for (Map<?, ?> map : effectList) {
                    Particle pType = parseParticle(map.get("type") != null ? String.valueOf(map.get("type")) : "END_ROD", Particle.END_ROD);
                    int pCount = Math.max(1, toInt(map.get("count"), 2));
                    double pOffset = toDouble(map.get("offset"), 0.55);
                    double pSpeed = toDouble(map.get("speed"), 0.008);
                    double pChance = Math.max(0.01, Math.min(1.0, toDouble(map.get("chance"), 1.0)));
                    Particle.DustOptions dust = null;
                    if (pType == Particle.DUST) {
                        Color col = parseHexColor(map.get("color") != null ? String.valueOf(map.get("color")) : "#141414");
                        float size = toFloat(map.get("size"), 1.1f);
                        dust = new Particle.DustOptions(col, size);
                    }
                    particles.add(new MiningNodeType.ParticleSpec(pType, pCount, pOffset, pSpeed, pChance, dust));
                }
            } else if (sec.contains("particles.type")) {
                Particle pType = parseParticle(sec.getString("particles.type", "SNOWFLAKE"), Particle.SNOWFLAKE);
                int pCount = Math.max(1, sec.getInt("particles.count", 3));
                double pOffset = sec.getDouble("particles.offset", 0.55);
                double pSpeed = sec.getDouble("particles.speed", 0.008);
                double pChance = Math.max(0.01, Math.min(1.0, sec.getDouble("particles.chance", 1.0)));
                Particle.DustOptions dust = null;
                if (pType == Particle.DUST) {
                    Color col = parseHexColor(sec.getString("particles.color", "#141414"));
                    float size = (float) sec.getDouble("particles.size", 1.1);
                    dust = new Particle.DustOptions(col, size);
                }
                particles.add(new MiningNodeType.ParticleSpec(pType, pCount, pOffset, pSpeed, pChance, dust));
            }

            ItemStack drop = ItemBuilder.fromConfig(sec.getConfigurationSection("drop"));

            MiningNodeType type = new MiningNodeType(
                    id.toLowerCase(),
                    sourceMat,
                    blockMat,
                    cooldownMat,
                    cooldownSec,
                    minAmt,
                    maxAmt,
                    sounds,
                    pEnabled,
                    particles,
                    drop
            );
            nodeTypes.put(type.id(), type);
        }
        plugin.getLogger().info("Cargados " + nodeTypes.size() + " tipos de nodos de mineria.");
        loadEvents(cfg);
    }

    private void loadEvents(FileConfiguration cfg) {
        events.clear();
        ConfigurationSection evSec = cfg.getConfigurationSection("events.types");
        if (evSec == null) return;
        for (String id : evSec.getKeys(false)) {
            ConfigurationSection sec = evSec.getConfigurationSection(id);
            if (sec == null) continue;
            MiningEventConfig.EventType eType;
            try {
                eType = MiningEventConfig.EventType.valueOf(sec.getString("type", "MULTIPLIER").toUpperCase());
            } catch (IllegalArgumentException ignored) {
                eType = MiningEventConfig.EventType.MULTIPLIER;
            }
            String displayName = sec.getString("display-name", id);
            int duration = Math.max(10, sec.getInt("duration-seconds", 120));
            int mult = Math.max(1, sec.getInt("multiplier", 2));

            int specCount = Math.max(1, sec.getInt("special.count", 3));
            Material specMat = parseMaterial(sec.getString("special.material", "GOLD_BLOCK"), Material.GOLD_BLOCK);
            Particle specPart = parseParticle(sec.getString("special.particle", "TOTEM_OF_UNDYING"), Particle.TOTEM_OF_UNDYING);
            int specMin = Math.max(1, sec.getInt("special.min-amount", 1));
            int specMax = Math.max(specMin, sec.getInt("special.max-amount", specMin));
            ItemStack specReward = ItemBuilder.fromConfig(sec.getConfigurationSection("special.reward"));

            int bombCount = Math.max(1, sec.getInt("bombs.count", 5));
            Material bombMat = parseMaterial(sec.getString("bombs.material", "COAL_BLOCK"), Material.COAL_BLOCK);
            Particle bombPart = parseParticle(sec.getString("bombs.particle", "SMOKE"), Particle.SMOKE);
            double bombDmg = Math.max(0.0, sec.getDouble("bombs.damage", 10.0));

            MiningEventConfig ev = new MiningEventConfig(
                    id.toLowerCase(), eType, displayName, duration, mult,
                    specCount, specMat, specPart, specMin, specMax, specReward,
                    bombCount, bombMat, bombPart, bombDmg
            );
            events.put(ev.id(), ev);
        }
        plugin.getLogger().info("Cargados " + events.size() + " eventos de mineria.");
    }

    public MiningEventConfig getEvent(String id) {
        return id != null ? events.get(id.toLowerCase()) : null;
    }

    public Collection<MiningEventConfig> getAllEvents() {
        return Collections.unmodifiableCollection(events.values());
    }

    public Set<String> getEventIds() {
        return Collections.unmodifiableSet(events.keySet());
    }

    public MiningNodeType getType(String id) {
        if (id == null) return null;
        return nodeTypes.get(id.toLowerCase());
    }

    public Collection<MiningNodeType> getAllTypes() {
        return Collections.unmodifiableCollection(nodeTypes.values());
    }

    public Set<String> getTypeIds() {
        return Collections.unmodifiableSet(nodeTypes.keySet());
    }

    public int getParticleViewDistance() {
        return particleViewDistance;
    }

    public int getParticleIntervalTicks() {
        return particleIntervalTicks;
    }

    public String getActionbarDrop() {
        return actionbarDrop;
    }

    public String getActionbarCooldown() {
        return actionbarCooldown;
    }

    public String getInventoryFullMessage() {
        return inventoryFullMessage;
    }

    private Material parseMaterial(String name, Material def) {
        if (name == null) return def;
        Material mat = Material.matchMaterial(name.toUpperCase());
        return mat != null ? mat : def;
    }

    private Particle parseParticle(String name, Particle def) {
        if (name == null) return def;
        try {
            return Particle.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return def;
        }
    }

    private Color parseHexColor(String hex) {
        if (hex == null) return Color.fromRGB(20, 20, 20);
        String clean = hex.trim().replace("#", "");
        try {
            int rgb = Integer.parseInt(clean, 16);
            return Color.fromRGB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        } catch (NumberFormatException ignored) {
            return Color.fromRGB(20, 20, 20);
        }
    }

    private Sound parseSound(String raw) {
        String norm = raw.trim().toLowerCase().replace('_', '.');
        NamespacedKey key = NamespacedKey.minecraft(norm);
        Sound byKey = Registry.SOUNDS.get(key);
        if (byKey != null) return byKey;
        try {
            return Sound.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private float toFloat(Object o, float def) {
        if (o instanceof Number n) return n.floatValue();
        if (o != null) {
            try {
                return Float.parseFloat(String.valueOf(o));
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private double toDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o != null) {
            try {
                return Double.parseDouble(String.valueOf(o));
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private int toInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        if (o != null) {
            try {
                return Integer.parseInt(String.valueOf(o));
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }
}
