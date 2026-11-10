package com.thunderstudios.koth.effects;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Rotatable;
import org.bukkit.entity.Firework;
import org.bukkit.inventory.meta.FireworkMeta;

public class KothFlag {

    private Location baseLocation;
    private Block bannerBlock;
    private BlockData originalBlockData;

    public void spawn(Location center) {
        remove();
        if (center == null || center.getWorld() == null) return;

        this.baseLocation = center.clone();
        Block b = center.getBlock();

        // Si el bloque actual es solido, plantar el estandarte sobre el bloque
        this.bannerBlock = b.getType().isSolid() ? b.getRelative(BlockFace.UP) : b;
        this.originalBlockData = bannerBlock.getBlockData();

        // Estandarte normal clavado en el suelo (inicia VERDE)
        setBannerMaterial(Material.LIME_BANNER);
    }

    public void updateState(boolean capturing, boolean contested) {
        if (bannerBlock == null) return;

        Material target;
        if (capturing) {
            target = contested ? Material.ORANGE_BANNER : Material.RED_BANNER;
        } else {
            target = Material.LIME_BANNER;
        }

        if (bannerBlock.getType() != target) {
            setBannerMaterial(target);
        }
    }

    private void setBannerMaterial(Material mat) {
        if (bannerBlock == null) return;
        bannerBlock.setType(mat, false);
        BlockData data = bannerBlock.getBlockData();
        if (data instanceof Rotatable rot) {
            rot.setRotation(BlockFace.SOUTH);
            bannerBlock.setBlockData(rot, false);
        }
    }

    public boolean isBannerBlock(Block b) {
        return bannerBlock != null && bannerBlock.equals(b);
    }

    public void playVictoryEffect() {
        if (baseLocation == null || baseLocation.getWorld() == null) return;
        World world = baseLocation.getWorld();

        Location topLoc = (bannerBlock != null ? bannerBlock.getLocation() : baseLocation).clone().add(0.5, 1.5, 0.5);

        world.strikeLightningEffect(topLoc);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, topLoc, 100, 0.8, 0.8, 0.8, 0.3);
        world.spawnParticle(Particle.FLAME, topLoc, 50, 0.5, 0.5, 0.5, 0.05);

        world.playSound(topLoc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 2.0f, 1.0f);
        world.playSound(topLoc, Sound.ENTITY_PLAYER_LEVELUP, 2.0f, 1.2f);
        world.playSound(topLoc, Sound.ITEM_GOAT_HORN_SOUND_1, 2.5f, 1.0f);

        spawnVictoryFireworks(topLoc, 3);
    }

    private void spawnVictoryFireworks(Location loc, int count) {
        World world = loc.getWorld();
        if (world == null) return;

        for (int i = 0; i < count; i++) {
            Location fLoc = loc.clone().add((Math.random() - 0.5) * 2.5, 0.5, (Math.random() - 0.5) * 2.5);
            Firework fw = world.spawn(fLoc, Firework.class);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.setPower(1);
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(Color.YELLOW, Color.RED, Color.GREEN)
                    .withFade(Color.WHITE)
                    .withFlicker()
                    .withTrail()
                    .build());
            fw.setFireworkMeta(meta);
        }
    }

    public void remove() {
        if (bannerBlock != null && originalBlockData != null) {
            bannerBlock.setBlockData(originalBlockData, false);
            bannerBlock = null;
            originalBlockData = null;
        }
    }
}
