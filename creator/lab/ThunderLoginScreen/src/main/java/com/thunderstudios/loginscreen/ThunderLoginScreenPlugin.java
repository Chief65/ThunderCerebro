package com.thunderstudios.loginscreen;

import com.thunderstudios.loginscreen.command.ProbarInicioDeSesionCommand;
import com.thunderstudios.loginscreen.listener.LoginScreenListener;
import com.thunderstudios.loginscreen.session.LoginSessionManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderLoginScreenPlugin extends JavaPlugin {

    private LoginSessionManager sessionManager;

    @Override
    public void onEnable() {
        this.sessionManager = new LoginSessionManager(this);
        this.sessionManager.start();

        ProbarInicioDeSesionCommand cmd = new ProbarInicioDeSesionCommand(this);
        PluginCommand pluginCmd = getCommand("probariniciodesesion");
        if (pluginCmd != null) {
            pluginCmd.setExecutor(cmd);
            pluginCmd.setTabCompleter(cmd);
        }

        getServer().getPluginManager().registerEvents(new LoginScreenListener(this), this);

        getLogger().info("ThunderLoginScreen v1.0.0 habilitado correctamente.");
    }

    @Override
    public void onDisable() {
        if (sessionManager != null) {
            sessionManager.stopAll();
        }
        getLogger().info("ThunderLoginScreen deshabilitado y sesiones restauradas.");
    }

    public LoginSessionManager getSessionManager() {
        return sessionManager;
    }
}
