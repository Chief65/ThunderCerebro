package com.thundermc.mining;

import com.thundermc.mining.command.MiningCommand;
import com.thundermc.mining.config.NodeConfigManager;
import com.thundermc.mining.delivery.ChristmasDeliveryManager;
import com.thundermc.mining.delivery.DeliveryGui;
import com.thundermc.mining.delivery.DeliveryListener;
import com.thundermc.mining.hook.ThunderMiningExpansion;
import com.thundermc.mining.listener.MiningListener;
import com.thundermc.mining.manager.MiningEventManager;
import com.thundermc.mining.manager.MiningManager;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderMiningPlugin extends JavaPlugin {

    private NodeConfigManager configManager;
    private MiningManager miningManager;
    private MiningEventManager eventManager;
    private ChristmasDeliveryManager deliveryManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.configManager = new NodeConfigManager(this);
        this.miningManager = new MiningManager(this);
        this.eventManager = new MiningEventManager(this);
        this.deliveryManager = new ChristmasDeliveryManager(this);

        getServer().getPluginManager().registerEvents(new MiningListener(this), this);
        getServer().getPluginManager().registerEvents(new DeliveryListener(this), this);

        PluginCommand cmd = getCommand("thundermining");
        if (cmd != null) {
            MiningCommand executor = new MiningCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        PluginCommand entregasCmd = getCommand("entregas");
        if (entregasCmd != null) {
            entregasCmd.setExecutor((sender, command, label, args) -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ItemBuilder.color("&cSolo jugadores."));
                    return true;
                }
                player.openInventory(new DeliveryGui(this, player).getInventory());
                return true;
            });
        }

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new ThunderMiningExpansion(this).register();
        }

        getLogger().info("ThunderMining habilitado correctamente.");
    }

    @Override
    public void onDisable() {
        if (eventManager != null) {
            eventManager.stopTasks();
            eventManager.stopActiveEvent(false);
        }
        if (miningManager != null) {
            miningManager.stopTasks();
            miningManager.restoreAllCooldowns();
            miningManager.saveNodesSync();
        }
        getLogger().info("ThunderMining deshabilitado y nodos restaurados.");
    }

    public NodeConfigManager getConfigManager() {
        return configManager;
    }

    public MiningManager getMiningManager() {
        return miningManager;
    }

    public MiningEventManager getEventManager() {
        return eventManager;
    }

    public ChristmasDeliveryManager getDeliveryManager() {
        return deliveryManager;
    }
}
