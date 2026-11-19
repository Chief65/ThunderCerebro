package com.thunderstudios.pets.pet;

import com.thunderstudios.pets.ThunderPetsPlugin;
import com.thunderstudios.pets.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PetManager {

    private final ThunderPetsPlugin plugin;
    private final Map<String, PetModel> models = new LinkedHashMap<>();
    private final Map<UUID, PetInstance> activePets = new ConcurrentHashMap<>();
    private final Map<UUID, PetModel> equippedModels = new ConcurrentHashMap<>();
    private final Map<UUID, BossBar> petBossBars = new ConcurrentHashMap<>();
    private final Set<UUID> pvpSuppressed = ConcurrentHashMap.newKeySet();

    private double smoothFactor = 0.25;
    private double maxFollowDistance = 20.0;
    private boolean hideInSpectator = true;

    public PetManager(ThunderPetsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadConfig() {
        despawnAll();
        models.clear();

        FileConfiguration config = plugin.getConfig();

        smoothFactor = config.getDouble("settings.smooth-factor", 0.25);
        maxFollowDistance = config.getDouble("settings.max-follow-distance", 20.0);
        hideInSpectator = config.getBoolean("settings.hide-in-spectator", true);

        ConfigurationSection petsSection = config.getConfigurationSection("pets");
        if (petsSection != null) {
            for (String key : petsSection.getKeys(false)) {
                ConfigurationSection sec = petsSection.getConfigurationSection(key);
                if (sec == null) continue;

                String name = sec.getString("name", "&eMascota");
                String permission = sec.getString("permission", "thunderpets.pet." + key.toLowerCase(Locale.ROOT));
                int slot = sec.getInt("gui.slot", 10);
                List<String> lore = sec.getStringList("gui.lore");

                String typeStr = sec.getString("type", "HEAD_ONLY");
                boolean halfBody = "HALF_BODY".equalsIgnoreCase(typeStr);
                String headTexture = sec.getString("head-texture", "");

                Material chestplateMat = null;
                Color chestplateColor = null;
                TrimPattern pattern = null;
                TrimMaterial trimMat = null;
                if (halfBody && sec.isConfigurationSection("chestplate")) {
                    String chestMatStr = sec.getString("chestplate.material", "NETHERITE_CHESTPLATE");
                    chestplateMat = Material.matchMaterial(chestMatStr);
                    if (chestplateMat == null) chestplateMat = Material.NETHERITE_CHESTPLATE;
                    chestplateColor = parseHexColor(sec.getString("chestplate.color", null));

                    String patStr = sec.getString("chestplate.trim-pattern", null);
                    pattern = (patStr != null && !patStr.isEmpty()) ? parseTrimPattern(patStr) : null;

                    String tmatStr = sec.getString("chestplate.trim-material", null);
                    trimMat = (tmatStr != null && !tmatStr.isEmpty()) ? parseTrimMaterial(tmatStr) : null;
                }

                Material mainHandMat = null;
                if (halfBody && sec.isString("main-hand")) {
                    mainHandMat = Material.matchMaterial(sec.getString("main-hand", "TOTEM_OF_UNDYING"));
                }

                double right = sec.getDouble("offset.right", 1.1);
                double behind = sec.getDouble("offset.behind", 0.5);
                double height = sec.getDouble("offset.height", 0.9);

                boolean bobbing = sec.getBoolean("bobbing.enabled", false);
                double amplitude = sec.getDouble("bobbing.amplitude", 0.1);
                double speed = sec.getDouble("bobbing.speed", 0.08);

                boolean particles = sec.getBoolean("particles.enabled", false);
                Particle particle = null;
                if (particles) {
                    try {
                        particle = Particle.valueOf(sec.getString("particles.type", "CHERRY_LEAVES"));
                    } catch (Exception e) {
                        particle = Particle.CHERRY_LEAVES;
                    }
                }
                int particleCount = sec.getInt("particles.count", 1);
                int particleInterval = sec.getInt("particles.interval-ticks", 3);
                double particleYOffset = sec.getDouble("particles.y-offset", halfBody ? 0.6 : 0.75);
                Color particleColor = parseHexColor(sec.getString("particles.color", null));
                String animationTheme = sec.getString("animation-theme", key);

                String qualityStr = sec.getString("quality", "SUPER");
                PetQuality quality = PetQuality.fromString(qualityStr);
                int phase = sec.getInt("phase", 1);
                int requiredLevel = sec.getInt("required-level", 1);

                PetModel model = new PetModel(
                        key, name, quality, phase, requiredLevel,
                        permission, slot, lore,
                        halfBody, headTexture,
                        chestplateMat, chestplateColor, pattern, trimMat,
                        mainHandMat,
                        right, behind, height,
                        bobbing, amplitude, speed,
                        particles, particle, particleCount, particleInterval,
                        particleYOffset, particleColor, animationTheme
                );

                models.put(key, model);
            }
        }
        plugin.getLogger().info("Se han cargado " + models.size() + " mascotas cosmeticas.");
    }

    private Color parseHexColor(String hex) {
        if (hex == null || hex.isEmpty()) return null;
        try {
            String clean = hex.startsWith("#") ? hex.substring(1) : hex;
            return Color.fromRGB(Integer.parseInt(clean, 16));
        } catch (Exception e) {
            return null;
        }
    }

    private TrimPattern parseTrimPattern(String pattern) {
        if (pattern == null) return TrimPattern.SILENCE;
        return switch (pattern.toUpperCase()) {
            case "SENTRY" -> TrimPattern.SENTRY;
            case "DUNE" -> TrimPattern.DUNE;
            case "COAST" -> TrimPattern.COAST;
            case "WILD" -> TrimPattern.WILD;
            case "WARD" -> TrimPattern.WARD;
            case "EYE" -> TrimPattern.EYE;
            case "VEX" -> TrimPattern.VEX;
            case "TIDE" -> TrimPattern.TIDE;
            case "SNOUT" -> TrimPattern.SNOUT;
            case "RIB" -> TrimPattern.RIB;
            case "SPIRE" -> TrimPattern.SPIRE;
            case "WAYFINDER" -> TrimPattern.WAYFINDER;
            case "SHAPER" -> TrimPattern.SHAPER;
            case "RAISER" -> TrimPattern.RAISER;
            case "HOST" -> TrimPattern.HOST;
            case "FLOW" -> TrimPattern.FLOW;
            case "BOLT" -> TrimPattern.BOLT;
            default -> TrimPattern.SILENCE;
        };
    }

    private TrimMaterial parseTrimMaterial(String mat) {
        if (mat == null) return TrimMaterial.GOLD;
        return switch (mat.toUpperCase()) {
            case "QUARTZ" -> TrimMaterial.QUARTZ;
            case "IRON" -> TrimMaterial.IRON;
            case "NETHERITE" -> TrimMaterial.NETHERITE;
            case "REDSTONE" -> TrimMaterial.REDSTONE;
            case "COPPER" -> TrimMaterial.COPPER;
            case "EMERALD" -> TrimMaterial.EMERALD;
            case "DIAMOND" -> TrimMaterial.DIAMOND;
            case "LAPIS" -> TrimMaterial.LAPIS;
            case "AMETHYST" -> TrimMaterial.AMETHYST;
            default -> TrimMaterial.GOLD;
        };
    }

    public boolean togglePet(Player player, String petId) {
        PetModel model = models.get(petId);
        if (model == null) return false;

        if (!player.hasPermission(model.getPermission())) {
            String prefix = plugin.getConfig().getString("messages.prefix", "&6&lMASCOTAS &8▸ ");
            String noPerm = plugin.getConfig().getString("messages.no-permission", "&cNo tienes permiso.");
            player.sendMessage(TextUtil.color(prefix + noPerm));
            return false;
        }

        UUID uuid = player.getUniqueId();
        PetModel prevEquipped = equippedModels.get(uuid);
        PetInstance current = activePets.remove(uuid);
        if (current != null) {
            current.despawnAnimated(plugin);
        }

        if (prevEquipped != null && prevEquipped.getId().equals(petId)) {
            equippedModels.remove(uuid);
            pvpSuppressed.remove(uuid);
            removePetAttributes(player);
            removeBossBar(uuid);
            String prefix = plugin.getConfig().getString("messages.prefix", "&6&lMASCOTAS &8▸ ");
            String msg = plugin.getConfig().getString("messages.pet-despawned", "&eHas guardado a tu mascota.");
            player.sendMessage(TextUtil.color(prefix + msg));
            return true;
        }

        equippedModels.put(uuid, model);
        applyPetAttributes(player);
        showOrUpdateBossBar(player, model, pvpSuppressed.contains(uuid));

        if (!pvpSuppressed.contains(uuid)) {
            PetInstance newPet = new PetInstance(player, model, smoothFactor, maxFollowDistance, hideInSpectator);
            activePets.put(uuid, newPet);
        }

        String prefix = plugin.getConfig().getString("messages.prefix", "&6&lMASCOTAS &8▸ ");
        String msg = plugin.getConfig().getString("messages.pet-summoned", "&aHas invocado a tu mascota %pet%&a.")
                .replace("%pet%", model.getName());
        player.sendMessage(TextUtil.color(prefix + msg));
        return true;
    }

    public void despawnPet(Player player) {
        UUID uuid = player.getUniqueId();
        PetModel hadEquipped = equippedModels.remove(uuid);
        pvpSuppressed.remove(uuid);
        PetInstance instance = activePets.remove(uuid);
        removePetAttributes(player);
        removeBossBar(uuid);
        if (instance != null) {
            instance.despawnAnimated(plugin);
        }
        if (hadEquipped != null || instance != null) {
            String prefix = plugin.getConfig().getString("messages.prefix", "&6&lMASCOTAS &8▸ ");
            String msg = plugin.getConfig().getString("messages.pet-despawned", "&eHas guardado a tu mascota.");
            player.sendMessage(TextUtil.color(prefix + msg));
        }
    }

    public void despawnSilently(UUID uuid) {
        equippedModels.remove(uuid);
        pvpSuppressed.remove(uuid);
        removeBossBar(uuid);
        PetInstance instance = activePets.remove(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            removePetAttributes(p);
        }
        if (instance != null) {
            instance.despawn();
        }
    }

    public void onEnterPvp(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        PetModel model = equippedModels.get(uuid);
        if (model == null) return;
        pvpSuppressed.add(uuid);
        PetInstance instance = activePets.remove(uuid);
        if (instance != null) {
            instance.despawnAnimated(plugin);
        }
        showOrUpdateBossBar(player, model, true);
    }

    public void onExitPvp(Player player) {
        if (player == null || !player.isOnline()) return;
        UUID uuid = player.getUniqueId();
        pvpSuppressed.remove(uuid);
        PetModel model = equippedModels.get(uuid);
        if (model == null) return;
        if (!activePets.containsKey(uuid)) {
            PetInstance newPet = new PetInstance(player, model, smoothFactor, maxFollowDistance, hideInSpectator);
            activePets.put(uuid, newPet);
        }
        showOrUpdateBossBar(player, model, false);
    }

    private void showOrUpdateBossBar(Player player, PetModel model, boolean inPvp) {
        UUID uuid = player.getUniqueId();
        String cleanName = model.getName()
                .replaceAll("(?i)&#[0-9a-f]{6}", "")
                .replaceAll("(?i)&[0-9a-fk-or]", "")
                .replaceAll("(?i)\\[Mascota\\]", "")
                .trim();
        String pvpSuffix = inPvp ? " &8[&cEn PvP&8]" : "";
        String title = TextUtil.color("&fMascota Activa: " + cleanName + pvpSuffix);
        BossBar bar = petBossBars.computeIfAbsent(uuid,
                k -> Bukkit.createBossBar(title, BarColor.PURPLE, BarStyle.SOLID));
        bar.setTitle(title);
        bar.setProgress(1.0);
        if (!bar.getPlayers().contains(player)) {
            bar.addPlayer(player);
        }
        bar.setVisible(true);
    }

    private void removeBossBar(UUID uuid) {
        BossBar bar = petBossBars.remove(uuid);
        if (bar != null) {
            bar.removeAll();
        }
    }

    public PetInstance getActivePet(Player player) {
        return activePets.get(player.getUniqueId());
    }

    public Map<String, PetModel> getModels() {
        return Collections.unmodifiableMap(models);
    }

    public void tickAll() {
        Iterator<Map.Entry<UUID, PetInstance>> it = activePets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PetInstance> entry = it.next();
            PetInstance pet = entry.getValue();
            if (!pet.isValid() || !pet.getPlayer().isOnline()) {
                pet.despawn();
                it.remove();
                continue;
            }
            pet.tick();
        }
    }

    public void despawnAll() {
        for (UUID uuid : new ArrayList<>(petBossBars.keySet())) {
            removeBossBar(uuid);
        }
        for (PetInstance pet : activePets.values()) {
            removePetAttributes(pet.getPlayer());
            pet.despawn();
        }
        activePets.clear();
        equippedModels.clear();
        pvpSuppressed.clear();
    }

    public void applyPetAttributes(Player player) {
        if (player == null || !player.isOnline()) return;
        removePetAttributes(player);
        addAttrModifier(player, Attribute.GENERIC_ATTACK_DAMAGE, "pet_damage", 1.5);
        addAttrModifier(player, Attribute.GENERIC_MOVEMENT_SPEED, "pet_speed", 0.015);
        addAttrModifier(player, Attribute.GENERIC_KNOCKBACK_RESISTANCE, "pet_kb", 0.05);
    }

    public void removePetAttributes(Player player) {
        if (player == null) return;
        removeAttrModifier(player, Attribute.GENERIC_ATTACK_DAMAGE, "pet_damage");
        removeAttrModifier(player, Attribute.GENERIC_MOVEMENT_SPEED, "pet_speed");
        removeAttrModifier(player, Attribute.GENERIC_KNOCKBACK_RESISTANCE, "pet_kb");
    }

    private void addAttrModifier(Player player, Attribute attr, String keyName, double amount) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        NamespacedKey key = new NamespacedKey(plugin, keyName);
        inst.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void removeAttrModifier(Player player, Attribute attr, String keyName) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        NamespacedKey key = new NamespacedKey(plugin, keyName);
        for (AttributeModifier mod : new ArrayList<>(inst.getModifiers())) {
            if (key.equals(mod.getKey())) {
                inst.removeModifier(mod);
            }
        }
    }
}
