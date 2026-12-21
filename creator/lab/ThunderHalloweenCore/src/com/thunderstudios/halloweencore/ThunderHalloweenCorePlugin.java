package com.thunderstudios.halloweencore;

import com.thunderstudios.halloweencore.cinematic.DragonNpcManager;
import com.thunderstudios.halloweencore.cinematic.ValeriaCinematicManager;
import com.thunderstudios.halloweencore.command.HalloweenCommand;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.gui.HalloweenGuiManager;
import com.thunderstudios.halloweencore.harvest.DeliveryManager;
import com.thunderstudios.halloweencore.harvest.HarvestFieldListener;
import com.thunderstudios.halloweencore.harvest.HarvestFieldManager;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.listener.HalloweenEventListener;
import com.thunderstudios.halloweencore.manager.BoosterManager;
import com.thunderstudios.halloweencore.manager.CandyHuntManager;
import com.thunderstudios.halloweencore.manager.EventGameplayManager;
import com.thunderstudios.halloweencore.manager.MissionManager;
import com.thunderstudios.halloweencore.manager.NightMarketManager;
import com.thunderstudios.halloweencore.manager.TopHologramManager;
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
    private DragonNpcManager dragonNpcManager;
    private HalloweenGuiManager guiManager;
    private EventGameplayManager gameplayManager;
    private NightMarketManager nightMarketManager;
    private BoosterManager boosterManager;
    private MissionManager missionManager;
    private CandyHuntManager candyHuntManager;
    private TopHologramManager topHologramManager;
    private HarvestFieldManager harvestFieldManager;
    private DeliveryManager deliveryManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.database = new HalloweenDatabase(this);
        this.bridge = new IntegrationBridge(this);
        this.cinematicManager = new ValeriaCinematicManager(this);
        this.dragonNpcManager = new DragonNpcManager(this);
        this.guiManager = new HalloweenGuiManager(this);
        this.gameplayManager = new EventGameplayManager(this);
        this.nightMarketManager = new NightMarketManager(this);
        this.boosterManager = new BoosterManager(this);
        this.missionManager = new MissionManager(this);
        this.candyHuntManager = new CandyHuntManager(this);
        this.topHologramManager = new TopHologramManager(this);
        this.harvestFieldManager = new HarvestFieldManager(this);
        this.deliveryManager = new DeliveryManager(this);

        HalloweenCommand cmd = new HalloweenCommand(this);
        PluginCommand pCmd = getCommand("halloween");
        if (pCmd != null) {
            pCmd.setExecutor(cmd);
            pCmd.setTabCompleter(cmd);
        }
        PluginCommand marketCmd = getCommand("halloweenmarket");
        if (marketCmd != null) {
            marketCmd.setExecutor(cmd);
            marketCmd.setTabCompleter(cmd);
        }

        getServer().getPluginManager().registerEvents(new HalloweenEventListener(this), this);
        getServer().getPluginManager().registerEvents(new HarvestFieldListener(this, harvestFieldManager), this);
        registerFancyNpcsHook();
        registerExcellentCratesHook();

        this.gameplayManager.startTasks();
        this.candyHuntManager.startTasks();
        this.topHologramManager.startTasks();
        this.harvestFieldManager.startTasks();

        // Reload ItemEdit cache once all plugins finish loading
        Bukkit.getScheduler().runTaskLater(this, () -> {
            bridge.setupVault();
            bridge.reloadServerItemsCache();
            for (org.bukkit.entity.Player p : Bukkit.getOnlinePlayers()) {
                processSoulsRefund(p);
            }
        }, 40L);

        getLogger().info("ThunderHalloweenCore v1.0.0 habilitado correctamente.");
    }

    public void processSoulsRefund(org.bukkit.entity.Player player) {
        if (player == null || !player.isOnline() || database == null || bridge == null) return;
        long refund = database.claimPendingSoulsRefund(player.getUniqueId());
        if (refund <= 0L) return;
        int amount = (int) Math.min(Integer.MAX_VALUE, refund);
        bridge.giveSouls(player, amount);
        String prefix = com.thunderstudios.halloweencore.util.ColorUtil.color(
                getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r"));
        player.sendMessage(com.thunderstudios.halloweencore.util.ColorUtil.color(
                prefix + "&aSe te han devuelto &3" + com.thunderstudios.halloweencore.util.ColorUtil.formatNum(amount)
                        + " Almas &ade tus donaciones al evento."));
        getLogger().info("[SoulsRefund] Devueltas " + amount + " almas a " + player.getName());
    }

    @Override
    public void onDisable() {
        if (cinematicManager != null) {
            cinematicManager.shutdownAll();
        }
        if (gameplayManager != null) {
            gameplayManager.stopTasks();
        }
        if (candyHuntManager != null) {
            candyHuntManager.stopTasks();
        }
        if (topHologramManager != null) {
            topHologramManager.stopTasks();
        }
        if (harvestFieldManager != null) {
            harvestFieldManager.stopTasks();
        }
        if (deliveryManager != null) {
            deliveryManager.clearAll();
        }
        if (boosterManager != null) {
            boosterManager.shutdown();
        }
        if (database != null) {
            database.flushAllSync();
        }
    }

    public void reloadCore() {
        reloadConfig();
        database.reloadNodesFromDb();
        bridge.setupVault();
        bridge.reloadServerItemsCache();
        nightMarketManager.reloadCatalogAndState();
        gameplayManager.startTasks();
        candyHuntManager.startTasks();
        topHologramManager.startTasks();
        harvestFieldManager.loadZones();
        harvestFieldManager.startTasks();
        deliveryManager.clearAll();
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
                            } else if (npcName != null && (npcName.equalsIgnoreCase("Dragonmil65")
                                    || npcName.equalsIgnoreCase("dragon_prisionero"))) {
                                Player player = (Player) getPlayerMethod.invoke(event);
                                if (player != null) {
                                    Bukkit.getScheduler().runTask(this, () -> dragonNpcManager.handleInteract(player));
                                }
                            } else if (npcName != null && npcName.equalsIgnoreCase(
                                    getConfig().getString("deliveries.npc-name", "Entregas"))) {
                                Player player = (Player) getPlayerMethod.invoke(event);
                                if (player != null) {
                                    Bukkit.getScheduler().runTask(this, () -> guiManager.openDeliveriesMenu(player));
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

    @SuppressWarnings("unchecked")
    private void registerExcellentCratesHook() {
        try {
            Class<? extends Event> openEventClass = (Class<? extends Event>) Class.forName(
                    "su.nightexpress.excellentcrates.api.event.CrateOpenEvent");
            Class<? extends Event> rewardEventClass = (Class<? extends Event>) Class.forName(
                    "su.nightexpress.excellentcrates.api.event.CrateObtainRewardEvent");
            Method getCrateMethod = openEventClass.getMethod("getCrate");
            Method getPlayerMethod = openEventClass.getMethod("getPlayer");
            Method rewardGetCrateMethod = rewardEventClass.getMethod("getCrate");
            Method rewardGetPlayerMethod = rewardEventClass.getMethod("getPlayer");
            final java.util.Map<java.util.UUID, Long> lastCountMs = new java.util.concurrent.ConcurrentHashMap<>();

            java.util.function.BiConsumer<Object, Player> countOpen = (crate, p) -> {
                if (crate == null || p == null) return;
                try {
                    String crateId = (String) crate.getClass().getMethod("getId").invoke(crate);
                    if (crateId != null && crateId.toLowerCase(java.util.Locale.ROOT).contains("halloween")) {
                        long now = System.currentTimeMillis();
                        Long prev = lastCountMs.get(p.getUniqueId());
                        if (prev != null && (now - prev) < 1500L) return;
                        lastCountMs.put(p.getUniqueId(), now);
                        HalloweenDatabase.PlayerStats st = database.getOrCreateStats(p.getUniqueId(), p.getName());
                        st.crateOpens += 1;
                        database.savePlayerAsync(st);
                    }
                } catch (Throwable ignored) {}
            };

            Bukkit.getPluginManager().registerEvent(
                    openEventClass,
                    new Listener() {},
                    EventPriority.MONITOR,
                    (listener, event) -> {
                        if (!openEventClass.isInstance(event)) return;
                        try {
                            countOpen.accept(getCrateMethod.invoke(event), (Player) getPlayerMethod.invoke(event));
                        } catch (Throwable ignored) {}
                    },
                    this,
                    true
            );
            Bukkit.getPluginManager().registerEvent(
                    rewardEventClass,
                    new Listener() {},
                    EventPriority.MONITOR,
                    (listener, event) -> {
                        if (!rewardEventClass.isInstance(event)) return;
                        try {
                            countOpen.accept(rewardGetCrateMethod.invoke(event), (Player) rewardGetPlayerMethod.invoke(event));
                        } catch (Throwable ignored) {}
                    },
                    this,
                    true
            );
            getLogger().info("Enlace nativo con ExcellentCrates (CrateOpenEvent + CrateObtainRewardEvent -> halloween) registrado.");
        } catch (ClassNotFoundException ignored) {
            getLogger().info("ExcellentCrates no detectado para hook directo de misiones.");
        } catch (Throwable t) {
            getLogger().warning("Error enlazando ExcellentCrates: " + t.getMessage());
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

    public BoosterManager getBoosterManager() {
        return boosterManager;
    }

    public MissionManager getMissionManager() {
        return missionManager;
    }

    public DragonNpcManager getDragonNpcManager() {
        return dragonNpcManager;
    }

    public TopHologramManager getTopHologramManager() {
        return topHologramManager;
    }

    public CandyHuntManager getCandyHuntManager() {
        return candyHuntManager;
    }

    public HarvestFieldManager getHarvestFieldManager() {
        return harvestFieldManager;
    }

    public DeliveryManager getDeliveryManager() {
        return deliveryManager;
    }
}
