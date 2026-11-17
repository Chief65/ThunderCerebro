package com.thunderstudios.pets.pet;

import com.thunderstudios.pets.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

public class PetInstance {

    private final Player player;
    private final PetModel model;
    private final double smoothFactor;
    private final double maxFollowDistanceSq;
    private final boolean hideInSpectator;

    private ArmorStand armorStand;
    private Location lastPlayerLoc;
    private long tickCount = 0;
    private boolean valid = true;

    public PetInstance(Player player, PetModel model, double smoothFactor, double maxFollowDistance, boolean hideInSpectator) {
        this.player = player;
        this.model = model;
        this.smoothFactor = Math.max(0.05, Math.min(1.0, smoothFactor));
        this.maxFollowDistanceSq = maxFollowDistance * maxFollowDistance;
        this.hideInSpectator = hideInSpectator;
        spawn();
    }

    private void spawn() {
        Location spawnLoc = calculateTargetLocation(player.getLocation(), -0.65);
        World world = player.getWorld();

        armorStand = world.spawn(spawnLoc, ArmorStand.class, entity -> {
            entity.setInvisible(true);
            entity.setSmall(true);
            entity.setMarker(true);
            entity.setGravity(false);
            entity.setBasePlate(false);
            entity.setPersistent(false);
            entity.setCanPickupItems(false);
            entity.setCollidable(false);
            entity.setInvulnerable(true);

            entity.setCustomName(null);
            entity.setCustomNameVisible(false);

            EntityEquipment eq = entity.getEquipment();
            if (eq != null) {
                eq.setHelmet(buildHeadItem());

                if (model.isHalfBody()) {
                    entity.setArms(true);

                    if (model.getChestplateMaterial() != null) {
                        eq.setChestplate(buildChestplate());
                    }

                    if (model.getMainHandMaterial() != null) {
                        eq.setItemInMainHand(new ItemStack(model.getMainHandMaterial()));
                    }
                } else {
                    entity.setArms(false);
                }
            }
        });
        playThemeEffect(spawnLoc.clone().add(0, 0.5, 0), true);
    }

    private boolean hiddenInSpectator = false;

    public void tick() {
        if (!valid) return;

        if (armorStand == null || !armorStand.isValid() || armorStand.isDead()) {
            if (player.isOnline() && player.isValid()) {
                spawn();
            } else {
                despawn();
                return;
            }
        }

        if (!player.isOnline() || !player.isValid()) {
            despawn();
            return;
        }

        tickCount++;

        // Modo espectador: ocultar o visibilizar equipamiento
        if (hideInSpectator && player.getGameMode() == GameMode.SPECTATOR) {
            if (!hiddenInSpectator) {
                hiddenInSpectator = true;
                EntityEquipment eq = armorStand.getEquipment();
                if (eq != null) eq.clear();
            }
            return;
        } else if (hiddenInSpectator) {
            hiddenInSpectator = false;
            EntityEquipment eq = armorStand.getEquipment();
            if (eq != null) {
                eq.setHelmet(buildHeadItem());
                if (model.isHalfBody()) {
                    if (model.getChestplateMaterial() != null) {
                        eq.setChestplate(buildChestplate());
                    }
                    if (model.getMainHandMaterial() != null) {
                        eq.setItemInMainHand(new ItemStack(model.getMainHandMaterial()));
                    }
                }
            }
        }

        Location playerLoc = player.getLocation();
        Location currentLoc = armorStand.getLocation();

        // Si el jugador cambió de mundo
        if (!currentLoc.getWorld().equals(playerLoc.getWorld())) {
            armorStand.remove();
            spawn();
            lastPlayerLoc = playerLoc.clone();
            return;
        }

        boolean playerMoved = (lastPlayerLoc == null)
                || lastPlayerLoc.distanceSquared(playerLoc) > 0.0004
                || Math.abs(lastPlayerLoc.getYaw() - playerLoc.getYaw()) > 1.0f;

        double bobOffset = 0.0;
        if (tickCount <= 8) {
            double progress = tickCount / 8.0;
            bobOffset = -0.65 * (1.0 - progress);
        } else if (model.isBobbingEnabled()) {
            bobOffset = Math.sin(tickCount * model.getBobbingSpeed()) * model.getBobbingAmplitude();
        }

        Location targetLoc = calculateTargetLocation(playerLoc, bobOffset);
        double distSq = currentLoc.distanceSquared(targetLoc);

        // DIRTY CHECKING: Si el jugador no se ha movido y la mascota ya está en posición
        if (tickCount > 8 && !playerMoved && distSq < 0.002 && Math.abs(currentLoc.getYaw() - playerLoc.getYaw()) < 1.5f) {
            // No teletransportar si no hay oscilación o si ya está perfectamente sincronizada
            if (!model.isBobbingEnabled()) {
                // Totalmente quieto, omitir paquete de red
            } else if (tickCount % 2 == 0) {
                // Bobbing suave throttled a la mitad de paquetes en reposo
                double ny = currentLoc.getY() + (targetLoc.getY() - currentLoc.getY()) * smoothFactor;
                armorStand.teleport(new Location(player.getWorld(), currentLoc.getX(), ny, currentLoc.getZ(), currentLoc.getYaw(), 0));
            }
        } else {
            if (distSq > maxFollowDistanceSq) {
                armorStand.teleport(targetLoc);
            } else {
                double nx = currentLoc.getX() + (targetLoc.getX() - currentLoc.getX()) * smoothFactor;
                double ny = currentLoc.getY() + (targetLoc.getY() - currentLoc.getY()) * smoothFactor;
                double nz = currentLoc.getZ() + (targetLoc.getZ() - currentLoc.getZ()) * smoothFactor;

                float curYaw = currentLoc.getYaw();
                float targetYaw = playerLoc.getYaw();
                float diff = (targetYaw - curYaw + 540) % 360 - 180;
                float newYaw = curYaw + diff * (float) Math.min(1.0, smoothFactor * 1.5);

                armorStand.teleport(new Location(player.getWorld(), nx, ny, nz, newYaw, 0));
            }
        }

        lastPlayerLoc = playerLoc.clone();

        // Partículas sutiles
        if (model.isParticlesEnabled() && model.getParticle() != null) {
            if (tickCount % Math.max(1, model.getParticleInterval()) == 0) {
                Location partLoc = armorStand.getLocation().clone().add(0, model.getParticleYOffset(), 0);
                if (model.getParticle() == Particle.DUST) {
                    Color col = model.getParticleColor() != null ? model.getParticleColor() : Color.fromRGB(255, 102, 0);
                    armorStand.getWorld().spawnParticle(
                            Particle.DUST,
                            partLoc,
                            model.getParticleCount(),
                            0.1, 0.06, 0.1,
                            0.01,
                            new Particle.DustOptions(col, 0.50f)
                    );
                } else {
                    armorStand.getWorld().spawnParticle(
                            model.getParticle(),
                            partLoc,
                            model.getParticleCount(),
                            0.1, 0.08, 0.1,
                            0.01
                    );
                }
            }
        }
    }

    private ItemStack buildChestplate() {
        ItemStack chest = new ItemStack(model.getChestplateMaterial());
        if (model.getChestplateColor() != null && chest.getItemMeta() instanceof LeatherArmorMeta leatherMeta) {
            leatherMeta.setColor(model.getChestplateColor());
            chest.setItemMeta(leatherMeta);
        }
        if (model.getTrimPattern() != null && model.getTrimMaterial() != null && chest.getItemMeta() instanceof ArmorMeta armorMeta) {
            armorMeta.setTrim(new ArmorTrim(model.getTrimMaterial(), model.getTrimPattern()));
            chest.setItemMeta(armorMeta);
        }
        return chest;
    }

    private Location calculateTargetLocation(Location pLoc, double bobOffset) {
        double yawRad = Math.toRadians(pLoc.getYaw());
        // Vector lateral derecho
        double rightX = Math.cos(yawRad) * model.getOffsetRight();
        double rightZ = Math.sin(yawRad) * model.getOffsetRight();
        // Vector hacia atrás
        double behindX = Math.sin(yawRad) * model.getOffsetBehind();
        double behindZ = -Math.cos(yawRad) * model.getOffsetBehind();

        double tx = pLoc.getX() + rightX + behindX;
        double ty = pLoc.getY() + model.getOffsetHeight() + bobOffset;
        double tz = pLoc.getZ() + rightZ + behindZ;

        return new Location(pLoc.getWorld(), tx, ty, tz, pLoc.getYaw(), 0);
    }

    public void despawnAnimated(Plugin plugin) {
        valid = false;
        if (armorStand == null || !armorStand.isValid()) {
            armorStand = null;
            return;
        }
        ArmorStand stand = armorStand;
        armorStand = null;
        playThemeEffect(stand.getLocation().clone().add(0, 0.45, 0), false);
        new BukkitRunnable() {
            int step = 0;
            @Override
            public void run() {
                step++;
                if (!stand.isValid() || step >= 4) {
                    if (stand.isValid()) stand.remove();
                    cancel();
                    return;
                }
                Location loc = stand.getLocation();
                loc.setY(loc.getY() - 0.14);
                stand.teleport(loc);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private ItemStack buildHeadItem() {
        String tex = model.getHeadTexture();
        if (tex != null && (tex.equalsIgnoreCase("PLAYER_SKIN") || tex.equalsIgnoreCase("SELF"))) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta skullMeta) {
                skullMeta.setOwningPlayer(player);
                head.setItemMeta(skullMeta);
            }
            return head;
        }
        return TextUtil.createCustomHead(tex);
    }

    private void playThemeEffect(Location loc, boolean entering) {
        World w = loc.getWorld();
        if (w == null) return;
        String theme = model.getAnimationTheme();
        switch (theme) {
            case "JACK" -> {
                w.spawnParticle(Particle.DUST, loc, 14, 0.22, 0.22, 0.22, 0.02,
                        new Particle.DustOptions(Color.fromRGB(255, 102, 0), 1.0f));
                w.spawnParticle(Particle.FLAME, loc, 5, 0.15, 0.15, 0.15, 0.02);
                w.playSound(loc, entering ? Sound.BLOCK_PUMPKIN_CARVE : Sound.ENTITY_BLAZE_SHOOT, 0.45f, entering ? 1.4f : 0.8f);
            }
            case "GHOSTFACE" -> {
                w.spawnParticle(Particle.LARGE_SMOKE, loc, 12, 0.2, 0.25, 0.2, 0.02);
                w.spawnParticle(Particle.ASH, loc, 10, 0.25, 0.25, 0.25, 0.01);
                w.playSound(loc, entering ? Sound.ENTITY_PHANTOM_AMBIENT : Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, entering ? 0.65f : 0.55f);
            }
            case "MICHAEL_MYERS" -> {
                w.spawnParticle(Particle.DUST, loc, 12, 0.2, 0.22, 0.2, 0.01,
                        new Particle.DustOptions(Color.fromRGB(122, 153, 172), 0.75f));
                w.spawnParticle(Particle.WHITE_ASH, loc, 8, 0.22, 0.22, 0.22, 0.01);
                w.playSound(loc, entering ? Sound.ITEM_TRIDENT_THROW : Sound.BLOCK_ANVIL_LAND, 0.35f, entering ? 0.60f : 0.50f);
            }
            default -> {
                w.spawnParticle(Particle.CRIT, loc, 12, 0.2, 0.2, 0.2, 0.05);
                w.spawnParticle(Particle.CLOUD, loc, 6, 0.15, 0.15, 0.15, 0.02);
                w.playSound(loc, entering ? Sound.ITEM_ARMOR_EQUIP_IRON : Sound.ENTITY_ITEM_PICKUP, 0.55f, entering ? 1.25f : 0.85f);
            }
        }
    }

    public void despawn() {
        valid = false;
        if (armorStand != null) {
            if (armorStand.isValid()) {
                armorStand.remove();
            }
            armorStand = null;
        }
    }

    public Player getPlayer() { return player; }
    public PetModel getModel() { return model; }
    public boolean isValid() { return valid; }
}
