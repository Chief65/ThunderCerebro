package com.thunderstudios.koth;

import com.thunderstudios.koth.command.KothCommand;
import com.thunderstudios.koth.config.KothConfig;
import com.thunderstudios.koth.listener.KothListener;
import com.thunderstudios.koth.manager.KothManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderKothPlugin extends JavaPlugin {

    private KothConfig kothConfig;
    private KothManager kothManager;

    @Override
    public void onEnable() {
        this.kothConfig = new KothConfig(this);
        this.kothConfig.load();

        this.kothManager = new KothManager(this);
        this.kothManager.initialize();

        getServer().getPluginManager().registerEvents(new KothListener(this), this);

        KothCommand kothCommand = new KothCommand(this);
        PluginCommand cmd = getCommand("koth");
        if (cmd != null) {
            cmd.setExecutor(kothCommand);
            cmd.setTabCompleter(kothCommand);
        }

        getLogger().info("ThunderKotH v" + getDescription().getVersion() + " habilitado exitosamente con conexión a FancyHolograms y efectos cinemáticos.");
    }

    @Override
    public void onDisable() {
        if (kothManager != null) {
            kothManager.cleanup();
        }
        getLogger().info("ThunderKotH desactivado.");
    }

    public KothConfig getKothConfig() { return kothConfig; }
    public KothManager getKothManager() { return kothManager; }
}
