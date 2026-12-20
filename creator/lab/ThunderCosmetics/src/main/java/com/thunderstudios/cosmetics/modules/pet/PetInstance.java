package com.thunderstudios.cosmetics.modules.pet;

import com.thunderstudios.cosmetics.util.HeadUtil;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

public class PetInstance {

    private final Player player;
    private final PetModel model;
    private final double smoothFactor;
    private final double maxFollowDistanceSq;
    private final boolean hideInSpectator;

    private final ItemStack cachedHead;
    private final ItemStack cachedChest;
    private final ItemStack cachedMainHand;

    private ArmorStand armorStand;
    private ItemDisplay handDisplay;
    private World lastWorld;
    private double lastPlayerX;
    private double lastPlayerY;
    private double lastPlayerZ;
    private float lastPlayerYaw;
    private boolean hasLastPos = false;

    private final Location tempTargetLoc;
    private final Location tempMoveLoc;
    private final Location tempHandLoc;
    private final Location tempParticleLoc;

    private long tickCount = 0;
    private boolean valid = true;
    private boolean hidden = false;

    public PetInstance(Player player, PetModel model, double smoothFactor, double maxFollowDistance, boolean hideInSpectator) {
        this.player = player;
        this.model = model;
        this.smoothFactor = Math.max(0.05, Math.min(1.0, smoothFactor));
        this.maxFollowDistanceSq = maxFollowDistance * maxFollowDistance;
        this.hideInSpectator = hideInSpectator;

        this.cachedHead = HeadUtil.createCustomHead(model.getHeadTexture(), player);
        this.cachedChest = buildChestplate(model);
        if (model.isHalfBody()) {
            if (model.getMainHandTexture() != null && !model.getMainHandTexture().isBlank()) {
                this.cachedMainHand = HeadUtil.createCustomHead(model.getMainHandTexture(), player);
            } else if (model.getMainHandMaterial() != null) {
                this.cachedMainHand = new ItemStack(model.getMainHandMaterial());
            } else {
                this.cachedMainHand = null;
            }
        } else {
            this.cachedMainHand = null;
        }

        Location pLoc = player.getLocation();
        this.tempTargetLoc = pLoc.clone();
        this.tempMoveLoc = pLoc.clone();
        this.tempHandLoc = pLoc.clone();
        this.tempParticleLoc = pLoc.clone();

        spawn();
    }

    private static ItemStack buildChestplate(PetModel model) {
        if (!model.isHalfBody() || model.getChestplateMaterial() == null) {
            return null;
        }
        ItemStack chest = new ItemStack(model.getChestplateMaterial());
        if (model.getChestplateColor() != null && chest.getItemMeta() instanceof LeatherArmorMeta leatherMeta) {
            leatherMeta.setColor(model.getChestplateColor());
            chest.setItemMeta(leatherMeta);
        }
        if (model.getTrimPattern() != null && model.getTrimMaterial() != null
                && chest.getItemMeta() instanceof ArmorMeta armorMeta) {
            armorMeta.setTrim(new ArmorTrim(model.getTrimMaterial(), model.getTrimPattern()));
            chest.setItemMeta(armorMeta);
        }
        return chest;
    }

    private void spawn() {
        Location pLoc = player.getLocation();
        calculateTargetLocation(pLoc, 0.0, tempTargetLoc);
        World world = pLoc.getWorld();
        if (world == null) return;

        armorStand = world.spawn(tempTargetLoc, ArmorStand.class, entity -> {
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
            entity.setArms(model.isHalfBody());
            applyEquipment(entity);
        });
        if (useScaledHandDisplay()) {
            spawnHandDisplay(tempTargetLoc);
        }
        hidden = false;
    }

    private boolean useScaledHandDisplay() {
        return model.isHalfBody() && cachedMainHand != null && model.getMainHandScale() > 0.0;
    }

    private void spawnHandDisplay(Location asLoc) {
        if (asLoc.getWorld() == null) return;
        calculateHandLocation(asLoc, tempHandLoc);
        float s = (float) model.getMainHandScale();
        handDisplay = asLoc.getWorld().spawn(tempHandLoc, ItemDisplay.class, display -> {
            display.setItemStack(cachedMainHand);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setTeleportDuration(2);
            display.setViewRange(1.0f);
            display.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(0f, 0f, 0f, 1f),
                    new Vector3f(s, s, s),
                    new AxisAngle4f(0f, 0f, 0f, 1f)
            ));
        });
    }

    private void calculateHandLocation(Location asLoc, Location out) {
        double yawRad = Math.toRadians(asLoc.getYaw());
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        double rightX = -cos * 0.21;
        double rightZ = -sin * 0.21;
        double fwdX = -sin * 0.16;
        double fwdZ = cos * 0.16;
        out.setWorld(asLoc.getWorld());
        out.setX(asLoc.getX() + rightX + fwdX);
        out.setY(asLoc.getY() + 0.48);
        out.setZ(asLoc.getZ() + rightZ + fwdZ);
        out.setYaw(asLoc.getYaw());
        out.setPitch(0f);
    }

    private void syncHandDisplay(Location asLoc) {
        if (!useScaledHandDisplay()) return;
        if (handDisplay == null || !handDisplay.isValid() || handDisplay.isDead()
                || !handDisplay.getWorld().equals(asLoc.getWorld())) {
            if (handDisplay != null && handDisplay.isValid()) {
                handDisplay.remove();
            }
            spawnHandDisplay(asLoc);
            return;
        }
        calculateHandLocation(asLoc, tempHandLoc);
        handDisplay.teleport(tempHandLoc);
    }

    private void applyEquipment(ArmorStand entity) {
        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return;
        eq.setHelmet(cachedHead);
        if (model.isHalfBody()) {
            if (cachedChest != null) {
                eq.setChestplate(cachedChest);
            }
            if (cachedMainHand != null && !useScaledHandDisplay()) {
                eq.setItemInMainHand(cachedMainHand);
            }
        }
    }

    private void setHiddenState(boolean hide) {
        if (hidden == hide || armorStand == null) return;
        hidden = hide;
        EntityEquipment eq = armorStand.getEquipment();
        if (eq == null) return;
        if (hide) {
            eq.clear();
            if (handDisplay != null) {
                if (handDisplay.isValid()) handDisplay.remove();
                handDisplay = null;
            }
        } else {
            applyEquipment(armorStand);
            if (useScaledHandDisplay() && handDisplay == null) {
                spawnHandDisplay(armorStand.getLocation());
            }
        }
    }

    private void despawnEntities() {
        if (handDisplay != null) {
            if (handDisplay.isValid()) {
                handDisplay.remove();
            }
            handDisplay = null;
        }
        if (armorStand != null) {
            if (armorStand.isValid()) {
                armorStand.remove();
            }
            armorStand = null;
        }
    }

    private boolean isVanished() {
        for (org.bukkit.metadata.MetadataValue meta : player.getMetadata("vanished")) {
            if (meta.asBoolean()) return true;
        }
        return false;
    }

    public void tick() {
        if (!valid) return;

        if (!player.isOnline()) {
            despawn();
            return;
        }

        // Si el jugador esta muerto esperando respawn, ocultamos la mascota sin destruir el PetInstance
        if (player.isDead() || !player.isValid()) {
            setHiddenState(true);
            return;
        }

        if (armorStand == null || !armorStand.isValid() || armorStand.isDead()) {
            despawnEntities();
            spawn();
            if (armorStand == null) return;
        }

        tickCount++;

        if ((hideInSpectator && player.getGameMode() == GameMode.SPECTATOR) || player.isInvisible() || isVanished()) {
            setHiddenState(true);
            return;
        } else if (hidden) {
            setHiddenState(false);
        }

        Location playerLoc = player.getLocation();
        Location currentLoc = armorStand.getLocation();
        World playerWorld = playerLoc.getWorld();

        if (playerWorld == null || !playerWorld.equals(currentLoc.getWorld())) {
            despawnEntities();
            spawn();
            updateLastPos(playerLoc);
            return;
        }

        boolean playerMoved = !hasLastPos
                || !playerWorld.equals(lastWorld)
                || distanceSq(lastPlayerX, lastPlayerY, lastPlayerZ, playerLoc) > 0.0004
                || Math.abs(lastPlayerYaw - playerLoc.getYaw()) > 1.0f;

        double bobOffset = model.isBobbingEnabled()
                ? Math.sin(tickCount * model.getBobbingSpeed()) * model.getBobbingAmplitude()
                : 0.0;

        calculateTargetLocation(playerLoc, bobOffset, tempTargetLoc);
        double distSq = currentLoc.distanceSquared(tempTargetLoc);

        if (!playerMoved && distSq < 0.002 && Math.abs(currentLoc.getYaw() - playerLoc.getYaw()) < 1.5f) {
            if (model.isBobbingEnabled() && (tickCount & 1L) == 0L) {
                double ny = currentLoc.getY() + (tempTargetLoc.getY() - currentLoc.getY()) * smoothFactor;
                tempMoveLoc.setWorld(playerWorld);
                tempMoveLoc.setX(currentLoc.getX());
                tempMoveLoc.setY(ny);
                tempMoveLoc.setZ(currentLoc.getZ());
                tempMoveLoc.setYaw(currentLoc.getYaw());
                tempMoveLoc.setPitch(0f);
                armorStand.teleport(tempMoveLoc);
                syncHandDisplay(tempMoveLoc);
            }
        } else if (distSq > maxFollowDistanceSq) {
            armorStand.teleport(tempTargetLoc);
            syncHandDisplay(tempTargetLoc);
        } else {
            double nx = currentLoc.getX() + (tempTargetLoc.getX() - currentLoc.getX()) * smoothFactor;
            double ny = currentLoc.getY() + (tempTargetLoc.getY() - currentLoc.getY()) * smoothFactor;
            double nz = currentLoc.getZ() + (tempTargetLoc.getZ() - currentLoc.getZ()) * smoothFactor;

            float curYaw = currentLoc.getYaw();
            float targetYaw = playerLoc.getYaw();
            float diff = (targetYaw - curYaw + 540f) % 360f - 180f;
            float newYaw = curYaw + diff * (float) Math.min(1.0, smoothFactor * 1.5);

            tempMoveLoc.setWorld(playerWorld);
            tempMoveLoc.setX(nx);
            tempMoveLoc.setY(ny);
            tempMoveLoc.setZ(nz);
            tempMoveLoc.setYaw(newYaw);
            tempMoveLoc.setPitch(0f);
            armorStand.teleport(tempMoveLoc);
            syncHandDisplay(tempMoveLoc);
        }

        updateLastPos(playerLoc);

        if (model.isParticlesEnabled() && model.getParticle() != null) {
            if (tickCount % Math.max(1, model.getParticleInterval()) == 0) {
                Location asLoc = armorStand.getLocation();
                tempParticleLoc.setWorld(playerWorld);
                tempParticleLoc.setX(asLoc.getX());
                tempParticleLoc.setY(asLoc.getY() + (model.isHalfBody() ? 0.6 : 0.75));
                tempParticleLoc.setZ(asLoc.getZ());
                playerWorld.spawnParticle(
                        model.getParticle(),
                        tempParticleLoc,
                        model.getParticleCount(),
                        0.1, 0.08, 0.1,
                        0.01
                );
            }
        }
    }

    private void updateLastPos(Location pLoc) {
        this.lastWorld = pLoc.getWorld();
        this.lastPlayerX = pLoc.getX();
        this.lastPlayerY = pLoc.getY();
        this.lastPlayerZ = pLoc.getZ();
        this.lastPlayerYaw = pLoc.getYaw();
        this.hasLastPos = true;
    }

    private static double distanceSq(double x1, double y1, double z1, Location loc) {
        double dx = x1 - loc.getX();
        double dy = y1 - loc.getY();
        double dz = z1 - loc.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private void calculateTargetLocation(Location pLoc, double bobOffset, Location out) {
        double yawRad = Math.toRadians(pLoc.getYaw());
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        double rightX = cos * model.getOffsetRight();
        double rightZ = sin * model.getOffsetRight();
        double behindX = sin * model.getOffsetBehind();
        double behindZ = -cos * model.getOffsetBehind();

        out.setWorld(pLoc.getWorld());
        out.setX(pLoc.getX() + rightX + behindX);
        out.setY(pLoc.getY() + model.getOffsetHeight() + bobOffset);
        out.setZ(pLoc.getZ() + rightZ + behindZ);
        out.setYaw(pLoc.getYaw());
        out.setPitch(0f);
    }

    public void despawn() {
        valid = false;
        if (armorStand != null) {
            if (armorStand.isValid()) {
                armorStand.remove();
            }
            armorStand = null;
        }
        if (handDisplay != null) {
            if (handDisplay.isValid()) {
                handDisplay.remove();
            }
            handDisplay = null;
        }
    }

    public Player getPlayer() { return player; }
    public PetModel getModel() { return model; }
    public boolean isValid() { return valid; }
}
