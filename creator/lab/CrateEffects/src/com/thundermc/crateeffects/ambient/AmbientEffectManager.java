package com.thundermc.crateeffects.ambient;

import com.thundermc.crateeffects.CrateEffects;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Bat;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.crate.impl.Crate;
import su.nightexpress.excellentcrates.util.pos.WorldPos;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class AmbientEffectManager {

    private final CrateEffects plugin;
    private static final Set<Location> activeOpeningLocations = ConcurrentHashMap.newKeySet();

    private BukkitTask ambientTask;
    private BukkitTask spookyEventTask;
    private int loopTicks = 0;
    private final Map<Location, BlockDisplay> activeVibrations = new HashMap<>();

    public AmbientEffectManager(CrateEffects plugin) {
        this.plugin = plugin;
    }

    public static void registerActiveOpening(Location loc) {
        if (loc != null) activeOpeningLocations.add(loc.getBlock().getLocation());
    }

    public static void unregisterActiveOpening(Location loc) {
        if (loc != null) activeOpeningLocations.remove(loc.getBlock().getLocation());
    }

    public static boolean isOpeningActive(Location loc) {
        if (loc == null) return false;
        return activeOpeningLocations.contains(loc.getBlock().getLocation());
    }

    public void start() {
        stop();

        // 1. Ciclo continuo suave (cada 4 ticks / 0.2s): Niebla a ras de suelo y fuego fatuo
        ambientTask = new BukkitRunnable() {
            @Override
            public void run() {
                loopTicks++;
                renderContinuousAmbient();
            }
        }.runTaskTimer(plugin, 40L, 4L);

        // 2. Ciclo tétrico periódico (cada ~13 segundos / 260 ticks): Vibración de la calabaza y sonidos
        spookyEventTask = new BukkitRunnable() {
            @Override
            public void run() {
                triggerSpookyEvents();
            }
        }.runTaskTimer(plugin, 100L, 260L);
    }

    public void stop() {
        if (ambientTask != null) {
            ambientTask.cancel();
            ambientTask = null;
        }
        if (spookyEventTask != null) {
            spookyEventTask.cancel();
            spookyEventTask = null;
        }
        // En un /reload las tareas de vibracion se cancelaban antes de
        // restaurar el bloque falso, dejando AIR visible a los clientes.
        for (Map.Entry<Location, BlockDisplay> entry : activeVibrations.entrySet()) {
            BlockDisplay display = entry.getValue();
            if (display.isValid()) display.remove();
            restoreRealBlock(entry.getKey(), null);
        }
        activeVibrations.clear();
    }

    private void renderContinuousAmbient() {
        if (!Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) return;

        try {
            Crate halloweenCrate = CratesAPI.getPlugin().getCrateManager().getCrateById("halloween");
            if (halloweenCrate == null || halloweenCrate.getBlockPositions() == null) return;

            for (WorldPos wp : halloweenCrate.getBlockPositions()) {
                Location loc = wp.toLocation();
                if (loc == null || loc.getWorld() == null || !loc.isChunkLoaded()) continue;
                if (isOpeningActive(loc)) continue;

                World world = loc.getWorld();
                Location center = loc.clone().add(0.5, 0.0, 0.5);

                // Asegurar que el bloque fisico mire hacia WEST (90, 0)
                Block block = loc.getBlock();
                if (block.getType().name().contains("PUMPKIN")) {
                    BlockData data = block.getBlockData();
                    if (data instanceof Directional dir && dir.getFacing() != org.bukkit.block.BlockFace.WEST) {
                        dir.setFacing(org.bukkit.block.BlockFace.WEST);
                        block.setBlockData(dir, false);
                    }
                }

                // A) Niebla a ras de suelo saliendo desde la misma base (suelo)
                double angleFog = (loopTicks * 0.15) % (2 * Math.PI);
                double fogX = center.getX() + Math.cos(angleFog) * 0.65;
                double fogZ = center.getZ() + Math.sin(angleFog) * 0.65;
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, fogX, center.getY() + 0.005, fogZ, 1, 0.02, 0.005, 0.02, 0.003);

                // B) Ojos y boca: únicamente fuego normal (FLAME) saliendo hacia West
                if (loopTicks % 2 == 0) {
                    world.spawnParticle(Particle.FLAME, center.getX() - 0.48, center.getY() + 0.50, center.getZ(), 1, 0.02, 0.04, 0.06, 0.01);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void triggerSpookyEvents() {
        if (!Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) return;

        try {
            Crate halloweenCrate = CratesAPI.getPlugin().getCrateManager().getCrateById("halloween");
            if (halloweenCrate == null || halloweenCrate.getBlockPositions() == null) return;

            for (WorldPos wp : halloweenCrate.getBlockPositions()) {
                Location loc = wp.toLocation();
                if (loc == null || loc.getWorld() == null || !loc.isChunkLoaded()) continue;
                if (isOpeningActive(loc)) continue;

                playSpookyVibrationAndSound(loc);
            }
        } catch (Throwable ignored) {}
    }

    private void playSpookyVibrationAndSound(Location loc) {
        World world = loc.getWorld();
        Block block = loc.getBlock();
        Location center = loc.clone().add(0.5, 0.0, 0.5);

        // 1. Sonido tenebroso aleatorio
        playRandomHorrorSound(world, center);

        // 2. Animación de Vibración Física de la Calabaza (16 ticks)
        Material pumpkinMat = block.getType().name().contains("PUMPKIN") ? block.getType() : Material.JACK_O_LANTERN;
        BlockData pData = pumpkinMat.createBlockData();
        if (pData instanceof Directional dir) {
            dir.setFacing(org.bukkit.block.BlockFace.WEST);
        }

        // Generar el display antes de ocultar el bloque: si el spawn falla,
        // el cliente no queda viendo AIR permanentemente.
        BlockDisplay vibratingDisplay = world.spawn(center, BlockDisplay.class, d -> {
            d.setBlock(pData);
            d.setGlowing(false);
            d.setPersistent(false);
        });
        Location vibrationKey = loc.getBlock().getLocation();
        activeVibrations.put(vibrationKey, vibratingDisplay);
        sendBlockFake(loc, Material.AIR);

        // Tarea de vibracion en alta frecuencia
        new BukkitRunnable() {
            int shakeTick = 0;

            @Override
            public void run() {
                if (isOpeningActive(loc) || vibratingDisplay == null || !vibratingDisplay.isValid()) {
                    cleanup();
                    cancel();
                    return;
                }

                shakeTick++;

                // Micro-sacudidas oscilatorias de alta frecuencia
                float offsetX = (float) (Math.sin(shakeTick * 3.8) * 0.035);
                float offsetZ = (float) (Math.cos(shakeTick * 3.8) * 0.035);

                vibratingDisplay.setTransformation(new Transformation(
                        new Vector3f(-0.5f + offsetX, 0.0f, -0.5f + offsetZ),
                        new Quaternionf(),
                        new Vector3f(1.0f, 1.0f, 1.0f),
                        new Quaternionf()
                ));

                // Chispas de fuego normal y humo tenue desde la base
                if (shakeTick % 2 == 0) {
                    world.spawnParticle(Particle.FLAME, center.getX() - 0.45, center.getY() + 0.5, center.getZ(), 2, 0.08, 0.08, 0.08, 0.02);
                    world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, center.getX(), center.getY() + 0.005, center.getZ(), 1, 0.1, 0.005, 0.1, 0.005);
                }

                if (shakeTick >= 18) {
                    cleanup();
                    cancel();
                }
            }

            private void cleanup() {
                if (vibratingDisplay != null && vibratingDisplay.isValid()) {
                    vibratingDisplay.remove();
                }
                activeVibrations.remove(vibrationKey, vibratingDisplay);
                restoreRealBlock(loc, pData);
            }
        }.runTaskTimer(plugin, 1L, 1L);

        // 3. Murciélago espectral ocasional (50% de probabilidad en cada evento)
        if (ThreadLocalRandom.current().nextBoolean()) {
            spawnAmbientBat(world, center);
        }
    }

    private void playRandomHorrorSound(World world, Location loc) {
        int choice = ThreadLocalRandom.current().nextInt(4);
        switch (choice) {
            case 0 -> {
                // Latido sordo de Warden y eco de caverna
                world.playSound(loc, Sound.ENTITY_WARDEN_HEARTBEAT, 1.8f, 0.65f);
                world.playSound(loc, Sound.AMBIENT_CAVE, 1.2f, 0.5f);
            }
            case 1 -> {
                // Suspiro fantasmal de Ghast
                world.playSound(loc, Sound.ENTITY_GHAST_WARN, 1.0f, 0.4f);
                world.playSound(loc, Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.4f, 0.8f);
            }
            case 2 -> {
                // Risa tenebrosa lejana de bruja y crujido de calabaza
                world.playSound(loc, Sound.ENTITY_WITCH_AMBIENT, 0.9f, 0.55f);
                world.playSound(loc, Sound.BLOCK_PUMPKIN_CARVE, 1.2f, 0.7f);
            }
            case 3 -> {
                // Gruñido ahogado de Wither y aleteo
                world.playSound(loc, Sound.ENTITY_WITHER_AMBIENT, 0.8f, 0.5f);
                world.playSound(loc, Sound.ENTITY_BAT_TAKEOFF, 1.5f, 0.85f);
            }
        }
    }

    private void spawnAmbientBat(World world, Location center) {
        Bat bat = world.spawn(center.clone().add(0, 0.8, 0), Bat.class, b -> {
            b.setPersistent(false);
            b.setInvulnerable(true);
            b.setAwake(true);
            b.setSilent(false);
            b.setVelocity(new Vector(0, 0.45, 0));
        });

        // Revolotea durante 35 ticks y se desvanece en almas oscuras
        new BukkitRunnable() {
            int t = 0;
            @Override
            public void run() {
                if (!bat.isValid() || isOpeningActive(center)) {
                    if (bat.isValid()) bat.remove();
                    cancel();
                    return;
                }
                t += 2;
                if (t >= 36) {
                    world.spawnParticle(Particle.SMOKE, bat.getLocation(), 8, 0.15, 0.15, 0.15, 0.02);
                    world.spawnParticle(Particle.FLAME, bat.getLocation(), 4, 0.1, 0.1, 0.1, 0.02);
                    bat.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    private void sendBlockFake(Location loc, Material mat) {
        try {
            BlockData fakeData = mat.createBlockData();
            for (Player p : loc.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(loc) < 2304.0) {
                    p.sendBlockChange(loc, fakeData);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void restoreRealBlock(Location loc, BlockData data) {
        try {
            // Se habia enviado un bloque falso solo al cliente. NO se debe
            // reescribir el bloque real: un jugador pudo cambiarlo entretanto.
            BlockData realData = loc.getBlock().getBlockData();
            for (Player p : loc.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(loc) < 2304.0) {
                    p.sendBlockChange(loc, realData);
                }
            }
        } catch (Throwable ignored) {}
    }
}
