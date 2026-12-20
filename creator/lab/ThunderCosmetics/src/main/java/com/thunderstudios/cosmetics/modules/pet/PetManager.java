package com.thunderstudios.cosmetics.modules.pet;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.HeadUtil;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PetManager {

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, PetModel> registeredPets = Collections.emptyMap();
    private final Map<UUID, PetInstance> activePets = new ConcurrentHashMap<>();

    private double smoothFactor = 0.25;
    private double maxFollowDistance = 20.0;
    private boolean hideInSpectator = true;
    private long tickInterval = 2L;

    public PetManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public long getTickInterval() {
        return tickInterval;
    }

    public void loadPets() {
        Map<String, PetModel> loaded = new LinkedHashMap<>();
        File file = new File(plugin.getDataFolder(), "miniaturas/miniaturas.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("miniaturas/miniaturas.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);

        smoothFactor = config.getDouble("settings.smooth-factor", 0.25);
        maxFollowDistance = config.getDouble("settings.max-follow-distance", 20.0);
        hideInSpectator = config.getBoolean("settings.hide-in-spectator", true);
        tickInterval = Math.max(1L, config.getLong("settings.tick-interval", 2L));

        ConfigurationSection section = config.getConfigurationSection("pets");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection p = section.getConfigurationSection(key);
                if (p == null) continue;

                String name = p.getString("name", key);
                PetQuality quality = PetQuality.fromString(p.getString("quality", "SUPER"));
                int phase = p.getInt("phase", 1);
                int reqLevel = p.getInt("required-level", 1);
                String perm = p.getString("permission", "thundercosmetics.pet." + key);
                int slot = p.getInt("gui.slot", 0);
                List<String> lore = p.getStringList("gui.lore");
                List<String> desc = p.getStringList("description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Miniatura cosmetica que te sigue", "&7en todo momento por el servidor.");
                }

                boolean halfBody = p.getBoolean("model.half-body", false) || "HALF_BODY".equalsIgnoreCase(p.getString("type"));
                String texture = p.getString("model.head-texture", p.getString("head-texture", ""));

                String cMat = p.getString("model.chestplate.material", p.getString("chestplate.material"));
                String cCol = p.getString("model.chestplate.color", p.getString("chestplate.color"));
                String cPat = p.getString("model.chestplate.trim-pattern", p.getString("chestplate.trim-pattern"));
                String cTrim = p.getString("model.chestplate.trim-material", p.getString("chestplate.trim-material"));
                String hMat = p.getString("model.main-hand.material", p.getString("main-hand"));
                String hTex = p.getString("model.main-hand.texture", p.getString("main-hand-texture", ""));
                double hScale = p.getDouble("model.main-hand.scale", p.getDouble("main-hand-scale", 0.0));

                Material chestMat = parseMaterial(cMat);
                Color chestColor = parseColor(cCol);
                TrimPattern pattern = parseTrimPattern(cPat);
                TrimMaterial trimMat = parseTrimMaterial(cTrim);
                Material handMat = parseMaterial(hMat);

                double offRight = p.getDouble("position.offset-right", p.getDouble("offset.right", 0.7));
                double offBehind = p.getDouble("position.offset-behind", p.getDouble("offset.behind", 0.5));
                double offHeight = p.getDouble("position.offset-height", p.getDouble("offset.height", 0.2));

                boolean bobbing = p.getBoolean("animation.bobbing", p.getBoolean("bobbing.enabled", true));
                double bobAmp = p.getDouble("animation.amplitude", p.getDouble("bobbing.amplitude", 0.08));
                double bobSpeed = p.getDouble("animation.speed", p.getDouble("bobbing.speed", 0.1));

                boolean particles = p.getBoolean("particles.enabled", false);
                Particle part = parseParticle(p.getString("particles.type"));
                int partCount = p.getInt("particles.count", 1);
                int partInterval = p.getInt("particles.interval", p.getInt("particles.interval-ticks", 5));

                PetModel model = new PetModel(key, name, quality, phase, reqLevel, perm, slot, lore, desc,
                        halfBody, texture, chestMat, chestColor, pattern, trimMat, handMat, hTex, hScale,
                        offRight, offBehind, offHeight, bobbing, bobAmp, bobSpeed,
                        particles, part, partCount, partInterval);

                loaded.put(key.toLowerCase(), model);
            }
        }
        this.registeredPets = Collections.unmodifiableMap(loaded);
        plugin.getLogger().info("Cargadas " + registeredPets.size() + " miniaturas cosmeticas.");
        org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(plugin, this::exportGeyserCustomSkulls);
    }

    /**
     * Generates a Geyser custom_mappings skull file (geyser-custom-skulls.json)
     * containing all skin hashes used by configured miniature heads and hand items.
     */
    public void exportGeyserCustomSkulls() {
        Set<String> hashes = new LinkedHashSet<>();
        for (PetModel model : registeredPets.values()) {
            String headHash = HeadUtil.extractSkinHash(model.getHeadTexture());
            if (headHash != null) {
                hashes.add(headHash);
            }
            String handHash = HeadUtil.extractSkinHash(model.getMainHandTexture());
            if (handHash != null) {
                hashes.add(handHash);
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"format_version\": 1,\n");
        sb.append("  \"skulls\": {\n");
        sb.append("    \"username\": [],\n");
        sb.append("    \"uuid\": [],\n");
        sb.append("    \"profile\": [],\n");
        sb.append("    \"skin_hash\": [\n");
        int i = 0;
        for (String hash : hashes) {
            sb.append("      \"").append(hash).append("\"");
            if (++i < hashes.size()) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append("    ]\n");
        sb.append("  }\n");
        sb.append("}\n");

        File outFile = new File(plugin.getDataFolder(), "geyser-custom-skulls.json");
        try {
            if (outFile.getParentFile() != null) {
                outFile.getParentFile().mkdirs();
            }
            Files.writeString(outFile.toPath(), sb.toString(), StandardCharsets.UTF_8);
            plugin.getLogger().info("Exportados " + hashes.size() + " skin_hash de miniaturas para Geyser en " + outFile.getName());
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo exportar geyser-custom-skulls.json: " + e.getMessage());
        }
    }

    public Collection<PetModel> getAllPets() {
        return Collections.unmodifiableCollection(registeredPets.values());
    }

    public PetModel getPet(String id) {
        if (id == null) return null;
        return registeredPets.get(id.toLowerCase());
    }

    public boolean hasPermission(Player player, PetModel model) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        if (model.getPermission().equalsIgnoreCase("none")) return true;
        return player.hasPermission(model.getPermission()) ||
               player.hasPermission("thundercosmetics.pet." + model.getId().toLowerCase()) ||
               player.hasPermission("thunderpets.pet." + model.getId().toLowerCase()) ||
               player.hasPermission("thunderpets.pet." + model.getQuality().name().toLowerCase());
    }

    public boolean summonPet(Player player, String petId) {
        return summonPet(player, petId, false);
    }

    public boolean summonPet(Player player, String petId, boolean bypassPermission) {
        PetModel model = getPet(petId);
        if (model == null || (!bypassPermission && !hasPermission(player, model))) return false;

        despawnPet(player.getUniqueId());

        PetInstance instance = new PetInstance(player, model, smoothFactor, maxFollowDistance, hideInSpectator);
        activePets.put(player.getUniqueId(), instance);

        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActivePetId(model.getId());
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void despawnPet(UUID uuid) {
        PetInstance removed = activePets.remove(uuid);
        if (removed != null) {
            removed.despawn();
        }
    }

    public void despawnAndClear(Player player) {
        despawnPet(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActivePetId(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void tickAll() {
        var it = activePets.entrySet().iterator();
        while (it.hasNext()) {
            PetInstance pet = it.next().getValue();
            try {
                pet.tick();
                if (!pet.isValid()) {
                    it.remove();
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Error al actualizar tick de miniatura: " + e.getMessage());
            }
        }
    }

    public void despawnAll() {
        for (PetInstance pet : activePets.values()) {
            pet.despawn();
        }
        activePets.clear();
    }

    public String getActivePetId(UUID uuid) {
        PetInstance pet = activePets.get(uuid);
        return pet != null ? pet.getModel().getId() : null;
    }

    public String getActivePetName(UUID uuid) {
        PetInstance pet = activePets.get(uuid);
        return pet != null ? pet.getModel().getName() : "";
    }

    private Material parseMaterial(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        try { return Material.valueOf(name.toUpperCase()); } catch (Exception e) { return null; }
    }

    private Color parseColor(String hex) {
        if (hex == null || hex.trim().isEmpty()) return null;
        try {
            return Color.fromRGB(Integer.parseInt(hex.replace("#", "").trim(), 16));
        } catch (Exception e) {
            return null;
        }
    }

    private TrimPattern parseTrimPattern(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        return switch (name.toUpperCase()) {
            case "SNOUT" -> TrimPattern.SNOUT;
            case "VEX" -> TrimPattern.VEX;
            case "WARD" -> TrimPattern.WARD;
            case "WILD" -> TrimPattern.WILD;
            case "COAST" -> TrimPattern.COAST;
            case "DUNE" -> TrimPattern.DUNE;
            case "EYE" -> TrimPattern.EYE;
            case "HOST" -> TrimPattern.HOST;
            case "RAISER" -> TrimPattern.RAISER;
            case "RIB" -> TrimPattern.RIB;
            case "SENTRY" -> TrimPattern.SENTRY;
            case "SHAPER" -> TrimPattern.SHAPER;
            case "SILENCE" -> TrimPattern.SILENCE;
            case "SPIRE" -> TrimPattern.SPIRE;
            case "TIDE" -> TrimPattern.TIDE;
            case "WAYFINDER" -> TrimPattern.WAYFINDER;
            default -> null;
        };
    }

    private TrimMaterial parseTrimMaterial(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        return switch (name.toUpperCase()) {
            case "AMETHYST" -> TrimMaterial.AMETHYST;
            case "COPPER" -> TrimMaterial.COPPER;
            case "DIAMOND" -> TrimMaterial.DIAMOND;
            case "EMERALD" -> TrimMaterial.EMERALD;
            case "GOLD" -> TrimMaterial.GOLD;
            case "IRON" -> TrimMaterial.IRON;
            case "LAPIS" -> TrimMaterial.LAPIS;
            case "NETHERITE" -> TrimMaterial.NETHERITE;
            case "QUARTZ" -> TrimMaterial.QUARTZ;
            case "REDSTONE" -> TrimMaterial.REDSTONE;
            default -> null;
        };
    }

    private Particle parseParticle(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        try { return Particle.valueOf(name.toUpperCase()); } catch (Exception e) { return null; }
    }
}
