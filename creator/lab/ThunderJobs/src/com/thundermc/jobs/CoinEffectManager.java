package com.thundermc.jobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class CoinEffectManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final long EFFECT_COOLDOWN_MS = 140L;
    private static final int COIN_COUNT = 4;

    private final ThunderJobsPlugin plugin;
    private final ItemStack coinItemLarge;
    private final ItemStack coinItemSmall;
    private final Set<Display> activeDisplays = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastEffectAt = new ConcurrentHashMap<>();

    public CoinEffectManager(ThunderJobsPlugin plugin) {
        this.plugin = plugin;
        this.coinItemLarge = createModelItem("ommited_diseno_20261205:lzfurniture/furniture/marauder/marauder_coins");
        this.coinItemSmall = createModelItem("ommited_diseno_20261205:lzfurniture/furniture/marauder/marauder_coins_small");
    }

    private ItemStack createModelItem(String namespacedModel) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            NamespacedKey modelKey = NamespacedKey.fromString(namespacedModel);
            if (modelKey != null) {
                try {
                    ItemMeta.class.getMethod("setItemModel", NamespacedKey.class).invoke(meta, modelKey);
                    item.setItemMeta(meta);
                    return item;
                } catch (Exception ignored) {
                }
            }
        }
        return new ItemStack(Material.GOLD_NUGGET);
    }

    public void spawnCoinBurst(Player player, Location origin, String formattedAmount) {
        if (player == null || origin == null || origin.getWorld() == null) return;
        if (!player.isOnline()) return;

        long now = System.currentTimeMillis();
        Long prev = lastEffectAt.get(player.getUniqueId());
        if (prev != null && (now - prev) < EFFECT_COOLDOWN_MS) {
            return;
        }
        lastEffectAt.put(player.getUniqueId(), now);

        World world = origin.getWorld();

        // 1. Holograma flotante (+cantidad con sprite de coins)
        Location textLoc = origin.clone().add(0.0, 0.35, 0.0);
        Component text = MM.deserialize("<white>\uE957</white> <#FEEB00>+" + formattedAmount + "</#FEEB00>");
        TextDisplay textDisplay = world.spawn(textLoc, TextDisplay.class, td -> {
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
                    new Vector3f(0.95f, 0.95f, 0.95f),
                    new AxisAngle4f()
            ));
        });
        activeDisplays.add(textDisplay);
        player.showEntity(plugin, textDisplay);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!textDisplay.isValid()) return;
            textDisplay.setInterpolationDelay(0);
            textDisplay.setInterpolationDuration(16);
            textDisplay.setTransformation(new Transformation(
                    new Vector3f(0f, 0.90f, 0f),
                    new AxisAngle4f(),
                    new Vector3f(1.05f, 1.05f, 1.05f),
                    new AxisAngle4f()
            ));
        }, 1L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            activeDisplays.remove(textDisplay);
            if (textDisplay.isValid()) textDisplay.remove();
        }, 19L);

        // 2. Monedas 3D saliendo hacia ambos lados del bloque (ItemDisplay no recogibles)
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double yawRad = Math.toRadians(player.getLocation().getYaw());
        // Vector perpendicular a la vista del jugador (izquierda/derecha)
        double rightX = Math.cos(yawRad);
        double rightZ = Math.sin(yawRad);
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);

        for (int i = 0; i < COIN_COUNT; i++) {
            int side = (i % 2 == 0) ? 1 : -1;
            double lateral = side * rng.nextDouble(0.55, 0.95);
            double depth = rng.nextDouble(-0.35, 0.35);
            float dx = (float) (rightX * lateral + fwdX * depth);
            float dz = (float) (rightZ * lateral + fwdZ * depth);
            float peakY = (float) rng.nextDouble(0.55, 0.95);
            float startYaw = (float) rng.nextDouble(0, Math.PI * 2);
            float spin = (float) (side * rng.nextDouble(2.5, 4.2));

            ItemStack modelToUse = (i % 2 == 0) ? coinItemLarge : coinItemSmall;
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
            activeDisplays.add(coin);
            player.showEntity(plugin, coin);

            // Fase 1: subida en arco hacia ambos lados girando en 3D
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!coin.isValid()) return;
                coin.setInterpolationDelay(0);
                coin.setInterpolationDuration(7);
                coin.setTransformation(new Transformation(
                        new Vector3f(dx, peakY, dz),
                        new AxisAngle4f(startYaw + spin, 0.15f, 1f, 0.1f),
                        new Vector3f(0.52f, 0.52f, 0.52f),
                        new AxisAngle4f()
                ));
            }, 1L);

            // Fase 2: caída parabólica y fade-out por escala
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!coin.isValid()) return;
                coin.setInterpolationDelay(0);
                coin.setInterpolationDuration(7);
                coin.setTransformation(new Transformation(
                        new Vector3f(dx * 1.45f, -0.20f, dz * 1.45f),
                        new AxisAngle4f(startYaw + spin * 2f, 0.15f, 1f, 0.1f),
                        new Vector3f(0.02f, 0.02f, 0.02f),
                        new AxisAngle4f()
                ));
            }, 8L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                activeDisplays.remove(coin);
                if (coin.isValid()) coin.remove();
            }, 16L);
        }
    }

    public void cleanupAll() {
        for (Display d : activeDisplays) {
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
        activeDisplays.clear();
        lastEffectAt.clear();
    }
}
