package com.thunderstudios.camps.model;

import org.bukkit.Location;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CampModels {

    private CampModels() {}

    public enum CampState {
        IDLE("Inactivo"),
        WAITING_PLAYER("Esperando jugador"),
        WAVE_1("Horda 1/3"),
        WAVE_2("Horda 2/3"),
        WAVE_3("Horda 3/3 (Mini Jefe)"),
        TRANSITION("Preparando siguiente horda"),
        UNLOCKED("Cofre desbloqueado");

        private final String label;

        CampState(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public boolean isActive() {
            return this != IDLE;
        }

        public boolean isWaveCombat() {
            return this == WAVE_1 || this == WAVE_2 || this == WAVE_3;
        }
    }

    public static class MobSpec {
        public final String rawType;
        public final boolean isMythic;
        public final EntityType vanillaType;
        public final int amount;
        public final String customName;
        public final double health;
        public final int speedAmplifier;
        public final int damageAmplifier;
        public final int resistanceAmplifier;
        public final boolean glowing;
        public final boolean isMiniboss;

        public MobSpec(String rawType, boolean isMythic, EntityType vanillaType, int amount,
                       String customName, double health, int speedAmplifier,
                       int damageAmplifier, int resistanceAmplifier,
                       boolean glowing, boolean isMiniboss) {
            this.rawType = rawType;
            this.isMythic = isMythic;
            this.vanillaType = vanillaType;
            this.amount = Math.max(1, amount);
            this.customName = customName;
            this.health = health;
            this.speedAmplifier = speedAmplifier;
            this.damageAmplifier = damageAmplifier;
            this.resistanceAmplifier = resistanceAmplifier;
            this.glowing = glowing;
            this.isMiniboss = isMiniboss;
        }
    }

    public static class RewardEntry {
        public final ItemStack item;
        public final int minAmount;
        public final int maxAmount;
        public final double chance;
        public final String itemEditId;
        public final String command;
        public final double weightedDecay;

        public RewardEntry(ItemStack item, int minAmount, int maxAmount, double chance) {
            this(item, minAmount, maxAmount, chance, null, null, 1.0);
        }

        public RewardEntry(ItemStack item, int minAmount, int maxAmount, double chance, String itemEditId, String command) {
            this(item, minAmount, maxAmount, chance, itemEditId, command, 1.0);
        }

        public RewardEntry(ItemStack item, int minAmount, int maxAmount, double chance, String itemEditId, String command, double weightedDecay) {
            this.item = item.clone();
            this.minAmount = Math.max(1, minAmount);
            this.maxAmount = Math.max(this.minAmount, maxAmount);
            this.chance = Math.max(0.0, Math.min(1.0, chance));
            this.itemEditId = itemEditId;
            this.command = command;
            this.weightedDecay = (Double.isFinite(weightedDecay) && weightedDecay > 0.0 && weightedDecay <= 1.0) ? weightedDecay : 1.0;
        }
    }

    public static class RewardSlot {
        public final RewardEntry entry;
        public final ItemStack displayItem;
        public final int amount;

        public RewardSlot(RewardEntry entry, ItemStack displayItem, int amount) {
            this.entry = entry;
            this.displayItem = displayItem;
            this.amount = amount;
        }
    }

    public static class CampRewardHolder implements InventoryHolder {
        public final String campId;
        private Inventory inventory;

        public CampRewardHolder(String campId) {
            this.campId = campId;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static class CampData {
        public final String id;
        public String displayName;
        public Location spawnLocation;
        public Location chestLocation;
        // -1 = usar el intervalo global de config.yml
        public int intervalMinutes = -1;

        public final List<RewardEntry> customRewards = new ArrayList<>();
        public final List<String> customCommands = new ArrayList<>();

        // Runtime state
        public CampState state = CampState.IDLE;
        public long gridAnchorMillis = 0L;
        public long idleStartMillis = 0L;
        public long nextSpawnMillis = 0L;
        public final Set<UUID> activeEntities = new HashSet<>();
        public UUID minibossUuid = null;
        public int totalWaveMobs = 0;
        public int nextWaveAfterTransition = 1;
        public long transitionStartMillis = 0L;
        public long transitionEndMillis = 0L;
        public UUID hologramUuid = null;
        public BossBar bossBar = null;
        public long activatedAtMillis = 0L;
        public long unlockedAtMillis = 0L;
        public long emptyAtMillis = 0L;
        public boolean lootGenerated = false;
        public boolean commandsExecuted = false;
        public final Set<UUID> openedByPlayers = new HashSet<>();
        public long lastLeashCheckMillis = 0L;
        public Inventory rewardInventory = null;
        public final Map<Integer, RewardSlot> rewardSlots = new HashMap<>();

        public CampData(String id) {
            this.id = id;
            this.displayName = id;
        }

        public boolean isReady() {
            return spawnLocation != null && spawnLocation.getWorld() != null
                    && chestLocation != null && chestLocation.getWorld() != null;
        }

        public void resetRuntime() {
            this.state = CampState.IDLE;
            this.activeEntities.clear();
            this.minibossUuid = null;
            this.totalWaveMobs = 0;
            this.nextWaveAfterTransition = 1;
            this.transitionStartMillis = 0L;
            this.transitionEndMillis = 0L;
            this.hologramUuid = null;
            this.bossBar = null;
            this.activatedAtMillis = 0L;
            this.unlockedAtMillis = 0L;
            this.emptyAtMillis = 0L;
            this.lootGenerated = false;
            this.commandsExecuted = false;
            this.openedByPlayers.clear();
            this.lastLeashCheckMillis = 0L;
            if (this.rewardInventory != null) {
                this.rewardInventory.clear();
                this.rewardInventory = null;
            }
            this.rewardSlots.clear();
        }
    }
}
