package com.thunderstudios.koth.listener;

import com.thunderstudios.koth.ThunderKothPlugin;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class KothListener implements Listener {

    private final ThunderKothPlugin plugin;

    public KothListener(ThunderKothPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (plugin.getKothManager().getFlag().isBannerBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStandDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof ArmorStand stand) {
            if (stand.isMarker() || (stand.customName() != null && stand.customName().toString().contains("Heraldo"))) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStandManipulate(PlayerArmorStandManipulateEvent event) {
        ArmorStand stand = event.getRightClicked();
        if (stand.isMarker() || (stand.customName() != null && stand.customName().toString().contains("Heraldo"))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStandInteract(PlayerInteractAtEntityEvent event) {
        if (event.getRightClicked() instanceof ArmorStand stand) {
            if (stand.isMarker() || (stand.customName() != null && stand.customName().toString().contains("Heraldo"))) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (p.equals(plugin.getKothManager().getCurrentCapper())) {
            // El capper se desconectó, el manager lo detectará en el siguiente tick
        }
    }
}
