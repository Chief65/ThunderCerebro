package com.thundermc.crateeffects.hologram;

import com.thundermc.crateeffects.CrateEffects;
import com.thundermc.crateeffects.ambient.AmbientEffectManager;
import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.data.TextHologramData;
import de.oliver.fancyholograms.api.hologram.Hologram;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Vector3f;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.api.event.CrateOpenEvent;
import su.nightexpress.excellentcrates.crate.impl.Crate;
import su.nightexpress.excellentcrates.util.pos.WorldPos;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CrateHologramManager implements Listener {

    // Etiquetas inline por línea:
    // Ejemplos de escala: !scale:2, !scale:1.5, !scale=2, !escala:2, !size:2, !tamano:2, [scale:2], <scale:2>
    private static final Pattern INLINE_SCALE_PATTERN = Pattern.compile(
            "(?i)(?:!(?:scale|escala|size|tamano)[:=\\s]+([0-9]+(?:\\.[0-9]+)?)|[\\[<](?:scale|escala|size|tamano)[:=\\s]+([0-9]+(?:\\.[0-9]+)?)[\\]>])"
    );

    // Ejemplos de fondo: !fondo, !fondo:90, !bg, !background, [fondo], <fondo>
    private static final Pattern INLINE_FONDO_PATTERN = Pattern.compile(
            "(?i)(?:!(?:fondo|bg|background)(?:[:=]([0-9]{1,3}))?|[\\[<](?:fondo|bg|background)(?:[:=]([0-9]{1,3}))?[\\]>])"
    );

    // Conversor de &#RRGGBB a <#RRGGBB>
    private static final Pattern LEGACY_HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private final CrateEffects plugin;

    private boolean enabled;
    private boolean disableNativeHolograms;
    private double yOffset;
    private float defaultScale;
    private double lineSpacing;
    private int defaultBgAlpha;
    private int bgRed;
    private int bgGreen;
    private int bgBlue;
    private List<String> defaultBodyTemplate;

    // Entradas unificadas por bloque físico (coordenadas serializadas)
    private final Map<String, CrateHoloEntry> entries = new ConcurrentHashMap<>();

    private BukkitTask refreshTask;

    public static class ParsedLine {
        public final String text;
        public final float scale;
        public final boolean hasBackground;
        public final int bgAlpha;

        public ParsedLine(String text, float scale, boolean hasBackground, int bgAlpha) {
            this.text = text;
            this.scale = scale;
            this.hasBackground = hasBackground;
            this.bgAlpha = bgAlpha;
        }
    }

    public static class CrateHoloEntry {
        public final String crateId;
        public final int index;
        public final Location blockLocation;
        public final List<ParsedLine> parsedLines;
        public final double crateYOffset;

        public final List<Hologram> holograms = new ArrayList<>();
        public final List<TextDisplay> nativeDisplays = new ArrayList<>();
        public boolean hidden = false;

        public CrateHoloEntry(String crateId, int index, Location blockLocation, List<ParsedLine> parsedLines, double crateYOffset) {
            this.crateId = crateId;
            this.index = index;
            this.blockLocation = blockLocation;
            this.parsedLines = parsedLines;
            this.crateYOffset = crateYOffset;
        }

        public void destroy() {
            if (!holograms.isEmpty()) {
                for (Hologram hologram : holograms) {
                    try {
                        for (Player player : Bukkit.getOnlinePlayers()) {
                            hologram.forceHideHologram(player);
                        }
                        FancyHologramsPlugin.get().getHologramManager().removeHologram(hologram);
                        hologram.deleteHologram();
                    } catch (Throwable ignored) {}
                }
                holograms.clear();
            }
            if (!nativeDisplays.isEmpty()) {
                for (TextDisplay td : nativeDisplays) {
                    try {
                        if (td != null && td.isValid()) {
                            td.remove();
                        }
                    } catch (Throwable ignored) {}
                }
                nativeDisplays.clear();
            }
            hidden = true;
        }
    }

    public CrateHologramManager(CrateEffects plugin) {
        this.plugin = plugin;
    }

    public void load() {
        stop();

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("holograms");
        if (sec == null) {
            this.enabled = true;
            this.disableNativeHolograms = true;
            this.yOffset = 1.35;
            this.defaultScale = 0.90f;
            this.lineSpacing = 0.26;
            this.defaultBgAlpha = 90;
            this.bgRed = 0;
            this.bgGreen = 0;
            this.bgBlue = 0;
            this.defaultBodyTemplate = Arrays.asList(
                    "&f&lCONSIGUE LLAVES",
                    "&7/almas &8- &7/tienda",
                    "{stars}",
                    "&7▲ &fClick-Izq: &7Preview ▲",
                    "&a▲ &aClick-Der: &aAbrir &a▲"
            );
        } else {
            this.enabled = sec.getBoolean("enabled", true);
            this.disableNativeHolograms = sec.getBoolean("disable_excellentcrates_holograms", true);
            this.yOffset = sec.getDouble("y_offset", 1.35);
            this.defaultScale = (float) sec.getDouble("scale", 0.90);
            this.lineSpacing = sec.getDouble("line_spacing", 0.26);
            this.defaultBgAlpha = Math.max(0, Math.min(255, sec.getInt("background_opacity", 90)));

            String rgbStr = sec.getString("background_rgb", "0, 0, 0");
            int r = 0, g = 0, b = 0;
            if (rgbStr != null) {
                String[] parts = rgbStr.split(",");
                if (parts.length == 3) {
                    try {
                        r = Math.max(0, Math.min(255, Integer.parseInt(parts[0].trim())));
                        g = Math.max(0, Math.min(255, Integer.parseInt(parts[1].trim())));
                        b = Math.max(0, Math.min(255, Integer.parseInt(parts[2].trim())));
                    } catch (NumberFormatException ignored) {}
                }
            }
            this.bgRed = r;
            this.bgGreen = g;
            this.bgBlue = b;

            this.defaultBodyTemplate = sec.getStringList("body_template");
            if (this.defaultBodyTemplate == null || this.defaultBodyTemplate.isEmpty()) {
                this.defaultBodyTemplate = Arrays.asList(
                        "&f&lCONSIGUE LLAVES",
                        "&7/almas &8- &7/tienda",
                        "{stars}",
                        "&7▲ &fClick-Izq: &7Preview ▲",
                        "&a▲ &aClick-Der: &aAbrir &a▲"
                );
            }
        }

        if (!enabled) {
            plugin.getLogger().info("Hologramas de cajas desactivados en config.");
            return;
        }

        // Tarea diferida para sincronizar cajas tras carga completa
        refreshTask = new BukkitRunnable() {
            @Override
            public void run() {
                spawnAllCrateHolograms();
            }
        }.runTaskLater(plugin, 30L);
    }

    public void stop() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        cleanup();
    }

    public void cleanup() {
        for (CrateHoloEntry entry : entries.values()) {
            entry.destroy();
        }
        entries.clear();
    }

    public void spawnAllCrateHolograms() {
        cleanup();

        if (!Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) return;

        try {
            Collection<Crate> crates = CratesAPI.getPlugin().getCrateManager().getCrates();
            if (crates == null || crates.isEmpty()) return;

            ConfigurationSection cratesSec = plugin.getConfig().getConfigurationSection("holograms.crates");

            for (Crate crate : crates) {
                if (disableNativeHolograms) {
                    try {
                        crate.removeHologram();
                    } catch (Throwable ignored) {}
                }

                Set<WorldPos> positions = crate.getBlockPositions();
                if (positions == null || positions.isEmpty()) continue;

                String crateId = crate.getId().toLowerCase();
                ConfigurationSection cSec = cratesSec != null ? cratesSec.getConfigurationSection(crateId) : null;

                float crateBaseScale = (cSec != null && cSec.contains("scale"))
                        ? (float) cSec.getDouble("scale", this.defaultScale)
                        : this.defaultScale;
                double crateYOffset = (cSec != null && cSec.contains("y_offset"))
                        ? cSec.getDouble("y_offset", this.yOffset)
                        : this.yOffset;

                List<String> rawLines = new ArrayList<>();

                // 1. Si la caja define 'lines' explícitamente, se usa control total línea a línea
                if (cSec != null && cSec.isList("lines")) {
                    rawLines.addAll(cSec.getStringList("lines"));
                } else {
                    // 2. Título configurable
                    if (cSec != null && cSec.isList("title")) {
                        rawLines.addAll(cSec.getStringList("title"));
                    } else if (cSec != null && cSec.isString("title")) {
                        rawLines.add(cSec.getString("title"));
                    } else {
                        rawLines.add("&6&lCAJA");
                        rawLines.add("&e&l" + crate.getName().toUpperCase());
                    }

                    // 3. Estrellas
                    String stars = (cSec != null && cSec.contains("stars")) ? cSec.getString("stars") : "&e★★★★★";

                    // 4. Cuerpo configurable
                    if (cSec != null && cSec.isList("body")) {
                        rawLines.addAll(cSec.getStringList("body"));
                    } else {
                        for (String line : defaultBodyTemplate) {
                            rawLines.add(line.replace("{stars}", stars));
                        }
                    }
                }

                List<ParsedLine> parsedLines = new ArrayList<>(rawLines.size());
                for (String raw : rawLines) {
                    parsedLines.add(parseLine(raw, crateBaseScale));
                }

                int idx = 0;
                for (WorldPos wp : positions) {
                    Location loc = wp.toLocation();
                    if (loc == null || loc.getWorld() == null) continue;

                    createEntryAndSpawn(crateId, idx++, loc, parsedLines, crateYOffset);
                }
            }
            plugin.getLogger().info("Hologramas de cajas con escala por linea y !fondo desplegados en " + entries.size() + " bloques.");
        } catch (Throwable t) {
            plugin.getLogger().warning("Error al inicializar hologramas de cajas: " + t.getMessage());
        }
    }

    /**
     * Extrae etiquetas inline de escala (!scale:2, !escala:1.5, etc.) y fondo (!fondo, !fondo:80, etc.)
     * limpiando la línea de texto resultante.
     */
    private ParsedLine parseLine(String rawLine, float fallbackScale) {
        if (rawLine == null) {
            return new ParsedLine("", fallbackScale, false, defaultBgAlpha);
        }

        String working = rawLine;
        float lineScale = fallbackScale;
        boolean hasBg = false;
        int bgAlpha = this.defaultBgAlpha;

        // 1. Extraer etiqueta de escala (!scale:X)
        Matcher scaleMatcher = INLINE_SCALE_PATTERN.matcher(working);
        if (scaleMatcher.find()) {
            String numStr = scaleMatcher.group(1) != null ? scaleMatcher.group(1) : scaleMatcher.group(2);
            try {
                float parsed = Float.parseFloat(numStr);
                if (parsed > 0.05f && parsed <= 10.0f) {
                    lineScale = parsed;
                }
            } catch (NumberFormatException ignored) {}
            working = scaleMatcher.replaceAll("");
        }

        // 2. Extraer etiqueta de fondo (!fondo / !fondo:alpha)
        Matcher fondoMatcher = INLINE_FONDO_PATTERN.matcher(working);
        if (fondoMatcher.find()) {
            hasBg = true;
            String alphaStr = fondoMatcher.group(1) != null ? fondoMatcher.group(1) : fondoMatcher.group(2);
            if (alphaStr != null && !alphaStr.isEmpty()) {
                try {
                    bgAlpha = Math.max(0, Math.min(255, Integer.parseInt(alphaStr)));
                } catch (NumberFormatException ignored) {}
            }
            working = fondoMatcher.replaceAll("");
        }

        // Limpiar espacios sobrantes en los extremos dejados al quitar las etiquetas
        String cleaned = working.trim();

        return new ParsedLine(cleaned, lineScale, hasBg, bgAlpha);
    }

    private void createEntryAndSpawn(String crateId, int index, Location blockLoc, List<ParsedLine> parsedLines, double crateYOffset) {
        String locKey = serializeLocation(blockLoc);
        CrateHoloEntry entry = new CrateHoloEntry(crateId, index, blockLoc, parsedLines, crateYOffset);
        entries.put(locKey, entry);
        spawnHologram(entry);
    }

    private void spawnHologram(CrateHoloEntry entry) {
        Location blockLoc = entry.blockLocation;
        boolean useFancy = Bukkit.getPluginManager().isPluginEnabled("FancyHolograms");

        // Limpiar cualquier holograma residual previo (incluyendo el antiguo monolítico y por líneas)
        if (useFancy) {
            try {
                String legacyName = "ce_crate_" + entry.crateId + "_" + entry.index;
                removeFancyHologramByName(legacyName);
                for (int i = 0; i < 32; i++) {
                    removeFancyHologramByName(legacyName + "_l" + i);
                }
            } catch (Throwable ignored) {}
        }

        List<ParsedLine> lines = entry.parsedLines;
        if (lines == null || lines.isEmpty()) return;

        // Apilado vertical desde la última línea (abajo, en crateYOffset) hacia la primera línea (arriba)
        double currentY = entry.crateYOffset;

        for (int i = lines.size() - 1; i >= 0; i--) {
            ParsedLine line = lines.get(i);
            Location lineLoc = blockLoc.clone().add(0.5, currentY, 0.5);

            // Si la línea no está vacía, spawnear su Display/Holograma individual con su escala y fondo propios
            if (!line.text.isEmpty()) {
                Color bgColor = line.hasBackground
                        ? Color.fromARGB(line.bgAlpha, bgRed, bgGreen, bgBlue)
                        : Hologram.TRANSPARENT;

                boolean spawnedFancy = false;
                if (useFancy) {
                    try {
                        String lineHoloName = "ce_crate_" + entry.crateId + "_" + entry.index + "_l" + i;
                        TextHologramData data = new TextHologramData(lineHoloName, lineLoc);
                        data.setText(Collections.singletonList(normalizeForFancyHolograms(line.text)));
                        data.setScale(new Vector3f(line.scale, line.scale, line.scale));
                        data.setBillboard(Display.Billboard.CENTER);
                        data.setBackground(bgColor);
                        data.setTextShadow(true);
                        data.setTextAlignment(TextDisplay.TextAlignment.CENTER);
                        data.setPersistent(false);

                        Hologram holo = FancyHologramsPlugin.get().getHologramManager().create(data);
                        FancyHologramsPlugin.get().getHologramManager().addHologram(holo);
                        holo.createHologram();

                        for (Player player : Bukkit.getOnlinePlayers()) {
                            if (player.getWorld().equals(lineLoc.getWorld())) {
                                holo.forceShowHologram(player);
                            }
                        }
                        holo.refreshForViewers();

                        entry.holograms.add(holo);
                        spawnedFancy = true;
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Fallo al usar FancyHolograms en linea " + i + " de caja " + entry.crateId + ": " + t.getMessage());
                    }
                }

                if (!spawnedFancy) {
                    try {
                        Color nativeBg = line.hasBackground
                                ? Color.fromARGB(line.bgAlpha, bgRed, bgGreen, bgBlue)
                                : Color.fromARGB(0, 0, 0, 0);
                        Component comp = deserializeLineComponent(line.text);

                        TextDisplay td = blockLoc.getWorld().spawn(lineLoc, TextDisplay.class, d -> {
                            d.text(comp);
                            d.setBillboard(Display.Billboard.CENTER);
                            d.setBackgroundColor(nativeBg);
                            d.setShadowed(true);
                            d.setAlignment(TextDisplay.TextAlignment.CENTER);
                            d.setTransformation(new org.bukkit.util.Transformation(
                                    new Vector3f(0, 0, 0),
                                    new org.joml.AxisAngle4f(),
                                    new Vector3f(line.scale, line.scale, line.scale),
                                    new org.joml.AxisAngle4f()
                            ));
                        });
                        entry.nativeDisplays.add(td);
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Error al crear TextDisplay nativo en linea " + i + ": " + t.getMessage());
                    }
                }
            }

            // Calcular el salto de altura hacia la línea inmediatamente superior (i - 1)
            double stepY = this.lineSpacing * line.scale;
            if (i > 0) {
                float upperScale = lines.get(i - 1).scale;
                if (upperScale > line.scale) {
                    // Compensar el borde inferior de una línea superior de mayor escala (ej. scale 2 sobre scale 1)
                    stepY += 0.035 * (upperScale - line.scale);
                }
                if (line.hasBackground || lines.get(i - 1).hasBackground) {
                    // Pequeño margen extra cuando hay caja de fondo (!fondo) para evitar solapamiento de bordes
                    stepY += 0.015 * Math.max(line.scale, upperScale);
                }
            }
            currentY += stepY;
        }

        entry.hidden = false;
    }

    private void removeFancyHologramByName(String holoName) {
        FancyHologramsPlugin.get().getHologramManager().getHologram(holoName).ifPresent(h -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                h.forceHideHologram(p);
            }
            FancyHologramsPlugin.get().getHologramManager().removeHologram(h);
            h.deleteHologram();
        });
    }

    /**
     * Convierte códigos hexadecimales &#RRGGBB a <#RRGGBB> compatibles con FancyHolograms.
     */
    private String normalizeForFancyHolograms(String text) {
        if (text == null) return "";
        return LEGACY_HEX_PATTERN.matcher(text).replaceAll("<#$1>");
    }

    /**
     * Deserializa texto con soporte de MiniMessage, &#RRGGBB y códigos legacy (&) para el fallback nativo.
     */
    private Component deserializeLineComponent(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        String withHexTags = LEGACY_HEX_PATTERN.matcher(text).replaceAll("<#$1>");
        try {
            String mm = withHexTags.replace('§', '&')
                    .replace("&0", "<black>")
                    .replace("&1", "<dark_blue>")
                    .replace("&2", "<dark_green>")
                    .replace("&3", "<dark_aqua>")
                    .replace("&4", "<dark_red>")
                    .replace("&5", "<dark_purple>")
                    .replace("&6", "<gold>")
                    .replace("&7", "<gray>")
                    .replace("&8", "<dark_gray>")
                    .replace("&9", "<blue>")
                    .replace("&a", "<green>")
                    .replace("&b", "<aqua>")
                    .replace("&c", "<red>")
                    .replace("&d", "<light_purple>")
                    .replace("&e", "<yellow>")
                    .replace("&f", "<white>")
                    .replace("&k", "<obfuscated>")
                    .replace("&l", "<bold>")
                    .replace("&m", "<strikethrough>")
                    .replace("&n", "<underlined>")
                    .replace("&o", "<italic>")
                    .replace("&r", "<reset>");
            return MiniMessage.miniMessage().deserialize(mm);
        } catch (Throwable ignored) {
            return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
        }
    }

    /**
     * Oculta de forma absoluta el holograma durante la animación de apertura.
     */
    public void hideHologram(Location loc) {
        if (loc == null) return;
        String locKey = serializeLocation(loc);
        CrateHoloEntry entry = entries.get(locKey);
        if (entry != null && !entry.hidden) {
            entry.destroy();
        }
    }

    /**
     * Restaura y recrea el holograma limpio ÚNICAMENTE cuando la animación ha concluido.
     */
    public void showHologram(Location loc) {
        if (loc == null) return;
        // Si la animación aún sigue activa en ese bloque, NO restaurar prematuramente
        if (AmbientEffectManager.isOpeningActive(loc)) return;

        String locKey = serializeLocation(loc);
        CrateHoloEntry entry = entries.get(locKey);
        if (entry != null && entry.hidden) {
            spawnHologram(entry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCrateOpen(CrateOpenEvent event) {
        Crate crate = event.getCrate();
        if (crate == null || crate.getBlockPositions() == null) return;

        Player p = event.getPlayer();
        Location pLoc = p.getLocation();

        for (WorldPos wp : crate.getBlockPositions()) {
            Location bLoc = wp.toLocation();
            if (bLoc != null && bLoc.getWorld() != null && bLoc.getWorld().equals(pLoc.getWorld())) {
                if (bLoc.distanceSquared(pLoc) <= 36.0) {
                    hideHologram(bLoc);
                    // Fallback extremo solo por si la apertura fuera abortada sin ejecutar onStop (30 segundos)
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!AmbientEffectManager.isOpeningActive(bLoc)) {
                            showHologram(bLoc);
                        }
                    }, 600L);
                    break;
                }
            }
        }
    }

    private String serializeLocation(Location loc) {
        return loc.getWorld().getName() + "_" + loc.getBlockX() + "_" + loc.getBlockY() + "_" + loc.getBlockZ();
    }
}
