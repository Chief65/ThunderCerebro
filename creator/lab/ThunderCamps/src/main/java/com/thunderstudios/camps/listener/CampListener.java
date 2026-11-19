package com.thunderstudios.camps.listener;

import com.thunderstudios.camps.config.CampConfig;
import com.thunderstudios.camps.manager.CampManager;
import com.thunderstudios.camps.model.CampModels.CampData;
import com.thunderstudios.camps.model.CampModels.CampRewardHolder;
import com.thunderstudios.camps.model.CampModels.CampState;
import com.thunderstudios.camps.util.TextUtil;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.Iterator;

public class CampListener implements Listener {

    private final CampConfig config;
    private final CampManager manager;

    public CampListener(CampConfig config, CampManager manager) {
        this.config = config;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        Entity entity = event.getEntity();
        String campId = entity.getPersistentDataContainer().get(manager.campIdKey, PersistentDataType.STRING);
        if (campId != null) {
            manager.onMobDeath(entity.getUniqueId(), campId);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChestInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;

        CampData camp = manager.getCampByChestBlock(block);
        if (camp == null) return;

        Player player = event.getPlayer();

        if (camp.state == CampState.WAITING_PLAYER) {
            event.setCancelled(true);
            manager.startWave(camp, 1);
            player.playSound(block.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 1.0f);
            return;
        }

        if (camp.state != CampState.UNLOCKED) {
            event.setCancelled(true);
            player.playSound(block.getLocation(), Sound.BLOCK_CHEST_LOCKED, 1.0f, 0.9f);
            block.getWorld().spawnParticle(Particle.SMOKE, block.getLocation().add(0.5, 1.0, 0.5), 10, 0.25, 0.25, 0.25, 0.02);
            manager.sendValeriaActionBar(player);
            return;
        }

        // Estado UNLOCKED: abrir GUI virtual Click-to-Claim para evitar dupeos
        event.setCancelled(true);
        manager.openRewardGui(camp, player);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRewardGuiClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof CampRewardHolder holder)) return;

        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) return;

        CampData camp = manager.getCamp(holder.campId);
        if (camp != null) {
            manager.claimRewardSlot(camp, player, event.getSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRewardGuiDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CampRewardHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (manager.getCampByChestBlock(event.getBlock()) != null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(TextUtil.parse(config.prefix + "<red>No puedes romper el cofre de un campamento activo."));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        Iterator<Block> it = event.blockList().iterator();
        while (it.hasNext()) {
            if (manager.getCampByChestBlock(it.next()) != null) {
                it.remove();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        Iterator<Block> it = event.blockList().iterator();
        while (it.hasNext()) {
            if (manager.getCampByChestBlock(it.next()) != null) {
                it.remove();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) {
            if (manager.getCampByChestBlock(b) != null) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) {
            if (manager.getCampByChestBlock(b) != null) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        if (event.getSource().getHolder() instanceof Container container) {
            if (manager.getCampByChestBlock(container.getBlock()) != null) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        for (Entity entity : event.getChunk().getEntities()) {
            String campId = entity.getPersistentDataContainer().get(manager.campIdKey, PersistentDataType.STRING);
            if (campId == null) continue;
            CampData camp = config.camps.get(campId);
            if (camp == null || !camp.state.isActive() || !camp.activeEntities.contains(entity.getUniqueId())) {
                entity.remove();
            }
        }
    }
}
