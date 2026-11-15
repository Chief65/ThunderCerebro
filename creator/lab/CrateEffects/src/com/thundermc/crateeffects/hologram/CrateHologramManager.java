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
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.api.crate.Reward;
import su.nightexpress.excellentcrates.api.event.CrateOpenEvent;
import su.nightexpress.excellentcrates.crate.impl.Crate;
import su.nightexpress.excellentcrates.crate.reward.impl.ItemReward;
import su.nightexpress.excellentcrates.util.ItemHelper;
import su.nightexpress.excellentcrates.util.pos.WorldPos;
import su.nightexpress.nightcore.bridge.item.AdaptedItem;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CrateHologramManager implements Listener {

    // Etiquetas inline por línea:
    // Escala: !scale:2, !scale:1.5, !scale=2, !escala:2, !size:2, !tamano:2, [scale:2], <scale:2>
    private static final Pattern INLINE_SCALE_PATTERN = Pattern.compile(
            "(?i)(?:!(?:scale|escala|size|tamano)[:=\\s]+([0-9]+(?:\\.[0-9]+)?)|[\\[<](?:scale|escala|size|tamano)[:=\\s]+([0-9]+(?:\\.[0-9]+)?)[\\]>])"
    );

    // Fondo: !fondo, !fondo:90, !bg, !background, [fondo], <fondo>
    private static final Pattern INLINE_FONDO_PATTERN = Pattern.compile(
            "(?i)(?:!(?:fondo|bg|background)(?:[:=]([0-9]{1,3}))?|[\\[<](?:fondo|bg|background)(?:[:=]([0-9]{1,3}))?[\\]>])"
    );

    // Preview (Objeto flotante en carrusel con el contenido de la caja): !preview, [preview], <preview>
    private static final Pattern INLINE_PREVIEW_PATTERN = Pattern.compile(
            "(?i)(?:!(?:preview|carrusel|carousel|items|item)|[\\[<](?:preview|carrusel|carousel|items|item)[\\]>])"
    );

    // Brillo animado: !brillo, !brillante, !shimmer, !shine (opcionalmente !brillo:#RRGGBB)
    private static final Pattern INLINE_SHIMMER_PATTERN = Pattern.compile(
            "(?i)(?:!(?:brillo|brillante|shimmer|shine|glow)(?:[:=]#?([A-Fa-f0-9]{6}))?|[\\[<](?:brillo|brillante|shimmer|shine|glow)(?:[:=]#?([A-Fa-f0-9]{6}))?[\\]>])"
    );

    // Conversor de &#RRGGBB a <#RRGGBB>
    private static final Pattern LEGACY_HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    // Tokenizador de colores y formatos para el motor de brillo letra a letra
    private static final Pattern COLOR_FORMAT_TOKEN_PATTERN = Pattern.compile(
            "(?i)(?:&#([A-Fa-f0-9]{6})|<#([A-Fa-f0-9]{6})>|[&§]([0-9a-fk-or]))"
    );

    private final CrateEffects plugin;
    private final NamespacedKey previewPdcKey;

    private boolean enabled;
    private boolean disableNativeHolograms;
    private double yOffset;
    private float defaultScale;
    private float defaultPreviewScale;
    private int previewIntervalTicks;
    private double lineSpacing;
    private int defaultBgAlpha;
    private int bgRed;
    private int bgGreen;
    private int bgBlue;
    private List<String> defaultBodyTemplate;

    // Entradas unificadas por bloque físico (coordenadas serializadas)
    private final Map<String, CrateHoloEntry> entries = new ConcurrentHashMap<>();

    private BukkitTask refreshTask;
    private BukkitTask animationTask;
    private long animationTick = 0;

    public static class StyledChar {
        public final char ch;
        public final int r, g, b;
        public final int shineR, shineG, shineB;
        public final boolean bold;
        public final boolean italic;
        public final boolean underlined;
        public final boolean strikethrough;

        public StyledChar(char ch, int r, int g, int b, int shineR, int shineG, int shineB,
                          boolean bold, boolean italic, boolean underlined, boolean strikethrough) {
            this.ch = ch;
            this.r = r;
            this.g = g;
            this.b = b;
            this.shineR = shineR;
            this.shineG = shineG;
            this.shineB = shineB;
            this.bold = bold;
            this.italic = italic;
            this.underlined = underlined;
            this.strikethrough = strikethrough;
        }
    }

    public static class ParsedLine {
        public final String text;
        public final float scale;
        public final boolean hasBackground;
        public final int bgAlpha;
        public final boolean isPreviewCarousel;
        public final boolean hasShimmer;
        public final String customShimmerHex;
        public final List<StyledChar> shimmerChars;

        public ParsedLine(String text, float scale, boolean hasBackground, int bgAlpha,
                          boolean isPreviewCarousel, boolean hasShimmer, String customShimmerHex,
                          List<StyledChar> shimmerChars) {
            this.text = text;
            this.scale = scale;
            this.hasBackground = hasBackground;
            this.bgAlpha = bgAlpha;
            this.isPreviewCarousel = isPreviewCarousel;
            this.hasShimmer = hasShimmer;
            this.customShimmerHex = customShimmerHex;
            this.shimmerChars = shimmerChars;
        }
    }

    public static class AnimatedTextHandle {
        public final ParsedLine line;
        public final Hologram fancyHolo;
        public final TextDisplay nativeDisplay;
        public String lastRenderedText = "";

        public AnimatedTextHandle(ParsedLine line, Hologram fancyHolo, TextDisplay nativeDisplay) {
            this.line = line;
            this.fancyHolo = fancyHolo;
            this.nativeDisplay = nativeDisplay;
        }
    }

    public static class PreviewCarouselHandle {
        public final Location baseLocation;
        public final float scale;
        public ItemDisplay itemDisplay;
        public int currentItemIndex = 0;
        public int ticksInCurrentItem = 0;

        public PreviewCarouselHandle(Location baseLocation, float scale, ItemDisplay itemDisplay) {
            this.baseLocation = baseLocation;
            this.scale = scale;
            this.itemDisplay = itemDisplay;
        }
    }

    public static class CrateHoloEntry {
        public final String crateId;
        public final int index;
        public final Location blockLocation;
        public final List<ParsedLine> parsedLines;
        public final double crateYOffset;
        public final List<ItemStack> rewardItems;

        public final List<Hologram> holograms = new ArrayList<>();
        public final List<TextDisplay> nativeDisplays = new ArrayList<>();
        public final List<AnimatedTextHandle> shimmerHandles = new ArrayList<>();
        public final List<PreviewCarouselHandle> previewHandles = new ArrayList<>();
        public boolean hidden = false;

        public CrateHoloEntry(String crateId, int index, Location blockLocation,
                              List<ParsedLine> parsedLines, double crateYOffset, List<ItemStack> rewardItems) {
            this.crateId = crateId;
            this.index = index;
            this.blockLocation = blockLocation;
            this.parsedLines = parsedLines;
            this.crateYOffset = crateYOffset;
            this.rewardItems = rewardItems;
        }

        public void destroy() {
            shimmerHandles.clear();
            if (!previewHandles.isEmpty()) {
                for (PreviewCarouselHandle ph : previewHandles) {
                    try {
                        if (ph.itemDisplay != null && ph.itemDisplay.isValid()) {
                            ph.itemDisplay.remove();
                        }
                    } catch (Throwable ignored) {}
                }
                previewHandles.clear();
            }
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
        this.previewPdcKey = new NamespacedKey(plugin, "ce_preview_item");
    }

    public void load() {
        stop();

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("holograms");
        if (sec == null) {
            this.enabled = true;
            this.disableNativeHolograms = true;
            this.yOffset = 1.35;
            this.defaultScale = 0.90f;
            this.defaultPreviewScale = 1.25f;
            this.previewIntervalTicks = 32;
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
            this.defaultPreviewScale = (float) sec.getDouble("preview_scale", 1.25);
            this.previewIntervalTicks = Math.max(8, sec.getInt("preview_interval_ticks", 32));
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
                startAnimationLoop();
            }
        }.runTaskLater(plugin, 30L);
    }

    public void stop() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }
        cleanup();
    }

    public void cleanup() {
        for (CrateHoloEntry entry : entries.values()) {
            entry.destroy();
        }
        entries.clear();
    }

    private void startAnimationLoop() {
        if (animationTask != null) {
            animationTask.cancel();
        }
        animationTick = 0;
        animationTask = new BukkitRunnable() {
            @Override
            public void run() {
                animationTick += 2;
                tickAnimations();
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    /**
     * Bucle cada 2 ticks (10 FPS para texto, interpolado a 60 FPS en cliente para el ItemDisplay):
     * 1. Avanza el carrusel 3D de objetos flotantes (!preview) con rotación Y continua y transición suave.
     * 2. Avanza la onda de brillante (shimmer) en los nombres de cada caja usando su propia paleta de color.
     */
    private void tickAnimations() {
        if (entries.isEmpty()) return;

        for (CrateHoloEntry entry : entries.values()) {
            if (entry.hidden) continue;
            Location bLoc = entry.blockLocation;
            if (bLoc == null || bLoc.getWorld() == null) continue;
            if (!bLoc.getWorld().isChunkLoaded(bLoc.getBlockX() >> 4, bLoc.getBlockZ() >> 4)) continue;

            // Comprobar si hay algún jugador cerca (radio 48 bloques) para no gastar paquetes en mundos vacíos
            boolean hasNearbyPlayer = false;
            for (Player p : bLoc.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(bLoc) <= 2304.0) {
                    hasNearbyPlayer = true;
                    break;
                }
            }
            if (!hasNearbyPlayer) continue;

            // 1. Animar Carrusel de Objetos Flotantes (!preview)
            if (!entry.previewHandles.isEmpty() && !entry.rewardItems.isEmpty()) {
                for (PreviewCarouselHandle ph : entry.previewHandles) {
                    tickPreviewCarousel(entry, ph);
                }
            }

            // 2. Animar Brillante (Shimmer) en las líneas de nombre de la caja
            if (!entry.shimmerHandles.isEmpty()) {
                for (AnimatedTextHandle sh : entry.shimmerHandles) {
                    tickShimmerLine(entry, sh);
                }
            }
        }
    }

    private void tickPreviewCarousel(CrateHoloEntry entry, PreviewCarouselHandle ph) {
        // Si el ItemDisplay fue removido por descarga de chunk, recrearlo
        if (ph.itemDisplay == null || !ph.itemDisplay.isValid()) {
            ItemStack initialItem = entry.rewardItems.get(ph.currentItemIndex % entry.rewardItems.size());
            ph.itemDisplay = spawnPreviewItemDisplay(ph.baseLocation, initialItem, ph.scale);
            if (ph.itemDisplay == null) return;
        }

        ph.ticksInCurrentItem += 2;
        int interval = this.previewIntervalTicks;

        // Giro continuo 360° en eje Y (4.5° por tick -> 9° cada 2 ticks) + flotación senoidal suave
        float yaw = (animationTick * 4.5f) % 360.0f;
        double bobOffset = Math.sin(animationTick * 0.12) * 0.035;
        Location targetLoc = ph.baseLocation.clone().add(0.0, bobOffset, 0.0);
        targetLoc.setYaw(yaw);
        targetLoc.setPitch(0.0f);
        ph.itemDisplay.teleport(targetLoc);

        if (entry.rewardItems.size() <= 1) return;

        // Transición estilo carrusel entre objetos de la caja:
        // - Últimos 4 ticks antes del cambio: contracción suave y desplazamiento de salida
        // - En el tick de cambio: actualiza el ItemStack al siguiente premio y se expande hacia el centro
        if (ph.ticksInCurrentItem == interval - 4) {
            ph.itemDisplay.setInterpolationDelay(0);
            ph.itemDisplay.setInterpolationDuration(4);
            ph.itemDisplay.setTransformation(new Transformation(
                    new Vector3f(-0.14f, -0.03f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.12f, 0.12f, 0.12f),
                    new Quaternionf()
            ));
        } else if (ph.ticksInCurrentItem >= interval) {
            ph.ticksInCurrentItem = 0;
            ph.currentItemIndex = (ph.currentItemIndex + 1) % entry.rewardItems.size();
            ItemStack nextItem = entry.rewardItems.get(ph.currentItemIndex);
            ph.itemDisplay.setItemStack(nextItem);

            // Entrada suave del nuevo ítem del carrusel expandiéndose a su escala completa
            ph.itemDisplay.setInterpolationDelay(0);
            ph.itemDisplay.setInterpolationDuration(5);
            ph.itemDisplay.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(ph.scale, ph.scale, ph.scale),
                    new Quaternionf()
            ));
        }
    }

    private void tickShimmerLine(CrateHoloEntry entry, AnimatedTextHandle sh) {
        List<StyledChar> chars = sh.line.shimmerChars;
        if (chars == null || chars.isEmpty()) return;

        int n = chars.size();
        // Ciclo completo de la onda de brillo:
        // Recorre desde -2.0 hasta n + 2.0 a velocidad 0.42 letras cada 2 ticks, con 10 pasos de pausa elegante
        int sweepSteps = (int) Math.ceil((n + 4.0) / 0.42);
        int pauseSteps = 10;
        int totalCycleSteps = sweepSteps + pauseSteps;

        long step = (animationTick / 2) % totalCycleSteps;
        double wavePos = (step < sweepSteps) ? (-2.0 + step * 0.42) : -999.0;

        String rendered = buildShimmerString(chars, wavePos);
        if (rendered.equals(sh.lastRenderedText)) return;
        sh.lastRenderedText = rendered;

        if (sh.fancyHolo != null && sh.fancyHolo.getData() instanceof TextHologramData textData) {
            try {
                textData.setText(Collections.singletonList(normalizeForFancyHolograms(rendered)));
                sh.fancyHolo.updateHologram();
                sh.fancyHolo.refreshForViewers();
            } catch (Throwable ignored) {}
        } else if (sh.nativeDisplay != null && sh.nativeDisplay.isValid()) {
            try {
                sh.nativeDisplay.text(deserializeLineComponent(rendered));
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Construye la cadena con el brillo interpolado letra a letra según la posición de la onda.
     */
    private String buildShimmerString(List<StyledChar> chars, double wavePos) {
        StringBuilder sb = new StringBuilder(chars.size() * 14);
        double radius = 1.85;

        for (int i = 0; i < chars.size(); i++) {
            StyledChar sc = chars.get(i);
            if (Character.isWhitespace(sc.ch)) {
                sb.append(sc.ch);
                continue;
            }

            double dist = Math.abs(i - wavePos);
            double weight = 0.0;
            if (dist < radius) {
                double norm = 1.0 - (dist / radius);
                // Curva suave (smoothstep) para un destello orgánico
                weight = norm * norm * (3.0 - 2.0 * norm);
            }

            int r = clampRgb((int) Math.round(sc.r + (sc.shineR - sc.r) * weight));
            int g = clampRgb((int) Math.round(sc.g + (sc.shineG - sc.g) * weight));
            int b = clampRgb((int) Math.round(sc.b + (sc.shineB - sc.b) * weight));

            sb.append(String.format(Locale.US, "&#%02X%02X%02X", r, g, b));
            if (sc.bold) sb.append("&l");
            if (sc.italic) sb.append("&o");
            if (sc.underlined) sb.append("&n");
            if (sc.strikethrough) sb.append("&m");
            sb.append(sc.ch);
        }
        return sb.toString();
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
                    rawLines.add("!preview");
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

                List<ParsedLine> parsedLines = new ArrayList<>();
                boolean firstTextLineSeen = false;
                for (String raw : rawLines) {
                    List<ParsedLine> extracted = parseLineWithPreview(crateId, raw, crateBaseScale, !firstTextLineSeen);
                    for (ParsedLine pl : extracted) {
                        if (!pl.isPreviewCarousel && !pl.text.isEmpty()) {
                            firstTextLineSeen = true;
                        }
                        parsedLines.add(pl);
                    }
                }

                List<ItemStack> rewardItems = extractCrateRewardItems(crate);

                int idx = 0;
                for (WorldPos wp : positions) {
                    Location loc = wp.toLocation();
                    if (loc == null || loc.getWorld() == null) continue;

                    createEntryAndSpawn(crateId, idx++, loc, parsedLines, crateYOffset, rewardItems);
                }
            }
            plugin.getLogger().info("Hologramas de cajas con !preview carrusel y !brillo desplegados en " + entries.size() + " bloques.");
        } catch (Throwable t) {
            plugin.getLogger().warning("Error al inicializar hologramas de cajas: " + t.getMessage());
        }
    }

    /**
     * Extrae todos los ItemStacks reales de las recompensas de la caja para el carrusel !preview.
     */
    private List<ItemStack> extractCrateRewardItems(Crate crate) {
        List<ItemStack> items = new ArrayList<>();
        try {
            Collection<Reward> rewards = crate.getRewards();
            if (rewards != null) {
                for (Reward reward : rewards) {
                    ItemStack resolved = resolveRewardDisplayItem(reward);
                    if (resolved != null && !resolved.getType().isAir() && resolved.getType().isItem()) {
                        ItemStack clone = resolved.clone();
                        clone.setAmount(1);
                        items.add(clone);
                    }
                }
            }
        } catch (Throwable ignored) {}

        if (items.isEmpty()) {
            try {
                ItemStack fallback = crate.getItemStack();
                if (fallback != null && !fallback.getType().isAir()) {
                    ItemStack clone = fallback.clone();
                    clone.setAmount(1);
                    items.add(clone);
                }
            } catch (Throwable ignored) {}
        }
        if (items.isEmpty()) {
            items.add(new ItemStack(Material.ENDER_CHEST, 1));
        }
        return items;
    }

    private ItemStack resolveRewardDisplayItem(Reward reward) {
        if (reward == null) return null;
        ItemStack preview = reward.getPreviewItem();

        if (reward instanceof ItemReward itemReward) {
            boolean previewHasName = (preview != null && preview.hasItemMeta() &&
                    (preview.getItemMeta().hasDisplayName() || preview.getItemMeta().hasItemName()));
            if (!previewHasName) {
                List<AdaptedItem> adapted = itemReward.getItems();
                if (adapted != null && !adapted.isEmpty()) {
                    ItemStack realItem = ItemHelper.toItemStack(adapted.get(0));
                    if (realItem != null && !realItem.getType().isAir()) {
                        return realItem;
                    }
                }
            }
        }
        return preview;
    }

    /**
     * Parsea una línea soportando:
     * - !preview (como línea propia "- !preview" o inline pegado a un texto, generando la capa de objeto flotante encima)
     * - !scale:X
     * - !fondo / !fondo:alpha
     * - !brillo / !brillo:#RRGGBB (o activación automática en el título principal de la caja)
     */
    private List<ParsedLine> parseLineWithPreview(String crateId, String rawLine, float fallbackScale, boolean isFirstTextLine) {
        if (rawLine == null) {
            return Collections.singletonList(new ParsedLine("", fallbackScale, false, defaultBgAlpha, false, false, null, Collections.emptyList()));
        }

        String working = rawLine;
        boolean hasPreviewTag = false;
        boolean hasExplicitScale = false;
        float lineScale = fallbackScale;
        boolean hasBg = false;
        int bgAlpha = this.defaultBgAlpha;
        boolean hasShimmerTag = false;
        String customShimmerHex = null;

        // 1. Detectar etiqueta !preview
        Matcher previewMatcher = INLINE_PREVIEW_PATTERN.matcher(working);
        if (previewMatcher.find()) {
            hasPreviewTag = true;
            working = previewMatcher.replaceAll("");
        }

        // 2. Extraer etiqueta de escala (!scale:X)
        Matcher scaleMatcher = INLINE_SCALE_PATTERN.matcher(working);
        if (scaleMatcher.find()) {
            String numStr = scaleMatcher.group(1) != null ? scaleMatcher.group(1) : scaleMatcher.group(2);
            try {
                float parsed = Float.parseFloat(numStr);
                if (parsed > 0.05f && parsed <= 10.0f) {
                    lineScale = parsed;
                    hasExplicitScale = true;
                }
            } catch (NumberFormatException ignored) {}
            working = scaleMatcher.replaceAll("");
        }

        // 3. Extraer etiqueta de fondo (!fondo / !fondo:alpha)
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

        // 4. Extraer etiqueta de brillo (!brillo / !brillo:#RRGGBB)
        Matcher shimmerMatcher = INLINE_SHIMMER_PATTERN.matcher(working);
        if (shimmerMatcher.find()) {
            hasShimmerTag = true;
            String hex = shimmerMatcher.group(1) != null ? shimmerMatcher.group(1) : shimmerMatcher.group(2);
            if (hex != null && !hex.isEmpty()) {
                customShimmerHex = hex.toUpperCase(Locale.ROOT);
            }
            working = shimmerMatcher.replaceAll("");
        }

        String cleaned = working.trim();

        // Caso A: La línea era exclusivamente "!preview" (o "!preview!scale:1.3")
        if (hasPreviewTag && cleaned.isEmpty()) {
            float previewScale = hasExplicitScale ? lineScale : this.defaultPreviewScale;
            return Collections.singletonList(new ParsedLine(
                    "", previewScale, false, 0, true, false, null, Collections.emptyList()
            ));
        }

        // Determinar si esta línea de texto lleva animación de brillante:
        // ÚNICAMENTE se activa cuando la línea incluye explícitamente la etiqueta !brillo
        boolean enableShimmer = hasShimmerTag && !cleaned.isEmpty();
        List<StyledChar> shimmerChars = enableShimmer
                ? parseStyledCharsForShimmer(crateId, cleaned, customShimmerHex)
                : Collections.emptyList();

        ParsedLine textLine = new ParsedLine(
                cleaned, lineScale, hasBg, bgAlpha, false, enableShimmer, customShimmerHex, shimmerChars
        );

        // Caso B: Si pusieron !preview pegado dentro de una línea con texto, crear la capa !preview justo encima
        if (hasPreviewTag) {
            ParsedLine previewLayer = new ParsedLine(
                    "", this.defaultPreviewScale, false, 0, true, false, null, Collections.emptyList()
            );
            return Arrays.asList(previewLayer, textLine);
        }

        return Collections.singletonList(textLine);
    }

    /**
     * Descompone el texto con códigos de color en una lista de caracteres con su RGB base y su RGB brillante
     * adaptado específicamente a la paleta de color de esa caja / letra.
     */
    private List<StyledChar> parseStyledCharsForShimmer(String crateId, String text, String customShimmerHex) {
        List<StyledChar> result = new ArrayList<>();
        if (text == null || text.isEmpty()) return result;

        int curR = 255, curG = 255, curB = 255;
        boolean bold = false;
        boolean italic = false;
        boolean underlined = false;
        boolean strikethrough = false;

        Integer customShineRGB = null;
        if (customShimmerHex != null && customShimmerHex.length() == 6) {
            try {
                customShineRGB = Integer.parseInt(customShimmerHex, 16);
            } catch (NumberFormatException ignored) {}
        }

        Matcher m = COLOR_FORMAT_TOKEN_PATTERN.matcher(text);
        int lastEnd = 0;

        while (m.find()) {
            // Procesar los caracteres visibles antes de este token
            for (int i = lastEnd; i < m.start(); i++) {
                char c = text.charAt(i);
                int[] shine = computeShineColor(crateId, curR, curG, curB, customShineRGB);
                result.add(new StyledChar(c, curR, curG, curB, shine[0], shine[1], shine[2],
                        bold, italic, underlined, strikethrough));
            }

            String hex1 = m.group(1);
            String hex2 = m.group(2);
            String code = m.group(3);

            if (hex1 != null || hex2 != null) {
                String hex = (hex1 != null) ? hex1 : hex2;
                int rgb = Integer.parseInt(hex, 16);
                curR = (rgb >> 16) & 0xFF;
                curG = (rgb >> 8) & 0xFF;
                curB = rgb & 0xFF;
                // En formato legacy de Minecraft, un código de color reinicia formatos salvo que siga &l
                bold = false;
                italic = false;
                underlined = false;
                strikethrough = false;
            } else if (code != null && !code.isEmpty()) {
                char ch = Character.toLowerCase(code.charAt(0));
                switch (ch) {
                    case 'l' -> bold = true;
                    case 'o' -> italic = true;
                    case 'n' -> underlined = true;
                    case 'm' -> strikethrough = true;
                    case 'r' -> {
                        curR = 255; curG = 255; curB = 255;
                        bold = false; italic = false; underlined = false; strikethrough = false;
                    }
                    default -> {
                        int[] mcRgb = legacyCodeToRgb(ch);
                        if (mcRgb != null) {
                            curR = mcRgb[0];
                            curG = mcRgb[1];
                            curB = mcRgb[2];
                            bold = false; italic = false; underlined = false; strikethrough = false;
                        }
                    }
                }
            }
            lastEnd = m.end();
        }

        for (int i = lastEnd; i < text.length(); i++) {
            char c = text.charAt(i);
            int[] shine = computeShineColor(crateId, curR, curG, curB, customShineRGB);
            result.add(new StyledChar(c, curR, curG, curB, shine[0], shine[1], shine[2],
                    bold, italic, underlined, strikethrough));
        }

        return result;
    }

    /**
     * Calcula el color brillante propio para cada letra/caja:
     * - Conserva el matiz (Hue) cromático del color de la letra/caja, elevando su luminosidad
     *   hacia un destello pastel-neón radiante acorde a su color.
     */
    private int[] computeShineColor(String crateId, int baseR, int baseG, int baseB, Integer customShineRGB) {
        if (customShineRGB != null) {
            return new int[]{
                    (customShineRGB >> 16) & 0xFF,
                    (customShineRGB >> 8) & 0xFF,
                    customShineRGB & 0xFF
            };
        }

        // Conversión RGB -> HSL para elevar la luminosidad manteniendo el matiz propio de cada color
        float r = baseR / 255.0f;
        float g = baseG / 255.0f;
        float b = baseB / 255.0f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float h = 0f, s = 0f;
        float l = (max + min) / 2.0f;

        if (max != min) {
            float d = max - min;
            s = l > 0.5f ? d / (2.0f - max - min) : d / (max + min);
            if (max == r) {
                h = (g - b) / d + (g < b ? 6.0f : 0.0f);
            } else if (max == g) {
                h = (b - r) / d + 2.0f;
            } else {
                h = (r - g) / d + 4.0f;
            }
            h /= 6.0f;
        }

        // Elevamos la luminosidad hacia 0.88 - 0.94 (brillo intenso con el tinte exacto del color base)
        // y aseguramos saturación alta para que el brillo tenga identidad cromática propia en cada caja
        float targetS = Math.min(1.0f, Math.max(s, 0.85f));
        float targetL = Math.min(0.92f, l + (1.0f - l) * 0.76f);

        // Ajuste especial para cajas oscuras (ej. Mítica rojo sangre #B01111 -> destello rubí/coral brillante #FF9E9E)
        if (l < 0.45f) {
            targetL = 0.82f;
            targetS = 1.0f;
        }

        return hslToRgb(h, targetS, targetL);
    }

    private int[] hslToRgb(float h, float s, float l) {
        float r, g, b;
        if (s == 0f) {
            r = g = b = l;
        } else {
            float q = l < 0.5f ? l * (1.0f + s) : l + s - l * s;
            float p = 2.0f * l - q;
            r = hueToRgb(p, q, h + 1.0f / 3.0f);
            g = hueToRgb(p, q, h);
            b = hueToRgb(p, q, h - 1.0f / 3.0f);
        }
        return new int[]{
                clampRgb(Math.round(r * 255.0f)),
                clampRgb(Math.round(g * 255.0f)),
                clampRgb(Math.round(b * 255.0f))
        };
    }

    private float hueToRgb(float p, float q, float t) {
        if (t < 0f) t += 1f;
        if (t > 1f) t -= 1f;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 1f / 2f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }

    private int[] legacyCodeToRgb(char c) {
        return switch (c) {
            case '0' -> new int[]{0, 0, 0};
            case '1' -> new int[]{0, 0, 170};
            case '2' -> new int[]{0, 170, 0};
            case '3' -> new int[]{0, 170, 170};
            case '4' -> new int[]{170, 0, 0};
            case '5' -> new int[]{170, 0, 170};
            case '6' -> new int[]{255, 170, 0};
            case '7' -> new int[]{170, 170, 170};
            case '8' -> new int[]{85, 85, 85};
            case '9' -> new int[]{85, 85, 255};
            case 'a' -> new int[]{85, 255, 85};
            case 'b' -> new int[]{85, 255, 255};
            case 'c' -> new int[]{255, 85, 85};
            case 'd' -> new int[]{255, 85, 255};
            case 'e' -> new int[]{255, 255, 85};
            case 'f' -> new int[]{255, 255, 255};
            default -> null;
        };
    }

    private static int clampRgb(int val) {
        return Math.max(0, Math.min(255, val));
    }

    private void createEntryAndSpawn(String crateId, int index, Location blockLoc,
                                     List<ParsedLine> parsedLines, double crateYOffset, List<ItemStack> rewardItems) {
        String locKey = serializeLocation(blockLoc);
        CrateHoloEntry entry = new CrateHoloEntry(crateId, index, blockLoc, parsedLines, crateYOffset, rewardItems);
        entries.put(locKey, entry);
        spawnHologram(entry);
    }

    private void spawnHologram(CrateHoloEntry entry) {
        Location blockLoc = entry.blockLocation;
        boolean useFancy = Bukkit.getPluginManager().isPluginEnabled("FancyHolograms");

        // Limpiar hologramas previos de FancyHolograms
        if (useFancy) {
            try {
                String legacyName = "ce_crate_" + entry.crateId + "_" + entry.index;
                removeFancyHologramByName(legacyName);
                for (int i = 0; i < 32; i++) {
                    removeFancyHologramByName(legacyName + "_l" + i);
                }
            } catch (Throwable ignored) {}
        }

        // Limpiar cualquier ItemDisplay huérfano previo en la columna de la caja
        cleanupOrphanPreviewDisplays(blockLoc);

        List<ParsedLine> lines = entry.parsedLines;
        if (lines == null || lines.isEmpty()) return;

        // Apilado vertical desde la última línea (abajo, en crateYOffset) hacia la primera línea (arriba)
        double currentY = entry.crateYOffset;

        for (int i = lines.size() - 1; i >= 0; i--) {
            ParsedLine line = lines.get(i);
            Location lineLoc = blockLoc.clone().add(0.5, currentY, 0.5);

            if (line.isPreviewCarousel) {
                // Spawnear el Objeto Flotante en Carrusel (!preview)
                ItemStack firstItem = entry.rewardItems.isEmpty()
                        ? new ItemStack(Material.ENDER_CHEST)
                        : entry.rewardItems.get(0);
                ItemDisplay itemDisplay = spawnPreviewItemDisplay(lineLoc, firstItem, line.scale);
                PreviewCarouselHandle handle = new PreviewCarouselHandle(lineLoc, line.scale, itemDisplay);
                // Desfase inicial sutil por índice para variedad visual
                handle.ticksInCurrentItem = (entry.index * 6) % this.previewIntervalTicks;
                entry.previewHandles.add(handle);
            } else if (!line.text.isEmpty()) {
                Color bgColor = line.hasBackground
                        ? Color.fromARGB(line.bgAlpha, bgRed, bgGreen, bgBlue)
                        : Hologram.TRANSPARENT;

                Hologram spawnedHolo = null;
                TextDisplay spawnedNative = null;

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
                        spawnedHolo = holo;
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Fallo al usar FancyHolograms en linea " + i + " de caja " + entry.crateId + ": " + t.getMessage());
                    }
                }

                if (spawnedHolo == null) {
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
                            d.setPersistent(false);
                            d.setAlignment(TextDisplay.TextAlignment.CENTER);
                            d.setTransformation(new Transformation(
                                    new Vector3f(0, 0, 0),
                                    new AxisAngle4f(),
                                    new Vector3f(line.scale, line.scale, line.scale),
                                    new AxisAngle4f()
                            ));
                        });
                        entry.nativeDisplays.add(td);
                        spawnedNative = td;
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Error al crear TextDisplay nativo en linea " + i + ": " + t.getMessage());
                    }
                }

                if (line.hasShimmer && !line.shimmerChars.isEmpty()) {
                    entry.shimmerHandles.add(new AnimatedTextHandle(line, spawnedHolo, spawnedNative));
                }
            }

            // Calcular el salto de altura hacia la línea inmediatamente superior (i - 1)
            double stepY = this.lineSpacing * line.scale;
            if (i > 0) {
                ParsedLine upperLine = lines.get(i - 1);
                if (upperLine.isPreviewCarousel) {
                    // Holgura vertical limpia para que el objeto flotante 3D (!preview) quede sobre el texto superior sin solaparse
                    stepY = (0.28 * line.scale) + 0.26;
                } else {
                    float upperScale = upperLine.scale;
                    if (upperScale > line.scale) {
                        stepY += 0.035 * (upperScale - line.scale);
                    }
                    if (line.hasBackground || upperLine.hasBackground) {
                        stepY += 0.015 * Math.max(line.scale, upperScale);
                    }
                }
            }
            currentY += stepY;
        }

        entry.hidden = false;
    }

    /**
     * Spawnea el ItemDisplay flotante 3D (ItemDisplayTransform.GROUND + rotación continua en eje Y,
     * idéntico al sistema de objeto flotante de NPCs).
     */
    private ItemDisplay spawnPreviewItemDisplay(Location loc, ItemStack item, float scale) {
        if (loc == null || loc.getWorld() == null || item == null) return null;
        try {
            return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setBillboard(Display.Billboard.FIXED);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                d.setPersistent(false);
                d.setInvulnerable(true);
                d.setTeleportDuration(2);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(4);
                d.getPersistentDataContainer().set(previewPdcKey, PersistentDataType.BYTE, (byte) 1);
                d.setTransformation(new Transformation(
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        new Quaternionf(),
                        new Vector3f(scale, scale, scale),
                        new Quaternionf()
                ));
            });
        } catch (Throwable t) {
            plugin.getLogger().warning("Error al crear ItemDisplay de !preview: " + t.getMessage());
            return null;
        }
    }

    private void cleanupOrphanPreviewDisplays(Location blockLoc) {
        if (blockLoc == null || blockLoc.getWorld() == null) return;
        try {
            Location center = blockLoc.clone().add(0.5, 2.2, 0.5);
            for (Entity entity : blockLoc.getWorld().getNearbyEntities(center, 1.2, 2.5, 1.2)) {
                if (entity instanceof ItemDisplay id && id.getPersistentDataContainer().has(previewPdcKey, PersistentDataType.BYTE)) {
                    id.remove();
                }
            }
        } catch (Throwable ignored) {}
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
     * Oculta de forma absoluta el holograma y el objeto flotante (!preview) durante la animación de apertura.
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
