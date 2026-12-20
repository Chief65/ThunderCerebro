package com.thundermc.drops.model;

import java.util.UUID;

public class PlayerDropData {

    private final UUID uuid;
    private volatile int standardCount;
    private volatile int epicCount;
    private volatile int divineCount;

    private volatile int totalOpened;
    private volatile int pityEpic;
    private volatile int pityMythic;

    private volatile int superWon;
    private volatile int raraWon;
    private volatile int epicaWon;
    private volatile int miticaWon;
    private volatile int divinaWon;

    private volatile boolean fastGuiMode;
    private volatile boolean dirty;

    public PlayerDropData(UUID uuid) {
        this.uuid = uuid;
    }

    public UUID getUuid() { return uuid; }

    public int getCount(DropTier tier) {
        return switch (tier) {
            case STANDARD -> standardCount;
            case EPIC_PLUS -> epicCount;
            case DIVINE -> divineCount;
        };
    }

    public int getTotalDrops() {
        return standardCount + epicCount + divineCount;
    }

    public void addDrops(DropTier tier, int amount) {
        if (amount <= 0) return;
        switch (tier) {
            case STANDARD -> standardCount += amount;
            case EPIC_PLUS -> epicCount += amount;
            case DIVINE -> divineCount += amount;
        }
        dirty = true;
    }

    public boolean consumeDrop(DropTier tier) {
        switch (tier) {
            case STANDARD -> {
                if (standardCount <= 0) return false;
                standardCount--;
            }
            case EPIC_PLUS -> {
                if (epicCount <= 0) return false;
                epicCount--;
            }
            case DIVINE -> {
                if (divineCount <= 0) return false;
                divineCount--;
            }
        }
        dirty = true;
        return true;
    }

    public void recordOpening(DropRarity finalRarity) {
        totalOpened++;
        if (finalRarity.getIndex() >= DropRarity.EPICA.getIndex()) {
            pityEpic = 0;
        } else {
            pityEpic++;
        }
        if (finalRarity.getIndex() >= DropRarity.MITICA.getIndex()) {
            pityMythic = 0;
        } else {
            pityMythic++;
        }
        switch (finalRarity) {
            case SUPER -> superWon++;
            case RARA -> raraWon++;
            case EPICA -> epicaWon++;
            case MITICA -> miticaWon++;
            case DIVINA -> divinaWon++;
        }
        dirty = true;
    }

    public int getStandardCount() { return standardCount; }
    public int getEpicCount() { return epicCount; }
    public int getDivineCount() { return divineCount; }
    public int getTotalOpened() { return totalOpened; }
    public int getPityEpic() { return pityEpic; }
    public int getPityMythic() { return pityMythic; }
    public int getSuperWon() { return superWon; }
    public int getRaraWon() { return raraWon; }
    public int getEpicaWon() { return epicaWon; }
    public int getMiticaWon() { return miticaWon; }
    public int getDivinaWon() { return divinaWon; }
    public boolean isFastGuiMode() { return fastGuiMode; }
    public boolean isDirty() { return dirty; }

    public void setFastGuiMode(boolean fastGuiMode) {
        this.fastGuiMode = fastGuiMode;
        this.dirty = true;
    }

    public void loadFromDb(int std, int ep, int div, int opened, int pEpic, int pMythic,
                           int sW, int rW, int eW, int mW, int dW, boolean fast) {
        this.standardCount = Math.max(0, std);
        this.epicCount = Math.max(0, ep);
        this.divineCount = Math.max(0, div);
        this.totalOpened = Math.max(0, opened);
        this.pityEpic = Math.max(0, pEpic);
        this.pityMythic = Math.max(0, pMythic);
        this.superWon = Math.max(0, sW);
        this.raraWon = Math.max(0, rW);
        this.epicaWon = Math.max(0, eW);
        this.miticaWon = Math.max(0, mW);
        this.divinaWon = Math.max(0, dW);
        this.fastGuiMode = fast;
        this.dirty = false;
    }

    public void clearDirty() { this.dirty = false; }
}
