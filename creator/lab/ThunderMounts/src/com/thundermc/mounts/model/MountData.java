package com.thundermc.mounts.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class MountData {

    private int level;
    private int remainingStaminaSeconds;
    private long cooldownEndTimestamp;
    private MountSkin selectedSkin;
    private final Set<String> unlockedSkins;

    public MountData(int level, int remainingStaminaSeconds, long cooldownEndTimestamp, MountSkin selectedSkin, Set<String> unlockedSkins) {
        this.level = MountTier.clampLevel(level);
        this.remainingStaminaSeconds = Math.max(0, remainingStaminaSeconds);
        this.cooldownEndTimestamp = Math.max(0L, cooldownEndTimestamp);
        this.unlockedSkins = new HashSet<>();
        if (unlockedSkins != null) {
            for (String s : unlockedSkins) {
                if (s != null && !s.isBlank()) this.unlockedSkins.add(s.toLowerCase());
            }
        }
        // La skin base siempre esta desbloqueada
        this.unlockedSkins.add(MountSkin.WHITE_PURE.getId());
        this.selectedSkin = (selectedSkin != null && hasUnlockedSkin(selectedSkin)) ? selectedSkin : MountSkin.WHITE_PURE;
    }

    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = MountTier.clampLevel(level); }
    public MountTier getTier() { return MountTier.forLevel(level); }

    public MountSkin getSelectedSkin() { return selectedSkin; }
    public void setSelectedSkin(MountSkin skin) {
        if (skin != null) this.selectedSkin = skin;
    }

    public boolean hasUnlockedSkin(MountSkin skin) {
        if (skin == null) return false;
        if (skin.getZafiroPrice() <= 0) return true;
        return unlockedSkins.contains(skin.getId());
    }

    public void unlockSkin(MountSkin skin) {
        if (skin != null) unlockedSkins.add(skin.getId());
    }

    public Set<String> getUnlockedSkins() {
        return Collections.unmodifiableSet(unlockedSkins);
    }

    public int getRemainingStaminaSeconds(int maxStamina) {
        checkCooldownExpired(maxStamina);
        return remainingStaminaSeconds;
    }

    public void setRemainingStaminaSeconds(int sec) {
        this.remainingStaminaSeconds = Math.max(0, sec);
    }

    public long getCooldownEndTimestamp() { return cooldownEndTimestamp; }

    public boolean isInCooldown(int maxStamina) {
        checkCooldownExpired(maxStamina);
        return System.currentTimeMillis() < cooldownEndTimestamp;
    }

    public long getRemainingCooldownSeconds(int maxStamina) {
        if (!isInCooldown(maxStamina)) return 0;
        return Math.max(0, (cooldownEndTimestamp - System.currentTimeMillis()) / 1000L);
    }

    public void startCooldown(int seconds) {
        this.remainingStaminaSeconds = 0;
        this.cooldownEndTimestamp = System.currentTimeMillis() + (seconds * 1000L);
    }

    public void checkCooldownExpired(int maxStamina) {
        if (cooldownEndTimestamp > 0 && System.currentTimeMillis() >= cooldownEndTimestamp) {
            this.cooldownEndTimestamp = 0;
            this.remainingStaminaSeconds = Math.max(60, maxStamina);
        }
    }

    public void consumeStamina(int seconds, int cooldownDuration) {
        this.remainingStaminaSeconds = Math.max(0, this.remainingStaminaSeconds - seconds);
        if (this.remainingStaminaSeconds <= 0) {
            startCooldown(cooldownDuration);
        }
    }

    public void resetStamina(int maxStamina) {
        this.remainingStaminaSeconds = Math.max(60, maxStamina);
        this.cooldownEndTimestamp = 0;
    }
}
