package com.thundermc.drops.listener;

import com.thundermc.drops.ThunderDropsPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerLifecycleListener implements Listener {

    private final ThunderDropsPlugin plugin;

    public PlayerLifecycleListener(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            plugin.getDropManager().preloadPlayer(e.getUniqueId());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.getDropManager().getPlayerData(e.getPlayer().getUniqueId());
        plugin.getDropManager().deliverPendingOnJoin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.getDropManager().unloadPlayer(e.getPlayer().getUniqueId());
    }
}
