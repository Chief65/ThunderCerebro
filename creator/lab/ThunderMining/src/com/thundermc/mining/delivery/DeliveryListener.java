package com.thundermc.mining.delivery;

import com.thundermc.mining.ThunderMiningPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

public class DeliveryListener implements Listener {

    private final ThunderMiningPlugin plugin;

    public DeliveryListener(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof DeliveryGui gui)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        int rawSlot = event.getRawSlot();
        for (int i = 0; i < DeliveryGui.CONTRACT_SLOTS.length; i++) {
            if (DeliveryGui.CONTRACT_SLOTS[i] == rawSlot) {
                plugin.getDeliveryManager().tryDeliver(player, i);
                gui.render(player);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof DeliveryGui) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractNpc(PlayerInteractEntityEvent event) {
        String npcKeyword = plugin.getConfig().getString("deliveries.npc-name", "Entregas");
        if (npcKeyword.isEmpty()) return;
        String customName = event.getRightClicked().getName();
        if (customName != null && customName.toLowerCase().contains(npcKeyword.toLowerCase())) {
            event.setCancelled(true);
            event.getPlayer().openInventory(new DeliveryGui(plugin, event.getPlayer()).getInventory());
        }
    }
}
