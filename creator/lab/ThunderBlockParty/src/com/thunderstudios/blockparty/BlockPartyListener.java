package com.thunderstudios.blockparty;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;

import java.util.Locale;

public class BlockPartyListener implements Listener {

    private final BlockPartyManager manager;

    public BlockPartyListener(BlockPartyManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission("thunderblockparty.admin") && !player.isOp()) {
            return;
        }

        String raw = event.getMessage().trim().toLowerCase(Locale.ROOT);

        // Soporta "//pos 1", "//pos1", "/pos 1"
        if (raw.equals("//pos 1") || raw.equals("/pos 1")) {
            event.setCancelled(true);
            manager.setPos1(player);
            return;
        }
        if (raw.equals("//pos1")) {
            manager.setPos1(player);
            return;
        }

        // Soporta "//pos 2", "//pos2", "/pos 2"
        if (raw.equals("//pos 2") || raw.equals("/pos 2")) {
            event.setCancelled(true);
            manager.setPos2(player);
            return;
        }
        if (raw.equals("//pos2")) {
            manager.setPos2(player);
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && manager.isParticipant(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (manager.isParticipant(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (manager.isParticipant(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (manager.isParticipant(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onFoodChange(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && manager.isParticipant(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
