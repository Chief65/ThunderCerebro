package com.thundermc.jobs;

import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class JobListener implements Listener {

    private final ThunderJobsPlugin plugin;
    private final JobManager jobManager;
    private final NamespacedKey spawnerMobKey;
    private final NamespacedKey brewerOwnerKey;

    // Mob UUID -> (Player UUID -> Damage dealt)
    private final Map<UUID, Map<UUID, Double>> mobDamageTracker = new HashMap<>();

    public JobListener(ThunderJobsPlugin plugin, JobManager jobManager) {
        this.plugin = plugin;
        this.jobManager = jobManager;
        this.spawnerMobKey = new NamespacedKey(plugin, "spawner_mob");
        this.brewerOwnerKey = new NamespacedKey(plugin, "brewer_owner");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        jobManager.updateBossBar(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        jobManager.removeBossBar(event.getPlayer());
    }

    // =========================================================================
    // ANTI-EXPLOIT: BLOQUES COLOCADOS POR JUGADORES
    // =========================================================================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!jobManager.isIgnorePlayerPlacedBlocks()) return;
        Block block = event.getBlockPlaced();
        if (!jobManager.getMinerBlocks().containsKey(block.getType())) return;

        Chunk chunk = block.getChunk();
        NamespacedKey key = blockKey(block);
        chunk.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
    }

    private boolean consumePlacedFlag(Block block) {
        if (!jobManager.isIgnorePlayerPlacedBlocks()) return false;
        PersistentDataContainer pdc = block.getChunk().getPersistentDataContainer();
        NamespacedKey key = blockKey(block);
        if (pdc.has(key, PersistentDataType.BYTE)) {
            pdc.remove(key);
            return true;
        }
        return false;
    }

    private NamespacedKey blockKey(Block block) {
        int lx = block.getX() & 15;
        int lz = block.getZ() & 15;
        return new NamespacedKey(plugin, "pb_" + lx + "_" + block.getY() + "_" + lz);
    }

    // =========================================================================
    // MINERO + ARTESANO (CULTIVOS MADUROS)
    // =========================================================================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (jobManager.isIgnoreCreative() && player.getGameMode() == GameMode.CREATIVE) return;

        Block block = event.getBlock();
        Material type = block.getType();

        boolean wasPlayerPlaced = consumePlacedFlag(block);

        PlayerJobData data = jobManager.getData(player.getUniqueId());
        JobType active = data.getActiveJob();
        if (active == null) return;

        if (active == JobType.MINERO) {
            if (wasPlayerPlaced) return;
            Double pay = jobManager.getMinerBlocks().get(type);
            if (pay == null) return;

            if (jobManager.isIgnoreSilkTouch()) {
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.containsEnchantment(Enchantment.SILK_TOUCH)) return;
            }
            jobManager.pay(player, JobType.MINERO, pay, block.getLocation().add(0.5, 0.5, 0.5));
        } else if (active == JobType.ARTESANO) {
            Double cropPay = jobManager.getArtisanCrops().get(type);
            if (cropPay == null) return;

            if (block.getBlockData() instanceof Ageable ageable) {
                if (ageable.getAge() < ageable.getMaximumAge()) return;
            }
            jobManager.pay(player, JobType.ARTESANO, cropPay, block.getLocation().add(0.5, 0.5, 0.5));
        }
    }

    // =========================================================================
    // CAZADOR: ANTI-SPAWNER + DAÑO MÍNIMO + PAGO
    // =========================================================================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (!jobManager.isIgnoreSpawnerMobs()) return;
        CreatureSpawnEvent.SpawnReason reason = event.getSpawnReason();
        if (reason == CreatureSpawnEvent.SpawnReason.SPAWNER
                || reason == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) {
            event.getEntity().getPersistentDataContainer().set(spawnerMobKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        Player attacker = resolvePlayerAttacker(event);
        if (attacker == null) return;

        mobDamageTracker
                .computeIfAbsent(entity.getUniqueId(), k -> new HashMap<>())
                .merge(attacker.getUniqueId(), event.getFinalDamage(), Double::sum);
    }

    private Player resolvePlayerAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) return p;
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Map<UUID, Double> damageMap = mobDamageTracker.remove(entity.getUniqueId());

        Player killer = entity.getKiller();
        if (killer == null) return;
        if (jobManager.isIgnoreCreative() && killer.getGameMode() == GameMode.CREATIVE) return;

        if (jobManager.isIgnoreSpawnerMobs()
                && entity.getPersistentDataContainer().has(spawnerMobKey, PersistentDataType.BYTE)) {
            return;
        }

        Double mobPay = jobManager.getHunterMobs().get(entity.getType());
        if (mobPay == null) return;

        double minRatio = jobManager.getMinMobDamageRatio();
        if (minRatio > 0) {
            @SuppressWarnings("deprecation")
            double maxHp = entity.getMaxHealth();
            double dealt = damageMap != null ? damageMap.getOrDefault(killer.getUniqueId(), 0.0) : 0.0;
            if (dealt < maxHp * minRatio) {
                return;
            }
        }

        jobManager.pay(killer, JobType.CAZADOR, mobPay, entity.getLocation().add(0.0, 1.0, 0.0));
    }

    // =========================================================================
    // ARTESANO: CRAFTEO + ALQUIMIA (BREWING STAND)
    // =========================================================================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (jobManager.isIgnoreCreative() && player.getGameMode() == GameMode.CREATIVE) return;

        ItemStack result = event.getRecipe() != null ? event.getRecipe().getResult() : null;
        if (result == null) return;

        Double unitPay = jobManager.getArtisanCrafts().get(result.getType());
        if (unitPay == null) return;

        int craftCount = 1;
        if (event.isShiftClick()) {
            craftCount = calculateMaxShiftCrafts(event.getInventory(), result);
        }
        if (craftCount <= 0) return;

        jobManager.pay(player, JobType.ARTESANO, unitPay * craftCount,
                player.getEyeLocation().add(player.getLocation().getDirection().multiply(1.1)));
    }

    private int calculateMaxShiftCrafts(CraftingInventory inv, ItemStack result) {
        int maxCrafts = 64;
        for (ItemStack item : inv.getMatrix()) {
            if (item != null && !item.getType().isAir()) {
                maxCrafts = Math.min(maxCrafts, item.getAmount());
            }
        }
        if (maxCrafts == 64) return 0;
        int maxStack = result.getMaxStackSize();
        int totalItems = maxCrafts * result.getAmount();
        return Math.max(1, Math.min(maxCrafts, totalItems / Math.max(1, result.getAmount())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrewerClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getInventory() instanceof BrewerInventory brewerInv)) return;
        if (brewerInv.getHolder() instanceof BrewingStand stand) {
            stand.getPersistentDataContainer().set(brewerOwnerKey, PersistentDataType.STRING, player.getUniqueId().toString());
            stand.update(false, false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        double perPotion = jobManager.getArtisanBrewPerPotion();
        if (perPotion <= 0) return;

        if (!(event.getBlock().getState() instanceof BrewingStand stand)) return;
        String ownerUuidStr = stand.getPersistentDataContainer().get(brewerOwnerKey, PersistentDataType.STRING);
        if (ownerUuidStr == null) return;

        Player owner;
        try {
            owner = plugin.getServer().getPlayer(UUID.fromString(ownerUuidStr));
        } catch (IllegalArgumentException e) {
            return;
        }
        if (owner == null || !owner.isOnline()) return;
        if (jobManager.isIgnoreCreative() && owner.getGameMode() == GameMode.CREATIVE) return;

        int potionCount = 0;
        BrewerInventory inv = event.getContents();
        for (int i = 0; i < 3; i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.getType().isAir()) {
                potionCount++;
            }
        }
        if (potionCount <= 0) return;

        jobManager.pay(owner, JobType.ARTESANO, perPotion * potionCount, event.getBlock().getLocation().add(0.5, 1.0, 0.5));
    }
}
