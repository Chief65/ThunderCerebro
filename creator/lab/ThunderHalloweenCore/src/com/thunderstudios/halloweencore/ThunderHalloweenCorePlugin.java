package com.thunderstudios.halloweencore;

import com.thunderstudios.halloweencore.cinematic.ValeriaCinematicManager;
import com.thunderstudios.halloweencore.command.HalloweenCommand;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.gui.HalloweenGuiManager;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.listener.HalloweenEventListener;
import com.thunderstudios.halloweencore.manager.EventGameplayManager;
import com.thunderstudios.halloweencore.manager.NightMarketManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;

public class ThunderHalloweenCorePlugin extends JavaPlugin {

    private HalloweenDatabase database;
    private IntegrationBridge bridge;
    private ValeriaCinematicManager cinematicManager;
    private HalloweenGuiManager guiManager;
    private EventGameplayManager gameplayManager;
    private NightMarketManager nightMarketManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.database = new HalloweenDatabase(this);
        this.bridge = new IntegrationBridge(this);
        this.cinematicManager = new ValeriaCinematicManager(this);
        this.guiManager = new HalloweenGuiManager(this);
        this.gameplayManager = new EventGameplayManager(this);
        this.nightMarketManager = new NightMarketManager(this);

        HalloweenCommand cmd = new HalloweenCommand(this);
        PluginCommand pCmd = getCommand("halloween");
        if (pCmd != null) {
            pCmd.setExecutor(cmd);
            pCmd.setTabCompleter(cmd);
        }

        getServer().getPluginManager().registerEvents(new HalloweenEventListener(this), this);
        registerFancyNpcsHook();

        this.gameplayManager.startTasks();

        // Reload ItemEdit cache once all plugins finish loading
        Bukkit.getScheduler().runTaskLater(this, () -> {
            bridge.setupVault();
            bridge.reloadServerItemsCache();
        }, 40L);

        getLogger().info("ThunderHalloweenCore v1.0.0 habilitado correctamente.");
    }

    @Override
    public void onDisable() {
        if (cinematicManager != null) {
            cinematicManager.shutdownAll();
        }
        if (gameplayManager != null) {
            gameplayManager.stopTasks();
        }
        if (database != null) {
            database.flushAllSync();
        }
    }

    public void reloadCore() {
        reloadConfig();
        bridge.setupVault();
        bridge.reloadServerItemsCache();
        nightMarketManager.reloadCatalogAndState();
        gameplayManager.startTasks();
    }

    @SuppressWarnings("unchecked")
    private void registerFancyNpcsHook() {
        try {
            Class<? extends Event> eventClass = (Class<? extends Event>) Class.forName("de.oliver.fancynpcs.api.events.NpcInteractEvent");
            Method getNpcMethod = eventClass.getMethod("getNpc");
            Method getPlayerMethod = eventClass.getMethod("getPlayer");

            Bukkit.getPluginManager().registerEvent(
                    eventClass,
                    new Listener() {},
                    EventPriority.NORMAL,
                    (listener, event) -> {
                        if (!eventClass.isInstance(event)) return;
                        try {
                            Object npc = getNpcMethod.invoke(event);
                            if (npc == null) return;
                            Method getData = npc.getClass().getMethod("getData");
                            Object data = getData.invoke(npc);
                            if (data == null) return;
                            Method getName = data.getClass().getMethod("getName");
                            String npcName = (String) getName.invoke(data);
                            String targetName = getConfig().getString("valeria.npc-name", "Valeria");

                            if (npcName != null && npcName.equalsIgnoreCase(targetName)) {
                                Player player = (Player) getPlayerMethod.invoke(event);
                                if (player != null) {
                                    Bukkit.getScheduler().runTask(this, () -> cinematicManager.handleValeriaInteract(player));
                                }
                            }
                        } catch (Throwable ignored) {}
                    },
                    this,
                    true
            );
            getLogger().info("Enlace nativo con FancyNpcs (NpcInteractEvent -> Valeria) registrado.");
        } catch (ClassNotFoundException ignored) {
            getLogger().info("FancyNpcs no detectado para hook directo; usa /halloween npcclick.");
        } catch (Throwable t) {
            getLogger().warning("No se pudo registrar hook de FancyNpcs: " + t.getMessage());
        }
    }

    public HalloweenDatabase getDatabase() {
        return database;
    }

    public IntegrationBridge getBridge() {
        return bridge;
    }

    public ValeriaCinematicManager getCinematicManager() {
        return cinematicManager;
    }

    public HalloweenGuiManager getGuiManager() {
        return guiManager;
    }

    public EventGameplayManager getGameplayManager() {
        return gameplayManager;
    }

    public NightMarketManager getNightMarketManager() {
        return nightMarketManager;
    }
}
