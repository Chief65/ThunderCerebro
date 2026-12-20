package com.thundermc.atlas.manager;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.text.Normalizer;
import java.util.*;

public class ZoneManager {

    private static final int[] PREFERRED_WARP_SLOTS = {
            10, 12, 14, 16, 27, 29, 31, 33, 35,
            11, 13, 15, 19, 21, 23, 25, 28, 30, 32, 34, 37, 39, 41, 43
    };

    private final ThunderAtlasPlugin plugin;
    private final Map<String, AtlasZone> zones = new LinkedHashMap<>();
    private String defaultWorldName = "SpawnBrutal";

    private double originX = -455.0;
    private double originZ = -280.0;
    private double handScale = 0.144963;
    private int offsetX = 5;
    private int offsetZ = 14;
    private double guiMinX = -698.93;
    private double guiMaxX = 602.02;
    private double guiMinZ = -296.26;
    private double guiMaxZ = 419.26;

    public ZoneManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        zones.clear();
        FileConfiguration cfg = plugin.getConfig();
        defaultWorldName = cfg.getString("settings.world", "SpawnBrutal");
        originX = cfg.getDouble("settings.map-projection.origin-x", -455.0);
        originZ = cfg.getDouble("settings.map-projection.origin-z", -280.0);
        handScale = cfg.getDouble("settings.map-projection.hand-scale", 0.144963);
        offsetX = cfg.getInt("settings.map-projection.hand-offset-x", 5);
        offsetZ = cfg.getInt("settings.map-projection.hand-offset-z", 14);
        guiMinX = cfg.getDouble("settings.map-projection.gui-min-x", -698.93);
        guiMaxX = cfg.getDouble("settings.map-projection.gui-max-x", 602.02);
        guiMinZ = cfg.getDouble("settings.map-projection.gui-min-z", -296.26);
        guiMaxZ = cfg.getDouble("settings.map-projection.gui-max-z", 419.26);

        ConfigurationSection sec = cfg.getConfigurationSection("zones");
        if (sec == null) return;

        for (String id : sec.getKeys(false)) {
            ConfigurationSection z = sec.getConfigurationSection(id);
            if (z == null) continue;

            String name = z.getString("name", id);
            String subtitle = z.getString("subtitle", "");
            String hexColor = z.getString("color", "#FEEB00");
            Color rgb = TextUtil.parseRgb(z.getString("particle-rgb", "254,235,0"), Color.YELLOW);
            String pinIa = z.getString("pin-ia", "thunder_atlas:pin_gold");
            String warpCardIa = z.getString("warp-card-ia", "thunder_atlas:warp_" + id.toLowerCase(Locale.ROOT));
            String iconModel = z.getString("icon-model", "");
            Material fallback = Material.matchMaterial(z.getString("fallback-material", "COMPASS"));
            if (fallback == null) fallback = Material.COMPASS;

            int mapSlot = z.getInt("map-slot", 22);
            int warpSlot = z.getInt("warp-slot", 10);
            String sound = z.getString("sound", "BLOCK_BELL_USE");
            float soundPitch = (float) z.getDouble("sound-pitch", 1.0);
            boolean autoGround = z.getBoolean("auto-ground", true);

            String worldName = z.getString("world", defaultWorldName);
            double wx = z.getDouble("warp.x", 0.5);
            double wy = z.getDouble("warp.y", 100.0);
            double wz = z.getDouble("warp.z", 0.5);
            float yaw = (float) z.getDouble("warp.yaw", 0.0);
            float pitch = (float) z.getDouble("warp.pitch", 0.0);

            double csx = z.getDouble("camera.start-x", wx + 25);
            double csy = z.getDouble("camera.start-y", wy + 25);
            double csz = z.getDouble("camera.start-z", wz + 25);
            double cex = z.getDouble("camera.end-x", wx - 25);
            double cey = z.getDouble("camera.end-y", wy + 20);
            double cez = z.getDouble("camera.end-z", wz + 25);
            double cfx = z.getDouble("camera.focus-x", wx);
            double cfy = z.getDouble("camera.focus-y", wy + 2);
            double cfz = z.getDouble("camera.focus-z", wz);

            List<String> desc = z.getStringList("description");
            List<String> narration = z.getStringList("narration");

            zones.put(id.toLowerCase(Locale.ROOT), new AtlasZone(
                    id.toLowerCase(Locale.ROOT), name, subtitle, hexColor, rgb,
                    pinIa, warpCardIa, iconModel, fallback, mapSlot, warpSlot, sound, soundPitch, autoGround,
                    worldName, wx, wy, wz, yaw, pitch,
                    csx, csy, csz, cex, cey, cez, cfx, cfy, cfz,
                    desc, narration
            ));
        }
        plugin.getLogger().info("Cargadas " + zones.size() + " zonas del Atlas en mundo " + defaultWorldName + ".");
    }

    public String getDefaultWorldName() {
        return defaultWorldName;
    }

    public Collection<AtlasZone> getZones() {
        return Collections.unmodifiableCollection(zones.values());
    }

    public List<AtlasZone> getZoneList() {
        return new ArrayList<>(zones.values());
    }

    public AtlasZone getZone(String id) {
        if (id == null) return null;
        return zones.get(id.toLowerCase(Locale.ROOT));
    }

    public AtlasZone getZoneByMapSlot(int slot) {
        for (AtlasZone z : zones.values()) {
            if (z.getMapSlot() == slot) return z;
        }
        return null;
    }

    public AtlasZone getZoneByWarpSlot(int slot) {
        for (AtlasZone z : zones.values()) {
            if (z.getWarpSlot() == slot) return z;
        }
        return null;
    }

    public AtlasZone findNearestZone(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        AtlasZone best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (AtlasZone z : zones.values()) {
            if (!loc.getWorld().getName().equalsIgnoreCase(z.getWorldName())) continue;
            double dx = loc.getX() - z.getWarpX();
            double dz = loc.getZ() - z.getWarpZ();
            double dSq = dx * dx + dz * dz;
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                best = z;
            }
        }
        return best;
    }

    /**
     * Resuelve un destino seguro (evitando bloques solidos en pies/cabeza o suelo danino).
     * Debe llamarse una vez el chunk esta cargado.
     */
    public Location resolveSafeWarpLocation(AtlasZone zone) {
        World w = Bukkit.getWorld(zone.getWorldName());
        if (w == null) return null;

        int bx = (int) Math.floor(zone.getWarpX());
        int bz = (int) Math.floor(zone.getWarpZ());
        int by = (int) Math.floor(zone.getWarpY());

        if (zone.isAutoGround()) {
            int highest = w.getHighestBlockYAt(bx, bz);
            if (highest > w.getMinHeight()) {
                by = highest + 1;
            }
        }

        // Busca hacia arriba hasta encontrar 2 bloques de aire libres sobre un bloque seguro
        for (int dy = 0; dy <= 16; dy++) {
            int testY = by + dy;
            if (testY >= w.getMaxHeight() - 2) break;
            Block feet = w.getBlockAt(bx, testY, bz);
            Block head = w.getBlockAt(bx, testY + 1, bz);
            Block ground = w.getBlockAt(bx, testY - 1, bz);
            if (feet.isPassable() && head.isPassable() && !ground.isPassable()
                    && ground.getType() != Material.LAVA && ground.getType() != Material.FIRE) {
                return new Location(w, bx + 0.5, testY, bz + 0.5, zone.getWarpYaw(), zone.getWarpPitch());
            }
        }
        return new Location(w, zone.getWarpX(), by, zone.getWarpZ(), zone.getWarpYaw(), zone.getWarpPitch());
    }

    public void saveWarpLocation(AtlasZone zone, Location loc) {
        saveWarpLocation(zone, loc, true);
    }

    public void saveWarpLocation(AtlasZone zone, Location loc, boolean autoUpdateMapSlot) {
        zone.setWarpLocation(loc);
        String base = "zones." + zone.getId() + ".";
        FileConfiguration cfg = plugin.getConfig();
        cfg.set(base + "world", loc.getWorld().getName());
        cfg.set(base + "auto-ground", false);
        cfg.set(base + "warp.x", round2(loc.getX()));
        cfg.set(base + "warp.y", round2(loc.getY()));
        cfg.set(base + "warp.z", round2(loc.getZ()));
        cfg.set(base + "warp.yaw", round2(loc.getYaw()));
        cfg.set(base + "warp.pitch", round2(loc.getPitch()));

        if (autoUpdateMapSlot) {
            int newSlot = projectWorldToFreeMapSlot(loc.getX(), loc.getZ(), zone.getId());
            if (newSlot >= 0) {
                zone.setMapSlot(newSlot);
                cfg.set(base + "map-slot", newSlot);
            }
        }
        plugin.saveConfig();
    }

    public AtlasZone createZone(String displayName, Location loc) {
        if (displayName == null || displayName.isBlank() || loc == null || loc.getWorld() == null) {
            return null;
        }
        String cleanName = displayName.trim();
        String baseId = slugify(cleanName);
        if (baseId.isEmpty()) baseId = "punto";
        String id = baseId;
        int suffix = 2;
        while (zones.containsKey(id)) {
            id = baseId + "_" + suffix++;
        }

        int mapSlot = projectWorldToFreeMapSlot(loc.getX(), loc.getZ(), null);
        if (mapSlot < 0) mapSlot = 22;
        int warpSlot = findFreeWarpSlot();

        String hexColor = "#FEEB00";
        Color rgb = Color.fromRGB(254, 235, 0);
        String pinIa = "thunder_atlas:pin_gold";
        String iconModel = "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_star";
        Material fallback = Material.NETHER_STAR;
        String subtitle = "Punto marcado en el mapa";
        List<String> desc = List.of("&7Punto de interés marcado en", "&7el mapa de la ciudad.");
        List<String> narration = List.of(
                "Has llegado a " + cleanName + ".",
                "Un punto clave del nuevo mundo de ThunderMC."
        );

        double wx = round2(loc.getX());
        double wy = round2(loc.getY());
        double wz = round2(loc.getZ());
        float yaw = (float) round2(loc.getYaw());
        float pitch = (float) round2(loc.getPitch());

        double csx = round2(wx + 35.0), csy = round2(wy + 32.0), csz = round2(wz + 35.0);
        double cex = round2(wx - 35.0), cey = round2(wy + 26.0), cez = round2(wz + 35.0);
        double cfx = wx, cfy = round2(wy + 2.0), cfz = wz;

        String warpCardIa = "thunder_atlas:warp_" + id;
        AtlasZone zone = new AtlasZone(
                id, cleanName, subtitle, hexColor, rgb,
                pinIa, warpCardIa, iconModel, fallback, mapSlot, warpSlot,
                "BLOCK_BELL_USE", 1.1f, false,
                loc.getWorld().getName(), wx, wy, wz, yaw, pitch,
                csx, csy, csz, cex, cey, cez, cfx, cfy, cfz,
                new ArrayList<>(desc), new ArrayList<>(narration)
        );
        zones.put(id, zone);

        String base = "zones." + id + ".";
        FileConfiguration cfg = plugin.getConfig();
        cfg.set(base + "name", cleanName);
        cfg.set(base + "subtitle", subtitle);
        cfg.set(base + "color", hexColor);
        cfg.set(base + "particle-rgb", "254,235,0");
        cfg.set(base + "pin-ia", pinIa);
        cfg.set(base + "warp-card-ia", warpCardIa);
        cfg.set(base + "icon-model", iconModel);
        cfg.set(base + "fallback-material", fallback.name());
        cfg.set(base + "map-slot", mapSlot);
        cfg.set(base + "warp-slot", warpSlot);
        cfg.set(base + "sound", "BLOCK_BELL_USE");
        cfg.set(base + "sound-pitch", 1.1);
        cfg.set(base + "auto-ground", false);
        cfg.set(base + "world", loc.getWorld().getName());
        cfg.set(base + "warp.x", wx);
        cfg.set(base + "warp.y", wy);
        cfg.set(base + "warp.z", wz);
        cfg.set(base + "warp.yaw", yaw);
        cfg.set(base + "warp.pitch", pitch);
        cfg.set(base + "camera.start-x", csx);
        cfg.set(base + "camera.start-y", csy);
        cfg.set(base + "camera.start-z", csz);
        cfg.set(base + "camera.end-x", cex);
        cfg.set(base + "camera.end-y", cey);
        cfg.set(base + "camera.end-z", cez);
        cfg.set(base + "camera.focus-x", cfx);
        cfg.set(base + "camera.focus-y", cfy);
        cfg.set(base + "camera.focus-z", cfz);
        cfg.set(base + "description", desc);
        cfg.set(base + "narration", narration);
        plugin.saveConfig();
        return zone;
    }

    public void renameZone(AtlasZone zone, String newName) {
        String clean = newName.trim();
        zone.setName(clean);
        plugin.getConfig().set("zones." + zone.getId() + ".name", clean);
        plugin.saveConfig();
    }

    public void setZoneSubtitle(AtlasZone zone, String newSubtitle) {
        String clean = newSubtitle.trim();
        zone.setSubtitle(clean);
        plugin.getConfig().set("zones." + zone.getId() + ".subtitle", clean);
        plugin.saveConfig();
    }

    public boolean setZoneColor(AtlasZone zone, String presetOrHex) {
        String key = presetOrHex.toLowerCase(Locale.ROOT).trim();
        String hex;
        String rgbStr;
        String pinIa;
        switch (key) {
            case "gold", "amarillo", "dorado" -> {
                hex = "#FEEB00"; rgbStr = "254,235,0"; pinIa = "thunder_atlas:pin_gold";
            }
            case "red", "rojo" -> {
                hex = "#FF524B"; rgbStr = "255,82,75"; pinIa = "thunder_atlas:pin_red";
            }
            case "cyan", "cian", "esmeralda" -> {
                hex = "#38E4C8"; rgbStr = "56,228,200"; pinIa = "thunder_atlas:pin_cyan";
            }
            case "blue", "azul" -> {
                hex = "#4DB2FF"; rgbStr = "77,178,255"; pinIa = "thunder_atlas:pin_blue";
            }
            case "green", "verde" -> {
                hex = "#59E94F"; rgbStr = "89,233,79"; pinIa = "thunder_atlas:pin_green";
            }
            case "purple", "morado", "violeta" -> {
                hex = "#C86BFF"; rgbStr = "200,107,255"; pinIa = "thunder_atlas:pin_purple";
            }
            case "ice", "hielo", "celeste" -> {
                hex = "#9CE8FF"; rgbStr = "156,232,255"; pinIa = "thunder_atlas:pin_ice";
            }
            case "gray", "gris", "plata" -> {
                hex = "#B8C4D4"; rgbStr = "184,196,212"; pinIa = "thunder_atlas:pin_gray";
            }
            default -> {
                if (!key.matches("^#[0-9a-f]{6}$")) {
                    return false;
                }
                hex = key.toUpperCase(Locale.ROOT);
                int r = Integer.parseInt(hex.substring(1, 3), 16);
                int g = Integer.parseInt(hex.substring(3, 5), 16);
                int b = Integer.parseInt(hex.substring(5, 7), 16);
                rgbStr = r + "," + g + "," + b;
                pinIa = zone.getPinIaId();
            }
        }
        Color rgb = TextUtil.parseRgb(rgbStr, Color.YELLOW);
        zone.setColorTheme(hex, rgb, pinIa);
        String base = "zones." + zone.getId() + ".";
        FileConfiguration cfg = plugin.getConfig();
        cfg.set(base + "color", hex);
        cfg.set(base + "particle-rgb", rgbStr);
        cfg.set(base + "pin-ia", pinIa);
        plugin.saveConfig();
        return true;
    }

    public void setZoneMapSlot(AtlasZone zone, int newSlot) {
        if (newSlot < 0 || newSlot >= 45) return;
        int oldSlot = zone.getMapSlot();
        AtlasZone occupant = getZoneByMapSlot(newSlot);
        FileConfiguration cfg = plugin.getConfig();
        if (occupant != null && !occupant.getId().equals(zone.getId())) {
            occupant.setMapSlot(oldSlot);
            cfg.set("zones." + occupant.getId() + ".map-slot", oldSlot);
        }
        zone.setMapSlot(newSlot);
        cfg.set("zones." + zone.getId() + ".map-slot", newSlot);
        plugin.saveConfig();
    }

    public void setZoneWarpSlot(AtlasZone zone, int newSlot) {
        if (newSlot < 9 || newSlot >= 45) return;
        int oldSlot = zone.getWarpSlot();
        AtlasZone occupant = getZoneByWarpSlot(newSlot);
        FileConfiguration cfg = plugin.getConfig();
        if (occupant != null && !occupant.getId().equals(zone.getId())) {
            occupant.setWarpSlot(oldSlot);
            cfg.set("zones." + occupant.getId() + ".warp-slot", oldSlot);
        }
        zone.setWarpSlot(newSlot);
        cfg.set("zones." + zone.getId() + ".warp-slot", newSlot);
        plugin.saveConfig();
    }

    public boolean deleteZone(String id) {
        if (id == null) return false;
        String key = id.toLowerCase(Locale.ROOT);
        AtlasZone removed = zones.remove(key);
        if (removed == null) return false;
        plugin.getConfig().set("zones." + key, null);
        plugin.saveConfig();
        return true;
    }

    /**
     * Proyecta coordenadas reales (X, Z) al slot exacto (0..44) del GUI 9x5 del mapa 2D
     * usando los limites exactos de la textura renderizada desde SpawnBrutal.
     */
    public int projectWorldToRawMapSlot(double worldX, double worldZ) {
        double spanX = Math.max(1.0, guiMaxX - guiMinX);
        double spanZ = Math.max(1.0, guiMaxZ - guiMinZ);
        double normX = Math.max(0.0, Math.min(0.9999, (worldX - guiMinX) / spanX));
        double normZ = Math.max(0.0, Math.min(0.9999, (worldZ - guiMinZ) / spanZ));
        int col = Math.max(0, Math.min(8, (int) Math.floor(normX * 9.0)));
        int row = Math.max(0, Math.min(4, (int) Math.floor(normZ * 5.0)));
        return row * 9 + col;
    }

    /**
     * Proyecta (X, Z) a un slot libre (0..44), resolviendo colisiones por distancia continua
     * real al centro de cada casilla libre.
     */
    public int projectWorldToFreeMapSlot(double worldX, double worldZ, String excludeZoneId) {
        int ideal = projectWorldToRawMapSlot(worldX, worldZ);
        if (isMapSlotFree(ideal, excludeZoneId)) return ideal;

        double spanX = Math.max(1.0, guiMaxX - guiMinX);
        double spanZ = Math.max(1.0, guiMaxZ - guiMinZ);
        double exactCol = Math.max(0.0, Math.min(8.999, ((worldX - guiMinX) / spanX) * 9.0));
        double exactRow = Math.max(0.0, Math.min(4.999, ((worldZ - guiMinZ) / spanZ) * 5.0));

        int bestSlot = -1;
        double bestDistSq = Double.MAX_VALUE;
        for (int s = 0; s < 45; s++) {
            if (!isMapSlotFree(s, excludeZoneId)) continue;
            double centerRow = (s / 9) + 0.5;
            double centerCol = (s % 9) + 0.5;
            double dr = centerRow - exactRow;
            double dc = centerCol - exactCol;
            double dSq = dr * dr + dc * dc;
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                bestSlot = s;
            }
        }
        return bestSlot >= 0 ? bestSlot : ideal;
    }

    private boolean isMapSlotFree(int slot, String excludeZoneId) {
        for (AtlasZone z : zones.values()) {
            if (excludeZoneId != null && z.getId().equalsIgnoreCase(excludeZoneId)) continue;
            if (z.getMapSlot() == slot) return false;
        }
        return true;
    }

    private int findFreeWarpSlot() {
        Set<Integer> used = new HashSet<>();
        for (AtlasZone z : zones.values()) {
            used.add(z.getWarpSlot());
        }
        for (int s : PREFERRED_WARP_SLOTS) {
            if (!used.contains(s)) return s;
        }
        for (int s = 9; s < 45; s++) {
            if (!used.contains(s)) return s;
        }
        return 10;
    }

    public static String slugify(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        String slug = normalized.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.length() > 28) slug = slug.substring(0, 28);
        return slug;
    }

    public void saveCameraPoint(AtlasZone zone, String point, Location loc) {
        String base = "zones." + zone.getId() + ".camera.";
        FileConfiguration cfg = plugin.getConfig();
        switch (point.toLowerCase(Locale.ROOT)) {
            case "start" -> {
                zone.setCameraStart(loc);
                cfg.set(base + "start-x", round2(loc.getX()));
                cfg.set(base + "start-y", round2(loc.getY()));
                cfg.set(base + "start-z", round2(loc.getZ()));
            }
            case "end" -> {
                zone.setCameraEnd(loc);
                cfg.set(base + "end-x", round2(loc.getX()));
                cfg.set(base + "end-y", round2(loc.getY()));
                cfg.set(base + "end-z", round2(loc.getZ()));
            }
            case "focus" -> {
                zone.setCameraFocus(loc);
                cfg.set(base + "focus-x", round2(loc.getX()));
                cfg.set(base + "focus-y", round2(loc.getY()));
                cfg.set(base + "focus-z", round2(loc.getZ()));
            }
        }
        plugin.saveConfig();
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
