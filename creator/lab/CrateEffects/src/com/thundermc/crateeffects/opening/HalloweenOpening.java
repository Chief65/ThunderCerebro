package com.thundermc.crateeffects.opening;

import com.thundermc.crateeffects.AnimationRunner;
import com.thundermc.crateeffects.CrateEffects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import su.nightexpress.excellentcrates.CratesPlugin;
import su.nightexpress.excellentcrates.api.crate.Reward;
import su.nightexpress.excellentcrates.crate.cost.Cost;
import su.nightexpress.excellentcrates.crate.impl.CrateSource;
import su.nightexpress.excellentcrates.crate.reward.impl.ItemReward;
import su.nightexpress.excellentcrates.opening.world.WorldOpening;
import su.nightexpress.excellentcrates.util.ItemHelper;
import su.nightexpress.excellentcrates.util.pos.WorldPos;
import su.nightexpress.nightcore.bridge.item.AdaptedItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HalloweenOpening extends WorldOpening {

    private final CrateEffects effectsPlugin;
    private final Reward winningReward;
    private final List<Reward> spinRewards = new ArrayList<>();
    private final List<Bat> spawnedBats = new ArrayList<>();

    private Block crateBlock;
    private BlockData originalBlockData;
    private Location displayLocation;

    private BlockDisplay pumpkinDisplay;
    private ItemDisplay rewardDisplay;
    private ItemDisplay leftDisplay;
    private ItemDisplay rightDisplay;
    private TextDisplay nameDisplay;
    private TextDisplay subtitleDisplay;

    private boolean completed = false;

    // Fases de animacion
    private static final int STATE_VIBRATIONS = 0;   // 3 vibraciones como abriendose con ligero crecimiento
    private static final int STATE_ERUPTING = 1;     // Erupcion: saltan murcielagos y fuego del centro
    private static final int STATE_CAROUSEL_RISE = 2;// Brotan los 3 items del interior de la calabaza hacia arriba
    private static final int STATE_SPINNING = 3;     // Ruleta CS:GO
    private static final int STATE_WINNER_DISPLAY = 4;// Celebracion ganadora
    private static final int STATE_CLOSING = 5;      // Cierre

    private int state = STATE_VIBRATIONS;
    private int stateTicks = 0;

    // Curva de giro CS:GO
    private static final int[] SPIN_DELAYS = new int[]{
            2, 2, 2, 2, 2, 2, 2, 2, 2, 2,
            3, 3, 3, 4, 4, 4,
            5, 5, 6, 7, 8, 10, 13
    };
    private int currentSpin = 0;
    private int spinDelayCounter = 0;

    // Ruleta de 3 items
    private Reward leftReward;
    private Reward centerReward;
    private Reward rightReward;

    private Location centerTarget;
    private Location leftTarget;
    private Location rightTarget;

    public HalloweenOpening(CrateEffects effectsPlugin, CratesPlugin plugin, Player player, CrateSource source, Cost cost) {
        super(plugin, player, source, cost);
        this.effectsPlugin = effectsPlugin;
        this.winningReward = this.crate.rollReward(player);

        List<Reward> available = new ArrayList<>(this.crate.getRewards(player));
        if (available.isEmpty()) {
            this.spinRewards.add(this.winningReward);
        } else {
            this.spinRewards.addAll(available);
        }
    }

    @Override
    public long getInterval() {
        return 1L;
    }

    @Override
    public boolean isCompleted() {
        return completed;
    }

    @Override
    public void instaRoll() {
        this.completed = true;
    }

    @Override
    protected void onStart() {
        setupEntities();
        this.setRefundable(false);
    }

    private void setupEntities() {
        try {
            crateBlock = this.source.getBlock();

            if (crateBlock == null) {
                Location playerLoc = this.player.getLocation();
                if (this.crate.getBlockPositions() != null) {
                    double closestDist = Double.MAX_VALUE;
                    for (WorldPos wp : this.crate.getBlockPositions()) {
                        Location loc = wp.toLocation();
                        if (loc != null && loc.getWorld() != null && loc.getWorld().equals(playerLoc.getWorld())) {
                            double distSq = loc.distanceSquared(playerLoc);
                            if (distSq < closestDist && distSq < 400.0) {
                                closestDist = distSq;
                                crateBlock = loc.getBlock();
                            }
                        }
                    }
                }
            }

            if (crateBlock != null) {
                com.thundermc.crateeffects.ambient.AmbientEffectManager.registerActiveOpening(crateBlock.getLocation());
                if (effectsPlugin.getHologramManager() != null) {
                    effectsPlugin.getHologramManager().hideHologram(crateBlock.getLocation());
                }
                originalBlockData = crateBlock.getBlockData();
                displayLocation = crateBlock.getLocation().clone().add(0.5, 0.0, 0.5);
                this.hideHologram(WorldPos.from(crateBlock));

                setFakeBlock(Material.AIR);
                Bukkit.getScheduler().runTaskLater(effectsPlugin, () -> {
                    if (!completed && state != STATE_CLOSING) setFakeBlock(Material.AIR);
                }, 1L);
                Bukkit.getScheduler().runTaskLater(effectsPlugin, () -> {
                    if (!completed && state != STATE_CLOSING) setFakeBlock(Material.AIR);
                }, 2L);
            } else {
                Location eye = this.player.getEyeLocation().clone();
                displayLocation = eye.add(this.player.getLocation().getDirection().multiply(2.2)).subtract(0.0, 0.5, 0.0);
            }

            World world = displayLocation.getWorld();

            // 1. Spawneo de la Calabaza Visual como JACK_O_LANTERN
            // La entidad se spawnea con yaw=0, pitch=0 y el BlockData tiene facing=WEST para mirar exactamente a 90, 0
            BlockData pData = Material.JACK_O_LANTERN.createBlockData();
            if (pData instanceof Directional dir) {
                dir.setFacing(org.bukkit.block.BlockFace.WEST);
            }

            Location spawnLoc = displayLocation.clone();
            spawnLoc.setYaw(0.0f);
            spawnLoc.setPitch(0.0f);

            pumpkinDisplay = world.spawn(spawnLoc, BlockDisplay.class, d -> {
                d.setBlock(pData);
                d.setTransformation(new Transformation(
                        new Vector3f(-0.5f, 0.0f, -0.5f),
                        new Quaternionf(),
                        new Vector3f(1.0f, 1.0f, 1.0f),
                        new Quaternionf()
                ));
                d.setGlowing(false); // Cero glow a peticion del Sr Ramos
                d.setPersistent(false);
            });

            // 2. Precalculo de vectores de vista para la tira CS:GO
            Vector lookAtCrate = displayLocation.toVector().subtract(player.getLocation().toVector()).setY(0);
            if (lookAtCrate.lengthSquared() < 0.001) {
                lookAtCrate = new Vector(0, 0, 1);
            } else {
                lookAtCrate.normalize();
            }
            Vector rightVec = lookAtCrate.clone().crossProduct(new Vector(0, 1, 0)).normalize();
            Vector leftVec = rightVec.clone().multiply(-1);
            Vector recessVec = lookAtCrate.clone().multiply(0.12);

            centerTarget = displayLocation.clone().add(0.0, 1.45, 0.0);
            leftTarget = centerTarget.clone().add(leftVec.clone().multiply(0.55)).add(recessVec);
            rightTarget = centerTarget.clone().add(rightVec.clone().multiply(0.55)).add(recessVec);

            centerReward = getRandomReward();
            leftReward = getRandomReward();
            rightReward = getRandomReward();

            state = STATE_VIBRATIONS;
            stateTicks = 0;

            effectsPlugin.getLogger().info("[HalloweenOpening] Iniciado para " + player.getName() + " en " + displayLocation);
        } catch (Throwable t) {
            effectsPlugin.getLogger().warning("Error al iniciar HalloweenOpening: " + t.getMessage());
            t.printStackTrace();
        }
    }

    @Override
    protected void onTick() {
        if (this.completed || displayLocation == null || displayLocation.getWorld() == null) {
            return;
        }

        if (crateBlock != null && state != STATE_CLOSING) {
            if (this.stateTicks <= 5 || this.stateTicks % 5 == 0) {
                setFakeBlock(Material.AIR);
            }
        }

        stateTicks++;
        World world = displayLocation.getWorld();

        switch (state) {
            case STATE_VIBRATIONS -> {
                // Secuencia de 3 vibraciones como abriendose con aumento progresivo de tamano hasta 1.15x
                handleVibrationsPhase(world);
            }
            case STATE_ERUPTING -> {
                // Erupcion: Saltan los murcielagos y llamas normales del centro
                handleEruptingPhase(world);
            }
            case STATE_CAROUSEL_RISE -> {
                // Los 3 items CS:GO brotan del interior hacia arriba
                if (stateTicks % 2 == 0) {
                    world.spawnParticle(Particle.FLAME, displayLocation.clone().add(0, 1.0, 0), 2, 0.15, 0.15, 0.15, 0.02);
                }

                if (stateTicks >= 16) {
                    state = STATE_SPINNING;
                    stateTicks = 0;
                    currentSpin = 0;
                    spinDelayCounter = 0;
                }
            }
            case STATE_SPINNING -> {
                spinDelayCounter++;
                int targetDelay = (currentSpin < SPIN_DELAYS.length) ? SPIN_DELAYS[currentSpin] : 14;

                if (spinDelayCounter >= targetDelay) {
                    spinDelayCounter = 0;

                    if (currentSpin < SPIN_DELAYS.length) {
                        leftReward = centerReward;
                        centerReward = rightReward;

                        if (currentSpin + 1 == SPIN_DELAYS.length) {
                            rightReward = winningReward;
                        } else {
                            rightReward = getRandomReward();
                        }

                        updateDisplays(leftReward, centerReward, rightReward);

                        float progress = (float) currentSpin / (float) SPIN_DELAYS.length;
                        float pitch = 1.0f + (progress * 0.6f);

                        // Sonido tetrico de hueso / click de ruleta
                        world.playSound(displayLocation, Sound.BLOCK_BONE_BLOCK_BREAK, 0.8f, pitch);
                        world.playSound(displayLocation, Sound.UI_BUTTON_CLICK, 0.5f, pitch);

                        // Particula de fuego normal en el giro
                        world.spawnParticle(Particle.FLAME, displayLocation.clone().add(0, 1.45, 0), 2, 0.2, 0.1, 0.2, 0.02);

                        currentSpin++;
                    } else {
                        displayWinner();
                        state = STATE_WINNER_DISPLAY;
                        stateTicks = 0;
                    }
                }
            }
            case STATE_WINNER_DISPLAY -> {
                // Climax de victoria durante 40 ticks (~2 segundos)
                if (stateTicks % 4 == 0) {
                    world.spawnParticle(Particle.FLAME, displayLocation.clone().add(0, 1.5, 0), 4, 0.3, 0.3, 0.3, 0.03);
                }

                if (stateTicks >= 40) {
                    // Cierre
                    if (rewardDisplay != null) {
                        rewardDisplay.setInterpolationDelay(0);
                        rewardDisplay.setInterpolationDuration(10);
                        rewardDisplay.setTransformation(new Transformation(
                                new Vector3f(0.0f, 0.0f, 0.0f),
                                new Quaternionf(),
                                new Vector3f(0.0f, 0.0f, 0.0f),
                                new Quaternionf()
                        ));
                    }

                    if (leftDisplay != null) { leftDisplay.remove(); leftDisplay = null; }
                    if (rightDisplay != null) { rightDisplay.remove(); rightDisplay = null; }
                    if (nameDisplay != null) { nameDisplay.text(Component.empty()); }
                    if (subtitleDisplay != null) { subtitleDisplay.text(Component.empty()); }

                    state = STATE_CLOSING;
                    stateTicks = 0;
                }
            }
            case STATE_CLOSING -> {
                if (stateTicks >= 12) {
                    this.completed = true;
                }
            }
        }
    }

    private void handleVibrationsPhase(World world) {
        if (pumpkinDisplay == null || !pumpkinDisplay.isValid()) return;

        float scale = 1.0f;
        float offsetX = 0.0f;
        float offsetZ = 0.0f;

        if (stateTicks <= 9) {
            // --- VIBRACION 1 (Ticks 0 a 9): Temblor inicial leve ---
            if (stateTicks == 1) {
                world.playSound(displayLocation, Sound.BLOCK_PUMPKIN_CARVE, 1.2f, 0.8f);
                world.playSound(displayLocation, Sound.BLOCK_WOODEN_DOOR_OPEN, 0.9f, 0.6f);
            }
            offsetX = (float) (Math.sin(stateTicks * 3.8) * 0.025);
            offsetZ = (float) (Math.cos(stateTicks * 3.8) * 0.025);
            scale = 1.0f + (stateTicks * 0.005f); // 1.0 -> 1.045

            if (stateTicks % 3 == 0) {
                world.spawnParticle(Particle.FLAME, displayLocation.getX() - 0.48 * scale, displayLocation.getY() + 0.5 * scale, displayLocation.getZ(), 2, 0.03, 0.03, 0.03, 0.01);
            }
        } else if (stateTicks <= 14) {
            // --- PAUSA 1 (Ticks 10 a 14): Latido sordo en calma ---
            scale = 1.045f;
            if (stateTicks == 10) {
                world.playSound(displayLocation, Sound.ENTITY_WARDEN_HEARTBEAT, 1.3f, 0.85f);
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, displayLocation.getX(), displayLocation.getY() + 0.005, displayLocation.getZ(), 1, 0.1, 0.005, 0.1, 0.003);
            }
        } else if (stateTicks <= 24) {
            // --- VIBRACION 2 (Ticks 15 a 24): Crujido mas fuerte y aumento de tamano ---
            if (stateTicks == 15) {
                world.playSound(displayLocation, Sound.BLOCK_BONE_BLOCK_BREAK, 1.1f, 0.8f);
                world.playSound(displayLocation, Sound.ENTITY_GHAST_WARN, 0.7f, 0.5f);
            }
            offsetX = (float) (Math.sin(stateTicks * 4.4) * 0.042);
            offsetZ = (float) (Math.cos(stateTicks * 4.4) * 0.042);
            scale = 1.045f + ((stateTicks - 14) * 0.006f); // 1.045 -> 1.105

            if (stateTicks % 2 == 0) {
                world.spawnParticle(Particle.FLAME, displayLocation.getX() - 0.48 * scale, displayLocation.getY() + 0.5 * scale, displayLocation.getZ(), 3, 0.04, 0.04, 0.04, 0.02);
            }
        } else if (stateTicks <= 29) {
            // --- PAUSA 2 (Ticks 25 a 29): Latido antes del estallido ---
            scale = 1.105f;
            if (stateTicks == 25) {
                world.playSound(displayLocation, Sound.ENTITY_WARDEN_HEARTBEAT, 1.6f, 1.05f);
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, displayLocation.getX(), displayLocation.getY() + 0.005, displayLocation.getZ(), 2, 0.15, 0.005, 0.15, 0.005);
            }
        } else if (stateTicks <= 39) {
            // --- VIBRACION 3 (Ticks 30 a 39): Temblor violento previo a la apertura ---
            if (stateTicks == 30) {
                world.playSound(displayLocation, Sound.BLOCK_WOODEN_TRAPDOOR_OPEN, 1.2f, 0.5f);
                world.playSound(displayLocation, Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.7f);
            }
            offsetX = (float) (Math.sin(stateTicks * 5.2) * 0.065);
            offsetZ = (float) (Math.cos(stateTicks * 5.2) * 0.065);
            scale = 1.105f + ((stateTicks - 29) * 0.0045f); // 1.105 -> 1.150

            world.spawnParticle(Particle.FLAME, displayLocation.getX() - 0.48 * scale, displayLocation.getY() + 0.5 * scale, displayLocation.getZ(), 3, 0.05, 0.05, 0.05, 0.02);
        } else {
            // Fin de vibraciones -> Pasamos a erupcion de murcielagos y fuego
            scale = 1.15f;
            state = STATE_ERUPTING;
            stateTicks = 0;
        }

        // Aplicar transformacion centrada sobre el bloque y anclada al suelo Y=0
        pumpkinDisplay.setTransformation(new Transformation(
                new Vector3f(-scale / 2.0f + offsetX, 0.0f, -scale / 2.0f + offsetZ),
                new Quaternionf(),
                new Vector3f(scale, scale, scale),
                new Quaternionf()
        ));
    }

    private void handleEruptingPhase(World world) {
        if (stateTicks == 1) {
            // Calabaza fija en tamano agrandado (1.15x)
            if (pumpkinDisplay != null && pumpkinDisplay.isValid()) {
                pumpkinDisplay.setTransformation(new Transformation(
                        new Vector3f(-0.575f, 0.0f, -0.575f),
                        new Quaternionf(),
                        new Vector3f(1.15f, 1.15f, 1.15f),
                        new Quaternionf()
                ));
            }

            // 1. Sonidos estrepitosos de apertura
            world.playSound(displayLocation, Sound.ENTITY_BAT_TAKEOFF, 2.0f, 0.8f);
            world.playSound(displayLocation, Sound.ENTITY_GHAST_SCREAM, 1.3f, 0.55f);
            world.playSound(displayLocation, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.85f);
            world.playSound(displayLocation, Sound.ENTITY_WITHER_SPAWN, 0.8f, 1.4f);

            // 2. Salto de murcielagos desde el centro
            for (int i = 0; i < 5; i++) {
                Bat bat = world.spawn(displayLocation.clone().add(0, 0.7, 0), Bat.class, b -> {
                    b.setPersistent(false);
                    b.setInvulnerable(true);
                    b.setAwake(true);
                    b.setSilent(false);

                    double angle = Math.random() * 2 * Math.PI;
                    double speed = 0.35 + Math.random() * 0.25;
                    b.setVelocity(new Vector(Math.cos(angle) * speed, 0.60 + (Math.random() * 0.35), Math.sin(angle) * speed));
                });
                spawnedBats.add(bat);

                // Desvanecer murcielago tras 26 ticks con fuego y humo
                Bukkit.getScheduler().runTaskLater(effectsPlugin, () -> {
                    if (bat.isValid()) {
                        bat.getWorld().spawnParticle(Particle.SMOKE, bat.getLocation(), 8, 0.15, 0.15, 0.15, 0.03);
                        bat.getWorld().spawnParticle(Particle.FLAME, bat.getLocation(), 4, 0.1, 0.1, 0.1, 0.02);
                        bat.remove();
                    }
                }, 26L);
            }

            // 3. Erupcion de fuego normal y lava del centro de la calabaza
            world.spawnParticle(Particle.FLAME, displayLocation.clone().add(0, 0.85, 0), 40, 0.25, 0.35, 0.25, 0.08);
            world.spawnParticle(Particle.LAVA, displayLocation.clone().add(0, 0.85, 0), 8, 0.2, 0.2, 0.2, 0.02);

            // 4. Humo denso a ras de suelo (misma base)
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, displayLocation.clone().add(0, 0.005, 0), 12, 0.3, 0.005, 0.3, 0.01);
        }

        if (stateTicks >= 8) {
            // Spawneo e inicio de elevacion del carrusel de recompensas
            spawnAndElevateCarousel(world);
            state = STATE_CAROUSEL_RISE;
            stateTicks = 0;
        }
    }

    private void spawnAndElevateCarousel(World world) {
        Location insidePumpkin = displayLocation.clone().add(0.0, 0.35, 0.0);

        rewardDisplay = world.spawn(insidePumpkin, ItemDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setItemStack(resolveDisplayItem(centerReward));
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.05f, 0.05f, 0.05f),
                    new Quaternionf()
            ));
        });

        leftDisplay = world.spawn(insidePumpkin, ItemDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setItemStack(resolveDisplayItem(leftReward));
            d.setBrightness(new Display.Brightness(4, 4));
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.05f, 0.05f, 0.05f),
                    new Quaternionf()
            ));
        });

        rightDisplay = world.spawn(insidePumpkin, ItemDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setItemStack(resolveDisplayItem(rightReward));
            d.setBrightness(new Display.Brightness(4, 4));
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.05f, 0.05f, 0.05f),
                    new Quaternionf()
            ));
        });

        // Interpolacion fluida hacia la cima (14 ticks)
        Bukkit.getScheduler().runTaskLater(effectsPlugin, () -> {
            if (rewardDisplay != null && rewardDisplay.isValid()) {
                rewardDisplay.teleport(centerTarget);
                rewardDisplay.setInterpolationDelay(0);
                rewardDisplay.setInterpolationDuration(14);
                rewardDisplay.setTransformation(new Transformation(
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        new Quaternionf(),
                        new Vector3f(0.85f, 0.85f, 0.85f),
                        new Quaternionf()
                ));
            }
            if (leftDisplay != null && leftDisplay.isValid()) {
                leftDisplay.teleport(leftTarget);
                leftDisplay.setInterpolationDelay(0);
                leftDisplay.setInterpolationDuration(14);
                leftDisplay.setTransformation(new Transformation(
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        new Quaternionf(),
                        new Vector3f(0.38f, 0.38f, 0.38f),
                        new Quaternionf()
                ));
            }
            if (rightDisplay != null && rightDisplay.isValid()) {
                rightDisplay.teleport(rightTarget);
                rightDisplay.setInterpolationDelay(0);
                rightDisplay.setInterpolationDuration(14);
                rightDisplay.setTransformation(new Transformation(
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        new Quaternionf(),
                        new Vector3f(0.38f, 0.38f, 0.38f),
                        new Quaternionf()
                ));
            }
        }, 1L);

        // TextDisplays flotantes arriba
        nameDisplay = world.spawn(displayLocation.clone().add(0.0, 2.95, 0.0), TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(1.30f, 1.30f, 1.30f),
                    new Quaternionf()
            ));
            d.text(formatRewardTitle(centerReward));
        });

        subtitleDisplay = world.spawn(displayLocation.clone().add(0.0, 2.50, 0.0), TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(150, 25, 10, 35));
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.85f, 0.85f, 0.85f),
                    new Quaternionf()
            ));
            d.text(formatRewardSubtitle(centerReward));
        });

        world.playSound(displayLocation, Sound.ENTITY_BLAZE_SHOOT, 1.1f, 1.3f);
        world.playSound(displayLocation, Sound.BLOCK_CHEST_OPEN, 1.0f, 0.8f);
    }

    private void updateDisplays(Reward left, Reward center, Reward right) {
        if (leftDisplay != null && left != null) {
            leftDisplay.setItemStack(resolveDisplayItem(left));
        }
        if (rewardDisplay != null && center != null) {
            rewardDisplay.setItemStack(resolveDisplayItem(center));
        }
        if (rightDisplay != null && right != null) {
            rightDisplay.setItemStack(resolveDisplayItem(right));
        }
        if (nameDisplay != null && center != null) {
            nameDisplay.text(formatRewardTitle(center));
        }
        if (subtitleDisplay != null && center != null) {
            subtitleDisplay.text(formatRewardSubtitle(center));
        }
    }

    private void displayWinner() {
        if (leftDisplay != null) {
            leftDisplay.setInterpolationDelay(0);
            leftDisplay.setInterpolationDuration(6);
            leftDisplay.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf()
            ));
        }
        if (rightDisplay != null) {
            rightDisplay.setInterpolationDelay(0);
            rightDisplay.setInterpolationDuration(6);
            rightDisplay.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf()
            ));
        }

        ItemStack item = resolveDisplayItem(winningReward);
        if (rewardDisplay != null && item != null) {
            rewardDisplay.setItemStack(item);
            rewardDisplay.setGlowing(true);

            String rarityId = winningReward.getRarity() != null ? winningReward.getRarity().getId() : "default";
            Color glowColor = resolveGlowColor(rarityId);
            try {
                rewardDisplay.setGlowColorOverride(glowColor);
            } catch (Throwable ignored) {}

            rewardDisplay.setInterpolationDelay(0);
            rewardDisplay.setInterpolationDuration(4);
            rewardDisplay.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(1.20f, 1.20f, 1.20f),
                    new Quaternionf()
            ));
        }

        if (nameDisplay != null) {
            nameDisplay.text(formatRewardTitle(winningReward));
        }
        if (subtitleDisplay != null) {
            subtitleDisplay.text(formatRewardSubtitle(winningReward));
        }

        // Rayo cosmico triunfal
        World world = displayLocation.getWorld();
        world.strikeLightningEffect(displayLocation);

        // Sonidos triunfales
        world.playSound(displayLocation, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1.0f);
        world.playSound(displayLocation, Sound.ENTITY_PLAYER_LEVELUP, 1.2f, 1.3f);

        // Ondas de particulas epicas (Totem y llamas normales unicamente)
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, displayLocation.clone().add(0, 1.5, 0), 80, 0.8, 0.8, 0.8, 0.2);
        world.spawnParticle(Particle.FLAME, displayLocation.clone().add(0, 1.4, 0), 50, 0.6, 0.6, 0.6, 0.05);

        // Fuegos artificiales de Halloween
        spawnHalloweenFireworks(displayLocation.clone().add(0, 1.5, 0));

        String rarityId = winningReward.getRarity() != null ? winningReward.getRarity().getId() : "default";
        AnimationRunner.playRewardAnimation(effectsPlugin, displayLocation.clone().add(0, 0.4, 0), player, rarityId);
    }

    private void spawnHalloweenFireworks(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        for (int i = 0; i < 3; i++) {
            Location fLoc = loc.clone().add((Math.random() - 0.5) * 2.0, 0.5, (Math.random() - 0.5) * 2.0);
            Firework fw = world.spawn(fLoc, Firework.class);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.setPower(1);
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.fromRGB(255, 140, 0), Color.fromRGB(160, 32, 240), Color.fromRGB(50, 205, 50))
                    .withFade(Color.BLACK, Color.ORANGE)
                    .withFlicker()
                    .withTrail()
                    .build());
            fw.setFireworkMeta(meta);
        }
    }

    private Reward getRandomReward() {
        return spinRewards.get(ThreadLocalRandom.current().nextInt(spinRewards.size()));
    }

    private ItemStack resolveDisplayItem(Reward reward) {
        if (reward == null) return null;
        ItemStack preview = reward.getPreviewItem();

        if (reward instanceof ItemReward itemReward) {
            boolean previewHasName = (preview != null && preview.hasItemMeta() &&
                    (preview.getItemMeta().hasDisplayName() || preview.getItemMeta().hasItemName()));
            if (!previewHasName) {
                List<AdaptedItem> items = itemReward.getItems();
                if (items != null && !items.isEmpty()) {
                    ItemStack realItem = ItemHelper.toItemStack(items.get(0));
                    if (realItem != null) {
                        return realItem;
                    }
                }
            }
        }
        return preview;
    }

    private Component formatRewardTitle(Reward reward) {
        if (reward == null) return Component.empty();
        Component nameComp = null;

        ItemStack item = resolveDisplayItem(reward);
        if (item != null && item.hasItemMeta()) {
            if (item.getItemMeta().hasDisplayName()) {
                try { nameComp = item.getItemMeta().displayName(); } catch (Throwable ignored) {}
            } else if (item.getItemMeta().hasItemName()) {
                try { nameComp = item.getItemMeta().itemName(); } catch (Throwable ignored) {}
            }
        }

        if (nameComp == null) {
            ItemStack preview = reward.getPreviewItem();
            if (preview != null && preview.hasItemMeta()) {
                if (preview.getItemMeta().hasDisplayName()) {
                    try { nameComp = preview.getItemMeta().displayName(); } catch (Throwable ignored) {}
                } else if (preview.getItemMeta().hasItemName()) {
                    try { nameComp = preview.getItemMeta().itemName(); } catch (Throwable ignored) {}
                }
            }
        }

        if (nameComp == null) {
            String rawName = reward.getName();
            if (rawName == null || rawName.isBlank()) {
                rawName = reward.getId();
            }
            nameComp = parseFormattedText(rawName);
        }

        return nameComp;
    }

    private Component formatRewardSubtitle(Reward reward) {
        if (reward == null) return Component.empty();

        double chance = reward.getRollChance();
        String probStr;
        if (chance <= 0.0) {
            probStr = "<1%";
        } else if (chance < 0.1) {
            probStr = String.format(Locale.US, "%.2f%%", chance);
        } else if (Math.abs(chance - Math.round(chance)) < 0.01) {
            probStr = String.format(Locale.US, "%.0f%%", chance);
        } else {
            probStr = String.format(Locale.US, "%.1f%%", chance);
        }

        return parseFormattedText("&7Probabilidad: &6" + probStr);
    }

    public static Component parseFormattedText(String input) {
        if (input == null || input.isBlank()) return Component.empty();
        String cleanInput = input.replaceAll("\\r?\\n\\s+", " ");

        String withoutClosing = cleanInput.replaceAll("</[^>]+>", "");
        Pattern hexTagPattern = Pattern.compile("<#([A-Fa-f0-9]{6})>");
        Matcher matcher = hexTagPattern.matcher(withoutClosing);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder repl = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                repl.append('§').append(c);
            }
            matcher.appendReplacement(sb, repl.toString());
        }
        matcher.appendTail(sb);

        String stripped = sb.toString().replaceAll("<[^>]+>", "").replace('&', '§');
        return LegacyComponentSerializer.legacySection().deserialize(stripped);
    }

    private void setFakeBlock(Material mat) {
        if (crateBlock == null || crateBlock.getWorld() == null) return;
        try {
            Location loc = crateBlock.getLocation();
            BlockData data = mat.createBlockData();
            if (player != null && player.isOnline()) {
                player.sendBlockChange(loc, data);
            }
            for (Player p : loc.getWorld().getPlayers()) {
                if (p != player && p.getLocation().distanceSquared(loc) < 2304.0) {
                    p.sendBlockChange(loc, data);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void restoreRealBlock() {
        if (crateBlock == null || crateBlock.getWorld() == null) return;
        try {
            Location loc = crateBlock.getLocation();
            BlockData data = (originalBlockData != null) ? originalBlockData : crateBlock.getBlockData();
            if (data instanceof Directional dir) {
                dir.setFacing(org.bukkit.block.BlockFace.WEST);
            }
            crateBlock.setBlockData(data, false);
            if (player != null && player.isOnline()) {
                player.sendBlockChange(loc, data);
            }
            for (Player p : loc.getWorld().getPlayers()) {
                if (p != player && p.getLocation().distanceSquared(loc) < 2304.0) {
                    p.sendBlockChange(loc, data);
                }
            }
        } catch (Throwable ignored) {}
    }

    private Color resolveGlowColor(String rarityId) {
        if (rarityId == null) return Color.fromRGB(255, 140, 0);
        return switch (rarityId.toLowerCase(Locale.ROOT)) {
            case "mitica" -> Color.fromRGB(163, 53, 238);
            case "epica" -> Color.fromRGB(155, 48, 255);
            case "rara" -> Color.fromRGB(0, 191, 255);
            case "comun" -> Color.fromRGB(50, 205, 50);
            default -> Color.fromRGB(255, 140, 0); // Naranja Halloween por defecto
        };
    }

    @Override
    protected void onComplete() {
    }

    @Override
    protected void onStop() {
        this.addReward(this.winningReward);

        for (Bat bat : spawnedBats) {
            if (bat != null && bat.isValid()) {
                bat.remove();
            }
        }
        spawnedBats.clear();

        if (pumpkinDisplay != null) {
            pumpkinDisplay.remove();
            pumpkinDisplay = null;
        }
        if (rewardDisplay != null) {
            rewardDisplay.remove();
            rewardDisplay = null;
        }
        if (leftDisplay != null) {
            leftDisplay.remove();
            leftDisplay = null;
        }
        if (rightDisplay != null) {
            rightDisplay.remove();
            rightDisplay = null;
        }
        if (nameDisplay != null) {
            nameDisplay.remove();
            nameDisplay = null;
        }
        if (subtitleDisplay != null) {
            subtitleDisplay.remove();
            subtitleDisplay = null;
        }

        if (crateBlock != null) {
            com.thundermc.crateeffects.ambient.AmbientEffectManager.unregisterActiveOpening(crateBlock.getLocation());
            if (effectsPlugin.getHologramManager() != null) {
                effectsPlugin.getHologramManager().showHologram(crateBlock.getLocation());
            }
            restoreRealBlock();
            this.showHologram(WorldPos.from(crateBlock));
            crateBlock = null;
        }

        super.onStop();
    }
}
