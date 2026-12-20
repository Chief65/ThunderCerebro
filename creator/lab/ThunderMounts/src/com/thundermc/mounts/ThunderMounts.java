package com.thundermc.mounts;

import com.thundermc.mounts.command.MountCommand;
import com.thundermc.mounts.listener.MountListener;
import com.thundermc.mounts.manager.MountManager;
import com.thundermc.mounts.manager.ShowroomManager;
import com.thundermc.mounts.util.EconomyBridge;
import com.thundermc.mounts.util.TextUtil;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderMounts extends JavaPlugin {

    private EconomyBridge economyBridge;
    private MountManager mountManager;
    private ShowroomManager showroomManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        String sapphireId = getConfig().getString("economy.sapphires-currency-id", "zafiros");
        this.economyBridge = new EconomyBridge(sapphireId);
        this.mountManager = new MountManager(this);
        this.showroomManager = new ShowroomManager(this);

        getServer().getPluginManager().registerEvents(new MountListener(this), this);

        MountCommand cmd = new MountCommand(this);
        if (getCommand("mount") != null) {
            getCommand("mount").setExecutor(cmd);
            getCommand("mount").setTabCompleter(cmd);
        }

        getLogger().info("ThunderMounts v2.0.0 habilitado (Vault=" + economyBridge.hasVault()
                + ", Zafiros=" + economyBridge.hasZafirosApi() + ").");
    }

    @Override
    public void onDisable() {
        if (showroomManager != null) showroomManager.shutdown();
        if (mountManager != null) mountManager.cleanup();
        getLogger().info("ThunderMounts deshabilitado.");
    }

    public EconomyBridge getEconomyBridge() { return economyBridge; }
    public MountManager getMountManager() { return mountManager; }
    public ShowroomManager getShowroomManager() { return showroomManager; }

    public String getMessage(String key) {
        String prefix = getConfig().getString("messages.prefix", "&#FEEB00&lMONTURAS &8| &r");
        String msg = getConfig().getString("messages." + key, "");
        return TextUtil.color(prefix + msg);
    }
}
