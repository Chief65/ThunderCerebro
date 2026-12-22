package com.thundermc.rtp;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderRTPPlugin extends JavaPlugin {

    private RtpManager rtpManager;
    private RtpMenuGui menuGui;
    private FloatingWorldManager floatingWorldManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.rtpManager = new RtpManager(this);
        this.menuGui = new RtpMenuGui(this);
        this.floatingWorldManager = new FloatingWorldManager(this);

        Bukkit.getPluginManager().registerEvents(this.menuGui, this);
        Bukkit.getPluginManager().registerEvents(this.floatingWorldManager, this);

        RtpCommand cmd = new RtpCommand(this);
        if (getCommand("rtp") != null) {
            getCommand("rtp").setExecutor(cmd);
        }
        if (getCommand("rtpworld") != null) {
            getCommand("rtpworld").setExecutor(cmd);
            getCommand("rtpworld").setTabCompleter(cmd);
        }

        this.floatingWorldManager.start();
        getLogger().info("ThunderRTP v" + getDescription().getVersion() + " iniciado.");
    }

    @Override
    public void onDisable() {
        if (floatingWorldManager != null) {
            floatingWorldManager.stop();
        }
        if (rtpManager != null) {
            rtpManager.cancelAll();
        }
        Bukkit.getScheduler().cancelTasks(this);
    }

    public void reloadAll() {
        reloadConfig();
        if (menuGui != null) menuGui.clearCache();
        if (floatingWorldManager != null) floatingWorldManager.reload();
    }

    public RtpManager getRtpManager() {
        return rtpManager;
    }

    public RtpMenuGui getMenuGui() {
        return menuGui;
    }

    public FloatingWorldManager getFloatingWorldManager() {
        return floatingWorldManager;
    }
}
