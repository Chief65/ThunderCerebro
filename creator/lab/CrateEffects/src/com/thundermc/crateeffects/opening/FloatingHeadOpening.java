package com.thundermc.crateeffects.opening;

import com.thundermc.crateeffects.AnimationRunner;
import com.thundermc.crateeffects.CrateEffects;
import com.thundermc.crateeffects.floating.FloatingCrateSpec;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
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

/**
 * Animación de apertura para cajas flotantes escaladas (ID: floating_head):
 * 1. Ascenso con giro acelerado, vibración, expansión y espiral de partículas.
 * 2. Explosión limpia de revelación donde la cabeza estalla y brota la ruleta CS:GO 3D.
 * 3. Ruleta CS:GO de 3 ítems flotantes con desaceleración progresiva.
 * 4. Clímax del premio ganador con pop 1.20x, glow de rareza, texto elevado y fuegos artificiales.
 * 5. Cierre atómico y restauración de la caja flotante en reposo y su holograma.
 */
public class FloatingHeadOpening extends WorldOpening {

    private final CrateEffects effectsPlugin;
    private final Reward winningReward;
    private final List<Reward> spinRewards = new ArrayList<>();

    private Block crateBlock;
    private BlockData originalBlockData;
    private Location baseLocation;
    private FloatingCrateSpec spec;

    private ItemDisplay headDisplay;
    private ItemDisplay rewardDisplay;
    private ItemDisplay leftDisplay;
    private ItemDisplay rightDisplay;
    private TextDisplay nameDisplay;
    private TextDisplay subtitleDisplay;

    private boolean completed = false;

    private static final int STATE_CHARGE = 0;         // Ascenso + giro acelerado + expansión (28 ticks)
    private static final int STATE_BURST = 1;          // Explosión y aparición de ruleta (8 ticks)
    private static final int STATE_SPINNING = 2;       // Ruleta CS:GO
    private static final int STATE_WINNER_DISPLAY = 3; // Exhibición ganadora (38 ticks)
    private static final int STATE_CLOSING = 4;        // Cierre (10 ticks)

    private int state = STATE_CHARGE;
    private int stateTicks = 0;
    private float spinYaw = 0.0f;

    private static final int[] SPIN_DELAYS = new int[]{
            2, 2, 2, 2, 2, 2, 2, 2,
            3, 3, 3, 4, 4, 5, 6, 7, 9, 12
    };
    private int currentSpin = 0;
    private int spinDelayCounter = 0;

    private Reward leftReward;
    private Reward centerReward;
    private Reward rightReward;

    private Location centerTarget;
    private Location leftTarget;
    private Location rightTarget;

    public FloatingHeadOpening(CrateEffects effectsPlugin, CratesPlugin plugin, Player player, CrateSource source, Cost cost) {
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
            if (crateBlock == null && this.crate.getBlockPositions() != null) {
                Location playerLoc = this.player.getLocation();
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

            if (effectsPlugin.getFloatingCrateManager() != null) {
                spec = effectsPlugin.getFloatingCrateManager().getSpecForCrate(this.crate.getId());
            }

            double yOff = (spec != null) ? spec.yOffset : 1.15;

            if (crateBlock != null) {
                if (effectsPlugin.getFloatingCrateManager() != null) {
                    effectsPlugin.getFloatingCrateManager().pauseAt(crateBlock.getLocation());
                }
                if (effectsPlugin.getHologramManager() != null) {
                    effectsPlugin.getHologramManager().hideHologram(crateBlock.getLocation());
                }
                originalBlockData = crateBlock.getBlockData();
                baseLocation = crateBlock.getLocation().clone().add(0.5, yOff, 0.5);
                this.hideHologram(WorldPos.from(crateBlock));

                if (spec == null || spec.hidePhysicalBlock) {
                    setFakeBlock(Material.AIR);
                }
            } else {
                Location eye = this.player.getEyeLocation().clone();
                baseLocation = eye.add(this.player.getLocation().getDirection().multiply(2.4));
            }

            World world = baseLocation.getWorld();
            if (world == null) {
                this.completed = true;
                return;
            }

            // Resolver ItemStack visual (Cabeza Base64 / ItemsAdder / fallback item de crate)
            ItemStack visualItem = null;
            if (effectsPlugin.getFloatingCrateManager() != null) {
                visualItem = effectsPlugin.getFloatingCrateManager().resolveItemForCrate(this.crate.getId());
            }
            if (visualItem == null || visualItem.getType().isAir()) {
                visualItem = this.crate.getItemStack();
            }
            if (visualItem == null || visualItem.getType().isAir()) {
                visualItem = new ItemStack(Material.ENDER_CHEST);
            }

            float baseScale = (spec != null) ? spec.scale : 2.0f;
            ItemDisplay.ItemDisplayTransform transform = (spec != null) ? spec.displayTransform : ItemDisplay.ItemDisplayTransform.FIXED;
            final ItemStack finalVisual = visualItem.clone();

            Location spawnLoc = baseLocation.clone();
            spawnLoc.setYaw(0.0f);
            spawnLoc.setPitch(0.0f);

            headDisplay = world.spawn(spawnLoc, ItemDisplay.class, d -> {
                d.setItemStack(finalVisual);
                d.setItemDisplayTransform(transform);
                d.setBillboard(Display.Billboard.FIXED);
                d.setPersistent(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setTransformation(new Transformation(
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        new Quaternionf(),
                        new Vector3f(baseScale, baseScale, baseScale),
                        new Quaternionf()
                ));
                if (spec != null && spec.glow) {
                    d.setGlowing(true);
                    try {
                        d.setGlowColorOverride(spec.glowColor);
                    } catch (Throwable ignored) {}
                }
            });

            // Vectores orientados al jugador para la tira CS:GO
            Vector lookAtCrate = baseLocation.toVector().subtract(player.getLocation().toVector()).setY(0);
            if (lookAtCrate.lengthSquared() < 0.001) {
                lookAtCrate = new Vector(0, 0, 1);
            } else {
                lookAtCrate.normalize();
            }
            Vector rightVec = lookAtCrate.clone().crossProduct(new Vector(0, 1, 0)).normalize();
            Vector leftVec = rightVec.clone().multiply(-1);
            Vector recessVec = lookAtCrate.clone().multiply(0.14);

            centerTarget = baseLocation.clone().add(0.0, 0.65, 0.0);
            leftTarget = centerTarget.clone().add(leftVec.clone().multiply(0.62)).add(recessVec);
            rightTarget = centerTarget.clone().add(rightVec.clone().multiply(0.62)).add(recessVec);

            centerReward = getRandomReward();
            leftReward = getRandomReward();
            rightReward = getRandomReward();

            world.playSound(baseLocation, Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.35f);

            state = STATE_CHARGE;
            stateTicks = 0;
            spinYaw = (spec != null) ? spec.fixedYaw : 0.0f;
        } catch (Throwable t) {
            effectsPlugin.getLogger().warning("[FloatingHeadOpening] Error en setup: " + t.getMessage());
            this.completed = true;
        }
    }

    @Override
    protected void onTick() {
        if (this.completed || baseLocation == null || baseLocation.getWorld() == null) {
            return;
        }

        try {
            if (crateBlock != null && state != STATE_CLOSING && (spec == null || spec.hidePhysicalBlock)) {
                if (stateTicks <= 4 || stateTicks % 10 == 0) {
                    setFakeBlock(Material.AIR);
                }
            }

            stateTicks++;
            World world = baseLocation.getWorld();

            switch (state) {
                case STATE_CHARGE -> handleChargePhase(world);
                case STATE_BURST -> handleBurstPhase(world);
                case STATE_SPINNING -> handleSpinningPhase(world);
                case STATE_WINNER_DISPLAY -> handleWinnerPhase(world);
                case STATE_CLOSING -> {
                    if (stateTicks >= 10) {
                        this.completed = true;
                    }
                }
            }
        } catch (Throwable t) {
            effectsPlugin.getLogger().warning("[FloatingHeadOpening] Excepcion en tick (finalizando apertura limpia): " + t.getMessage());
            this.completed = true;
        }
    }

    private void handleChargePhase(World world) {
        int duration = 28;
        float progress = Math.min(1.0f, (float) stateTicks / (float) duration);

        float baseScale = (spec != null) ? spec.scale : 2.0f;
        float currentScale = baseScale * (1.0f + 0.30f * progress);
        float riseY = 0.60f * progress;

        // Giro acelerado progresivo + vibración sutil al final
        float angularVel = 6.0f + (progress * progress * 34.0f);
        spinYaw = (spinYaw + angularVel) % 360.0f;

        float jitterX = 0.0f;
        float jitterZ = 0.0f;
        if (progress > 0.55f) {
            float amp = (progress - 0.55f) * 0.09f;
            jitterX = (float) (Math.sin(stateTicks * 3.7) * amp);
            jitterZ = (float) (Math.cos(stateTicks * 3.7) * amp);
        }

        if (headDisplay != null && headDisplay.isValid()) {
            headDisplay.setInterpolationDelay(0);
            headDisplay.setInterpolationDuration(1);
            Quaternionf rot = new Quaternionf()
                    .rotateY((float) Math.toRadians(spinYaw))
                    .rotateX((float) Math.toRadians(Math.sin(stateTicks * 0.5) * 8.0 * progress));
            headDisplay.setTransformation(new Transformation(
                    new Vector3f(jitterX, riseY, jitterZ),
                    rot,
                    new Vector3f(currentScale, currentScale, currentScale),
                    new Quaternionf()
            ));
        }

        // Espiral de partículas envolviendo la cabeza
        double angle = stateTicks * 0.55;
        double radius = Math.max(0.55, baseScale * 0.38) * (1.15 - 0.35 * progress);
        double px = baseLocation.getX() + Math.cos(angle) * radius;
        double pz = baseLocation.getZ() + Math.sin(angle) * radius;
        double py = baseLocation.getY() + riseY - 0.15 + (progress * 0.3);

        spawnThemedParticle(world, px, py, pz, 2);

        if (stateTicks % 5 == 0) {
            world.playSound(baseLocation, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.9f + (progress * 0.8f));
        }

        if (stateTicks >= duration) {
            triggerBurst(world);
            state = STATE_BURST;
            stateTicks = 0;
        }
    }

    private void triggerBurst(World world) {
        Location burstCenter = baseLocation.clone().add(0.0, 0.65, 0.0);

        // Contraer cabeza a 0 con explosión visual
        if (headDisplay != null && headDisplay.isValid()) {
            headDisplay.setInterpolationDelay(0);
            headDisplay.setInterpolationDuration(5);
            headDisplay.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.65f, 0.0f),
                    new Quaternionf().rotateY((float) Math.toRadians(spinYaw + 90f)),
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf()
            ));
        }

        world.playSound(burstCenter, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.0f, 1.1f);
        world.playSound(burstCenter, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1.25f);
        try {
            Color flashColor = (spec != null && spec.particleColor != null) ? spec.particleColor : Color.WHITE;
            world.spawnParticle(Particle.FLASH, burstCenter, 1, 0.0, 0.0, 0.0, 0.0, flashColor);
        } catch (Throwable ignored) {}
        try {
            world.spawnParticle(Particle.FIREWORK, burstCenter, 18, 0.35, 0.35, 0.35, 0.12);
        } catch (Throwable ignored) {}
        spawnThemedParticle(world, burstCenter.getX(), burstCenter.getY(), burstCenter.getZ(), 14);

        // Spawnear la tira CS:GO emergiendo desde el centro de la explosión
        rewardDisplay = spawnSpinItem(burstCenter, centerTarget, centerReward, 0.90f, 15);
        leftDisplay = spawnSpinItem(burstCenter, leftTarget, leftReward, 0.42f, 6);
        rightDisplay = spawnSpinItem(burstCenter, rightTarget, rightReward, 0.42f, 6);

        nameDisplay = world.spawn(centerTarget.clone().add(0.0, 1.05, 0.0), TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setPersistent(false);
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(1.28f, 1.28f, 1.28f),
                    new Quaternionf()
            ));
            d.text(formatRewardTitle(centerReward));
        });

        subtitleDisplay = world.spawn(centerTarget.clone().add(0.0, 0.70, 0.0), TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(140, 20, 20, 25));
            d.setPersistent(false);
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(0.85f, 0.85f, 0.85f),
                    new Quaternionf()
            ));
            d.text(formatRewardSubtitle(centerReward));
        });
    }

    private ItemDisplay spawnSpinItem(Location origin, Location target, Reward reward, float targetScale, int brightness) {
        World world = target.getWorld();
        if (world == null) return null;

        ItemDisplay disp = world.spawn(target, ItemDisplay.class, d -> {
            d.setItemStack(resolveDisplayItem(reward));
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(brightness, brightness));
            Vector3f offset = new Vector3f(
                    (float) (origin.getX() - target.getX()),
                    (float) (origin.getY() - target.getY()),
                    (float) (origin.getZ() - target.getZ())
            );
            d.setTransformation(new Transformation(
                    offset,
                    new Quaternionf(),
                    new Vector3f(0.05f, 0.05f, 0.05f),
                    new Quaternionf()
            ));
        });

        Bukkit.getScheduler().runTaskLater(effectsPlugin, () -> {
            if (disp.isValid()) {
                disp.setInterpolationDelay(0);
                disp.setInterpolationDuration(7);
                disp.setTransformation(new Transformation(
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        new Quaternionf(),
                        new Vector3f(targetScale, targetScale, targetScale),
                        new Quaternionf()
                ));
            }
        }, 1L);

        return disp;
    }

    private void handleBurstPhase(World world) {
        if (stateTicks == 6 && headDisplay != null) {
            headDisplay.remove();
            headDisplay = null;
        }
        if (stateTicks >= 8) {
            state = STATE_SPINNING;
            stateTicks = 0;
            currentSpin = 0;
            spinDelayCounter = 0;
        }
    }

    private void handleSpinningPhase(World world) {
        spinDelayCounter++;
        int targetDelay = (currentSpin < SPIN_DELAYS.length) ? SPIN_DELAYS[currentSpin] : 13;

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

                updateSpinDisplays(leftReward, centerReward, rightReward);

                float progress = (float) currentSpin / (float) SPIN_DELAYS.length;
                float pitch = 1.0f + (progress * 0.55f);
                world.playSound(centerTarget, Sound.UI_BUTTON_CLICK, 0.65f, pitch);

                currentSpin++;
            } else {
                displayWinner(world);
                state = STATE_WINNER_DISPLAY;
                stateTicks = 0;
            }
        }
    }

    private void handleWinnerPhase(World world) {
        if (stateTicks % 5 == 0) {
            spawnThemedParticle(world, centerTarget.getX(), centerTarget.getY(), centerTarget.getZ(), 2);
        }

        if (stateTicks >= 38) {
            if (rewardDisplay != null && rewardDisplay.isValid()) {
                rewardDisplay.setInterpolationDelay(0);
                rewardDisplay.setInterpolationDuration(8);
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

    private void updateSpinDisplays(Reward left, Reward center, Reward right) {
        if (leftDisplay != null && left != null) leftDisplay.setItemStack(resolveDisplayItem(left));
        if (rewardDisplay != null && center != null) rewardDisplay.setItemStack(resolveDisplayItem(center));
        if (rightDisplay != null && right != null) rightDisplay.setItemStack(resolveDisplayItem(right));
        if (nameDisplay != null && center != null) nameDisplay.text(formatRewardTitle(center));
        if (subtitleDisplay != null && center != null) subtitleDisplay.text(formatRewardSubtitle(center));
    }

    private void displayWinner(World world) {
        if (leftDisplay != null && leftDisplay.isValid()) {
            leftDisplay.setInterpolationDelay(0);
            leftDisplay.setInterpolationDuration(5);
            leftDisplay.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(), new Quaternionf()));
        }
        if (rightDisplay != null && rightDisplay.isValid()) {
            rightDisplay.setInterpolationDelay(0);
            rightDisplay.setInterpolationDuration(5);
            rightDisplay.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(), new Quaternionf()));
        }

        ItemStack item = resolveDisplayItem(winningReward);
        String rarityId = (winningReward != null && winningReward.getRarity() != null)
                ? winningReward.getRarity().getId()
                : this.crate.getId();

        if (rewardDisplay != null && item != null) {
            rewardDisplay.setItemStack(item);
            rewardDisplay.setGlowing(true);
            try {
                rewardDisplay.setGlowColorOverride(resolveGlowColor(rarityId));
            } catch (Throwable ignored) {}

            rewardDisplay.setInterpolationDelay(0);
            rewardDisplay.setInterpolationDuration(4);
            rewardDisplay.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(1.22f, 1.22f, 1.22f),
                    new Quaternionf()
            ));
        }

        if (nameDisplay != null) nameDisplay.text(formatRewardTitle(winningReward));
        if (subtitleDisplay != null) subtitleDisplay.text(formatRewardSubtitle(winningReward));

        world.playSound(centerTarget, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.25f);
        world.playSound(centerTarget, Sound.ENTITY_PLAYER_LEVELUP, 0.85f, 1.35f);

        AnimationRunner.playRewardAnimation(effectsPlugin, centerTarget.clone().add(0, 0.3, 0), player, rarityId);
    }

    private void spawnThemedParticle(World world, double x, double y, double z, int count) {
        Particle p = (spec != null && spec.particle != null) ? spec.particle : Particle.END_ROD;
        try {
            if (p == Particle.DUST) {
                Color c = (spec != null) ? spec.particleColor : Color.fromRGB(0, 191, 255);
                world.spawnParticle(Particle.DUST, x, y, z, count, 0.12, 0.12, 0.12, 0.0, new Particle.DustOptions(c, 1.15f));
            } else {
                world.spawnParticle(p, x, y, z, count, 0.14, 0.14, 0.14, 0.03);
            }
        } catch (Throwable ignored) {}
    }

    private Reward getRandomReward() {
        return spinRewards.get(ThreadLocalRandom.current().nextInt(spinRewards.size()));
    }

    private ItemStack resolveDisplayItem(Reward reward) {
        if (reward == null) return null;
        ItemStack preview = reward.getPreviewItem();
        if (reward instanceof ItemReward itemReward) {
            boolean previewHasName = (preview != null && preview.hasItemMeta()
                    && (preview.getItemMeta().hasDisplayName() || preview.getItemMeta().hasItemName()));
            if (!previewHasName) {
                List<AdaptedItem> items = itemReward.getItems();
                if (items != null && !items.isEmpty()) {
                    ItemStack real = ItemHelper.toItemStack(items.get(0));
                    if (real != null) return real;
                }
            }
        }
        return preview;
    }

    private Component formatRewardTitle(Reward reward) {
        if (reward == null) return Component.empty();
        ItemStack item = resolveDisplayItem(reward);
        if (item != null && item.hasItemMeta()) {
            if (item.getItemMeta().hasDisplayName()) {
                try { return item.getItemMeta().displayName(); } catch (Throwable ignored) {}
            } else if (item.getItemMeta().hasItemName()) {
                try { return item.getItemMeta().itemName(); } catch (Throwable ignored) {}
            }
        }
        String raw = reward.getName();
        if (raw == null || raw.isBlank()) raw = reward.getId();
        return ShulkerOpening.parseFormattedText(raw);
    }

    private Component formatRewardSubtitle(Reward reward) {
        if (reward == null) return Component.empty();
        double chance = reward.getRollChance();
        String probStr;
        if (chance <= 0.0) probStr = "<1%";
        else if (chance < 0.1) probStr = String.format(Locale.US, "%.2f%%", chance);
        else if (Math.abs(chance - Math.round(chance)) < 0.01) probStr = String.format(Locale.US, "%.0f%%", chance);
        else probStr = String.format(Locale.US, "%.1f%%", chance);
        return ShulkerOpening.parseFormattedText("&7Probabilidad: &e" + probStr);
    }

    private Color resolveGlowColor(String rarityId) {
        if (spec != null && spec.glowColor != null && rarityId == null) return spec.glowColor;
        if (rarityId == null) return Color.YELLOW;
        return switch (rarityId.toLowerCase(Locale.ROOT)) {
            case "mitica" -> Color.fromRGB(208, 38, 38);
            case "epica", "consumibles" -> Color.fromRGB(155, 48, 255);
            case "rara" -> Color.fromRGB(0, 191, 255);
            case "super", "comun", "vote" -> Color.fromRGB(50, 205, 50);
            default -> Color.fromRGB(255, 215, 0);
        };
    }

    private void setFakeBlock(Material material) {
        if (crateBlock == null) return;
        BlockData fake = material.createBlockData();
        Location loc = crateBlock.getLocation();
        for (Player p : crateBlock.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= 6400.0) {
                p.sendBlockChange(loc, fake);
            }
        }
    }

    @Override
    protected void onComplete() {
    }

    @Override
    protected void onStop() {
        this.addReward(this.winningReward);

        if (headDisplay != null) { headDisplay.remove(); headDisplay = null; }
        if (rewardDisplay != null) { rewardDisplay.remove(); rewardDisplay = null; }
        if (leftDisplay != null) { leftDisplay.remove(); leftDisplay = null; }
        if (rightDisplay != null) { rightDisplay.remove(); rightDisplay = null; }
        if (nameDisplay != null) { nameDisplay.remove(); nameDisplay = null; }
        if (subtitleDisplay != null) { subtitleDisplay.remove(); subtitleDisplay = null; }

        if (crateBlock != null) {
            Location loc = crateBlock.getLocation();
            if (effectsPlugin.getFloatingCrateManager() != null) {
                effectsPlugin.getFloatingCrateManager().resumeAt(loc);
            }
            if (effectsPlugin.getHologramManager() != null) {
                effectsPlugin.getHologramManager().showHologram(loc);
            }
            if (originalBlockData != null && (spec != null && !spec.hidePhysicalBlock)) {
                for (Player p : crateBlock.getWorld().getPlayers()) {
                    if (p.getLocation().distanceSquared(loc) <= 6400.0) {
                        p.sendBlockChange(loc, originalBlockData);
                    }
                }
            }
            this.showHologram(WorldPos.from(crateBlock));
            crateBlock = null;
        }

        super.onStop();
    }
}
