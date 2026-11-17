package com.thunderstudios.pets.listener;

import com.thunderstudios.pets.ThunderPetsPlugin;
import me.chancesd.pvpmanager.event.PlayerTagEvent;
import me.chancesd.pvpmanager.event.PlayerUntagEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class PvPManagerListener implements Listener {

    private final ThunderPetsPlugin plugin;

    public PvPManagerListener(ThunderPetsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTag(PlayerTagEvent event) {
        plugin.getPetManager().onEnterPvp(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerUntag(PlayerUntagEvent event) {
        plugin.getPetManager().onExitPvp(event.getPlayer());
    }
}
