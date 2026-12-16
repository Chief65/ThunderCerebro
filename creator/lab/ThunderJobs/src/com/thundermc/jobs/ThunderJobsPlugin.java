package com.thundermc.jobs;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderJobsPlugin extends JavaPlugin {

    private VaultHook vaultHook;
    private JobManager jobManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.vaultHook = new VaultHook();
        this.vaultHook.setup(getLogger());

        this.jobManager = new JobManager(this, vaultHook);
        JobMenu jobMenu = new JobMenu(jobManager);
        JobListener jobListener = new JobListener(this, jobManager);
        JobCommands jobCommands = new JobCommands(jobManager, jobMenu);

        getServer().getPluginManager().registerEvents(jobMenu, this);
        getServer().getPluginManager().registerEvents(jobListener, this);

        PluginCommand trabajosCmd = getCommand("trabajos");
        if (trabajosCmd != null) {
            trabajosCmd.setExecutor(jobCommands);
            trabajosCmd.setTabCompleter(jobCommands);
        }

        PluginCommand adminCmd = getCommand("thunderjobs");
        if (adminCmd != null) {
            adminCmd.setExecutor(jobCommands);
            adminCmd.setTabCompleter(jobCommands);
        }

        // Actualiza BossBar al cambiar el día de ciclo y guarda datos cada 5 minutos
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                jobManager.updateBossBar(online);
            }
        }, 200L, 600L);

        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> {
            jobManager.saveData();
        }, 6000L, 6000L);

        for (Player online : Bukkit.getOnlinePlayers()) {
            jobManager.updateBossBar(online);
        }

        getLogger().info("ThunderJobs v1.0.0 habilitado correctamente (3 trabajos + tope diario + BossBar).");
    }

    @Override
    public void onDisable() {
        if (jobManager != null) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                jobManager.removeBossBar(online);
            }
            jobManager.cleanupEffects();
            jobManager.saveData();
        }
    }
}
