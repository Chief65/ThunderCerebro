package com.thunderstudios.camps;

import com.thunderstudios.camps.command.CampCommand;
import com.thunderstudios.camps.config.CampConfig;
import com.thunderstudios.camps.hook.CampPlaceholderExpansion;
import com.thunderstudios.camps.listener.CampListener;
import com.thunderstudios.camps.manager.CampManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderCampsPlugin extends JavaPlugin {

    private CampConfig campConfig;
    private CampManager campManager;

    @Override
    public void onEnable() {
        this.campConfig = new CampConfig(this);
        this.campConfig.loadAll();

        this.campManager = new CampManager(this, this.campConfig);
        this.campManager.startScheduler();

        getServer().getPluginManager().registerEvents(new CampListener(campConfig, campManager), this);

        PluginCommand cmd = getCommand("camp");
        if (cmd != null) {
            CampCommand executor = new CampCommand(this, campConfig, campManager);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new CampPlaceholderExpansion(this, campManager).register();
            getLogger().info("PlaceholderAPI detectado: placeholders %thundercamps_countdown_<id>% registrados.");
        }

        getLogger().info("ThunderCamps v1.0.0 habilitado correctamente (" + campConfig.camps.size() + " campamentos cargados).");
    }

    @Override
    public void onDisable() {
        if (campManager != null) {
            campManager.stopScheduler();
            campManager.cleanupAllActive();
        }
        getLogger().info("ThunderCamps deshabilitado y campamentos activos limpiados.");
    }
}
