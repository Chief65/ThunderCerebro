package com.thunderstudios.cosmetics.modules.aura;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor de Auras: columnas continuas que nacen en el suelo y suben hacia arriba cuando el jugador esta quieto.
 */
public class AuraParticleManager {

    private static final double MOVE_THRESHOLD_SQ = 0.001;
    private static final int REQUIRED_STILL_TICKS = 8; // 0.4s quieto consecutivo antes de emitir

    private final ThunderCosmeticsPlugin plugin;
    private final Map<String, AuraParticleModel> registeredAuras = new LinkedHashMap<>();
    private final Map<UUID, String> activeAuras = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastLocations = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> stillTicks = new ConcurrentHashMap<>();
    private BukkitTask auraTask;
    private long tickStep = 0L;

    public AuraParticleManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAuras() {
        registeredAuras.clear();
        File file = new File(plugin.getDataFolder(), "auras/auras.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("auras/auras.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("auras");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String name = section.getString(key + ".name", key);
                Particle particle = parseParticle(section.getString(key + ".particle", "DUST"));
                String secRaw = section.getString(key + ".secondary-particle", "");
                Particle secondaryParticle = secRaw.isBlank() ? null : parseParticle(secRaw);
                String hex = section.getString(key + ".color", "#FFFFFF");
                float size = (float) section.getDouble(key + ".size", 0.85);
                String perm = section.getString(key + ".permission", "thundercosmetics.aura." + key.toLowerCase());
                CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".quality", "SUPER"));
                List<String> desc = section.getStringList(key + ".description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Energia ascendente que brota", "&7desde el suelo al estar quieto.");
                }
                registeredAuras.put(key.toLowerCase(),
                        new AuraParticleModel(key.toLowerCase(), name, particle, secondaryParticle,
                                parseHexColor(hex), size, perm, quality, desc));
            }
        }
        startTask();
        plugin.getLogger().info("Cargadas " + registeredAuras.size() + " auras de particulas.");
    }

    private void startTask() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        // 1 tick para movimiento continuo ascendente desde el suelo
        auraTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAuras, 1L, 1L);
    }

    private void tickAuras() {
        if (activeAuras.isEmpty()) return;
        tickStep++;

        for (Map.Entry<UUID, String> entry : activeAuras.entrySet()) {
            UUID uuid = entry.getKey();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) continue;
            if (player.getGameMode() == GameMode.SPECTATOR || player.isInvisible()) continue;
            if (player.isGliding() || player.isRiptiding()) continue;

            AuraParticleModel aura = getAura(entry.getValue());
            if (aura == null) continue;

            Location current = player.getLocation();
            Location prev = lastLocations.get(uuid);
            lastLocations.put(uuid, current.clone());

            if (prev == null || prev.getWorld() != current.getWorld() || prev.distanceSquared(current) > MOVE_THRESHOLD_SQ) {
                stillTicks.put(uuid, 0);
                continue;
            }

            int still = stillTicks.merge(uuid, 1, Integer::sum);
            if (still < REQUIRED_STILL_TICKS) {
                continue;
            }

            if (aura.getParticle() == Particle.SHRIEK) {
                // SHRIEK empieza al ras del suelo (y+0.0 / y+0.05) para terminar mas abajo,
                // con radio abierto 0.48 alrededor del jugador cada 9 ticks.
                if (tickStep % 9 == 0) {
                    double angle = (tickStep * 0.08) % (Math.PI * 2);
                    double r = 0.48;
                    Location low = current.clone().add(Math.cos(angle) * r, 0.0, Math.sin(angle) * r);
                    Location mid = current.clone().add(Math.cos(angle + Math.PI) * r, 0.05, Math.sin(angle + Math.PI) * r);
                    player.getWorld().spawnParticle(Particle.SHRIEK, low, 1, 0.0, 0.0, 0.0, 0.0, 0, false);
                    player.getWorld().spawnParticle(Particle.SHRIEK, mid, 1, 0.0, 0.0, 0.0, 0.0, 0, false);
                }
            } else if (aura.getParticle() != Particle.DUST) {
                // Particulas no-DUST en patron de 3 columnas ascendentes en espiral
                if (tickStep % 2 != 0) {
                    if (aura.getSecondaryParticle() != null) {
                        spawnSpiralColumns(player, current, aura.getSecondaryParticle(), 0.12, 0.62, 24, 0.18, Math.PI / 3.0);
                    }
                    continue;
                }
                spawnSpiralColumns(player, current, aura.getParticle(), 0.12, 0.62, 24, 0.08, 0.0);
            } else {
                // DUST: 3 columnas desfasadas que suben continuamente desde y=0.05 hasta y=2.05
                Particle.DustOptions dust = new Particle.DustOptions(aura.getDustColor(), aura.getSize());
                double baseAngle = (tickStep * 0.10) % (Math.PI * 2);
                double radius = 0.62;
                int cycle = 24; // 24 ticks = 1.2s por subida completa
                for (int col = 0; col < 3; col++) {
                    double phase = ((tickStep + col * 8) % cycle) / (double) cycle;
                    double y = 0.05 + (phase * 2.0);
                    double a = baseAngle + (col * (Math.PI * 2.0 / 3.0));
                    Location p = current.clone().add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                    player.getWorld().spawnParticle(Particle.DUST, p, 1, 0.01, 0.0, 0.01, 0.0, dust, false);
                }
                if (aura.getSecondaryParticle() != null && tickStep % 2 == 0) {
                    spawnSpiralColumns(player, current, aura.getSecondaryParticle(), 0.10, 0.62, 24, 0.15, Math.PI / 3.0);
                }
            }
        }
    }

    private void spawnSpiralColumns(Player player, Location center, Particle particle,
                                    double speed, double radius, int cycle, double minY, double angleOffset) {
        double baseAngle = ((tickStep * speed) + angleOffset) % (Math.PI * 2);
        for (int col = 0; col < 3; col++) {
            double phase = ((tickStep + col * 8) % cycle) / (double) cycle;
            double y = minY + (phase * 1.95);
            double a = baseAngle + (col * (Math.PI * 2.0 / 3.0));
            Location p = center.clone().add(Math.cos(a) * radius, y, Math.sin(a) * radius);
            player.getWorld().spawnParticle(particle, p, 1, 0.0, 0.0, 0.0, 0.0, null, false);
        }
    }

    public void shutdown() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        lastLocations.clear();
        stillTicks.clear();
    }

    public Collection<AuraParticleModel> getAllAuras() {
        return Collections.unmodifiableCollection(registeredAuras.values());
    }

    public AuraParticleModel getAura(String id) {
        if (id == null) return null;
        return registeredAuras.get(id.toLowerCase().trim());
    }

    public boolean hasPermission(Player player, AuraParticleModel aura) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        if (aura.getPermission().equalsIgnoreCase("none")) return true;
        return player.hasPermission(aura.getPermission()) ||
               player.hasPermission("thundercosmetics.aura." + aura.getId().toLowerCase());
    }

    public boolean equipAura(Player player, String auraId) {
        AuraParticleModel aura = getAura(auraId);
        if (aura == null || !hasPermission(player, aura)) {
            return false;
        }
        activeAuras.put(player.getUniqueId(), aura.getId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveAuraId(aura.getId());
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void clearAura(Player player) {
        activeAuras.remove(player.getUniqueId());
        lastLocations.remove(player.getUniqueId());
        stillTicks.remove(player.getUniqueId());
        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveAuraId(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    public void setCachedAura(UUID uuid, String auraId) {
        if (auraId == null || auraId.isEmpty()) {
            activeAuras.remove(uuid);
        } else {
            activeAuras.put(uuid, auraId.toLowerCase());
        }
    }

    public void removePlayer(UUID uuid) {
        activeAuras.remove(uuid);
        lastLocations.remove(uuid);
        stillTicks.remove(uuid);
    }

    public String getActiveAuraId(UUID uuid) {
        return activeAuras.get(uuid);
    }

    private Color parseHexColor(String hex) {
        try {
            return Color.fromRGB(Integer.parseInt(hex.replace("#", "").trim(), 16));
        } catch (Exception e) {
            return Color.WHITE;
        }
    }

    private Particle parseParticle(String name) {
        if (name == null || name.isBlank()) return Particle.DUST;
        try {
            return Particle.valueOf(name.toUpperCase().trim());
        } catch (Exception e) {
            return Particle.DUST;
        }
    }
}
