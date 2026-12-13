package com.thundermc.levels.listener;

import com.thundermc.levels.ThunderLevelsPlugin;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class XpListener implements Listener {

    private final ThunderLevelsPlugin plugin;
    private final Map<Material, Long> miningXp = new EnumMap<>(Material.class);
    private final Map<EntityType, Long> mobXp = new EnumMap<>(EntityType.class);

    // Bounded LRU set of player-placed block keys to prevent place-break XP farming
    private final Set<Long> placedBlocks = Collections.newSetFromMap(
            new LinkedHashMap<>(4096, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
                    return size() > 16384;
                }
            }
    );

    public XpListener(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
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
                    miningXp.put(mat, mSec.getLong(key, 0L));
                }
            }
        }

        ConfigurationSection eSec = plugin.getConfig().getConfigurationSection("xp-sources.mobs");
        if (eSec != null) {
            for (String key : eSec.getKeys(false)) {
                try {
                    EntityType type = EntityType.valueOf(key.toUpperCase());
                    mobXp.put(type, eSec.getLong(key, 0L));
                } catch (IllegalArgumentException ignored) {}
            }
        }
    }

    private long packBlock(Block b) {
        // World hash mixed into packed XYZ to avoid cross-world collisions
        long x = b.getX() & 0x3FFFFFFL;
        long z = b.getZ() & 0x3FFFFFFL;
        long y = b.getY() & 0xFFFL;
        long w = (b.getWorld().getUID().getLeastSignificantBits() & 0xFFL) << 56;
        return w | (x << 30) | (z << 12) | y;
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
            synchronized (placedBlocks) {
                placedBlocks.add(packBlock(e.getBlock()));
            }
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

        // Anti-Silk-Touch exploit on ores
        ItemStack tool = p.getInventory().getItemInMainHand();
        if (tool.containsEnchantment(Enchantment.SILK_TOUCH) && mat != Material.STONE && mat != Material.DEEPSLATE) {
            return;
        }

        long key = packBlock(e.getBlock());
        synchronized (placedBlocks) {
            if (placedBlocks.remove(key)) {
                return;
            }
        }

        plugin.getLevelManager().addXp(p, xp);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        if (killer.getGameMode() == GameMode.CREATIVE || killer.getGameMode() == GameMode.SPECTATOR) return;
        plugin.getLevelManager().markActive(killer.getUniqueId());

        Long xp = mobXp.get(e.getEntityType());
        if (xp != null && xp > 0) {
            plugin.getLevelManager().addXp(killer, xp);
        }
    }
}
