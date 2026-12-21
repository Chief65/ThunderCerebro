package com.thunderstudios.camps.config;

import com.thunderstudios.camps.ThunderCampsPlugin;
import com.thunderstudios.camps.model.CampModels.CampData;
import com.thunderstudios.camps.model.CampModels.MobSpec;
import com.thunderstudios.camps.model.CampModels.RewardEntry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.thunderstudios.camps.util.TextUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class CampConfig {

    private final ThunderCampsPlugin plugin;
    private File campsFile;
    private YamlConfiguration campsYaml;

    public boolean schedulerEnabled;
    public int intervalMinutes;
    public int minPlayers;
    public int maxActiveCamps;
    public int timeoutMinutes;

    public double activationRadius;
    public double spawnRadius;
    public double leashRadius;
    public double bossbarRadius;
    public int waveTransitionSeconds;
    public int glowRemainingThreshold;

    public Material chestMaterial;
    public int despawnAfterUnlockSeconds;
    public int despawnAfterEmptySeconds;

    public String prefix;
    public String msgCampSpawned;
    public String msgWaveStart;
    public String msgMinibossStart;
    public String msgWaveCleared;
    public String msgChestLocked;
    public String msgChestUnlocked;
    public String msgCampTimeout;

    public String valeriaHeadTag = "<head:Valeria> ";
    public int valeriaCharsPerTick = 1;
    public final List<DialoguePart> valeriaDialogue = new ArrayList<>();

    public static class DialoguePart {
        public final String rawText;
        public final String soundName;
        public final float volume;
        public final float pitch;
        public final int holdTicks;

        public DialoguePart(String rawText, String soundName, float volume, float pitch, int holdTicks) {
            this.rawText = rawText;
            this.soundName = soundName;
            this.volume = volume;
            this.pitch = pitch;
            this.holdTicks = Math.max(15, holdTicks);
        }
    }

    public List<String> holoIdleLines = new ArrayList<>();
    public List<String> holoWaitingLines = new ArrayList<>();
    public List<String> holoWaveLines = new ArrayList<>();
    public List<String> holoMinibossLines = new ArrayList<>();
    public List<String> holoTransitionLines = new ArrayList<>();
    public List<String> holoUnlockedLines = new ArrayList<>();

    public final List<MobSpec> defaultWave1 = new ArrayList<>();
    public final List<MobSpec> defaultWave2 = new ArrayList<>();
    public final List<MobSpec> defaultWave3 = new ArrayList<>();

    public final List<RewardEntry> defaultRewards = new ArrayList<>();
    public final List<String> defaultRewardCommands = new ArrayList<>();
    public String rewardGuiTitle = "&6✦ Botín del Campamento ✦";

    private YamlConfiguration itemEditDb;

    public final Map<String, CampData> camps = new LinkedHashMap<>();

    public CampConfig(ThunderCampsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        schedulerEnabled = cfg.getBoolean("scheduler.enabled", true);
        intervalMinutes = Math.max(1, cfg.getInt("scheduler.interval-minutes", 30));
        minPlayers = Math.max(0, cfg.getInt("scheduler.min-players", 1));
        maxActiveCamps = cfg.getInt("scheduler.max-active-camps", 0);
        timeoutMinutes = Math.max(1, cfg.getInt("scheduler.timeout-minutes", 15));

        activationRadius = cfg.getDouble("combat.activation-radius", 24.0);
        spawnRadius = cfg.getDouble("combat.spawn-radius", 6.0);
        leashRadius = cfg.getDouble("combat.leash-radius", 35.0);
        bossbarRadius = cfg.getDouble("combat.bossbar-radius", 48.0);
        waveTransitionSeconds = Math.max(1, cfg.getInt("combat.wave-transition-seconds", 3));
        glowRemainingThreshold = Math.max(0, cfg.getInt("combat.glow-remaining-threshold", 3));

        String matName = cfg.getString("chest.material", "CHEST").toUpperCase();
        Material parsedMat = Material.matchMaterial(matName);
        chestMaterial = (parsedMat != null && parsedMat.isBlock()) ? parsedMat : Material.CHEST;
        despawnAfterUnlockSeconds = Math.max(10, cfg.getInt("chest.despawn-after-unlock-seconds", 90));
        despawnAfterEmptySeconds = Math.max(2, cfg.getInt("chest.despawn-after-empty-seconds", 5));

        prefix = cfg.getString("messages.prefix", "<gold><bold>[Campamentos]</bold></gold> ");
        msgCampSpawned = cfg.getString("messages.camp-spawned", "");
        msgWaveStart = cfg.getString("messages.wave-start", "");
        msgMinibossStart = cfg.getString("messages.miniboss-start", "");
        msgWaveCleared = cfg.getString("messages.wave-cleared", "");
        msgChestLocked = cfg.getString("messages.chest-locked", "");
        msgChestUnlocked = cfg.getString("messages.chest-unlocked", "");
        msgCampTimeout = cfg.getString("messages.camp-timeout", "");

        valeriaHeadTag = cfg.getString("valeria-dialogue.head-tag", "<head:Valeria> ");
        valeriaCharsPerTick = Math.max(1, cfg.getInt("valeria-dialogue.chars-per-tick", 1));
        valeriaDialogue.clear();
        List<Map<?, ?>> parts = cfg.getMapList("valeria-dialogue.parts");
        for (Map<?, ?> map : parts) {
            Object txtObj = map.get("text");
            if (txtObj == null) continue;
            String text = String.valueOf(txtObj);
            String sound = map.containsKey("sound") ? String.valueOf(map.get("sound")) : "ENTITY_ILLUSIONER_CAST_SPELL";
            float vol = (float) getDouble(map, "volume", 0.9);
            float pitch = (float) getDouble(map, "pitch", 1.25);
            int hold = getInt(map, "hold-ticks", 40);
            valeriaDialogue.add(new DialoguePart(text, sound, vol, pitch, hold));
        }
        if (valeriaDialogue.isEmpty()) {
            valeriaDialogue.add(new DialoguePart("&d&lValeria &8» &f¡Cuidado, &e%player%&f!", "ENTITY_ILLUSIONER_CAST_SPELL", 0.85f, 1.25f, 30));
            valeriaDialogue.add(new DialoguePart("&d&lValeria &8» &fEstos campamentos son del malvado &4&lJack&f.", "ENTITY_VILLAGER_AMBIENT", 0.9f, 1.25f, 40));
            valeriaDialogue.add(new DialoguePart("&d&lValeria &8» &fDerrota sus &c3 hordas &fpara abrir el &6cofre&f.", "BLOCK_AMETHYST_BLOCK_CHIME", 0.95f, 1.15f, 45));
        }

        holoIdleLines = loadLines(cfg, "holograms.idle-lines", List.of(
                "&6⚔ &lCAMPAMENTO: &f%camp%",
                "&7Sin horda activa",
                "&ePróxima horda en: &a%time%"
        ));
        holoWaitingLines = loadLines(cfg, "holograms.waiting-lines", List.of(
                "&6⚔ &lCAMPAMENTO: &f%camp%",
                "&c🔒 Cofre Sellado",
                "&7Acércate o haz clic para iniciar"
        ));
        holoWaveLines = loadLines(cfg, "holograms.wave-lines", List.of(
                "&6⚔ &lCAMPAMENTO: &f%camp%",
                "&c🔒 Cofre Sellado &8| &e%state%",
                "&fEnemigos restantes: &c%remaining%"
        ));
        holoMinibossLines = loadLines(cfg, "holograms.miniboss-lines", List.of(
                "&6⚔ &lCAMPAMENTO: &f%camp%",
                "&c🔒 Cofre Sellado",
                "&4☠ MINI JEFE ACTIVO &8(&c%remaining%&8)"
        ));
        holoTransitionLines = loadLines(cfg, "holograms.transition-lines", List.of(
                "&6⚔ &lCAMPAMENTO: &f%camp%",
                "&e⏳ Siguiente horda en camino..."
        ));
        holoUnlockedLines = loadLines(cfg, "holograms.unlocked-lines", List.of(
                "&a🔓 &l¡COFRE DESBLOQUEADO!",
                "&eHaz clic derecho para reclamar"
        ));

        defaultWave1.clear();
        defaultWave2.clear();
        defaultWave3.clear();
        loadMobList(cfg.getMapList("waves.wave1"), defaultWave1);
        loadMobList(cfg.getMapList("waves.wave2"), defaultWave2);
        loadMobList(cfg.getMapList("waves.wave3"), defaultWave3);

        defaultRewards.clear();
        defaultRewardCommands.clear();
        loadItemEditDb();
        rewardGuiTitle = cfg.getString("default-rewards.title", "&6✦ Botín del Campamento ✦");
        loadRewardsFromSection(cfg.getConfigurationSection("default-rewards"), defaultRewards, defaultRewardCommands);

        loadCampsFile();
    }

    public void loadItemEditDb() {
        File ieFile = new File(plugin.getDataFolder().getParentFile(), "ItemEdit/database/server-database.yml");
        if (ieFile.exists()) {
            itemEditDb = YamlConfiguration.loadConfiguration(ieFile);
        } else {
            itemEditDb = null;
        }
    }

    public ItemStack getItemEditStack(String id) {
        if (itemEditDb == null || id == null || id.isEmpty()) return null;
        return itemEditDb.getItemStack(id + ".item");
    }

    private void loadMobList(List<Map<?, ?>> rawList, List<MobSpec> target) {
        if (rawList == null) return;
        for (Map<?, ?> map : rawList) {
            Object typeObj = map.get("type");
            if (typeObj == null) continue;
            String rawType = String.valueOf(typeObj).trim();
            boolean isMythic = rawType.toLowerCase().startsWith("mythic:");
            EntityType vanillaType = EntityType.ZOMBIE;
            if (!isMythic) {
                try {
                    vanillaType = EntityType.valueOf(rawType.toUpperCase());
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("[ThunderCamps] EntityType desconocido en config: " + rawType);
                    continue;
                }
            }

            int amount = getInt(map, "amount", 1);
            String name = map.containsKey("name") ? String.valueOf(map.get("name")) : "";
            double health = getDouble(map, "health", 20.0);
            int speed = getInt(map, "speed-amplifier", -1);
            int damage = getInt(map, "damage-amplifier", -1);
            int resistance = getInt(map, "resistance-amplifier", -1);
            boolean glowing = getBoolean(map, "glowing", false);
            boolean isMiniboss = getBoolean(map, "is-miniboss", false);

            target.add(new MobSpec(rawType, isMythic, vanillaType, amount, name,
                    health, speed, damage, resistance, glowing, isMiniboss));
        }
    }

    private void loadRewardsFromSection(ConfigurationSection sec, List<RewardEntry> outItems, List<String> outCmds) {
        if (sec == null) return;
        List<Map<?, ?>> itemMaps = sec.getMapList("items");
        for (Map<?, ?> map : itemMaps) {
            int min = getInt(map, "min", 1);
            int max = getInt(map, "max", min);
            double chance = getDouble(map, "chance", 1.0);
            double decay = getDouble(map, "weighted-decay", 1.0);
            String command = map.containsKey("command") ? String.valueOf(map.get("command")) : null;

            if (map.containsKey("itemedit")) {
                String ieId = String.valueOf(map.get("itemedit"));
                ItemStack ieStack = getItemEditStack(ieId);
                if (ieStack != null) {
                    outItems.add(new RewardEntry(ieStack, min, max, chance, ieId, command, decay));
                } else {
                    plugin.getLogger().warning("[ThunderCamps] ItemEdit ID no encontrado en server-database.yml: " + ieId);
                }
                continue;
            }

            if (map.containsKey("itemstack") && map.get("itemstack") instanceof ItemStack stack) {
                outItems.add(new RewardEntry(stack, min, max, chance, null, command, decay));
                continue;
            }

            if (map.containsKey("material")) {
                Material mat = Material.matchMaterial(String.valueOf(map.get("material")).toUpperCase());
                if (mat != null && mat != Material.AIR) {
                    ItemStack stack = new ItemStack(mat, 1);
                    ItemMeta meta = stack.getItemMeta();
                    if (meta != null) {
                        if (map.containsKey("name")) {
                            meta.displayName(TextUtil.legacy(String.valueOf(map.get("name"))));
                        }
                        if (map.get("lore") instanceof List<?> rawLore) {
                            List<net.kyori.adventure.text.Component> loreComp = new ArrayList<>();
                            for (Object line : rawLore) {
                                loreComp.add(TextUtil.legacy(String.valueOf(line)));
                            }
                            meta.lore(loreComp);
                        }
                        stack.setItemMeta(meta);
                    }
                    outItems.add(new RewardEntry(stack, min, max, chance, null, command, decay));
                }
            }
        }
        // Tambien soporta seccion indexada custom-items (guardada por /camp addreward o /camp additemedit)
        ConfigurationSection customSec = sec.getConfigurationSection("custom-items");
        if (customSec != null) {
            for (String key : customSec.getKeys(false)) {
                int min = customSec.getInt(key + ".min", 1);
                int max = customSec.getInt(key + ".max", min);
                double chance = customSec.getDouble(key + ".chance", 1.0);
                String command = customSec.getString(key + ".command", null);
                String ieId = customSec.getString(key + ".itemedit", null);

                if (ieId != null && !ieId.isEmpty()) {
                    ItemStack ieStack = getItemEditStack(ieId);
                    if (ieStack != null) {
                        outItems.add(new RewardEntry(ieStack, min, max, chance, ieId, command));
                        continue;
                    }
                }

                ItemStack stack = customSec.getItemStack(key + ".item");
                if (stack != null && stack.getType() != Material.AIR) {
                    outItems.add(new RewardEntry(stack, min, max, chance, ieId, command));
                }
            }
        }

        if (sec.isList("commands")) {
            outCmds.addAll(sec.getStringList("commands"));
        }
    }

    private void loadCampsFile() {
        campsFile = new File(plugin.getDataFolder(), "camps.yml");
        if (!campsFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                campsFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("No se pudo crear camps.yml: " + e.getMessage());
            }
        }
        campsYaml = YamlConfiguration.loadConfiguration(campsFile);
        camps.clear();

        ConfigurationSection root = campsYaml.getConfigurationSection("camps");
        if (root == null) return;

        for (String id : root.getKeys(false)) {
            ConfigurationSection sec = root.getConfigurationSection(id);
            if (sec == null) continue;

            CampData data = new CampData(id);
            data.displayName = sec.getString("display-name", id);
            data.intervalMinutes = sec.getInt("interval-minutes", -1);
            data.spawnLocation = readLocation(sec.getConfigurationSection("spawn"));
            data.chestLocation = readLocation(sec.getConfigurationSection("chest"));
            loadRewardsFromSection(sec.getConfigurationSection("rewards"), data.customRewards, data.customCommands);
            camps.put(id.toLowerCase(), data);
        }
    }

    public void saveCamps() {
        if (campsYaml == null) return;
        campsYaml.set("camps", null);
        for (CampData data : camps.values()) {
            String base = "camps." + data.id;
            campsYaml.set(base + ".display-name", data.displayName);
            if (data.intervalMinutes > 0) {
                campsYaml.set(base + ".interval-minutes", data.intervalMinutes);
            }
            writeLocation(campsYaml, base + ".spawn", data.spawnLocation);
            writeLocation(campsYaml, base + ".chest", data.chestLocation);

            if (!data.customCommands.isEmpty()) {
                campsYaml.set(base + ".rewards.commands", data.customCommands);
            }
            if (!data.customRewards.isEmpty()) {
                int idx = 0;
                for (RewardEntry entry : data.customRewards) {
                    String path = base + ".rewards.custom-items.item_" + idx;
                    if (entry.itemEditId != null && !entry.itemEditId.isEmpty()) {
                        campsYaml.set(path + ".itemedit", entry.itemEditId);
                    } else {
                        campsYaml.set(path + ".item", entry.item);
                    }
                    if (entry.command != null && !entry.command.isEmpty()) {
                        campsYaml.set(path + ".command", entry.command);
                    }
                    campsYaml.set(path + ".min", entry.minAmount);
                    campsYaml.set(path + ".max", entry.maxAmount);
                    campsYaml.set(path + ".chance", entry.chance);
                    idx++;
                }
            }
        }
        try {
            campsYaml.save(campsFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Error guardando camps.yml: " + e.getMessage());
        }
    }

    public void addDefaultCustomReward(ItemStack hand, double chance, int min, int max) {
        FileConfiguration cfg = plugin.getConfig();
        String base = "default-rewards.custom-items";
        ConfigurationSection sec = cfg.getConfigurationSection(base);
        int idx = (sec == null) ? 0 : sec.getKeys(false).size();
        String key = "item_" + System.currentTimeMillis() + "_" + idx;

        ItemStack clone = hand.clone();
        clone.setAmount(1);
        cfg.set(base + "." + key + ".item", clone);
        cfg.set(base + "." + key + ".min", min);
        cfg.set(base + "." + key + ".max", max);
        cfg.set(base + "." + key + ".chance", chance);
        plugin.saveConfig();

        defaultRewards.add(new RewardEntry(clone, min, max, chance));
    }

    public void addDefaultItemEditReward(String itemEditId, ItemStack resolved, double chance, int min, int max) {
        FileConfiguration cfg = plugin.getConfig();
        String base = "default-rewards.custom-items";
        ConfigurationSection sec = cfg.getConfigurationSection(base);
        int idx = (sec == null) ? 0 : sec.getKeys(false).size();
        String key = "ie_" + System.currentTimeMillis() + "_" + idx;

        cfg.set(base + "." + key + ".itemedit", itemEditId);
        cfg.set(base + "." + key + ".min", min);
        cfg.set(base + "." + key + ".max", max);
        cfg.set(base + "." + key + ".chance", chance);
        plugin.saveConfig();

        defaultRewards.add(new RewardEntry(resolved, min, max, chance, itemEditId, null));
    }

    private Location readLocation(ConfigurationSection sec) {
        if (sec == null) return null;
        String worldName = sec.getString("world");
        if (worldName == null) return null;
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        double x = sec.getDouble("x");
        double y = sec.getDouble("y");
        double z = sec.getDouble("z");
        float yaw = (float) sec.getDouble("yaw", 0.0);
        float pitch = (float) sec.getDouble("pitch", 0.0);
        return new Location(world, x, y, z, yaw, pitch);
    }

    private void writeLocation(YamlConfiguration yaml, String path, Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        yaml.set(path + ".world", loc.getWorld().getName());
        yaml.set(path + ".x", loc.getX());
        yaml.set(path + ".y", loc.getY());
        yaml.set(path + ".z", loc.getZ());
        yaml.set(path + ".yaw", loc.getYaw());
        yaml.set(path + ".pitch", loc.getPitch());
    }

    private List<String> loadLines(FileConfiguration cfg, String path, List<String> def) {
        List<String> list = cfg.getStringList(path);
        return (list == null || list.isEmpty()) ? def : list;
    }

    private int getInt(Map<?, ?> map, String key, int def) {
        Object o = map.get(key);
        return (o instanceof Number n) ? n.intValue() : def;
    }

    private double getDouble(Map<?, ?> map, String key, double def) {
        Object o = map.get(key);
        return (o instanceof Number n) ? n.doubleValue() : def;
    }

    private boolean getBoolean(Map<?, ?> map, String key, boolean def) {
        Object o = map.get(key);
        return (o instanceof Boolean b) ? b : def;
    }
}
