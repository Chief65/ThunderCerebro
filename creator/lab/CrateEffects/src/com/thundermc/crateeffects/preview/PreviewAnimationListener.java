package com.thundermc.crateeffects.preview;

import com.thundermc.crateeffects.CrateEffects;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PreviewAnimationListener implements Listener {

    private final CrateEffects plugin;

    public PreviewAnimationListener(CrateEffects plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        // Se ejecuta en el siguiente tick para garantizar que ExcellentCrates y nightcore
        // hayan finalizado la asignación del viewer en MenuRegistry y colocado los ítems.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (plugin.getPreviewAnimationManager() != null) {
                plugin.getPreviewAnimationManager().handleInventoryOpen(player);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            if (plugin.getPreviewAnimationManager() != null &&
                    plugin.getPreviewAnimationManager().isAnimating(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            if (plugin.getPreviewAnimationManager() != null &&
                    plugin.getPreviewAnimationManager().isAnimating(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) {
            if (plugin.getPreviewAnimationManager() != null) {
                plugin.getPreviewAnimationManager().cancelAnimation(player.getUniqueId());
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (plugin.getPreviewAnimationManager() != null) {
            plugin.getPreviewAnimationManager().cancelAnimation(event.getPlayer().getUniqueId());
        }
    }
}
