package com.thunderstudios.cosmetics.model;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public class PlayerCosmetics {

    private final UUID uuid;
    private volatile String activeTag;
    private volatile String activeNickColor;
    private volatile String activeChatColor;
    private volatile String activeChatShadow;
    private final Set<String> activeChatFormats = Collections.synchronizedSet(new LinkedHashSet<>());
    private volatile String activeGlowColor;
    private volatile String activeAuraId;
    private volatile String activePetId;
    private volatile String activeTrailId;
    private volatile String activeJoinMessageId;
    private volatile boolean dirty;

    public record Snapshot(
            UUID uuid,
            String activeTag,
            String activeNickColor,
            String activeChatColor,
            String activeChatShadow,
            String serializedChatFormats,
            String activeGlowColor,
            String activeAuraId,
            String activePetId,
            String activeTrailId,
            String activeJoinMessageId
    ) {}

    public Snapshot captureSnapshotAndResetDirty() {
        this.dirty = false;
        return new Snapshot(
                uuid,
                activeTag,
                activeNickColor,
                activeChatColor,
                activeChatShadow,
                getSerializedChatFormats(),
                activeGlowColor,
                activeAuraId,
                activePetId,
                activeTrailId,
                activeJoinMessageId
        );
    }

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

    public String getActiveNickColor() {
        return activeNickColor;
    }

    public void setActiveNickColor(String activeNickColor) {
        this.activeNickColor = activeNickColor;
        this.dirty = true;
    }

    public String getActiveChatColor() {
        return activeChatColor;
    }

    public void setActiveChatColor(String activeChatColor) {
        this.activeChatColor = activeChatColor;
        this.dirty = true;
    }

    public String getActiveChatShadow() {
        return activeChatShadow;
    }

    public void setActiveChatShadow(String activeChatShadow) {
        this.activeChatShadow = activeChatShadow;
        this.dirty = true;
    }

    public Set<String> getActiveChatFormats() {
        synchronized (activeChatFormats) {
            return Set.copyOf(activeChatFormats);
        }
    }

    public void setActiveChatFormats(Set<String> formats) {
        synchronized (activeChatFormats) {
            this.activeChatFormats.clear();
            if (formats != null) {
                for (String f : formats) {
                    if (f != null && !f.isBlank()) {
                        this.activeChatFormats.add(f.trim().toUpperCase());
                    }
                }
            }
        }
        this.dirty = true;
    }

    public boolean toggleChatFormat(String format) {
        String norm = format.trim().toUpperCase();
        boolean added;
        synchronized (activeChatFormats) {
            if (activeChatFormats.contains(norm)) {
                activeChatFormats.remove(norm);
                added = false;
            } else {
                activeChatFormats.add(norm);
                added = true;
            }
        }
        this.dirty = true;
        return added;
    }

    public void clearChatFormats() {
        synchronized (activeChatFormats) {
            if (!activeChatFormats.isEmpty()) {
                activeChatFormats.clear();
                this.dirty = true;
            }
        }
    }

    public String getSerializedChatFormats() {
        synchronized (activeChatFormats) {
            return String.join(",", activeChatFormats);
        }
    }

    public void loadSerializedChatFormats(String raw) {
        synchronized (activeChatFormats) {
            this.activeChatFormats.clear();
            if (raw != null && !raw.isBlank()) {
                for (String part : raw.split(",")) {
                    if (!part.isBlank()) {
                        this.activeChatFormats.add(part.trim().toUpperCase());
                    }
                }
            }
        }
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

    public String getActiveTrailId() {
        return activeTrailId;
    }

    public void setActiveTrailId(String activeTrailId) {
        this.activeTrailId = activeTrailId;
        this.dirty = true;
    }

    public String getActiveAuraId() {
        return activeAuraId;
    }

    public void setActiveAuraId(String activeAuraId) {
        this.activeAuraId = activeAuraId;
        this.dirty = true;
    }

    public String getActiveJoinMessageId() {
        return activeJoinMessageId;
    }

    public void setActiveJoinMessageId(String activeJoinMessageId) {
        this.activeJoinMessageId = activeJoinMessageId;
        this.dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void setDirty(boolean dirty) {
        this.dirty = dirty;
    }
}
