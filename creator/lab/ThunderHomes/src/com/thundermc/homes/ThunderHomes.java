package com.thundermc.homes;

import com.thundermc.homes.command.HomesCommand;
import com.thundermc.homes.listener.ChatInputListener;
import com.thundermc.homes.listener.GuiListener;
import com.thundermc.homes.manager.GuiAnimationManager;
import com.thundermc.homes.manager.HomeManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderHomes extends JavaPlugin {

    private HomeManager homeManager;
    private GuiAnimationManager animationManager;
    private ChatInputListener chatInputListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.homeManager = new HomeManager(this);
        this.animationManager = new GuiAnimationManager(this);
        this.chatInputListener = new ChatInputListener(this);

        // Registrar Eventos
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(chatInputListener, this);

        // Registrar Comandos
        HomesCommand cmdExecutor = new HomesCommand(this);

        PluginCommand homesCmd = getCommand("homes");
        if (homesCmd != null) {
            homesCmd.setExecutor(cmdExecutor);
            homesCmd.setTabCompleter(cmdExecutor);
        }

        PluginCommand adminCmd = getCommand("thunderhomes");
        if (adminCmd != null) {
            adminCmd.setExecutor(cmdExecutor);
            adminCmd.setTabCompleter(cmdExecutor);
        }

        getLogger().info("ThunderHomes 1.0.0 cargado con éxito para Minecraft 1.21.11.");
    }

    @Override
    public void onDisable() {
        getLogger().info("ThunderHomes 1.0.0 deshabilitado.");
    }

    public HomeManager getHomeManager() {
        return homeManager;
    }

    public GuiAnimationManager getAnimationManager() {
        return animationManager;
    }

    public ChatInputListener getChatInputListener() {
        return chatInputListener;
    }
}
