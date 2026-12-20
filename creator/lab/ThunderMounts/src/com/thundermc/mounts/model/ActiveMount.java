package com.thundermc.mounts.model;

import com.thundermc.mounts.util.MountAnimationPlayer;
import org.bukkit.Location;
import org.bukkit.entity.AbstractHorse;

import java.util.UUID;

public class ActiveMount {

    private final UUID playerUuid;
    private final AbstractHorse entity;
    private final MountSkin skin;
    private int level;
    private double lastX;
    private double lastZ;

    public ActiveMount(UUID playerUuid, AbstractHorse entity, MountSkin skin, int level) {
        this.playerUuid = playerUuid;
        this.entity = entity;
        this.skin = skin;
        this.level = level;
        Location loc = entity.getLocation();
        this.lastX = loc.getX();
        this.lastZ = loc.getZ();
    }

    public UUID getPlayerUuid() { return playerUuid; }
    public AbstractHorse getEntity() { return entity; }
    public MountSkin getSkin() { return skin; }
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; }

    public boolean consumeMovedCheck() {
        if (entity == null || !entity.isValid()) return false;
        Location loc = entity.getLocation();
        double dx = loc.getX() - lastX;
        double dz = loc.getZ() - lastZ;
        lastX = loc.getX();
        lastZ = loc.getZ();
        return (dx * dx + dz * dz) > 0.025;
    }

    public void despawn() {
        if (entity != null && entity.isValid()) {
            Location loc = entity.getLocation();
            entity.remove();
            MountAnimationPlayer.playExit(loc, skin, null);
        }
    }
}
