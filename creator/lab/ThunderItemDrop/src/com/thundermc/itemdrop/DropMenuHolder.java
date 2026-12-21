package com.thundermc.itemdrop;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

/**
 * Holder dedicado para aislar cada sesion de cofre de subida por jugador.
 */
public final class DropMenuHolder implements InventoryHolder {

    private final UUID sessionId;
    private final String batchName;
    private final boolean manualBatch;
    private Inventory inventory;
    private boolean processed;

    public DropMenuHolder(String batchName, boolean manualBatch) {
        this.sessionId = UUID.randomUUID();
        this.batchName = batchName;
        this.manualBatch = manualBatch;
        this.processed = false;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public String getBatchName() {
        return batchName;
    }

    public boolean isManualBatch() {
        return manualBatch;
    }

    public boolean isProcessed() {
        return processed;
    }

    public void markProcessed() {
        this.processed = true;
    }
}
