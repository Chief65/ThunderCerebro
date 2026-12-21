package com.thunderstudios.probe.bot.nms;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Runtime handle representing a live synthetic player inside the server.
 */
public final class SyntheticBot {

    private final UUID uuid;
    private final String name;
    private final Player bukkitPlayer;
    private final Object nmsHandle;
    private final FakeConnection connection;
    private final Location anchor;

    private double headingRad;
    private int actionCooldownTicks;
    private boolean sprinting;

    public SyntheticBot(UUID uuid, String name, Player bukkitPlayer, Object nmsHandle,
                        FakeConnection connection, Location anchor, double initialHeadingRad) {
        this.uuid = uuid;
        this.name = name;
        this.bukkitPlayer = bukkitPlayer;
        this.nmsHandle = nmsHandle;
        this.connection = connection;
        this.anchor = anchor.clone();
        this.headingRad = initialHeadingRad;
        this.actionCooldownTicks = 0;
        this.sprinting = false;
    }

    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public Player getBukkitPlayer() { return bukkitPlayer; }
    public Object getNmsHandle() { return nmsHandle; }
    public FakeConnection getConnection() { return connection; }
    public Location getAnchor() { return anchor; }

    public double getHeadingRad() { return headingRad; }
    public void setHeadingRad(double headingRad) { this.headingRad = headingRad; }

    public int getActionCooldownTicks() { return actionCooldownTicks; }
    public void setActionCooldownTicks(int ticks) { this.actionCooldownTicks = ticks; }
    public void decrementCooldown() { if (actionCooldownTicks > 0) actionCooldownTicks--; }

    public boolean isSprinting() { return sprinting; }
    public void setSprinting(boolean sprinting) { this.sprinting = sprinting; }
}
