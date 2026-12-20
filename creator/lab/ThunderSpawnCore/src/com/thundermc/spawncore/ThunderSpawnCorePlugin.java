package com.thundermc.spawncore;

import com.thundermc.spawncore.command.SpawnCoreCommand;
import com.thundermc.spawncore.module.PointsHologramModule;
import com.thundermc.spawncore.module.SpawnModule;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public class ThunderSpawnCorePlugin extends JavaPlugin {

    private final List<SpawnModule> modules = new ArrayList<>();
    private PointsHologramModule pointsModule;
    private String prefix;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        prefix = getConfig().getString("settings.prefix", "&8[&#FEEB00&lSpawnCore&8] &r");

        pointsModule = new PointsHologramModule(this);
        if (getConfig().getBoolean("modules.points-holograms", true)) {
            modules.add(pointsModule);
        }

        for (SpawnModule module : modules) {
            try {
                module.enable();
            } catch (Throwable t) {
                getLogger().severe("Error habilitando módulo " + module.getId() + ": " + t.getMessage());
            }
        }

        SpawnCoreCommand cmd = new SpawnCoreCommand(this);
        PluginCommand pc = getCommand("spawncore");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        getLogger().info("ThunderSpawnCore v" + getDescription().getVersion() + " habilitado (" + modules.size() + " módulo(s) activos).");
    }

    @Override
    public void onDisable() {
        for (SpawnModule module : modules) {
            try {
                module.disable();
            } catch (Throwable ignored) {
            }
        }
        modules.clear();
    }

    public void reloadCore() {
        reloadConfig();
        prefix = getConfig().getString("settings.prefix", "&8[&#FEEB00&lSpawnCore&8] &r");
        for (SpawnModule module : modules) {
            module.reload();
        }
    }

    public PointsHologramModule getPointsModule() {
        return pointsModule;
    }

    public String getPrefix() {
        return prefix;
    }
}
