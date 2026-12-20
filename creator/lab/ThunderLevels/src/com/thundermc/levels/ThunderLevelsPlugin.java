package com.thundermc.levels;

import com.thundermc.levels.command.AdminCommand;
import com.thundermc.levels.command.NivelCommand;
import com.thundermc.levels.database.LevelDatabase;
import com.thundermc.levels.gui.NivelGui;
import com.thundermc.levels.hook.ThunderLevelsExpansion;
import com.thundermc.levels.listener.XpListener;
import com.thundermc.levels.manager.LevelManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.sql.SQLException;

public class ThunderLevelsPlugin extends JavaPlugin {

    private Economy economy;
    private LevelDatabase database;
    private LevelManager levelManager;
    private XpListener xpListener;
    private NivelGui nivelGui;
    private BukkitTask playtimeTask;
    private BukkitTask autosaveTask;
    private BukkitTask bossBarSweepTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        database = new LevelDatabase(this);
        try {
            database.init();
        } catch (SQLException e) {
            getLogger().severe("No se pudo inicializar SQLite WAL: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        setupEconomy();

        levelManager = new LevelManager(this);
        levelManager.loadConfigValues();

        nivelGui = new NivelGui(this);
        xpListener = new XpListener(this);

        getServer().getPluginManager().registerEvents(xpListener, this);
        getServer().getPluginManager().registerEvents(nivelGui, this);

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new ThunderLevelsExpansion(this).register();
            getLogger().info("Expansion %thunderlevels_*% registrada en PlaceholderAPI.");
        }

        NivelCommand nivelCmd = new NivelCommand(this);
        if (getCommand("nivel") != null) getCommand("nivel").setExecutor(nivelCmd);

        AdminCommand adminCmd = new AdminCommand(this);
        if (getCommand("thunderlevels") != null) {
            getCommand("thunderlevels").setExecutor(adminCmd);
            getCommand("thunderlevels").setTabCompleter(adminCmd);
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            levelManager.getPlayerData(p.getUniqueId());
            levelManager.markActive(p.getUniqueId());
        }

        startTasks();
        getLogger().info("ThunderLevels v" + getDescription().getVersion() + " habilitado (Camino de Niveles).");
    }

    @Override
    public void onDisable() {
        if (playtimeTask != null) playtimeTask.cancel();
        if (autosaveTask != null) autosaveTask.cancel();
        if (bossBarSweepTask != null) bossBarSweepTask.cancel();
        if (levelManager != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                levelManager.hideBossBar(p.getUniqueId());
            }
            levelManager.saveAllSync();
        }
        if (database != null) {
            database.close();
        }
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
        }
    }

    private void startTasks() {
        if (playtimeTask != null) playtimeTask.cancel();
        if (autosaveTask != null) autosaveTask.cancel();
        if (bossBarSweepTask != null) bossBarSweepTask.cancel();

        int interval = Math.max(10, getConfig().getInt("settings.playtime-interval-seconds", 60));
        long xp = getConfig().getLong("settings.playtime-xp", 25L);
        long afkTimeout = getConfig().getLong("settings.playtime-afk-timeout-seconds", 120L);

        playtimeTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
                if (levelManager.isRecentlyActive(p.getUniqueId(), afkTimeout)) {
                    levelManager.addXp(p, xp);
                }
            }
        }, interval * 20L, interval * 20L);

        autosaveTask = Bukkit.getScheduler().runTaskTimer(this, () -> levelManager.saveAllAsync(), 6000L, 6000L);
        bossBarSweepTask = Bukkit.getScheduler().runTaskTimer(this, () -> levelManager.sweepExpiredBossBars(), 20L, 20L);
    }

    public void reloadPlugin() {
        reloadConfig();
        levelManager.loadConfigValues();
        xpListener.loadXpValues();
        if (nivelGui != null) nivelGui.clearCache();
        startTasks();
    }

    public Economy getEconomy() { return economy; }
    public LevelDatabase getDatabase() { return database; }
    public LevelManager getLevelManager() { return levelManager; }
    public NivelGui getNivelGui() { return nivelGui; }

    public String getPrefix() {
        return getConfig().getString("messages.prefix", "&8[&#FEEB00&lNivel&8] &r");
    }

    public String getRawMessage(String key) {
        return getConfig().getString("messages." + key, "");
    }
}
