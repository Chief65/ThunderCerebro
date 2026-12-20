package com.thundermc.drops;

import com.thundermc.drops.ceremony.DropCeremonyGui;
import com.thundermc.drops.ceremony.DropCeremonyManager;
import com.thundermc.drops.command.DropsCommand;
import com.thundermc.drops.database.DropDatabase;
import com.thundermc.drops.gui.DropsGui;
import com.thundermc.drops.hook.ThunderDropsExpansion;
import com.thundermc.drops.listener.PlayerLifecycleListener;
import com.thundermc.drops.manager.DropManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.sql.SQLException;

public class ThunderDropsPlugin extends JavaPlugin {

    private Economy economy;
    private DropDatabase database;
    private DropManager dropManager;
    private DropCeremonyManager ceremonyManager;
    private DropCeremonyGui ceremonyGui;
    private DropsGui dropsGui;
    private BukkitTask autosaveTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        database = new DropDatabase(this);
        try {
            database.init();
        } catch (SQLException e) {
            getLogger().severe("No se pudo inicializar SQLite WAL para ThunderDrops: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        setupEconomy();

        dropManager = new DropManager(this);
        ceremonyManager = new DropCeremonyManager(this);
        ceremonyGui = new DropCeremonyGui(this);
        dropsGui = new DropsGui(this);

        getServer().getPluginManager().registerEvents(new PlayerLifecycleListener(this), this);
        getServer().getPluginManager().registerEvents(ceremonyManager, this);
        getServer().getPluginManager().registerEvents(ceremonyGui, this);
        getServer().getPluginManager().registerEvents(dropsGui, this);

        DropsCommand cmd = new DropsCommand(this);
        PluginCommand dropsCmd = getCommand("drops");
        if (dropsCmd != null) {
            dropsCmd.setExecutor(cmd);
            dropsCmd.setTabCompleter(cmd);
        }
        PluginCommand adminCmd = getCommand("thunderdrops");
        if (adminCmd != null) {
            adminCmd.setExecutor(cmd);
            adminCmd.setTabCompleter(cmd);
        }

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new ThunderDropsExpansion(this).register();
            getLogger().info("Expansión %thunderdrops_*% registrada en PlaceholderAPI.");
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            dropManager.getPlayerData(p.getUniqueId());
            dropManager.deliverPendingOnJoin(p);
        }

        autosaveTask = Bukkit.getScheduler().runTaskTimer(this, () -> dropManager.saveAllAsync(), 6000L, 6000L);
        getLogger().info("ThunderDrops v" + getDescription().getVersion() + " habilitado (Ceremonia 3D 4-Toques + Pity SQLite + Bóveda).");
    }

    @Override
    public void onDisable() {
        if (autosaveTask != null) autosaveTask.cancel();
        if (ceremonyManager != null) ceremonyManager.shutdown();
        if (dropManager != null) dropManager.saveAllSync();
        if (database != null) database.close();
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
        }
    }

    public Economy getEconomy() { return economy; }
    public DropDatabase getDatabase() { return database; }
    public DropManager getDropManager() { return dropManager; }
    public DropCeremonyManager getCeremonyManager() { return ceremonyManager; }
    public DropCeremonyGui getCeremonyGui() { return ceremonyGui; }
    public DropsGui getDropsGui() { return dropsGui; }
}
