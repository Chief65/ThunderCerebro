package com.thundermc.itemdrop;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class ThunderItemDrop extends JavaPlugin {

    private ItemDatabaseManager databaseManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.databaseManager = new ItemDatabaseManager(this);
        this.databaseManager.load();

        PluginCommand cmd = getCommand("itemdrop");
        if (cmd != null) {
            ItemDropCommand executor = new ItemDropCommand(this, databaseManager);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getServer().getPluginManager().registerEvents(new DropMenuListener(this, databaseManager), this);
        getLogger().info("ThunderItemDrop habilitado. Items en base de datos: " + databaseManager.getItemCount());
    }

    @Override
    public void onDisable() {
        if (databaseManager != null) {
            databaseManager.flushSync();
        }
    }
}
