package com.thundermc.menu;

import com.thundermc.menu.command.MenuCommand;
import com.thundermc.menu.gui.GeneralMenuGui;
import com.thundermc.menu.util.MenuUiUtil;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderMenuPlugin extends JavaPlugin {

    private GeneralMenuGui generalMenuGui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        generalMenuGui = new GeneralMenuGui(this);
        getServer().getPluginManager().registerEvents(generalMenuGui, this);

        MenuCommand cmd = new MenuCommand(this);
        for (String name : new String[]{"menu", "perfil", "thundermenu"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }

        getLogger().info("ThunderMenu v" + getDescription().getVersion() + " habilitado (Menú General 2 Páginas Pixelart 3x4 + Mi Perfil).");
    }

    @Override
    public void onDisable() {
        if (generalMenuGui != null) generalMenuGui.shutdown();
    }

    public void reloadMenuCore() {
        reloadConfig();
        MenuUiUtil.clearCaches();
    }

    public GeneralMenuGui getGeneralMenuGui() {
        return generalMenuGui;
    }

    public String getPrefix() {
        return getConfig().getString("settings.prefix", "&8[&#FEEB00&lThunderMC&8] &r");
    }
}
