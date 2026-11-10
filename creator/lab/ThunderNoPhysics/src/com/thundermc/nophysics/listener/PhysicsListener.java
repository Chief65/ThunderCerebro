package com.thundermc.nophysics.listener;

import com.thundermc.nophysics.ThunderNoPhysics;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;

public final class PhysicsListener implements Listener {

    private final ThunderNoPhysics plugin;

    public PhysicsListener(ThunderNoPhysics plugin) {
        this.plugin = plugin;
    }

    /**
     * Interrumpe BlockPhysicsEvent en la prioridad más baja.
     * Cancela la actualización de bloques, desprendimiento de antorchas, carteles, alfombras,
     * caídas por falta de soporte y propagación de redstone en los mundos configurados.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockPhysics(BlockPhysicsEvent event) {
        if (!plugin.isBlockPhysicsEnabled()) {
            return;
        }
        if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
            event.setCancelled(true);
        }
    }

    /**
     * Evita que arena, grava o yunques caigan como entidades físicas o solidifiquen al caer.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (!plugin.isFallingBlocksEnabled()) {
            return;
        }
        if (event.getEntity() instanceof FallingBlock) {
            if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
                event.setCancelled(true);
            }
        }
    }

    /**
     * Evita la desaparición natural o por desconexión de hojas.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLeavesDecay(LeavesDecayEvent event) {
        if (!plugin.isLeafDecayEnabled()) {
            return;
        }
        if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
            event.setCancelled(true);
        }
    }

    /**
     * Evita que el hielo o la nieve se derritan por luz/calor, o que el coral se seque.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent event) {
        if (!plugin.isBlockFadeEnabled()) {
            return;
        }
        if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
            event.setCancelled(true);
        }
    }

    /**
     * Evita que bloques sean consumidos o destruidos por fuego.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        if (!plugin.isBlockBurnEnabled()) {
            return;
        }
        if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
            event.setCancelled(true);
        }
    }

    /**
     * Evita que el hielo o la nieve se formen por frío o lluvia en zonas de construcción.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockForm(BlockFormEvent event) {
        if (!plugin.isBlockFormEnabled()) {
            return;
        }
        if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
            event.setCancelled(true);
        }
    }

    /**
     * Evita propagación no deseada de fuego o expansión de micelio/césped si está configurado.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockSpread(BlockSpreadEvent event) {
        if (!plugin.isBlockSpreadEnabled()) {
            return;
        }
        if (plugin.isWorldDisabled(event.getBlock().getWorld().getName())) {
            event.setCancelled(true);
        }
    }
}
