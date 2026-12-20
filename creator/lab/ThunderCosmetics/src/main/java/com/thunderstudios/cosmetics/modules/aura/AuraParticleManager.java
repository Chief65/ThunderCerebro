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
    private static final double VIEW_DISTANCE_SQ = 24.0 * 24.0;

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, AuraParticleModel> registeredAuras = Collections.emptyMap();
    private final Map<String, Particle.DustOptions> cachedDustOptions = new ConcurrentHashMap<>();
    private final Map<String, Particle.DustOptions> cachedSecondaryDustOptions = new ConcurrentHashMap<>();
    private final Particle.DustOptions goldStarDust = new Particle.DustOptions(Color.fromRGB(255, 215, 0), 0.90f);
    private final Map<UUID, String> activeAuras = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerPos> lastPositions = new ConcurrentHashMap<>();
    private final Location tempLoc = new Location(null, 0, 0, 0);
    private final Location tempPlayerLoc = new Location(null, 0, 0, 0);
    private final Location tempViewerLoc = new Location(null, 0, 0, 0);
    private BukkitTask auraTask;
    private long tickStep = 0L;

    private static final class PlayerPos {
        org.bukkit.World world;
        double x, y, z;
        int stillTicks;

        void update(org.bukkit.World world, double x, double y, double z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.stillTicks = 0;
        }

        double distanceSq(double ox, double oy, double oz) {
            double dx = this.x - ox;
            double dy = this.y - oy;
            double dz = this.z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public AuraParticleManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAuras() {
        Map<String, AuraParticleModel> loaded = new LinkedHashMap<>();
        cachedDustOptions.clear();
        cachedSecondaryDustOptions.clear();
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
                String secHex = section.getString(key + ".secondary-color", "");
                Color secondaryColor = secHex.isBlank() ? null : parseHexColor(secHex);
                int intervalTicks = section.getInt(key + ".interval-ticks", 1);
                String style = section.getString(key + ".style", "SPIRAL");
                float size = (float) section.getDouble(key + ".size", 0.85);
                String perm = section.getString(key + ".permission", "thundercosmetics.aura." + key.toLowerCase());
                CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".quality", "SUPER"));
                List<String> desc = section.getStringList(key + ".description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Energia ascendente que brota", "&7desde el suelo al estar quieto.");
                }
                AuraParticleModel model = new AuraParticleModel(key.toLowerCase(), name, particle, secondaryParticle,
                        parseHexColor(hex), secondaryColor, intervalTicks, style, size, perm, quality, desc);
                loaded.put(key.toLowerCase(), model);
                cachedDustOptions.put(key.toLowerCase(), new Particle.DustOptions(model.getDustColor(), model.getSize()));
                if (secondaryColor != null) {
                    cachedSecondaryDustOptions.put(key.toLowerCase(), new Particle.DustOptions(secondaryColor, model.getSize()));
                }
            }
        }
        this.registeredAuras = Collections.unmodifiableMap(loaded);
        startTask();
        plugin.getLogger().info("Cargadas " + registeredAuras.size() + " auras de particulas.");
    }

    private boolean isVanished(Player player) {
        for (org.bukkit.metadata.MetadataValue meta : player.getMetadata("vanished")) {
            if (meta.asBoolean()) return true;
        }
        return false;
    }

    private void spawnForViewers(Player source, org.bukkit.World world, Particle particle, Location loc, int count,
                                 double dx, double dy, double dz, double extra, Object data) {
        for (Player viewer : world.getPlayers()) {
            if (viewer != source) {
                if (plugin.isHidingOtherParticles(viewer.getUniqueId())) continue;
                if (plugin.isBedrockPlayer(viewer.getUniqueId()) && (tickStep & 1L) != 0L) continue;
            }
            if (viewer.getLocation(tempViewerLoc).distanceSquared(loc) <= VIEW_DISTANCE_SQ) {
                viewer.spawnParticle(particle, loc, count, dx, dy, dz, extra, data);
            }
        }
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
            if (player.getGameMode() == GameMode.SPECTATOR || player.isInvisible() || isVanished(player)) continue;
            if (player.isGliding() || player.isRiptiding()) continue;

            AuraParticleModel aura = registeredAuras.get(entry.getValue());
            if (aura == null) continue;

            Location current = player.getLocation(tempPlayerLoc);
            org.bukkit.World world = current.getWorld();
            if (world == null) continue;

            PlayerPos prev = lastPositions.get(uuid);
            boolean moved = (prev == null || prev.world != world
                    || prev.distanceSq(current.getX(), current.getY(), current.getZ()) > MOVE_THRESHOLD_SQ);

            if (prev == null) {
                prev = new PlayerPos();
                lastPositions.put(uuid, prev);
            }
            if (moved) {
                prev.update(world, current.getX(), current.getY(), current.getZ());
                continue;
            }

            prev.stillTicks++;
            if (prev.stillTicks < REQUIRED_STILL_TICKS) {
                continue;
            }

            tempLoc.setWorld(world);
            if (aura.getParticle() == Particle.SHRIEK) {
                if (tickStep % 9 == 0) {
                    double angle = (tickStep * 0.08) % (Math.PI * 2);
                    double r = 0.48;
                    setTempLoc(current.getX() + Math.cos(angle) * r, current.getY(), current.getZ() + Math.sin(angle) * r);
                    spawnForViewers(player, world, Particle.SHRIEK, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, 0);
                    setTempLoc(current.getX() + Math.cos(angle + Math.PI) * r, current.getY() + 0.05, current.getZ() + Math.sin(angle + Math.PI) * r);
                    spawnForViewers(player, world, Particle.SHRIEK, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, 0);
                }
            } else if (aura.getParticle() != Particle.DUST) {
                if (tickStep % 2 != 0) {
                    if (aura.getSecondaryParticle() != null) {
                        spawnSpiralColumns(player, world, current, aura.getSecondaryParticle(), 0.12, 0.62, 24, 0.18, Math.PI / 3.0);
                    }
                    continue;
                }
                spawnSpiralColumns(player, world, current, aura.getParticle(), 0.12, 0.62, 24, 0.08, 0.0);
            } else {
                if (tickStep % aura.getIntervalTicks() != 0) {
                    continue;
                }
                Particle.DustOptions dust = cachedDustOptions.computeIfAbsent(
                        aura.getId(), k -> new Particle.DustOptions(aura.getDustColor(), aura.getSize()));
                Particle.DustOptions secDust = cachedSecondaryDustOptions.get(aura.getId());
                String style = aura.getStyle();
                double baseAngle = (tickStep * 0.10) % (Math.PI * 2);
                double radius = 0.62;
                int cycle = 24;

                if ("CHRISTMAS_TREE".equals(style)) {
                    double phase = (tickStep % 36) / 36.0;
                    double y = 0.10 + phase * 2.15;
                    double r = 0.88 * (1.0 - phase * 0.88);
                    double a = tickStep * 0.28;
                    for (int h = 0; h < 2; h++) {
                        double ah = a + h * Math.PI;
                        setTempLoc(current.getX() + Math.cos(ah) * r, current.getY() + y, current.getZ() + Math.sin(ah) * r);
                        Particle.DustOptions colDust = (phase > 0.86) ? goldStarDust : (((tickStep + h) % 4 == 0 && secDust != null) ? secDust : dust);
                        spawnForViewers(player, world, Particle.DUST, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, colDust);
                    }
                    if (phase > 0.85 && tickStep % 2 == 0) {
                        setTempLoc(current.getX(), current.getY() + 2.34, current.getZ());
                        spawnForViewers(player, world, Particle.DUST, tempLoc, 2, 0.06, 0.06, 0.06, 0.0, goldStarDust);
                    }
                } else if ("MINIMAL_CROWN".equals(style)) {
                    double rot = (tickStep * 0.05) % (Math.PI * 2);
                    double r = 0.31;
                    for (int p = 0; p < 4; p++) {
                        double a = rot + p * (Math.PI / 2.0) + ((tickStep % 5) * (Math.PI / 10.0));
                        double wave = Math.abs(Math.sin(a * 2.5));
                        double y = 2.02 + wave * 0.11;
                        setTempLoc(current.getX() + Math.cos(a) * r, current.getY() + y, current.getZ() + Math.sin(a) * r);
                        Particle.DustOptions c = (wave > 0.80 && secDust != null) ? secDust : dust;
                        spawnForViewers(player, world, Particle.DUST, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, c);
                    }
                } else if ("SNOWFALL".equals(style)) {
                    if (tickStep % 2 == 0) {
                        double hashA = ((tickStep * 1.6180339) % 1.0) * Math.PI * 2.0;
                        double hashR = 0.15 + (((tickStep * 0.754877) % 1.0) * 0.60);
                        double y = 2.40 - (((tickStep * 0.37) % 1.0) * 2.15);
                        setTempLoc(current.getX() + Math.cos(hashA) * hashR, current.getY() + y, current.getZ() + Math.sin(hashA) * hashR);
                        if (aura.getSecondaryParticle() != null && tickStep % 4 == 0) {
                            spawnForViewers(player, world, aura.getSecondaryParticle(), tempLoc, 1, 0.0, 0.0, 0.0, 0.0, null);
                        } else {
                            spawnForViewers(player, world, Particle.DUST, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, dust);
                        }
                    }
                } else if (secDust != null) {
                    for (int col = 0; col < 2; col++) {
                        double phase = ((tickStep + col * 12) % cycle) / (double) cycle;
                        double y = 0.08 + (phase * 1.95);
                        double a = baseAngle + (col * Math.PI);
                        setTempLoc(current.getX() + Math.cos(a) * radius, current.getY() + y, current.getZ() + Math.sin(a) * radius);
                        spawnForViewers(player, world, Particle.DUST, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, col == 0 ? dust : secDust);
                    }
                    if (aura.getSecondaryParticle() != null && tickStep % 8 == 0) {
                        double a = (tickStep * 0.23) % (Math.PI * 2);
                        double y = 0.35 + ((tickStep % 32) / 32.0) * 1.6;
                        setTempLoc(current.getX() + Math.cos(a) * 0.72, current.getY() + y, current.getZ() + Math.sin(a) * 0.72);
                        spawnForViewers(player, world, aura.getSecondaryParticle(), tempLoc, 1, 0.0, 0.0, 0.0, 0.0, null);
                    }
                } else {
                    for (int col = 0; col < 3; col++) {
                        double phase = ((tickStep + col * 8) % cycle) / (double) cycle;
                        double y = 0.05 + (phase * 2.0);
                        double a = baseAngle + (col * (Math.PI * 2.0 / 3.0));
                        setTempLoc(current.getX() + Math.cos(a) * radius, current.getY() + y, current.getZ() + Math.sin(a) * radius);
                        spawnForViewers(player, world, Particle.DUST, tempLoc, 1, 0.01, 0.0, 0.01, 0.0, dust);
                    }
                    if (aura.getSecondaryParticle() != null && tickStep % 2 == 0) {
                        spawnSpiralColumns(player, world, current, aura.getSecondaryParticle(), 0.10, 0.62, 24, 0.15, Math.PI / 3.0);
                    }
                }
            }
        }
    }

    private void setTempLoc(double x, double y, double z) {
        tempLoc.setX(x);
        tempLoc.setY(y);
        tempLoc.setZ(z);
    }

    private void spawnSpiralColumns(Player source, org.bukkit.World world, Location center, Particle particle,
                                    double speed, double radius, int cycle, double minY, double angleOffset) {
        double baseAngle = ((tickStep * speed) + angleOffset) % (Math.PI * 2);
        for (int col = 0; col < 3; col++) {
            double phase = ((tickStep + col * 8) % cycle) / (double) cycle;
            double y = minY + (phase * 1.95);
            double a = baseAngle + (col * (Math.PI * 2.0 / 3.0));
            setTempLoc(center.getX() + Math.cos(a) * radius, center.getY() + y, center.getZ() + Math.sin(a) * radius);
            spawnForViewers(source, world, particle, tempLoc, 1, 0.0, 0.0, 0.0, 0.0, null);
        }
    }

    public void shutdown() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        lastPositions.clear();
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
        lastPositions.remove(player.getUniqueId());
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
        lastPositions.remove(uuid);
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
