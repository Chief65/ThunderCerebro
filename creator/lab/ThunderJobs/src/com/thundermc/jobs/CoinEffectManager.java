package com.thundermc.jobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

public class CoinEffectManager {

    public enum BurstStyle {
        NORMAL,
        CRITICAL,
        SPECIAL,
        POST_LIMIT
    }

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final long EFFECT_COOLDOWN_MS = 140L;
    private static final int DEFAULT_COIN_COUNT = 2;
    private static final int MAX_DISPLAYS_PER_PLAYER = 14;
    private static final String IA_COIN_ID = "thunder_jobs:thunder_coin";
    private static final int FALLBACK_CMD = 10057;

    private final ThunderJobsPlugin plugin;
    private volatile ItemStack cachedCoinItem;
    private volatile boolean coinResolved = false;
    private final Set<Display> activeDisplays = ConcurrentHashMap.newKeySet();
    private final Map<UUID, AtomicInteger> playerDisplayCounts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastEffectAt = new ConcurrentHashMap<>();
    private final Map<UUID, Display[]> activeRichVeinMarkers = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> richVeinExpiryTasks = new ConcurrentHashMap<>();

    public CoinEffectManager(ThunderJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public void clearPlayer(UUID uuid) {
        clearRichVeinMarker(uuid);
        playerDisplayCounts.remove(uuid);
        lastEffectAt.remove(uuid);
    }

    private ItemStack resolveCoinItem() {
        if (coinResolved && cachedCoinItem != null) {
            return cachedCoinItem;
        }
        coinResolved = true;
        try {
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object stack = customStackClass.getMethod("getInstance", String.class).invoke(null, IA_COIN_ID);
            if (stack != null) {
                ItemStack iaItem = (ItemStack) customStackClass.getMethod("getItemStack").invoke(stack);
                if (iaItem != null && !iaItem.getType().isAir()) {
                    cachedCoinItem = iaItem.clone();
                    return cachedCoinItem;
                }
            }
        } catch (Throwable ignored) {
        }

        ItemStack fallback = new ItemStack(Material.PAPER);
        ItemMeta meta = fallback.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(FALLBACK_CMD);
            fallback.setItemMeta(meta);
        }
        cachedCoinItem = fallback;
        return fallback;
    }

    private boolean canSpawnDisplay(UUID uuid, int needed) {
        AtomicInteger counter = playerDisplayCounts.computeIfAbsent(uuid, k -> new AtomicInteger(0));
        return counter.get() + needed <= MAX_DISPLAYS_PER_PLAYER;
    }

    private void trackDisplay(UUID uuid, Display display) {
        activeDisplays.add(display);
        playerDisplayCounts.computeIfAbsent(uuid, k -> new AtomicInteger(0)).incrementAndGet();
    }

    private void untrackDisplay(UUID uuid, Display display) {
        if (activeDisplays.remove(display)) {
            AtomicInteger counter = playerDisplayCounts.get(uuid);
            if (counter != null) {
                counter.updateAndGet(v -> Math.max(0, v - 1));
            }
        }
        if (display.isValid()) {
            display.remove();
        }
    }

    private record CoinAnim(ItemDisplay coin, float dx, float peakY, float dz, float startYaw, float spin) {}

    public void spawnCoinBurst(Player player, Location origin, String formattedAmount, BurstStyle style, String extraLabel) {
        if (player == null || origin == null || origin.getWorld() == null) return;
        if (!player.isOnline()) return;

        long now = System.currentTimeMillis();
        Long prev = lastEffectAt.get(player.getUniqueId());
        if (style == BurstStyle.NORMAL || style == BurstStyle.POST_LIMIT) {
            if (prev != null && (now - prev) < EFFECT_COOLDOWN_MS) {
                return;
            }
        }
        lastEffectAt.put(player.getUniqueId(), now);

        World world = origin.getWorld();
        UUID uuid = player.getUniqueId();

        if (style == BurstStyle.POST_LIMIT) {
            if (!canSpawnDisplay(uuid, 1)) return;
            Component xpText = MM.deserialize("<#7DF9FF>+" + formattedAmount + " PO</#7DF9FF>");
            spawnFloatingText(player, world, origin.clone().add(0.0, 0.35, 0.0), xpText, 0.90f, 1.0f);
            player.spawnParticle(Particle.ENCHANT, origin, 8, 0.25, 0.25, 0.25, 0.3);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, 1.65f);
            return;
        }

        int coinCount = switch (style) {
            case CRITICAL -> 4;
            case SPECIAL -> 5;
            default -> DEFAULT_COIN_COUNT;
        };

        if (!canSpawnDisplay(uuid, 1 + coinCount)) {
            if (canSpawnDisplay(uuid, 1)) {
                Component fallbackText = buildBurstText(formattedAmount, style, extraLabel);
                spawnFloatingText(player, world, origin.clone().add(0.0, 0.35, 0.0), fallbackText, 0.95f, 1.05f);
            }
            return;
        }

        // 1. Holograma flotante
        Component text = buildBurstText(formattedAmount, style, extraLabel);
        float targetScale = (style == BurstStyle.CRITICAL || style == BurstStyle.SPECIAL) ? 1.22f : 1.05f;
        spawnFloatingText(player, world, origin.clone().add(0.0, 0.35, 0.0), text, 0.95f, targetScale);

        // 2. Partículas y sonidos extra según estilo
        if (style == BurstStyle.CRITICAL) {
            player.spawnParticle(Particle.ELECTRIC_SPARK, origin, 14, 0.35, 0.35, 0.35, 0.2);
            player.spawnParticle(Particle.CRIT, origin, 10, 0.25, 0.25, 0.25, 0.15);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.85f, 1.45f);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.65f, 1.75f);
        } else if (style == BurstStyle.SPECIAL) {
            player.spawnParticle(Particle.FIREWORK, origin, 16, 0.35, 0.35, 0.35, 0.12);
            player.spawnParticle(Particle.END_ROD, origin, 10, 0.3, 0.3, 0.3, 0.06);
            player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1.35f);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.6f);
        }

        // 3. Monedas 3D agrupadas en solo 3 tareas en vez de 3*N tareas
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double yawRad = Math.toRadians(player.getLocation().getYaw());
        double rightX = Math.cos(yawRad);
        double rightZ = Math.sin(yawRad);
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);

        ItemStack modelToUse = resolveCoinItem();
        List<CoinAnim> coins = new ArrayList<>(coinCount);
        for (int i = 0; i < coinCount; i++) {
            int side = (i % 2 == 0) ? 1 : -1;
            double minLat = (style == BurstStyle.NORMAL) ? 0.50 : 0.65;
            double maxLat = (style == BurstStyle.NORMAL) ? 0.90 : 1.25;
            double lateral = side * rng.nextDouble(minLat, maxLat);
            double depth = rng.nextDouble(-0.35, 0.35);
            float dx = (float) (rightX * lateral + fwdX * depth);
            float dz = (float) (rightZ * lateral + fwdZ * depth);
            float peakY = (float) rng.nextDouble(0.55, style == BurstStyle.NORMAL ? 0.95 : 1.20);
            float startYaw = (float) rng.nextDouble(0, Math.PI * 2);
            float spin = (float) (side * rng.nextDouble(2.6, 4.4));

            ItemDisplay coin = world.spawn(origin, ItemDisplay.class, id -> {
                id.setItemStack(modelToUse);
                id.setBillboard(Display.Billboard.FIXED);
                id.setPersistent(false);
                id.setVisibleByDefault(false);
                id.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(startYaw, 0f, 1f, 0f),
                        new Vector3f(0.46f, 0.46f, 0.46f),
                        new AxisAngle4f()
                ));
            });
            trackDisplay(uuid, coin);
            player.showEntity(plugin, coin);
            coins.add(new CoinAnim(coin, dx, peakY, dz, startYaw, spin));
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (CoinAnim c : coins) {
                if (!c.coin().isValid()) continue;
                c.coin().setInterpolationDelay(0);
                c.coin().setInterpolationDuration(7);
                c.coin().setTransformation(new Transformation(
                        new Vector3f(c.dx(), c.peakY(), c.dz()),
                        new AxisAngle4f(c.startYaw() + c.spin(), 0.15f, 1f, 0.1f),
                        new Vector3f(0.54f, 0.54f, 0.54f),
                        new AxisAngle4f()
                ));
            }
        }, 1L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (CoinAnim c : coins) {
                if (!c.coin().isValid()) continue;
                c.coin().setInterpolationDelay(0);
                c.coin().setInterpolationDuration(7);
                c.coin().setTransformation(new Transformation(
                        new Vector3f(c.dx() * 1.45f, -0.20f, c.dz() * 1.45f),
                        new AxisAngle4f(c.startYaw() + c.spin() * 2f, 0.15f, 1f, 0.1f),
                        new Vector3f(0.02f, 0.02f, 0.02f),
                        new AxisAngle4f()
                ));
            }
        }, 8L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (CoinAnim c : coins) {
                untrackDisplay(uuid, c.coin());
            }
        }, 16L);
    }

    private Component buildBurstText(String formattedAmount, BurstStyle style, String extraLabel) {
        String amountTag = switch (style) {
            case CRITICAL -> "<#FFAA00><bold>CRÍTICO!</bold></#FFAA00> <white>\uE957</white> <#FFF155><bold>+" + formattedAmount + "</bold></#FFF155>";
            case SPECIAL -> "<white>\uE957</white> <#FFD700><bold>+" + formattedAmount + "</bold></#FFD700>";
            default -> "<white>\uE957</white> <#FEEB00>+" + formattedAmount + "</#FEEB00>";
        };
        if (extraLabel != null && !extraLabel.isEmpty()) {
            return MM.deserialize(extraLabel + " " + amountTag);
        }
        return MM.deserialize(amountTag);
    }

    private void spawnFloatingText(Player player, World world, Location loc, Component text, float startScale, float endScale) {
        UUID uuid = player.getUniqueId();
        TextDisplay textDisplay = world.spawn(loc, TextDisplay.class, td -> {
            td.text(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            td.setPersistent(false);
            td.setVisibleByDefault(false);
            td.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(),
                    new Vector3f(startScale, startScale, startScale),
                    new AxisAngle4f()
            ));
        });
        trackDisplay(uuid, textDisplay);
        player.showEntity(plugin, textDisplay);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!textDisplay.isValid()) return;
            textDisplay.setInterpolationDelay(0);
            textDisplay.setInterpolationDuration(16);
            textDisplay.setTransformation(new Transformation(
                    new Vector3f(0f, 0.90f, 0f),
                    new AxisAngle4f(),
                    new Vector3f(endScale, endScale, endScale),
                    new AxisAngle4f()
            ));
        }, 1L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> untrackDisplay(uuid, textDisplay), 19L);
    }

    // =========================================================================
    // MARCADOR DE VETA RICA (MINERO)
    // =========================================================================
    public void spawnRichVeinMarker(Player player, Block block) {
        if (player == null || block == null) return;
        UUID uuid = player.getUniqueId();
        clearRichVeinMarker(uuid);

        World world = block.getWorld();

        BlockDisplay glowBox = world.spawn(block.getLocation(), BlockDisplay.class, bd -> {
            bd.setBlock(Material.GOLD_BLOCK.createBlockData());
            bd.setGlowing(true);
            bd.setGlowColorOverride(Color.fromRGB(255, 215, 0));
            bd.setPersistent(false);
            bd.setVisibleByDefault(false);
            bd.setTransformation(new Transformation(
                    new Vector3f(-0.015f, -0.015f, -0.015f),
                    new AxisAngle4f(),
                    new Vector3f(1.03f, 1.03f, 1.03f),
                    new AxisAngle4f()
            ));
        });

        activeDisplays.add(glowBox);
        player.showEntity(plugin, glowBox);
        activeRichVeinMarkers.put(uuid, new Display[]{glowBox});

        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        player.spawnParticle(Particle.ELECTRIC_SPARK, center, 16, 0.45, 0.45, 0.45, 0.15);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.9f, 1.4f);

        BukkitTask expiryTask = Bukkit.getScheduler().runTaskLater(plugin, () -> clearRichVeinMarker(uuid), 120L);
        richVeinExpiryTasks.put(uuid, expiryTask);
    }

    public void clearRichVeinMarker(UUID uuid) {
        BukkitTask task = richVeinExpiryTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
        Display[] markers = activeRichVeinMarkers.remove(uuid);
        if (markers != null) {
            for (Display d : markers) {
                activeDisplays.remove(d);
                if (d != null && d.isValid()) {
                    d.remove();
                }
            }
        }
    }

    // =========================================================================
    // MARCADOR DE OBJETIVO ÉLITE (CAZADOR)
    // =========================================================================
    public void spawnEliteHuntCue(Player player, LivingEntity target) {
        if (player == null || target == null) return;
        target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 400, 0, false, false, false));
        Location loc = target.getLocation().add(0, 1.0, 0);
        player.spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 18, 0.45, 0.6, 0.45, 0.05);
        player.spawnParticle(Particle.CRIT, loc, 12, 0.4, 0.5, 0.4, 0.1);
        player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.85f, 1.35f);
        player.showTitle(Title.title(
                Component.empty(),
                MM.deserialize("<red><bold>⚔ OBJETIVO:</bold></red> <white>Elimina al Mob Élite</white> <dark_gray>→</dark_gray> <gold>x2.5 Monedas</gold>"),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2200), Duration.ofMillis(350))
        ));
        player.sendMessage(JobManager.color("&c&lOBJETIVO CAZADOR &8| &fMob Élite marcado cerca de ti (&e&lx2.5 monedas&f)."));
    }

    // =========================================================================
    // ANIMACIÓN DE ACTIVACIÓN DE FLOWSTATE (30s)
    // =========================================================================
    public void playBoostActivated(Player player) {
        if (player == null || !player.isOnline()) return;
        Location loc = player.getLocation().add(0, 1.0, 0);
        player.spawnParticle(Particle.ELECTRIC_SPARK, loc, 40, 0.7, 0.8, 0.7, 0.3);
        player.spawnParticle(Particle.END_ROD, loc, 18, 0.5, 0.7, 0.5, 0.1);
        player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.4f, 0.9f);

        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 600, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 600, 0, false, false, true));

        if (plugin.isPacketEventsEnabled()) {
            try {
                FlowstateToolListener.triggerTotemLightningPop(plugin, player);
            } catch (Throwable ignored) {
            }
        }

        player.showTitle(Title.title(
                Component.empty(),
                MM.deserialize("<gradient:#FF9100:#FFF53C>¡Flowstate!</gradient>"),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2100), Duration.ofMillis(450))
        ));
    }

    // =========================================================================
    // CELEBRACIÓN DE SUBIDA DE GRADO DE MAESTRÍA
    // =========================================================================
    public void playMasteryLevelUp(Player player, JobType job, String jobDisplayName, int newLevel) {
        if (player == null || !player.isOnline()) return;
        Location loc = player.getLocation().add(0, 1.0, 0);
        player.spawnParticle(Particle.TOTEM_OF_UNDYING, loc, 35, 0.6, 0.8, 0.6, 0.25);
        player.spawnParticle(Particle.END_ROD, loc, 18, 0.5, 0.7, 0.5, 0.08);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.0f, 1.0f);

        if (plugin.isPacketEventsEnabled()) {
            try {
                FlowstateToolListener.triggerTotemMedalPop(plugin, player, newLevel);
            } catch (Throwable ignored) {
            }
        }

        String rankRoman = PlayerJobData.formatRankAndRoman(newLevel);
        String sym = PlayerJobData.getRankSymbol(newLevel);
        String cStart = PlayerJobData.getRankColorStart(newLevel);
        String cEnd = PlayerJobData.getRankColorEnd(newLevel);
        String subSuffix = newLevel > 10 ? " — ¡Objetivo Amatista!" : (newLevel == 10 ? " — ¡Maestría Final!" : " mejorada");
        player.showTitle(Title.title(
                MM.deserialize("<gradient:" + cStart + ":" + cEnd + ">" + rankRoman + "</gradient>"),
                MM.deserialize("<gray>Maestría de " + jobDisplayName + subSuffix + "</gray>"),
                Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(2200), Duration.ofMillis(450))
        ));
        player.sendMessage(JobManager.color("&b&lMAESTRÍA DE OFICIO &8| &fTu oficio &e" + jobDisplayName + " &fasciende a &f" + sym + " &" + cStart + rankRoman + "&f."));
    }

    public void cleanupAll() {
        for (BukkitTask task : richVeinExpiryTasks.values()) {
            if (task != null) task.cancel();
        }
        richVeinExpiryTasks.clear();
        for (Display d : activeDisplays) {
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
        activeDisplays.clear();
        activeRichVeinMarkers.clear();
        playerDisplayCounts.clear();
        lastEffectAt.clear();
    }
}
