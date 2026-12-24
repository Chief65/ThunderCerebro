package com.thundermc.holo;

import com.thundermc.holo.command.HoloCommand;
import com.thundermc.holo.manager.HoloManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderHoloPlugin extends JavaPlugin {

    private HoloManager holoManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.holoManager = new HoloManager(this);
        this.holoManager.enable();

        PluginCommand cmd = getCommand("tholo");
        if (cmd != null) {
            HoloCommand handler = new HoloCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
    }

    @Override
    public void onDisable() {
        if (holoManager != null) {
            holoManager.saveGroups();
            holoManager.saveHolograms();
        }
    }

    public HoloManager getHoloManager() {
        return holoManager;
    }

    public String getPrefix() {
        return getConfig().getString("settings.prefix", "&#FEEB00&lThunderHolo &8» &7");
    }
}
