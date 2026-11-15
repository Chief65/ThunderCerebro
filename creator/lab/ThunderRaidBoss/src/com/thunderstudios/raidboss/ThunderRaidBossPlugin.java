package com.thunderstudios.raidboss;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderRaidBossPlugin extends JavaPlugin {

    private RaidBossManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.manager = new RaidBossManager(this);

        RaidBossCommand cmd = new RaidBossCommand(this, manager);
        registerCmd("raidboss", cmd);
        registerCmd("setboss", cmd);

        getServer().getPluginManager().registerEvents(new RaidBossListener(this, manager), this);

        // Purgar hologramas, cristales u orbes huérfanos de sesiones anteriores al arrancar el servidor
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (manager != null && !manager.isActive()) {
                manager.purgeAllArenaOrphans();
            }
        }, 20L);

        getLogger().info("ThunderRaidBoss v1.1.0 habilitado correctamente.");
    }

    private void registerCmd(String name, RaidBossCommand executor) {
        PluginCommand pCmd = getCommand(name);
        if (pCmd != null) {
            pCmd.setExecutor(executor);
            pCmd.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            if (manager.isActive()) {
                manager.stopEncounter("Apagado o reinicio del servidor");
            } else {
                manager.purgeAllArenaOrphans();
            }
        }
    }
}
