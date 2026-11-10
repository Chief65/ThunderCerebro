package com.thundermc.homes.model;

public class HomeSlotConfig {
    private final int slot;
    private final SlotCategory category;
    private final String rankId;
    private final String rankDisplayName;
    private final String permission;
    private final boolean defaultUnlocked;
    private final int orderIndex;

    public HomeSlotConfig(int slot, SlotCategory category, String rankId, String rankDisplayName,
                          String permission, boolean defaultUnlocked, int orderIndex) {
        this.slot = slot;
        this.category = category;
        this.rankId = rankId;
        this.rankDisplayName = rankDisplayName;
        this.permission = permission;
        this.defaultUnlocked = defaultUnlocked;
        this.orderIndex = orderIndex;
    }

    public int getSlot() {
        return slot;
    }

    public SlotCategory getCategory() {
        return category;
    }

    public String getRankId() {
        return rankId;
    }

    public String getRankDisplayName() {
        return rankDisplayName;
    }

    public String getPermission() {
        return permission;
    }

    public boolean isDefaultUnlocked() {
        return defaultUnlocked;
    }

    public int getOrderIndex() {
        return orderIndex;
    }
}
