package com.thundermc.jobs;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderJobsPlugin extends JavaPlugin {

    private VaultHook vaultHook;
    private JobManager jobManager;
    private Object flowstatePacketListener;
    private volatile boolean packetEventsEnabled = false;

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

        if (getServer().getPluginManager().isPluginEnabled("packetevents")) {
            try {
                FlowstateToolListener listener = new FlowstateToolListener(jobManager);
                com.github.retrooper.packetevents.PacketEvents.getAPI().getEventManager().registerListener(listener);
                this.flowstatePacketListener = listener;
                this.packetEventsEnabled = true;
                // Precargar templates de picos tras arranque de ItemsAdder (sin llamadas off-thread)
                Bukkit.getScheduler().runTaskLater(this, listener::preloadFlameTemplates, 40L);
                getLogger().info("PacketEvents vinculado para overlay animado de Flowstate en picos.");
            } catch (Throwable t) {
                getLogger().warning("No se pudo vincular PacketEvents para overlay de picos: " + t.getMessage());
            }
        }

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

        final int[] tickCounter = {0};
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            tickCounter[0]++;
            for (Player online : Bukkit.getOnlinePlayers()) {
                jobManager.tickStableActionBar(online, tickCounter[0]);
            }
        }, 2L, 2L);

        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> {
            jobManager.saveData();
        }, 6000L, 6000L);

        for (Player online : Bukkit.getOnlinePlayers()) {
            jobManager.updateBossBar(online);
        }

        getLogger().info("ThunderJobs v1.0.0 habilitado correctamente (3 trabajos + maestrías + anti-dupe).");
    }

    public boolean isPacketEventsEnabled() {
        return packetEventsEnabled;
    }

    @Override
    public void onDisable() {
        if (flowstatePacketListener != null) {
            try {
                com.github.retrooper.packetevents.PacketEvents.getAPI().getEventManager()
                        .unregisterListener((com.github.retrooper.packetevents.event.PacketListenerCommon) flowstatePacketListener);
            } catch (Throwable ignored) {
            }
        }
        if (jobManager != null) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                jobManager.removeBossBar(online);
            }
            jobManager.cleanupEffects();
            jobManager.saveData();
        }
    }
}
