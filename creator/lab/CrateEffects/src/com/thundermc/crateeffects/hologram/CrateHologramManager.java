package com.thundermc.crateeffects.hologram;

import com.thundermc.crateeffects.CrateEffects;
import com.thundermc.crateeffects.ambient.AmbientEffectManager;
import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.data.TextHologramData;
import de.oliver.fancyholograms.api.hologram.Hologram;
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

public class CrateHologramManager implements Listener {

    private final CrateEffects plugin;

    private boolean enabled;
    private boolean disableNativeHolograms;
    private double yOffset;
    private float scale;
    private List<String> defaultBodyTemplate;

    // Entradas unificadas por bloque físico (coordenadas serializadas)
    private final Map<String, CrateHoloEntry> entries = new ConcurrentHashMap<>();

    private BukkitTask refreshTask;

    public static class CrateHoloEntry {
        public final String crateId;
        public final int index;
        public final Location blockLocation;
        public final List<String> lines;

        public Hologram hologram;
        public TextDisplay nativeDisplay;
        public boolean hidden = false;

        public CrateHoloEntry(String crateId, int index, Location blockLocation, List<String> lines) {
            this.crateId = crateId;
            this.index = index;
            this.blockLocation = blockLocation;
            this.lines = lines;
        }

        public void destroy() {
            if (hologram != null) {
                try {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        hologram.forceHideHologram(player);
                    }
                    FancyHologramsPlugin.get().getHologramManager().removeHologram(hologram);
                    hologram.deleteHologram();
                } catch (Throwable ignored) {}
                hologram = null;
            }
            if (nativeDisplay != null && nativeDisplay.isValid()) {
                nativeDisplay.remove();
                nativeDisplay = null;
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
            this.scale = 0.90f;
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
            this.scale = (float) sec.getDouble("scale", 0.90);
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

                // Construcción de líneas en UN SOLO BLOQUE UNIFICADO (estilo NPCs)
                List<String> unifiedLines = new ArrayList<>();

                // 1. Si la caja define 'lines' explícitamente, se usa control total línea a línea
                if (cSec != null && cSec.isList("lines")) {
                    unifiedLines.addAll(cSec.getStringList("lines"));
                } else {
                    // 2. Título configurable
                    if (cSec != null && cSec.isList("title")) {
                        unifiedLines.addAll(cSec.getStringList("title"));
                    } else if (cSec != null && cSec.isString("title")) {
                        unifiedLines.add(cSec.getString("title"));
                    } else {
                        unifiedLines.add("&6&lCAJA");
                        unifiedLines.add("&e&l" + crate.getName().toUpperCase());
                    }

                    // 3. Estrellas
                    String stars = (cSec != null && cSec.contains("stars")) ? cSec.getString("stars") : "&e★★★★★";

                    // 4. Cuerpo configurable
                    if (cSec != null && cSec.isList("body")) {
                        unifiedLines.addAll(cSec.getStringList("body"));
                    } else {
                        for (String line : defaultBodyTemplate) {
                            unifiedLines.add(line.replace("{stars}", stars));
                        }
                    }
                }

                int idx = 0;
                for (WorldPos wp : positions) {
                    Location loc = wp.toLocation();
                    if (loc == null || loc.getWorld() == null) continue;

                    createEntryAndSpawn(crateId, idx++, loc, unifiedLines);
                }
            }
            plugin.getLogger().info("Hologramas unificados de cajas desplegados en " + entries.size() + " bloques.");
        } catch (Throwable t) {
            plugin.getLogger().warning("Error al inicializar hologramas de cajas: " + t.getMessage());
        }
    }

    private void createEntryAndSpawn(String crateId, int index, Location blockLoc, List<String> lines) {
        String locKey = serializeLocation(blockLoc);
        CrateHoloEntry entry = new CrateHoloEntry(crateId, index, blockLoc, lines);
        entries.put(locKey, entry);
        spawnHologram(entry);
    }

    private void spawnHologram(CrateHoloEntry entry) {
        Location blockLoc = entry.blockLocation;
        Location holoLoc = blockLoc.clone().add(0.5, yOffset, 0.5);

        boolean useFancy = Bukkit.getPluginManager().isPluginEnabled("FancyHolograms");

        if (useFancy) {
            try {
                String holoName = "ce_crate_" + entry.crateId + "_" + entry.index;

                // Limpiar si existiera previamente
                FancyHologramsPlugin.get().getHologramManager().getHologram(holoName).ifPresent(h -> {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        h.forceHideHologram(p);
                    }
                    FancyHologramsPlugin.get().getHologramManager().removeHologram(h);
                    h.deleteHologram();
                });

                TextHologramData data = new TextHologramData(holoName, holoLoc);
                data.setText(entry.lines);
                data.setScale(new Vector3f(scale, scale, scale));
                data.setBillboard(Display.Billboard.CENTER);
                data.setBackground(Hologram.TRANSPARENT);
                data.setTextShadow(true);
                data.setTextAlignment(TextDisplay.TextAlignment.CENTER);
                // No persistente en disco
                data.setPersistent(false);

                Hologram holo = FancyHologramsPlugin.get().getHologramManager().create(data);
                FancyHologramsPlugin.get().getHologramManager().addHologram(holo);
                holo.createHologram();

                // Forzar el renderizado inmediato para todos los jugadores en rango
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getWorld().equals(holoLoc.getWorld())) {
                        holo.forceShowHologram(player);
                    }
                }
                holo.refreshForViewers();

                entry.hologram = holo;
                entry.hidden = false;
                return;
            } catch (Throwable t) {
                plugin.getLogger().warning("Fallo al usar FancyHolograms para caja " + entry.crateId + ", usando fallback nativo: " + t.getMessage());
            }
        }

        // Fallback Nativo (TextDisplay Bukkit único)
        try {
            TextDisplay td = blockLoc.getWorld().spawn(holoLoc, TextDisplay.class, d -> {
                d.setText(String.join("\n", entry.lines).replace('&', '§'));
                d.setBillboard(Display.Billboard.CENTER);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setShadowed(true);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setTransformation(new org.bukkit.util.Transformation(
                        new Vector3f(0, 0, 0),
                        new org.joml.AxisAngle4f(),
                        new Vector3f(scale, scale, scale),
                        new org.joml.AxisAngle4f()
                ));
            });

            entry.nativeDisplay = td;
            entry.hidden = false;
        } catch (Throwable t) {
            plugin.getLogger().warning("Error al crear TextDisplay nativo: " + t.getMessage());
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
