package com.thunderstudios.cinematics.listener;

import com.thunderstudios.cinematics.ThunderCinematics;
import com.thunderstudios.cinematics.engine.CinematicEngine;
import com.thunderstudios.cinematics.engine.CinematicSession;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

public class CinematicListener implements Listener {

    private final ThunderCinematics plugin;
    private final CinematicEngine engine;

    public CinematicListener(ThunderCinematics plugin) {
        this.plugin = plugin;
        this.engine = plugin.getEngine();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (engine.isPlayerInCinematic(player)) {
            CinematicSession session = engine.getPlayerSession(player);
            if (session != null) {
                session.removePlayerMidScene(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (engine.isPlayerInCinematic(player)) {
            // Cancelar desplazamientos de WASD de los jugadores
            if (event.getFrom().getX() != event.getTo().getX() ||
                event.getFrom().getY() != event.getTo().getY() ||
                event.getFrom().getZ() != event.getTo().getZ()) {
                // Permitimos que el teleport del motor los mueva, pero cancelamos inputs del cliente
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        if (engine.isPlayerInCinematic(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (engine.isPlayerInCinematic(player)) {
            CinematicSession session = engine.getPlayerSession(player);
            if (session != null && session.isActive()) {
                event.setCancelled(true);
            } else {
                engine.unregisterPlayer(player.getUniqueId());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (engine.isPlayerInCinematic(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && engine.isPlayerInCinematic(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (engine.isPlayerInCinematic(player)) {
            CinematicSession session = engine.getPlayerSession(player);
            if (session != null) {
                session.removePlayerMidScene(player);
            }
        }
    }
}
