package com.thunderstudios.camps.util;

import com.thunderstudios.camps.model.CampModels.MobSpec;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;

public final class MobSpawnerHelper {

    private MobSpawnerHelper() {}

    public static Location findSafeSpawnLocation(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) return center;

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int baseY = center.getBlockY();

        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = rng.nextDouble(0, Math.PI * 2);
            double dist = rng.nextDouble(1.0, Math.max(1.5, radius));
            int x = (int) Math.floor(center.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(center.getZ() + Math.sin(angle) * dist);

            for (int dy = 3; dy >= -4; dy--) {
                int y = baseY + dy;
                if (y <= world.getMinHeight() + 1 || y >= world.getMaxHeight() - 2) continue;

                Block ground = world.getBlockAt(x, y - 1, z);
                Block feet = world.getBlockAt(x, y, z);
                Block head = world.getBlockAt(x, y + 1, z);

                if (ground.getType().isSolid() && !ground.isLiquid()
                        && feet.getType().isAir() && head.getType().isAir()) {
                    return new Location(world, x + 0.5, y, z + 0.5, rng.nextFloat() * 360f, 0f);
                }
            }
        }
        return center.clone().add(0, 0.2, 0);
    }

    public static Entity spawnMob(MobSpec spec, Location loc, String campId, int waveNumber,
                                  NamespacedKey campKey, NamespacedKey waveKey, Logger logger) {
        Entity spawned = null;

        if (spec.isMythic) {
            if (Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) {
                try {
                    String mythicName = spec.rawType.substring("mythic:".length());
                    ActiveMob activeMob = MythicBukkit.inst().getMobManager().spawnMob(mythicName, loc);
                    if (activeMob != null && activeMob.getEntity() != null) {
                        spawned = activeMob.getEntity().getBukkitEntity();
                    }
                } catch (Throwable t) {
                    logger.warning("[ThunderCamps] Error al spawnear MythicMob '" + spec.rawType + "': " + t.getMessage());
                }
            } else {
                logger.warning("[ThunderCamps] MythicMobs no esta habilitado para spawnear '" + spec.rawType + "'. Usando fallback ZOMBIE.");
            }
        }

        if (spawned == null) {
            if (spec.vanillaType == null || !spec.vanillaType.isSpawnable()) {
                logger.warning("[ThunderCamps] EntityType invalido: " + spec.rawType);
                return null;
            }
            spawned = loc.getWorld().spawnEntity(loc, spec.vanillaType);
        }

        spawned.getPersistentDataContainer().set(campKey, PersistentDataType.STRING, campId);
        spawned.getPersistentDataContainer().set(waveKey, PersistentDataType.INTEGER, waveNumber);

        if (spawned instanceof LivingEntity living) {
            living.setRemoveWhenFarAway(false);

            if (!spec.isMythic) {
                if (spec.customName != null && !spec.customName.isEmpty()) {
                    living.customName(TextUtil.legacy(spec.customName));
                    living.setCustomNameVisible(true);
                }

                if (spec.health > 0) {
                    AttributeInstance maxHealth = living.getAttribute(Attribute.GENERIC_MAX_HEALTH);
                    if (maxHealth != null) {
                        maxHealth.setBaseValue(spec.health);
                        living.setHealth(spec.health);
                    }
                }

                if (spec.speedAmplifier >= 0) {
                    living.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, spec.speedAmplifier, false, false));
                }
                if (spec.damageAmplifier >= 0) {
                    living.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION, spec.damageAmplifier, false, false));
                }
                if (spec.resistanceAmplifier >= 0) {
                    living.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, PotionEffect.INFINITE_DURATION, spec.resistanceAmplifier, false, false));
                }

                if (spec.isMiniboss) {
                    equipMiniboss(living);
                }
            }

            if (spec.glowing) {
                living.setGlowing(true);
            }
        }

        return spawned;
    }

    private static void equipMiniboss(LivingEntity living) {
        EntityEquipment eq = living.getEquipment();
        if (eq == null) return;

        ItemStack helm = new ItemStack(Material.NETHERITE_HELMET);
        helm.addUnsafeEnchantment(Enchantment.PROTECTION, 2);
        ItemStack chest = new ItemStack(Material.IRON_CHESTPLATE);
        chest.addUnsafeEnchantment(Enchantment.PROTECTION, 2);
        ItemStack weapon = new ItemStack(Material.NETHERITE_AXE);
        weapon.addUnsafeEnchantment(Enchantment.SHARPNESS, 2);

        eq.setHelmet(helm);
        eq.setChestplate(chest);
        eq.setItemInMainHand(weapon);

        // Evitar que suelten su equipo OP al morir
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setItemInMainHandDropChance(0f);
    }

    public static void playEmergeAnimation(Plugin plugin, Entity entity, Location targetLoc, boolean isMiniboss) {
        if (entity == null || !entity.isValid() || targetLoc.getWorld() == null) return;
        if (!targetLoc.getChunk().isLoaded()) return;

        Block groundBlock = targetLoc.clone().add(0, -1, 0).getBlock();
        BlockData groundData = groundBlock.getType().isSolid()
                ? groundBlock.getBlockData()
                : Material.DIRT.createBlockData();

        Location startLoc = targetLoc.clone().add(0, -1.8, 0);
        entity.teleport(startLoc);

        entity.setGravity(false);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        if (entity instanceof Mob mob) {
            mob.setAI(false);
        }

        final int totalSteps = 9; // 9 * 2 ticks = 18 ticks (~0.9s)
        new BukkitRunnable() {
            int step = 0;

            private void restoreEntityState() {
                entity.setGravity(true);
                entity.setInvulnerable(false);
                entity.setSilent(false);
                if (entity instanceof Mob mob) {
                    mob.setAI(true);
                }
            }

            @Override
            public void run() {
                if (!entity.isValid() || entity.isDead()) {
                    restoreEntityState();
                    if (entity.isValid() && !entity.isDead()) {
                        entity.teleport(targetLoc);
                    }
                    cancel();
                    return;
                }

                step++;
                double progress = (double) step / totalSteps;
                Location current = startLoc.clone().add(0, 1.8 * progress, 0);
                entity.teleport(current);

                World w = targetLoc.getWorld();
                Location fxLoc = targetLoc.clone().add(0, 0.15, 0);
                w.spawnParticle(Particle.BLOCK, fxLoc, 10, 0.35, 0.1, 0.35, 0.05, groundData);
                w.spawnParticle(Particle.SMOKE, fxLoc, 4, 0.25, 0.15, 0.25, 0.02);

                if (isMiniboss) {
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, fxLoc, 6, 0.45, 0.3, 0.45, 0.03);
                }

                if (step % 3 == 1) {
                    w.playSound(targetLoc, Sound.BLOCK_GRAVEL_BREAK, 0.85f, 0.7f + (float) (progress * 0.4));
                }

                if (step >= totalSteps) {
                    entity.teleport(targetLoc);
                    entity.setGravity(true);
                    entity.setInvulnerable(false);
                    entity.setSilent(false);
                    if (entity instanceof Mob mob) {
                        mob.setAI(true);
                    }

                    w.spawnParticle(Particle.BLOCK, fxLoc, 20, 0.45, 0.2, 0.45, 0.1, groundData);
                    if (isMiniboss) {
                        w.playSound(targetLoc, Sound.ENTITY_WARDEN_EMERGE, 1.0f, 0.9f);
                        w.spawnParticle(Particle.FLAME, fxLoc, 25, 0.6, 0.4, 0.6, 0.06);
                    } else {
                        w.playSound(targetLoc, Sound.BLOCK_ROOTED_DIRT_BREAK, 1.0f, 0.8f);
                    }
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 2L);
    }
}
