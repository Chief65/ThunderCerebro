package com.thundermc.levels.listener;

import com.thundermc.levels.ThunderLevelsPlugin;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class XpListener implements Listener {

    private final ThunderLevelsPlugin plugin;
    private final NamespacedKey spawnerMobKey;
    private final Map<Material, Long> miningXp = new EnumMap<>(Material.class);
    private final Map<EntityType, Long> mobXp = new EnumMap<>(EntityType.class);

    // Per-world bounded LRU set of player-placed blocks (zero bit-overlap, main-thread only)
    private final Map<UUID, Set<Long>> placedBlocksByWorld = new HashMap<>();

    public XpListener(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
        this.spawnerMobKey = new NamespacedKey(plugin, "spawner_mob");
        loadXpValues();
    }

    public void loadXpValues() {
        miningXp.clear();
        mobXp.clear();

        ConfigurationSection mSec = plugin.getConfig().getConfigurationSection("xp-sources.mining");
        if (mSec != null) {
            for (String key : mSec.getKeys(false)) {
                Material mat = Material.matchMaterial(key);
                if (mat != null) {
                    long val = mSec.getLong(key, 0L);
                    if (val > 0) miningXp.put(mat, val);
                }
            }
        }

        ConfigurationSection eSec = plugin.getConfig().getConfigurationSection("xp-sources.mobs");
        if (eSec != null) {
            for (String key : eSec.getKeys(false)) {
                try {
                    EntityType type = EntityType.valueOf(key.toUpperCase(Locale.ROOT));
                    long val = eSec.getLong(key, 0L);
                    if (val > 0) mobXp.put(type, val);
                } catch (IllegalArgumentException ignored) {}
            }
        }
    }

    private Set<Long> getWorldPlacedSet(UUID worldUid) {
        return placedBlocksByWorld.computeIfAbsent(worldUid, id -> Collections.newSetFromMap(
                new LinkedHashMap<>(2048, 0.75f, true) {
                    @Override
                    protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
                        return size() > 16384;
                    }
                }
        ));
    }

    /**
     * Exact 64-bit Minecraft BlockPos packing: 26 bits X | 26 bits Z | 12 bits Y (zero bit overlap).
     */
    private static long packCoords(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38)
                | (((long) z & 0x3FFFFFFL) << 12)
                | ((long) y & 0xFFFL);
    }

    private static long packBlock(Block b) {
        return packCoords(b.getX(), b.getY(), b.getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            plugin.getLevelManager().preloadPlayer(e.getUniqueId());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.getLevelManager().getPlayerData(e.getPlayer().getUniqueId());
        plugin.getLevelManager().markActive(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.getLevelManager().unloadPlayer(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.hasChangedBlock()) {
            plugin.getLevelManager().markActive(e.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (miningXp.containsKey(e.getBlock().getType())) {
            getWorldPlacedSet(e.getBlock().getWorld().getUID()).add(packBlock(e.getBlock()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        shiftPlacedBlocks(e.getBlocks(), e.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        shiftPlacedBlocks(e.getBlocks(), e.getDirection());
    }

    private void shiftPlacedBlocks(List<Block> blocks, BlockFace dir) {
        if (blocks.isEmpty()) return;
        UUID worldUid = blocks.get(0).getWorld().getUID();
        Set<Long> set = placedBlocksByWorld.get(worldUid);
        if (set == null || set.isEmpty()) return;

        int dx = dir.getModX();
        int dy = dir.getModY();
        int dz = dir.getModZ();

        // Collect shifted positions first so chain pushes don't collide mid-loop
        long[] toAdd = new long[blocks.size()];
        int addCount = 0;
        for (Block b : blocks) {
            long oldKey = packBlock(b);
            if (set.remove(oldKey)) {
                toAdd[addCount++] = packCoords(b.getX() + dx, b.getY() + dy, b.getZ() + dz);
            }
        }
        for (int i = 0; i < addCount; i++) {
            set.add(toAdd[i]);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        plugin.getLevelManager().markActive(p.getUniqueId());

        Material mat = e.getBlock().getType();
        Long xp = miningXp.get(mat);
        if (xp == null || xp <= 0) return;

        // Check placed-block flag first (and consume it)
        Set<Long> set = placedBlocksByWorld.get(e.getBlock().getWorld().getUID());
        if (set != null && set.remove(packBlock(e.getBlock()))) {
            return;
        }

        // Verify valid tool (prevents bare-hand XP on Diamond Ore / Ancient Debris)
        ItemStack tool = p.getInventory().getItemInMainHand();
        if (e.getBlock().getDrops(tool).isEmpty()) {
            return;
        }

        // Anti-Silk-Touch exploit on ores
        if (tool.containsEnchantment(Enchantment.SILK_TOUCH) && mat != Material.STONE && mat != Material.DEEPSLATE) {
            return;
        }

        plugin.getLevelManager().addXp(p, xp);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent e) {
        CreatureSpawnEvent.SpawnReason reason = e.getSpawnReason();
        if (reason == CreatureSpawnEvent.SpawnReason.SPAWNER
                || reason == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) {
            e.getEntity().getPersistentDataContainer().set(spawnerMobKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        if (killer.getGameMode() == GameMode.CREATIVE || killer.getGameMode() == GameMode.SPECTATOR) return;
        if (e.getEntity().getPersistentDataContainer().has(spawnerMobKey, PersistentDataType.BYTE)) return;

        plugin.getLevelManager().markActive(killer.getUniqueId());

        Long xp = mobXp.get(e.getEntityType());
        if (xp != null && xp > 0) {
            plugin.getLevelManager().addXp(killer, xp);
        }
    }
}
