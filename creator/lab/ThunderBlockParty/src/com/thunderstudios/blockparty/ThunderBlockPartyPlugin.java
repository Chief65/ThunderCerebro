package com.thunderstudios.blockparty;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderBlockPartyPlugin extends JavaPlugin {

    private BlockPartyManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.manager = new BlockPartyManager(this);

        BlockPartyCommand cmdExecutor = new BlockPartyCommand(manager);
        registerCmd("touchminigame", cmdExecutor);
        registerCmd("pos1", cmdExecutor);
        registerCmd("pos2", cmdExecutor);

        getServer().getPluginManager().registerEvents(new BlockPartyListener(manager), this);
        getLogger().info("ThunderBlockParty v1.0.0 habilitado correctamente.");
    }

    private void registerCmd(String name, BlockPartyCommand executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (manager != null && manager.isRunning()) {
            manager.stopMinigame("Reinicio o apagado del servidor");
        }
    }
}
