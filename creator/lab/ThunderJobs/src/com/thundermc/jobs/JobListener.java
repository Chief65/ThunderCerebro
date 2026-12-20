package com.thundermc.jobs;

import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class JobListener implements Listener {

    private final ThunderJobsPlugin plugin;
    private final JobManager jobManager;
    private final NamespacedKey spawnerMobKey;
    private final NamespacedKey brewerOwnerKey;
    private final NamespacedKey eliteTargetKey;

    // Mob UUID -> (Player UUID -> Damage dealt), bounded and cleaned on unload/death
    private final Map<UUID, Map<UUID, Double>> mobDamageTracker = new HashMap<>();
    private final Map<UUID, RichVeinTarget> activeRichVeins = new ConcurrentHashMap<>();

    private record RichVeinTarget(String worldName, int x, int y, int z, long expiresAtMs) {
        boolean matches(Block b) {
            return b.getX() == x && b.getY() == y && b.getZ() == z && b.getWorld().getName().equals(worldName);
        }
    }

    public JobListener(ThunderJobsPlugin plugin, JobManager jobManager) {
        this.plugin = plugin;
        this.jobManager = jobManager;
        this.spawnerMobKey = new NamespacedKey(plugin, "spawner_mob");
        this.brewerOwnerKey = new NamespacedKey(plugin, "brewer_owner");
        this.eliteTargetKey = new NamespacedKey(plugin, "elite_target");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        jobManager.updateBossBar(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        jobManager.onPlayerQuit(event.getPlayer());
        activeRichVeins.remove(uuid);
    }

    // =========================================================================
    // ANTI-EXPLOIT: BLOQUES COLOCADOS POR JUGADORES (PDC + PISTONES + EXPLOSIONES)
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (!jobManager.isIgnorePlayerPlacedBlocks()) return;
        shiftPlacedBlocks(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (!jobManager.isIgnorePlayerPlacedBlocks()) return;
        shiftPlacedBlocks(event.getBlocks(), event.getDirection());
    }

    private void shiftPlacedBlocks(List<Block> blocks, BlockFace dir) {
        if (blocks.isEmpty()) return;
        List<Block> toMark = new ArrayList<>();
        for (Block b : blocks) {
            if (jobManager.getMinerBlocks().containsKey(b.getType()) && consumePlacedFlag(b)) {
                toMark.add(b.getRelative(dir));
            }
        }
        for (Block moved : toMark) {
            moved.getChunk().getPersistentDataContainer().set(blockKey(moved), PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!jobManager.isIgnorePlayerPlacedBlocks()) return;
        cleanupExplodedBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!jobManager.isIgnorePlayerPlacedBlocks()) return;
        cleanupExplodedBlocks(event.blockList());
    }

    private void cleanupExplodedBlocks(List<Block> blocks) {
        for (Block b : blocks) {
            if (jobManager.getMinerBlocks().containsKey(b.getType())) {
                consumePlacedFlag(b);
            }
        }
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
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Material type = block.getType();

        // Solo leer/limpiar PDC si el bloque es minable (evita allocs en dirt/grass/wood)
        boolean isMinerBlock = jobManager.getMinerBlocks().containsKey(type);
        boolean wasPlayerPlaced = isMinerBlock && consumePlacedFlag(block);

        if (jobManager.isIgnoreCreative() && player.getGameMode() == GameMode.CREATIVE) return;

        PlayerJobData data = jobManager.getDataIfPresent(player.getUniqueId());
        if (data == null) return;
        JobType active = data.getActiveJob();
        if (active == null) return;

        if (active == JobType.MINERO) {
            if (!isMinerBlock || wasPlayerPlaced) return;
            Double pay = jobManager.getMinerBlocks().get(type);
            if (pay == null) return;

            ItemStack hand = player.getInventory().getItemInMainHand();
            Collection<ItemStack> expectedDrops = block.getDrops(hand, player);
            if (expectedDrops.isEmpty()) return; // Bloquea picar menas con mano vacía/pico inválido

            if (jobManager.isIgnoreSilkTouch() && hand.containsEnchantment(Enchantment.SILK_TOUCH)) {
                return;
            }

            Location center = block.getLocation().add(0.5, 0.5, 0.5);
            UUID uuid = player.getUniqueId();
            RichVeinTarget richVein = activeRichVeins.get(uuid);
            double specialMult = 1.0;
            String specialTag = null;

            if (richVein != null && System.currentTimeMillis() <= richVein.expiresAtMs() && richVein.matches(block)) {
                activeRichVeins.remove(uuid);
                jobManager.getCoinEffectManager().clearRichVeinMarker(uuid);
                specialMult = 3.0;
                specialTag = "<gold>✦ VETA RICA</gold>";
                player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1.4f);
            } else if ((richVein == null || System.currentTimeMillis() > richVein.expiresAtMs())
                    && ThreadLocalRandom.current().nextDouble() < 0.06) {
                Block candidate = findNearbyRichVeinCandidate(block);
                if (candidate != null) {
                    activeRichVeins.put(uuid, new RichVeinTarget(
                            candidate.getWorld().getName(), candidate.getX(), candidate.getY(), candidate.getZ(),
                            System.currentTimeMillis() + 6000L));
                    jobManager.getCoinEffectManager().spawnRichVeinMarker(player, candidate);
                }
            }

            // Ventaja de Maestría: Auto-Fundición preservando Fortuna / cantidad real de cobre
            Material smelted = getSmeltedDrop(type);
            if (smelted != null) {
                double autoSmeltChance = jobManager.getAutoSmeltChance(data.getMasteryLevel(JobType.MINERO));
                if (autoSmeltChance > 0 && ThreadLocalRandom.current().nextDouble() < autoSmeltChance) {
                    int totalIngots = 0;
                    for (ItemStack drop : expectedDrops) {
                        totalIngots += drop.getAmount();
                    }
                    totalIngots = Math.max(1, totalIngots);
                    event.setDropItems(false);
                    block.getWorld().dropItemNaturally(center, new ItemStack(smelted, totalIngots));
                    player.spawnParticle(Particle.FLAME, center, 8, 0.2, 0.2, 0.2, 0.03);
                    player.playSound(player.getLocation(), Sound.BLOCK_FURNACE_FIRE_CRACKLE, 0.6f, 1.25f);
                }
            }

            jobManager.pay(player, JobType.MINERO, pay, center, specialMult, specialTag);
        } else if (active == JobType.ARTESANO) {
            Double cropPay = jobManager.getArtisanCrops().get(type);
            if (cropPay == null) return;

            if (block.getBlockData() instanceof Ageable ageable) {
                if (ageable.getAge() < ageable.getMaximumAge()) return;
            }
            boolean isSpecialOrder = type == jobManager.getArtisanSpecialOrder();
            jobManager.pay(player, JobType.ARTESANO, cropPay, block.getLocation().add(0.5, 0.5, 0.5),
                    isSpecialOrder ? 2.0 : 1.0, isSpecialOrder ? "<light_purple>★ PEDIDO</light_purple>" : null);
        }
    }

    // =========================================================================
    // CAZADOR: ANTI-SPAWNER + DAÑO MÍNIMO + PAGO (SIN MEMORY LEAK)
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
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        if (mobDamageTracker.isEmpty()) return;
        for (Entity entity : event.getEntities()) {
            mobDamageTracker.remove(entity.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!jobManager.getHunterMobs().containsKey(entity.getType())) return; // Solo rastrear mobs cazables
        Player attacker = resolvePlayerAttacker(event);
        if (attacker == null) return;

        if (mobDamageTracker.size() > 4096) {
            mobDamageTracker.clear();
        }
        mobDamageTracker
                .computeIfAbsent(entity.getUniqueId(), k -> new HashMap<>())
                .merge(attacker.getUniqueId(), event.getFinalDamage(), Double::sum);
    }

    private Player resolvePlayerAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) return p;
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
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

        PlayerJobData data = jobManager.getDataIfPresent(killer.getUniqueId());
        if (data == null || data.getActiveJob() != JobType.CAZADOR) return;

        Location loc = entity.getLocation().add(0.0, 1.0, 0.0);
        String targetOwner = entity.getPersistentDataContainer().get(eliteTargetKey, PersistentDataType.STRING);
        boolean wasElite = targetOwner != null && targetOwner.equals(killer.getUniqueId().toString());
        boolean wasFrenzy = !wasElite && data.consumeHunterFrenzy();

        double specialMult = (wasElite || wasFrenzy) ? 2.5 : 1.0;
        String specialTag = wasElite ? "<red>⚔ ÉLITE</red>" : (wasFrenzy ? "<red>⚔ FRENESÍ</red>" : null);

        if (wasElite || wasFrenzy) {
            killer.playSound(killer.getLocation(), Sound.ENTITY_WITHER_BREAK_BLOCK, 0.45f, 1.6f);
        } else if (ThreadLocalRandom.current().nextDouble() < 0.12) {
            LivingEntity nextTarget = findNearbyWildMob(killer, entity);
            if (nextTarget != null) {
                nextTarget.getPersistentDataContainer().set(eliteTargetKey, PersistentDataType.STRING, killer.getUniqueId().toString());
                jobManager.getCoinEffectManager().spawnEliteHuntCue(killer, nextTarget);
            } else {
                data.activateHunterFrenzy(10000L);
                killer.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 200, 0, false, false, true));
                killer.spawnParticle(Particle.CRIMSON_SPORE, killer.getLocation().add(0, 1, 0), 18, 0.5, 0.5, 0.5, 0.05);
                killer.playSound(killer.getLocation(), Sound.BLOCK_BELL_USE, 0.7f, 1.5f);
                killer.sendMessage(JobManager.color("&c&lCAZADOR &8| &f¡Frenesí de Caza (10s)! Tu próxima baja dará &e&lx2.5 monedas&f."));
            }
        }

        double orbChance = jobManager.getBonusOrbChance(data.getMasteryLevel(JobType.CAZADOR));
        if (orbChance > 0 && ThreadLocalRandom.current().nextDouble() < orbChance) {
            event.setDroppedExp(event.getDroppedExp() + 3);
            killer.spawnParticle(Particle.SOUL, loc, 6, 0.3, 0.3, 0.3, 0.03);
        }

        jobManager.pay(killer, JobType.CAZADOR, mobPay, loc, specialMult, specialTag);
    }

    // =========================================================================
    // ARTESANO: CRAFTEO (ANTI-DUPE + VALIDACIÓN REAL) + ALQUIMIA
    // =========================================================================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (jobManager.isIgnoreCreative() && player.getGameMode() == GameMode.CREATIVE) return;
        if (event.getAction() == InventoryAction.NOTHING) return;

        ItemStack result = event.getRecipe() != null ? event.getRecipe().getResult() : null;
        if (result == null || result.getType().isAir()) return;

        Double unitPay = jobManager.getArtisanCrafts().get(result.getType());
        if (unitPay == null) return;

        // Anti-Dupe duro: bloquear cualquier receta de descompresión 1-bloque -> lingotes/gemas
        if (isReversibleUnpackCraft(event.getInventory())) return;

        PlayerJobData data = jobManager.getDataIfPresent(player.getUniqueId());
        if (data == null || data.getActiveJob() != JobType.ARTESANO) return;

        int craftCount;
        if (event.isShiftClick()) {
            craftCount = calculateActualShiftCrafts(player.getInventory(), event.getInventory(), result);
        } else {
            // Verificar que el click normal realmente pueda recoger el resultado
            if (!canAcceptSingleCraft(event, player, result)) return;
            craftCount = 1;
        }
        if (craftCount <= 0) return;

        boolean isSpecialOrder = result.getType() == jobManager.getArtisanSpecialOrder();
        double doubleChance = jobManager.getDoubleCraftChance(data.getMasteryLevel(JobType.ARTESANO));
        if (doubleChance > 0 && ThreadLocalRandom.current().nextDouble() < doubleChance) {
            if (player.getInventory().firstEmpty() != -1) {
                ItemStack bonus = result.clone();
                bonus.setAmount(1);
                player.getInventory().addItem(bonus);
                player.spawnParticle(Particle.ENCHANT, player.getLocation().add(0, 1.2, 0), 14, 0.4, 0.4, 0.4, 0.4);
                player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.65f, 1.4f);
            }
        }

        jobManager.pay(player, JobType.ARTESANO, unitPay * craftCount,
                player.getEyeLocation().add(player.getLocation().getDirection().multiply(1.1)),
                isSpecialOrder ? 2.0 : 1.0,
                isSpecialOrder ? "<light_purple>★ PEDIDO</light_purple>" : null);
    }

    private boolean isReversibleUnpackCraft(CraftingInventory inv) {
        int nonEmpty = 0;
        Material singleMat = null;
        for (ItemStack item : inv.getMatrix()) {
            if (item != null && !item.getType().isAir()) {
                nonEmpty++;
                singleMat = item.getType();
            }
        }
        if (nonEmpty == 1 && singleMat != null) {
            String name = singleMat.name();
            if (name.endsWith("_BLOCK") || name.endsWith("_INGOT") || name.equals("DIAMOND") || name.equals("EMERALD")) {
                return true;
            }
        }
        return false;
    }

    private boolean canAcceptSingleCraft(CraftItemEvent event, Player player, ItemStack result) {
        switch (event.getClick()) {
            case DROP, CONTROL_DROP -> {
                return true;
            }
            case NUMBER_KEY -> {
                int hotbar = event.getHotbarButton();
                if (hotbar < 0 || hotbar > 8) return false;
                ItemStack target = player.getInventory().getItem(hotbar);
                return target == null || target.getType().isAir();
            }
            case SWAP_OFFHAND -> {
                ItemStack off = player.getInventory().getItemInOffHand();
                return off.getType().isAir();
            }
            default -> {
                ItemStack cursor = event.getCursor();
                if (cursor == null || cursor.getType().isAir()) return true;
                return cursor.isSimilar(result)
                        && (cursor.getAmount() + result.getAmount()) <= cursor.getMaxStackSize();
            }
        }
    }

    private int calculateActualShiftCrafts(PlayerInventory playerInv, CraftingInventory craftInv, ItemStack result) {
        int maxByMatrix = Integer.MAX_VALUE;
        for (ItemStack item : craftInv.getMatrix()) {
            if (item != null && !item.getType().isAir()) {
                maxByMatrix = Math.min(maxByMatrix, item.getAmount());
            }
        }
        if (maxByMatrix == Integer.MAX_VALUE || maxByMatrix <= 0) return 0;

        int maxStack = result.getMaxStackSize();
        int freeItemSlots = 0;
        for (ItemStack slotItem : playerInv.getStorageContents()) {
            if (slotItem == null || slotItem.getType().isAir()) {
                freeItemSlots += maxStack;
            } else if (slotItem.isSimilar(result)) {
                freeItemSlots += Math.max(0, maxStack - slotItem.getAmount());
            }
        }
        int perCraft = Math.max(1, result.getAmount());
        int maxBySpace = freeItemSlots / perCraft;
        return Math.max(0, Math.min(maxByMatrix, maxBySpace));
    }

    private Block findNearbyRichVeinCandidate(Block origin) {
        BlockFace[] faces = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    Block b = origin.getRelative(dx, dy, dz);
                    if (!jobManager.getMinerBlocks().containsKey(b.getType())) continue;
                    if (b.getChunk().getPersistentDataContainer().has(blockKey(b), PersistentDataType.BYTE)) continue;
                    for (BlockFace face : faces) {
                        if (b.getRelative(face).isPassable()) {
                            return b;
                        }
                    }
                }
            }
        }
        return null;
    }

    private Material getSmeltedDrop(Material ore) {
        return switch (ore) {
            case IRON_ORE, DEEPSLATE_IRON_ORE -> Material.IRON_INGOT;
            case GOLD_ORE, DEEPSLATE_GOLD_ORE -> Material.GOLD_INGOT;
            case COPPER_ORE, DEEPSLATE_COPPER_ORE -> Material.COPPER_INGOT;
            default -> null;
        };
    }

    private LivingEntity findNearbyWildMob(Player killer, LivingEntity excluded) {
        for (Entity e : killer.getNearbyEntities(16.0, 8.0, 16.0)) {
            if (!(e instanceof LivingEntity le)) continue;
            if (le.equals(excluded) || le.isDead()) continue;
            if (!jobManager.getHunterMobs().containsKey(le.getType())) continue;
            if (jobManager.isIgnoreSpawnerMobs()
                    && le.getPersistentDataContainer().has(spawnerMobKey, PersistentDataType.BYTE)) {
                continue;
            }
            return le;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrewerClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getInventory() instanceof BrewerInventory brewerInv)) return;
        if (brewerInv.getHolder() instanceof BrewingStand stand) {
            String uuidStr = player.getUniqueId().toString();
            String existing = stand.getPersistentDataContainer().get(brewerOwnerKey, PersistentDataType.STRING);
            if (!uuidStr.equals(existing)) {
                stand.getPersistentDataContainer().set(brewerOwnerKey, PersistentDataType.STRING, uuidStr);
                stand.update(false, false);
            }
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
        List<ItemStack> results = event.getResults();
        for (int i = 0; i < 3; i++) {
            ItemStack before = inv.getItem(i);
            ItemStack after = (results != null && i < results.size()) ? results.get(i) : null;
            if (before != null && !before.getType().isAir() && after != null && !after.equals(before)) {
                potionCount++;
            }
        }
        if (potionCount <= 0) return;

        jobManager.pay(owner, JobType.ARTESANO, perPotion * potionCount, event.getBlock().getLocation().add(0.5, 1.0, 0.5));
    }
}
