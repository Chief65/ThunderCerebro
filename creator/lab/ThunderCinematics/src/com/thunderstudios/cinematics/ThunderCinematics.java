package com.thunderstudios.cinematics;

import com.thunderstudios.cinematics.api.CinematicAPI;
import com.thunderstudios.cinematics.command.CinematicCommand;
import com.thunderstudios.cinematics.engine.CinematicEngine;
import com.thunderstudios.cinematics.listener.CinematicListener;
import com.thunderstudios.cinematics.scenes.BossSummonScene;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderCinematics extends JavaPlugin {

    private static ThunderCinematics instance;
    private CinematicEngine engine;

    @Override
    public void onEnable() {
        instance = this;

        // 1. Iniciar motor
        this.engine = new CinematicEngine(this);
        this.engine.start();

        // 2. Registrar escenas por defecto
        CinematicAPI.registerScene(new BossSummonScene());

        // 3. Registrar listeners
        getServer().getPluginManager().registerEvents(new CinematicListener(this), this);

        // 4. Registrar comando
        CinematicCommand cmd = new CinematicCommand(this);
        if (getCommand("cinematic") != null) {
            getCommand("cinematic").setExecutor(cmd);
            getCommand("cinematic").setTabCompleter(cmd);
        }

        getLogger().info("ThunderCinematics v" + getDescription().getVersion() + " habilitado exitosamente.");
    }

    @Override
    public void onDisable() {
        if (engine != null) {
            engine.stop();
        }
        getLogger().info("ThunderCinematics deshabilitado.");
    }

    public static ThunderCinematics getInstance() {
        return instance;
    }

    public CinematicEngine getEngine() {
        return engine;
    }
}
