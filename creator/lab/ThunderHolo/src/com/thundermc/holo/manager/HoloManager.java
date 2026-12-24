package com.thundermc.holo.manager;

import com.thundermc.holo.ThunderHoloPlugin;
import com.thundermc.holo.model.HoloEntry;
import com.thundermc.holo.model.HoloGroup;
import com.thundermc.holo.util.HoloTextUtil;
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
import java.util.*;

public class HoloManager {

    private final ThunderHoloPlugin plugin;
    private final File groupsFile;
    private final File hologramsFile;

    private final Map<String, HoloGroup> groups = new LinkedHashMap<>();
    private final Map<String, HoloEntry> holograms = new LinkedHashMap<>();
    private final Map<UUID, String> activeGroupByPlayer = new HashMap<>();

    private String hologramPrefix = "th_";
    private double defaultHeightOffset = 1.5;
    private String defaultGroupId = "default";

    public HoloManager(ThunderHoloPlugin plugin) {
        this.plugin = plugin;
        this.groupsFile = new File(plugin.getDataFolder(), "groups.yml");
        this.hologramsFile = new File(plugin.getDataFolder(), "holograms.yml");
    }

    public void enable() {
        ensureDefaults();
        loadConfigSettings();
        loadGroups();
        loadHolograms();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int synced = syncAllToFancyHolograms();
            plugin.getLogger().info("ThunderHolo activo: " + groups.size() + " grupos, "
                    + holograms.size() + " hologramas (" + synced + " sincronizados con FancyHolograms).");
        }, 40L);
    }

    public void reload() {
        plugin.reloadConfig();
        ensureDefaults();
        loadConfigSettings();
        loadGroups();
        loadHolograms();
        syncAllToFancyHolograms();
    }

    private void ensureDefaults() {
        if (!groupsFile.exists()) {
            plugin.saveResource("groups.yml", false);
        }
        if (!hologramsFile.exists()) {
            saveHolograms();
        }
    }

    private void loadConfigSettings() {
        hologramPrefix = plugin.getConfig().getString("settings.hologram-prefix", "th_");
        if (hologramPrefix == null || hologramPrefix.isBlank()) hologramPrefix = "th_";
        defaultHeightOffset = plugin.getConfig().getDouble("settings.default-height-offset", 1.5);
        defaultGroupId = HoloTextUtil.slugify(plugin.getConfig().getString("settings.default-group", "default"), "default");
    }

    // ==================== GRUPOS ====================

    public HoloGroup getOrCreateGroup(String rawGroupId) {
        String id = HoloTextUtil.slugify(rawGroupId, defaultGroupId);
        return groups.computeIfAbsent(id, k -> {
            HoloGroup g = new HoloGroup(k);
            saveGroups();
            return g;
        });
    }

    public HoloGroup getGroup(String rawGroupId) {
        if (rawGroupId == null) return groups.get(defaultGroupId);
        return groups.get(HoloTextUtil.slugify(rawGroupId, defaultGroupId));
    }

    public Collection<HoloGroup> getGroups() {
        return Collections.unmodifiableCollection(groups.values());
    }

    public String getActiveGroup(UUID playerId) {
        return activeGroupByPlayer.getOrDefault(playerId, defaultGroupId);
    }

    public String setActiveGroup(UUID playerId, String rawGroupId) {
        HoloGroup g = getOrCreateGroup(rawGroupId);
        activeGroupByPlayer.put(playerId, g.getId());
        return g.getId();
    }

    // ==================== HOLOGRAMAS ====================

    public Collection<HoloEntry> getHolograms() {
        return Collections.unmodifiableCollection(holograms.values());
    }

    public List<HoloEntry> getHologramsByGroup(String groupId) {
        String norm = HoloTextUtil.slugify(groupId, defaultGroupId);
        List<HoloEntry> out = new ArrayList<>();
        for (HoloEntry e : holograms.values()) {
            if (e.getGroupId().equalsIgnoreCase(norm)) {
                out.add(e);
            }
        }
        return out;
    }

    public HoloEntry getHologram(String id) {
        if (id == null) return null;
        return holograms.get(id.toLowerCase(Locale.ROOT));
    }

    public HoloEntry createHologram(String displayName, String groupId, Location playerLoc) {
        if (displayName == null || displayName.isBlank() || playerLoc == null || playerLoc.getWorld() == null) {
            return null;
        }
        String cleanName = displayName.trim();
        HoloGroup group = getOrCreateGroup(groupId != null ? groupId : defaultGroupId);

        String baseId = HoloTextUtil.slugify(cleanName, "holo");
        String id = baseId;
        int suffix = 2;
        while (holograms.containsKey(id)) {
            id = baseId + "_" + suffix++;
        }

        double x = round2(playerLoc.getX());
        double y = round2(playerLoc.getY() + defaultHeightOffset);
        double z = round2(playerLoc.getZ());
        float yaw = round2Float(playerLoc.getYaw());

        HoloEntry entry = new HoloEntry(id, cleanName, group.getId(), playerLoc.getWorld().getName(), x, y, z, yaw, 0f, true);
        holograms.put(id, entry);
        saveHolograms();
        upsertFancyHologram(entry, true);
        return entry;
    }

    public boolean moveHologram(String id, Location playerLoc) {
        HoloEntry entry = getHologram(id);
        if (entry == null || playerLoc == null || playerLoc.getWorld() == null) return false;
        entry.setPosition(
                playerLoc.getWorld().getName(),
                round2(playerLoc.getX()),
                round2(playerLoc.getY() + defaultHeightOffset),
                round2(playerLoc.getZ()),
                round2Float(playerLoc.getYaw()),
                0f
        );
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public boolean setHologramGroup(String id, String newGroupId) {
        HoloEntry entry = getHologram(id);
        if (entry == null) return false;
        HoloGroup g = getOrCreateGroup(newGroupId);
        entry.setGroupId(g.getId());
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public boolean renameHologram(String id, String newName) {
        HoloEntry entry = getHologram(id);
        if (entry == null || newName == null || newName.isBlank()) return false;
        entry.setDisplayName(newName.trim());
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public boolean setLines(String id, List<String> lines) {
        HoloEntry entry = getHologram(id);
        if (entry == null) return false;
        entry.setLines(lines == null || lines.isEmpty() ? null : new ArrayList<>(lines));
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public boolean addLine(String id, String line) {
        HoloEntry entry = getHologram(id);
        if (entry == null || line == null) return false;
        List<String> current = entry.getLines() != null
                ? new ArrayList<>(entry.getLines())
                : new ArrayList<>(resolveRawTemplateLines(entry));
        current.add(line);
        entry.setLines(current);
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public boolean nudgeHeight(String id, double deltaY) {
        HoloEntry entry = getHologram(id);
        if (entry == null) return false;
        entry.setY(round2(entry.getY() + deltaY));
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public int nudgeGroupHeight(String groupId, double deltaY) {
        List<HoloEntry> list = getHologramsByGroup(groupId);
        for (HoloEntry entry : list) {
            entry.setY(round2(entry.getY() + deltaY));
            if (entry.isVisible()) upsertFancyHologram(entry, false);
        }
        if (!list.isEmpty()) {
            saveFancyHolograms();
            saveHolograms();
        }
        return list.size();
    }

    public boolean rescaleHologram(String id, Float scale) {
        HoloEntry entry = getHologram(id);
        if (entry == null) return false;
        entry.setScale(scale == null ? null : clampScale(scale));
        saveHolograms();
        if (entry.isVisible()) upsertFancyHologram(entry, true);
        return true;
    }

    public int rescaleGroup(String groupId, float scale) {
        HoloGroup g = getGroup(groupId);
        if (g == null) return 0;
        float clamped = clampScale(scale);
        g.setScale(clamped);
        saveGroups();
        int count = 0;
        for (HoloEntry entry : getHologramsByGroup(g.getId())) {
            if (entry.isVisible()) upsertFancyHologram(entry, false);
            count++;
        }
        saveFancyHolograms();
        return count;
    }

    public boolean setVisible(String id, boolean visible) {
        HoloEntry entry = getHologram(id);
        if (entry == null) return false;
        entry.setVisible(visible);
        saveHolograms();
        if (visible) {
            upsertFancyHologram(entry, true);
        } else {
            removeFancyHologram(entry.getId(), true);
        }
        return true;
    }

    public int setGroupVisible(String groupId, boolean visible) {
        List<HoloEntry> list = getHologramsByGroup(groupId);
        for (HoloEntry entry : list) {
            entry.setVisible(visible);
            if (visible) {
                upsertFancyHologram(entry, false);
            } else {
                removeFancyHologram(entry.getId(), false);
            }
        }
        if (!list.isEmpty()) {
            saveFancyHolograms();
            saveHolograms();
        }
        return list.size();
    }

    public boolean deleteHologram(String id) {
        if (id == null) return false;
        HoloEntry removed = holograms.remove(id.toLowerCase(Locale.ROOT));
        if (removed == null) return false;
        removeFancyHologram(removed.getId(), true);
        saveHolograms();
        return true;
    }

    public int deleteGroup(String groupId) {
        List<HoloEntry> list = getHologramsByGroup(groupId);
        for (HoloEntry entry : list) {
            holograms.remove(entry.getId());
            removeFancyHologram(entry.getId(), false);
        }
        if (!list.isEmpty()) {
            saveFancyHolograms();
            saveHolograms();
        }
        return list.size();
    }

    // ==================== FANCYHOLOGRAMS SYNC ====================

    public String getFancyName(String id) {
        return hologramPrefix + id;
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

    public int syncAllToFancyHolograms() {
        if (!isFancyHologramsAvailable()) return 0;

        HologramManager hm = FancyHologramsPlugin.get().getHologramManager();
        Set<String> validFancyNames = new HashSet<>();
        int synced = 0;

        for (HoloEntry entry : holograms.values()) {
            String fancyName = getFancyName(entry.getId());
            if (entry.isVisible()) {
                validFancyNames.add(fancyName);
                if (upsertFancyHologram(entry, false)) synced++;
            } else {
                removeFancyHologram(entry.getId(), false);
            }
        }

        // Limpiar huérfanos en FancyHolograms que empiecen por nuestro prefijo pero ya no existan en holograms.yml
        List<Hologram> toRemove = new ArrayList<>();
        for (Hologram h : hm.getHolograms()) {
            String name = h.getName();
            if (name != null && name.startsWith(hologramPrefix) && !validFancyNames.contains(name)) {
                toRemove.add(h);
            }
        }
        for (Hologram orphan : toRemove) {
            hm.removeHologram(orphan);
        }

        saveFancyHolograms();
        return synced;
    }

    private boolean upsertFancyHologram(HoloEntry entry, boolean save) {
        if (!isFancyHologramsAvailable()) return false;
        Location loc = entry.toLocation();
        if (loc == null) return false;

        try {
            HologramManager hm = FancyHologramsPlugin.get().getHologramManager();
            String fancyName = getFancyName(entry.getId());

            HoloGroup group = getGroup(entry.getGroupId());
            if (group == null) group = getOrCreateGroup(defaultGroupId);

            float scale = clampScale(entry.getScale() != null ? entry.getScale() : group.getScale());
            Display.Billboard billboard = entry.getBillboard() != null ? entry.getBillboard() : group.getBillboard();
            TextDisplay.TextAlignment alignment = entry.getTextAlignment() != null ? entry.getTextAlignment() : group.getTextAlignment();
            String bgRaw = entry.getBackground() != null ? entry.getBackground() : group.getBackground();
            boolean shadow = entry.getTextShadow() != null ? entry.getTextShadow() : group.isTextShadow();
            boolean seeThrough = entry.getSeeThrough() != null ? entry.getSeeThrough() : group.isSeeThrough();
            int visDist = Math.max(8, entry.getVisibilityDistance() != null ? entry.getVisibilityDistance() : group.getVisibilityDistance());
            int updateInterval = entry.getUpdateInterval() != null ? entry.getUpdateInterval() : group.getUpdateInterval();
            float transY = entry.getTranslationY() != null ? entry.getTranslationY() : group.getTranslationY();
            List<String> lines = resolveFinalLines(entry, group);

            Optional<Hologram> existingOpt = hm.getHologram(fancyName);
            if (existingOpt.isPresent() && existingOpt.get().getData() instanceof TextHologramData data) {
                Hologram holo = existingOpt.get();
                applyData(data, loc, lines, bgRaw, shadow, seeThrough, alignment, billboard, scale, transY, visDist, updateInterval);
                holo.forceUpdate();
                holo.refreshForViewers();
                if (save) hm.saveHolograms();
                return true;
            }

            if (existingOpt.isPresent()) {
                hm.removeHologram(existingOpt.get());
            }

            TextHologramData data = new TextHologramData(fancyName, loc);
            applyData(data, loc, lines, bgRaw, shadow, seeThrough, alignment, billboard, scale, transY, visDist, updateInterval);

            Hologram holo = hm.create(data);
            hm.addHologram(holo);
            holo.refreshForViewers();
            if (save) hm.saveHolograms();
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Error sincronizando holograma " + entry.getId() + ": " + t.getMessage());
            return false;
        }
    }

    private void applyData(TextHologramData data, Location loc, List<String> lines, String bgRaw,
                           boolean shadow, boolean seeThrough, TextDisplay.TextAlignment alignment,
                           Display.Billboard billboard, float scale, float transY,
                           int visDist, int updateInterval) {
        data.setLocation(loc);
        data.setText(lines);
        data.setBackground(HoloTextUtil.parseBackground(bgRaw));
        data.setTextShadow(shadow);
        data.setSeeThrough(seeThrough);
        data.setTextAlignment(alignment);
        data.setBillboard(billboard);
        data.setScale(new Vector3f(scale, scale, scale));
        data.setTranslation(new Vector3f(0f, transY, 0f));
        data.setVisibilityDistance(visDist);
        data.setTextUpdateInterval(updateInterval);
        data.setPersistent(true);
    }

    private List<String> resolveRawTemplateLines(HoloEntry entry) {
        HoloGroup group = getGroup(entry.getGroupId());
        if (group == null) group = getOrCreateGroup(defaultGroupId);
        return group.getDefaultLines();
    }

    private List<String> resolveFinalLines(HoloEntry entry, HoloGroup group) {
        boolean useSmallCaps = entry.getSmallCaps() != null ? entry.getSmallCaps() : group.isSmallCaps();
        String nameValue = useSmallCaps ? HoloTextUtil.toSmallCaps(entry.getDisplayName()) : entry.getDisplayName();

        List<String> source = (entry.getLines() != null && !entry.getLines().isEmpty())
                ? entry.getLines()
                : group.getDefaultLines();

        List<String> resolved = new ArrayList<>(source.size());
        for (String line : source) {
            resolved.add(line
                    .replace("{name}", nameValue)
                    .replace("{raw_name}", entry.getDisplayName())
                    .replace("{id}", entry.getId())
                    .replace("{group}", entry.getGroupId()));
        }
        return resolved;
    }

    private void removeFancyHologram(String id, boolean save) {
        if (!isFancyHologramsAvailable()) return;
        try {
            HologramManager hm = FancyHologramsPlugin.get().getHologramManager();
            Optional<Hologram> opt = hm.getHologram(getFancyName(id));
            if (opt.isPresent()) {
                hm.removeHologram(opt.get());
                if (save) hm.saveHolograms();
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Error eliminando holograma " + id + ": " + t.getMessage());
        }
    }

    private void saveFancyHolograms() {
        if (!isFancyHologramsAvailable()) return;
        try {
            FancyHologramsPlugin.get().getHologramManager().saveHolograms();
        } catch (Throwable t) {
            plugin.getLogger().warning("Error guardando FancyHolograms: " + t.getMessage());
        }
    }

    // ==================== PERSISTENCIA YAML ====================

    private void loadGroups() {
        groups.clear();
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(groupsFile);
        ConfigurationSection sec = yml.getConfigurationSection("groups");
        if (sec != null) {
            for (String rawKey : sec.getKeys(false)) {
                ConfigurationSection gSec = sec.getConfigurationSection(rawKey);
                if (gSec == null) continue;
                String id = HoloTextUtil.slugify(rawKey, defaultGroupId);
                HoloGroup g = new HoloGroup(id);
                g.setScale(clampScale((float) gSec.getDouble("scale", 1.0)));
                g.setBillboard(parseBillboard(gSec.getString("billboard", "CENTER"), Display.Billboard.CENTER));
                g.setTextAlignment(parseAlignment(gSec.getString("text-alignment", "CENTER"), TextDisplay.TextAlignment.CENTER));
                g.setBackground(gSec.getString("background", "TRANSPARENT"));
                g.setTextShadow(gSec.getBoolean("text-shadow", true));
                g.setSeeThrough(gSec.getBoolean("see-through", false));
                g.setVisibilityDistance(Math.max(8, gSec.getInt("visibility-distance", 48)));
                g.setUpdateInterval(gSec.getInt("update-interval", -1));
                g.setSmallCaps(gSec.getBoolean("small-caps", false));
                g.setTranslationY((float) gSec.getDouble("translation-y", 0.0));
                List<String> lines = gSec.getStringList("default-lines");
                if (!lines.isEmpty()) g.setDefaultLines(lines);
                groups.put(id, g);
            }
        }
        if (!groups.containsKey(defaultGroupId)) {
            groups.put(defaultGroupId, new HoloGroup(defaultGroupId));
            saveGroups();
        }
    }

    public synchronized void saveGroups() {
        YamlConfiguration yml = new YamlConfiguration();
        for (HoloGroup g : groups.values()) {
            String base = "groups." + g.getId() + ".";
            yml.set(base + "scale", round2(g.getScale()));
            yml.set(base + "billboard", g.getBillboard().name());
            yml.set(base + "text-alignment", g.getTextAlignment().name());
            yml.set(base + "background", g.getBackground());
            yml.set(base + "text-shadow", g.isTextShadow());
            yml.set(base + "see-through", g.isSeeThrough());
            yml.set(base + "visibility-distance", g.getVisibilityDistance());
            yml.set(base + "update-interval", g.getUpdateInterval());
            yml.set(base + "small-caps", g.isSmallCaps());
            yml.set(base + "translation-y", round2(g.getTranslationY()));
            yml.set(base + "default-lines", g.getDefaultLines());
        }
        atomicSave(yml, groupsFile);
    }

    private void loadHolograms() {
        holograms.clear();
        if (!hologramsFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(hologramsFile);
        ConfigurationSection sec = yml.getConfigurationSection("holograms");
        if (sec == null) return;

        for (String rawId : sec.getKeys(false)) {
            ConfigurationSection h = sec.getConfigurationSection(rawId);
            if (h == null) continue;
            String id = rawId.toLowerCase(Locale.ROOT);
            String name = h.getString("name", id);
            String group = HoloTextUtil.slugify(h.getString("group", defaultGroupId), defaultGroupId);
            getOrCreateGroup(group);

            String world = h.getString("world", "world");
            double x = h.getDouble("x", 0.5);
            double y = h.getDouble("y", 64.0);
            double z = h.getDouble("z", 0.5);
            float yaw = (float) h.getDouble("yaw", 0.0);
            float pitch = (float) h.getDouble("pitch", 0.0);
            boolean visible = h.getBoolean("visible", true);

            HoloEntry entry = new HoloEntry(id, name, group, world, x, y, z, yaw, pitch, visible);
            if (h.contains("lines")) {
                List<String> l = h.getStringList("lines");
                if (!l.isEmpty()) entry.setLines(l);
            }
            if (h.contains("scale")) entry.setScale(clampScale((float) h.getDouble("scale")));
            if (h.contains("billboard")) entry.setBillboard(parseBillboard(h.getString("billboard"), null));
            if (h.contains("text-alignment")) entry.setTextAlignment(parseAlignment(h.getString("text-alignment"), null));
            if (h.contains("background")) entry.setBackground(h.getString("background"));
            if (h.contains("text-shadow")) entry.setTextShadow(h.getBoolean("text-shadow"));
            if (h.contains("see-through")) entry.setSeeThrough(h.getBoolean("see-through"));
            if (h.contains("visibility-distance")) entry.setVisibilityDistance(h.getInt("visibility-distance"));
            if (h.contains("update-interval")) entry.setUpdateInterval(h.getInt("update-interval"));
            if (h.contains("small-caps")) entry.setSmallCaps(h.getBoolean("small-caps"));
            if (h.contains("translation-y")) entry.setTranslationY((float) h.getDouble("translation-y"));

            holograms.put(id, entry);
        }
    }

    public synchronized void saveHolograms() {
        YamlConfiguration yml = new YamlConfiguration();
        for (HoloEntry e : holograms.values()) {
            String base = "holograms." + e.getId() + ".";
            yml.set(base + "name", e.getDisplayName());
            yml.set(base + "group", e.getGroupId());
            yml.set(base + "world", e.getWorldName());
            yml.set(base + "x", e.getX());
            yml.set(base + "y", e.getY());
            yml.set(base + "z", e.getZ());
            yml.set(base + "yaw", round2(e.getYaw()));
            yml.set(base + "pitch", round2(e.getPitch()));
            yml.set(base + "visible", e.isVisible());

            if (e.getLines() != null) yml.set(base + "lines", e.getLines());
            if (e.getScale() != null) yml.set(base + "scale", round2(e.getScale()));
            if (e.getBillboard() != null) yml.set(base + "billboard", e.getBillboard().name());
            if (e.getTextAlignment() != null) yml.set(base + "text-alignment", e.getTextAlignment().name());
            if (e.getBackground() != null) yml.set(base + "background", e.getBackground());
            if (e.getTextShadow() != null) yml.set(base + "text-shadow", e.getTextShadow());
            if (e.getSeeThrough() != null) yml.set(base + "see-through", e.getSeeThrough());
            if (e.getVisibilityDistance() != null) yml.set(base + "visibility-distance", e.getVisibilityDistance());
            if (e.getUpdateInterval() != null) yml.set(base + "update-interval", e.getUpdateInterval());
            if (e.getSmallCaps() != null) yml.set(base + "small-caps", e.getSmallCaps());
            if (e.getTranslationY() != null) yml.set(base + "translation-y", round2(e.getTranslationY()));
        }
        atomicSave(yml, hologramsFile);
    }

    private void atomicSave(YamlConfiguration yml, File target) {
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            File tmp = new File(plugin.getDataFolder(), target.getName() + ".tmp");
            yml.save(tmp);
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar " + target.getName() + ": " + e.getMessage());
        }
    }

    private Display.Billboard parseBillboard(String raw, Display.Billboard fallback) {
        if (raw == null) return fallback;
        try {
            return Display.Billboard.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private TextDisplay.TextAlignment parseAlignment(String raw, TextDisplay.TextAlignment fallback) {
        if (raw == null) return fallback;
        try {
            return TextDisplay.TextAlignment.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    public double getDefaultHeightOffset() { return defaultHeightOffset; }

    private float clampScale(float s) {
        return Math.max(0.1f, Math.min(35.0f, s));
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private float round2Float(float v) {
        return Math.round(v * 100.0f) / 100.0f;
    }
}
