package com.thundermc.spawncore.module;

import com.thundermc.spawncore.ThunderSpawnCorePlugin;
import com.thundermc.spawncore.model.SpawnPoint;
import com.thundermc.spawncore.util.SmallCapsUtil;
import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.HologramManager;
import de.oliver.fancyholograms.api.data.TextHologramData;
import de.oliver.fancyholograms.api.hologram.Hologram;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class PointsHologramModule implements SpawnModule {

    private final ThunderSpawnCorePlugin plugin;
    private final File pointsFile;
    private final Map<String, SpawnPoint> points = new LinkedHashMap<>();

    private double heightOffset = 23.0;
    private float defaultScale = 12.5f;
    private int visibilityDistance = 400;
    private Display.Billboard billboard = Display.Billboard.CENTER;
    private boolean textShadow = true;
    private boolean seeThrough = false;
    private String underlineStyle = "FINO";
    private int minUnderlineSpaces = 14;
    private String hologramPrefix = "tsc_pt_";

    public PointsHologramModule(ThunderSpawnCorePlugin plugin) {
        this.plugin = plugin;
        this.pointsFile = new File(plugin.getDataFolder(), "points.yml");
    }

    @Override
    public String getId() {
        return "points-holograms";
    }

    @Override
    public void enable() {
        loadConfigSettings();
        loadPoints();
        // Esperar 40 ticks a que FancyHolograms termine de cargar sus hologramas antes de sincronizar
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int synced = syncAllToFancyHolograms();
            plugin.getLogger().info("Módulo PointsHologram activo: " + points.size() + " puntos (" + synced + " hologramas sincronizados).");
        }, 40L);
    }

    @Override
    public void disable() {
        savePoints();
    }

    @Override
    public void reload() {
        loadConfigSettings();
        loadPoints();
        syncAllToFancyHolograms();
    }

    private void loadConfigSettings() {
        heightOffset = plugin.getConfig().getDouble("holograms.height-offset", 23.0);
        defaultScale = clampScale((float) plugin.getConfig().getDouble("holograms.default-scale", 12.5));
        visibilityDistance = Math.max(16, plugin.getConfig().getInt("holograms.visibility-distance", 400));
        String bb = plugin.getConfig().getString("holograms.billboard", "CENTER").trim().toUpperCase(Locale.ROOT);
        try {
            billboard = Display.Billboard.valueOf(bb);
        } catch (IllegalArgumentException e) {
            billboard = Display.Billboard.CENTER;
        }
        textShadow = plugin.getConfig().getBoolean("holograms.text-shadow", true);
        seeThrough = plugin.getConfig().getBoolean("holograms.see-through", false);
        underlineStyle = plugin.getConfig().getString("holograms.underline-style", "FINO").trim().toUpperCase(Locale.ROOT);
        minUnderlineSpaces = Math.max(6, plugin.getConfig().getInt("holograms.min-underline-spaces", 14));
        hologramPrefix = plugin.getConfig().getString("holograms.hologram-prefix", "tsc_pt_");
    }

    public Collection<SpawnPoint> getPoints() {
        return Collections.unmodifiableCollection(points.values());
    }

    public SpawnPoint getPoint(String id) {
        if (id == null) return null;
        return points.get(id.toLowerCase(Locale.ROOT));
    }

    public String getHologramName(String pointId) {
        return hologramPrefix + pointId;
    }

    public List<String> buildHologramLines(SpawnPoint pt) {
        String smallCaps = SmallCapsUtil.toSmallCaps(pt.getDisplayName());
        String line1 = "&f" + smallCaps;
        String hex = pt.getHexColor();
        int width = Math.max(minUnderlineSpaces, Math.min(28, pt.getDisplayName().length() + 4));

        return switch (underlineStyle) {
            case "FINO", "THIN" -> List.of(line1, "&#" + hex + "&m" + " ".repeat(width));
            case "ALTO", "TALL" -> {
                int blocks = Math.max(8, width / 2 + 2);
                yield List.of(line1, "&#" + hex + "&l" + "█".repeat(blocks));
            }
            case "PIN" -> {
                int blocks = Math.max(8, width / 2 + 2);
                yield List.of(
                        line1,
                        "&#" + hex + "&l" + "▄".repeat(blocks),
                        "&#" + hex + "&l┃",
                        "&#" + hex + "&l┃",
                        "&#" + hex + "&l┃",
                        "&#" + hex + "&l▼"
                );
            }
            default -> { // GRUESO (4px solid colored bar)
                int blocks = Math.max(8, width / 2 + 2);
                yield List.of(line1, "&#" + hex + "&l" + "▄".repeat(blocks));
            }
        };
    }

    public String getUnderlineStyle() {
        return underlineStyle;
    }

    public boolean setUnderlineStyle(String raw) {
        if (raw == null) return false;
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        if (!List.of("FINO", "GRUESO", "ALTO", "PIN").contains(norm)) return false;
        underlineStyle = norm;
        plugin.getConfig().set("holograms.underline-style", norm);
        plugin.saveConfig();
        syncAllToFancyHolograms();
        return true;
    }

    public int nudgeAllHeight(double deltaY) {
        int count = 0;
        for (SpawnPoint pt : points.values()) {
            pt.setY(round2(pt.getY() + deltaY));
            if (pt.isVisible()) upsertFancyHologram(pt);
            count++;
        }
        savePoints();
        return count;
    }

    public int rescaleAll(float newScale) {
        float clamped = clampScale(newScale);
        int count = 0;
        for (SpawnPoint pt : points.values()) {
            pt.setScale(clamped);
            if (pt.isVisible()) upsertFancyHologram(pt);
            count++;
        }
        plugin.getConfig().set("holograms.default-scale", round2(clamped));
        plugin.saveConfig();
        savePoints();
        return count;
    }

    public SpawnPoint createPoint(String displayName, Location playerLoc, String customHex, Float customScale) {
        if (displayName == null || displayName.isBlank() || playerLoc == null || playerLoc.getWorld() == null) {
            return null;
        }
        String cleanName = displayName.trim();
        String baseId = SmallCapsUtil.slugify(cleanName);
        String id = baseId;
        int suffix = 2;
        while (points.containsKey(id)) {
            id = baseId + "_" + suffix++;
        }

        String hex = SmallCapsUtil.normalizeHex(customHex);
        if (hex == null) {
            List<String> used = new ArrayList<>();
            for (SpawnPoint p : points.values()) used.add(p.getHexColor());
            hex = SmallCapsUtil.generateDistinctVibrantHex(used);
        }

        float scale = customScale != null ? clampScale(customScale) : defaultScale;
        double x = round2(playerLoc.getX());
        double y = round2(playerLoc.getY() + heightOffset);
        double z = round2(playerLoc.getZ());

        SpawnPoint pt = new SpawnPoint(id, cleanName, hex, playerLoc.getWorld().getName(), x, y, z, scale, true);
        points.put(id, pt);
        savePoints();
        upsertFancyHologram(pt);
        return pt;
    }

    public boolean movePoint(String id, Location playerLoc) {
        SpawnPoint pt = getPoint(id);
        if (pt == null || playerLoc == null || playerLoc.getWorld() == null) return false;
        pt.setPosition(
                playerLoc.getWorld().getName(),
                round2(playerLoc.getX()),
                round2(playerLoc.getY() + heightOffset),
                round2(playerLoc.getZ())
        );
        savePoints();
        if (pt.isVisible()) upsertFancyHologram(pt);
        return true;
    }

    public boolean nudgeHeight(String id, double deltaY) {
        SpawnPoint pt = getPoint(id);
        if (pt == null) return false;
        pt.setY(round2(pt.getY() + deltaY));
        savePoints();
        if (pt.isVisible()) upsertFancyHologram(pt);
        return true;
    }

    public boolean renamePoint(String id, String newName) {
        SpawnPoint pt = getPoint(id);
        if (pt == null || newName == null || newName.isBlank()) return false;
        pt.setDisplayName(newName.trim());
        savePoints();
        if (pt.isVisible()) upsertFancyHologram(pt);
        return true;
    }

    public String recolorPoint(String id, String rawHexOrRandom) {
        SpawnPoint pt = getPoint(id);
        if (pt == null) return null;
        String hex;
        if (rawHexOrRandom == null || rawHexOrRandom.equalsIgnoreCase("random") || rawHexOrRandom.equalsIgnoreCase("aleatorio")) {
            List<String> used = new ArrayList<>();
            for (SpawnPoint p : points.values()) {
                if (!p.getId().equals(pt.getId())) used.add(p.getHexColor());
            }
            hex = SmallCapsUtil.generateDistinctVibrantHex(used);
        } else {
            hex = SmallCapsUtil.normalizeHex(rawHexOrRandom);
            if (hex == null) return null;
        }
        pt.setHexColor(hex);
        savePoints();
        if (pt.isVisible()) upsertFancyHologram(pt);
        return hex;
    }

    public boolean rescalePoint(String id, float newScale) {
        SpawnPoint pt = getPoint(id);
        if (pt == null) return false;
        pt.setScale(clampScale(newScale));
        savePoints();
        if (pt.isVisible()) upsertFancyHologram(pt);
        return true;
    }

    public boolean setVisible(String id, boolean visible) {
        SpawnPoint pt = getPoint(id);
        if (pt == null) return false;
        pt.setVisible(visible);
        savePoints();
        if (visible) {
            upsertFancyHologram(pt);
        } else {
            removeFancyHologram(pt.getId());
        }
        return true;
    }

    public int setAllVisible(boolean visible) {
        int count = 0;
        for (SpawnPoint pt : points.values()) {
            pt.setVisible(visible);
            if (visible) {
                upsertFancyHologram(pt);
            } else {
                removeFancyHologram(pt.getId());
            }
            count++;
        }
        savePoints();
        return count;
    }

    public boolean deletePoint(String id) {
        if (id == null) return false;
        SpawnPoint removed = points.remove(id.toLowerCase(Locale.ROOT));
        if (removed == null) return false;
        removeFancyHologram(removed.getId());
        savePoints();
        return true;
    }

    public int deleteAll() {
        int count = points.size();
        for (String id : new ArrayList<>(points.keySet())) {
            removeFancyHologram(id);
        }
        points.clear();
        savePoints();
        return count;
    }

    /**
     * Importa automáticamente las zonas ya existentes de ThunderAtlas (si existe plugins/ThunderAtlas/config.yml)
     * creando sus puntos y hologramas con colores hexadecimales aleatorios distintos.
     */
    public int importFromThunderAtlas() {
        File atlasCfgFile = new File(plugin.getDataFolder().getParentFile(), "ThunderAtlas/config.yml");
        if (!atlasCfgFile.exists()) return 0;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(atlasCfgFile);
        ConfigurationSection zonesSec = yml.getConfigurationSection("zones");
        if (zonesSec == null) return 0;

        String defaultWorld = yml.getString("settings.world", plugin.getConfig().getString("settings.spawn-world", "SpawnBrutal"));
        int imported = 0;
        for (String key : zonesSec.getKeys(false)) {
            ConfigurationSection z = zonesSec.getConfigurationSection(key);
            if (z == null) continue;
            String id = SmallCapsUtil.slugify(key);
            if (points.containsKey(id)) continue;

            String name = z.getString("name", key);
            String worldName = z.getString("world", defaultWorld);
            double x = round2(z.getDouble("warp.x", 0.5));
            double y = round2(z.getDouble("warp.y", 85.0) + heightOffset);
            double zCoord = round2(z.getDouble("warp.z", 0.5));

            List<String> used = new ArrayList<>();
            for (SpawnPoint p : points.values()) used.add(p.getHexColor());
            String hex = SmallCapsUtil.generateDistinctVibrantHex(used);

            SpawnPoint pt = new SpawnPoint(id, name, hex, worldName, x, y, zCoord, defaultScale, true);
            points.put(id, pt);
            upsertFancyHologram(pt);
            imported++;
        }
        if (imported > 0) savePoints();
        return imported;
    }

    public int syncAllToFancyHolograms() {
        if (!isFancyHologramsAvailable()) return 0;
        int synced = 0;
        for (SpawnPoint pt : points.values()) {
            if (pt.isVisible()) {
                if (upsertFancyHologram(pt)) synced++;
            } else {
                removeFancyHologram(pt.getId());
            }
        }
        return synced;
    }

    public boolean isFancyHologramsAvailable() {
        if (!Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) return false;
        try {
            return FancyHologramsPlugin.isEnabled() && FancyHologramsPlugin.get() != null
                    && FancyHologramsPlugin.get().getHologramManager() != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean upsertFancyHologram(SpawnPoint pt) {
        if (!isFancyHologramsAvailable()) return false;
        Location loc = pt.toLocation();
        if (loc == null) return false;

        try {
            HologramManager hm = FancyHologramsPlugin.get().getHologramManager();
            String holoName = getHologramName(pt.getId());
            List<String> lines = buildHologramLines(pt);
            Optional<Hologram> existingOpt = hm.getHologram(holoName);

            if (existingOpt.isPresent() && existingOpt.get().getData() instanceof TextHologramData data) {
                Hologram holo = existingOpt.get();
                data.setLocation(loc);
                data.setText(lines);
                data.setBackground(Hologram.TRANSPARENT);
                data.setTextShadow(textShadow);
                data.setSeeThrough(seeThrough);
                data.setTextAlignment(TextDisplay.TextAlignment.CENTER);
                data.setBillboard(billboard);
                data.setScale(new Vector3f(pt.getScale(), pt.getScale(), pt.getScale()));
                data.setVisibilityDistance(visibilityDistance);
                data.setPersistent(true);
                holo.forceUpdate();
                holo.refreshForViewers();
                hm.saveHolograms();
                return true;
            }

            if (existingOpt.isPresent()) {
                hm.removeHologram(existingOpt.get());
            }

            TextHologramData data = new TextHologramData(holoName, loc);
            data.setText(lines);
            data.setBackground(Hologram.TRANSPARENT);
            data.setTextShadow(textShadow);
            data.setSeeThrough(seeThrough);
            data.setTextAlignment(TextDisplay.TextAlignment.CENTER);
            data.setBillboard(billboard);
            data.setScale(new Vector3f(pt.getScale(), pt.getScale(), pt.getScale()));
            data.setVisibilityDistance(visibilityDistance);
            data.setPersistent(true);

            Hologram holo = hm.create(data);
            hm.addHologram(holo);
            holo.refreshForViewers();
            hm.saveHolograms();
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Error sincronizando holograma " + pt.getId() + " en FancyHolograms: " + t.getMessage());
            return false;
        }
    }

    private void removeFancyHologram(String pointId) {
        if (!isFancyHologramsAvailable()) return;
        try {
            HologramManager hm = FancyHologramsPlugin.get().getHologramManager();
            String holoName = getHologramName(pointId);
            hm.getHologram(holoName).ifPresent(holo -> {
                hm.removeHologram(holo);
                hm.saveHolograms();
            });
        } catch (Throwable t) {
            plugin.getLogger().warning("Error eliminando holograma " + pointId + ": " + t.getMessage());
        }
    }

    private void loadPoints() {
        points.clear();
        if (!pointsFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(pointsFile);
        ConfigurationSection sec = yml.getConfigurationSection("points");
        if (sec == null) return;

        for (String id : sec.getKeys(false)) {
            ConfigurationSection p = sec.getConfigurationSection(id);
            if (p == null) continue;
            String name = p.getString("name", id);
            String hex = SmallCapsUtil.normalizeHex(p.getString("hex", "FEEB00"));
            if (hex == null) hex = "FEEB00";
            String world = p.getString("world", plugin.getConfig().getString("settings.spawn-world", "SpawnBrutal"));
            double x = p.getDouble("x", 0.5);
            double y = p.getDouble("y", 85.0);
            double z = p.getDouble("z", 0.5);
            float scale = clampScale((float) p.getDouble("scale", defaultScale));
            boolean visible = p.getBoolean("visible", true);
            points.put(id.toLowerCase(Locale.ROOT), new SpawnPoint(id.toLowerCase(Locale.ROOT), name, hex, world, x, y, z, scale, visible));
        }
    }

    public synchronized void savePoints() {
        YamlConfiguration yml = new YamlConfiguration();
        for (SpawnPoint pt : points.values()) {
            String base = "points." + pt.getId() + ".";
            yml.set(base + "name", pt.getDisplayName());
            yml.set(base + "hex", pt.getHexColor());
            yml.set(base + "world", pt.getWorldName());
            yml.set(base + "x", pt.getX());
            yml.set(base + "y", pt.getY());
            yml.set(base + "z", pt.getZ());
            yml.set(base + "scale", round2(pt.getScale()));
            yml.set(base + "visible", pt.isVisible());
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            File tmp = new File(plugin.getDataFolder(), "points.yml.tmp");
            yml.save(tmp);
            try {
                Files.move(tmp.toPath(), pointsFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp.toPath(), pointsFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar points.yml: " + e.getMessage());
        }
    }

    public double getHeightOffset() { return heightOffset; }

    private float clampScale(float s) {
        return Math.max(0.25f, Math.min(35.0f, s));
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
