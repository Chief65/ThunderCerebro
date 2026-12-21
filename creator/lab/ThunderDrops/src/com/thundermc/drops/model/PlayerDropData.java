package com.thundermc.drops.model;

import java.util.UUID;

public class PlayerDropData {

    private final UUID uuid;
    private volatile int superCount;
    private volatile int raraCount;
    private volatile int epicaCount;
    private volatile int miticaCount;
    private volatile int divinaCount;
    private volatile int jefesCount;

    private volatile int totalOpened;
    private volatile int pityEpic;
    private volatile int pityMythic;

    private volatile int superWon;
    private volatile int raraWon;
    private volatile int epicaWon;
    private volatile int miticaWon;
    private volatile int divinaWon;
    private volatile int bossWon;

    private volatile boolean fastGuiMode;
    private volatile boolean dirty;

    public PlayerDropData(UUID uuid) {
        this.uuid = uuid;
    }

    public UUID getUuid() { return uuid; }

    public int getCount(DropTier tier) {
        if (tier == null) return 0;
        return switch (tier) {
            case SUPER -> superCount;
            case RARA -> raraCount;
            case EPICA -> epicaCount;
            case MITICA -> miticaCount;
            case DIVINA -> divinaCount;
            case JEFES -> jefesCount;
        };
    }

    public int getTotalDrops() {
        return superCount + raraCount + epicaCount + miticaCount + divinaCount + jefesCount;
    }

    public void addDrops(DropTier tier, int amount) {
        if (tier == null || amount <= 0) return;
        switch (tier) {
            case SUPER -> superCount += amount;
            case RARA -> raraCount += amount;
            case EPICA -> epicaCount += amount;
            case MITICA -> miticaCount += amount;
            case DIVINA -> divinaCount += amount;
            case JEFES -> jefesCount += amount;
        }
        dirty = true;
    }

    public boolean consumeDrop(DropTier tier) {
        if (tier == null) return false;
        switch (tier) {
            case SUPER -> {
                if (superCount <= 0) return false;
                superCount--;
            }
            case RARA -> {
                if (raraCount <= 0) return false;
                raraCount--;
            }
            case EPICA -> {
                if (epicaCount <= 0) return false;
                epicaCount--;
            }
            case MITICA -> {
                if (miticaCount <= 0) return false;
                miticaCount--;
            }
            case DIVINA -> {
                if (divinaCount <= 0) return false;
                divinaCount--;
            }
            case JEFES -> {
                if (jefesCount <= 0) return false;
                jefesCount--;
            }
        }
        dirty = true;
        return true;
    }

    public void recordOpening(DropRarity finalRarity) {
        totalOpened++;
        if (finalRarity.isBoss()) {
            bossWon++;
        } else {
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
                default -> {}
            }
        }
        dirty = true;
    }

    public int getStandardCount() { return superCount; }
    public int getSuperCount() { return superCount; }
    public int getRaraCount() { return raraCount; }
    public int getEpicCount() { return epicaCount; }
    public int getMiticaCount() { return miticaCount; }
    public int getDivineCount() { return divinaCount; }
    public int getJefesCount() { return jefesCount; }

    public int getTotalOpened() { return totalOpened; }
    public int getPityEpic() { return pityEpic; }
    public int getPityMythic() { return pityMythic; }
    public int getSuperWon() { return superWon; }
    public int getRaraWon() { return raraWon; }
    public int getEpicaWon() { return epicaWon; }
    public int getMiticaWon() { return miticaWon; }
    public int getDivinaWon() { return divinaWon; }
    public int getBossWon() { return bossWon; }
    public boolean isFastGuiMode() { return fastGuiMode; }
    public boolean isDirty() { return dirty; }

    public void setFastGuiMode(boolean fastGuiMode) {
        this.fastGuiMode = fastGuiMode;
        this.dirty = true;
    }

    public void loadFromDb(int sup, int rar, int ep, int mit, int div, int boss,
                           int opened, int pEpic, int pMythic,
                           int sW, int rW, int eW, int mW, int dW, int bW, boolean fast) {
        this.superCount = Math.max(0, sup);
        this.raraCount = Math.max(0, rar);
        this.epicaCount = Math.max(0, ep);
        this.miticaCount = Math.max(0, mit);
        this.divinaCount = Math.max(0, div);
        this.jefesCount = Math.max(0, boss);
        this.totalOpened = Math.max(0, opened);
        this.pityEpic = Math.max(0, pEpic);
        this.pityMythic = Math.max(0, pMythic);
        this.superWon = Math.max(0, sW);
        this.raraWon = Math.max(0, rW);
        this.epicaWon = Math.max(0, eW);
        this.miticaWon = Math.max(0, mW);
        this.divinaWon = Math.max(0, dW);
        this.bossWon = Math.max(0, bW);
        this.fastGuiMode = fast;
        this.dirty = false;
    }

    public void clearDirty() { this.dirty = false; }
}
