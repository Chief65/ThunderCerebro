package com.thunderstudios.cosmetics.model;

import java.util.UUID;

public class PlayerCosmetics {

    private final UUID uuid;
    private String activeTag;
    private String activeChatColor;
    private String activeGlowColor;
    private String activePetId;
    private boolean dirty;

    public PlayerCosmetics(UUID uuid) {
        this.uuid = uuid;
        this.dirty = false;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getActiveTag() {
        return activeTag;
    }

    public void setActiveTag(String activeTag) {
        this.activeTag = activeTag;
        this.dirty = true;
    }

    public String getActiveChatColor() {
        return activeChatColor;
    }

    public void setActiveChatColor(String activeChatColor) {
        this.activeChatColor = activeChatColor;
        this.dirty = true;
    }

    public String getActiveGlowColor() {
        return activeGlowColor;
    }

    public void setActiveGlowColor(String activeGlowColor) {
        this.activeGlowColor = activeGlowColor;
        this.dirty = true;
    }

    public String getActivePetId() {
        return activePetId;
    }

    public void setActivePetId(String activePetId) {
        this.activePetId = activePetId;
        this.dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void setDirty(boolean dirty) {
        this.dirty = dirty;
    }
}
