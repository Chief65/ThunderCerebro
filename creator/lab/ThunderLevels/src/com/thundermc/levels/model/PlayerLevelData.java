package com.thundermc.levels.model;

import java.util.UUID;

public class PlayerLevelData {

    private final UUID uuid;
    private volatile int level;
    private volatile long xp;
    private volatile boolean dirty;

    public PlayerLevelData(UUID uuid, int level, long xp) {
        this.uuid = uuid;
        this.level = Math.max(1, level);
        this.xp = Math.max(0L, xp);
        this.dirty = false;
    }

    public UUID getUuid() { return uuid; }
    public int getLevel() { return level; }
    public long getXp() { return xp; }
    public boolean isDirty() { return dirty; }
    public void clearDirty() { this.dirty = false; }

    public void setLevel(int level) {
        this.level = Math.max(1, level);
        this.dirty = true;
    }

    public void setXp(long xp) {
        this.xp = Math.max(0L, xp);
        this.dirty = true;
    }

    public void addXp(long amount) {
        if (amount > 0) {
            this.xp += amount;
            this.dirty = true;
        }
    }
}
