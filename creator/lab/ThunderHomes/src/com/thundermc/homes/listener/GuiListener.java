package com.thundermc.homes.listener;

import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.gui.ConfirmDeleteGui;
import com.thundermc.homes.gui.HomesGui;
import com.thundermc.homes.model.HomeSlotConfig;
import com.thundermc.homes.util.ColorUtil;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryHolder;

public class GuiListener implements Listener {

    private final ThunderHomes plugin;

    public GuiListener(ThunderHomes plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof HomesGui homesGui) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;

            int rawSlot = event.getRawSlot();
            if (rawSlot < 0 || rawSlot >= event.getInventory().getSize()) return;

            // Bloquear clics mientras dura la animación
            if (plugin.getAnimationManager().isAnimating(player.getUniqueId())) return;

            int closeSlot = plugin.getConfig().getInt("footer.close-button.slot", 40);
            if (rawSlot == closeSlot) {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.0f);
                return;
            }

            // Hogar establecido
            String homeName = homesGui.getHomeAtSlot(rawSlot);
            if (homeName != null) {
                if (event.isLeftClick()) {
                    player.closeInventory();
                    plugin.getHomeManager().teleportPlayerHome(player, homeName);
                } else if (event.isRightClick()) {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.0f);
                    ConfirmDeleteGui confirmGui = new ConfirmDeleteGui(plugin, player, homeName);
                    player.openInventory(confirmGui.getInventory());
                }
                return;
            }

            // Hogar disponible
            if (homesGui.isAvailableSlot(rawSlot)) {
                boolean promptChat = plugin.getConfig().getBoolean("creation.prompt-chat", true);
                if (promptChat) {
                    player.closeInventory();
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 1.0f);
                    plugin.getChatInputListener().startWaitingInput(player);
                } else {
                    int nextNum = plugin.getHomeManager().getPlayerHomes(player).size() + 1;
                    String defPrefix = plugin.getConfig().getString("creation.default-prefix", "home");
                    String autoName = defPrefix + nextNum;
                    plugin.getHomeManager().setPlayerHome(player, autoName);
                    plugin.getAnimationManager().openAnimated(player);
                }
                return;
            }

            // Hogar bloqueado
            if (homesGui.isLockedSlot(rawSlot)) {
                HomeSlotConfig config = homesGui.getSlotConfig(rawSlot);
                String rank = config != null ? config.getRankDisplayName() : "Rango Superior";
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);

                String prefix = plugin.getConfig().getString("messages.prefix", "&#FFF000&lTHUNDERMC &8▶ ");
                String lockedMsg = plugin.getConfig().getString("messages.locked", "&c✘ Oof, necesitas el rango {rank} &cpara poder desbloquear este hogar.")
                        .replace("{rank}", rank);
                player.sendMessage(ColorUtil.color(prefix + lockedMsg));
            }
            return;
        }

        if (holder instanceof ConfirmDeleteGui confirmGui) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;

            int rawSlot = event.getRawSlot();
            int acceptSlot = plugin.getConfig().getInt("confirmation-menu.accept-slot", 15);
            int cancelSlot = plugin.getConfig().getInt("confirmation-menu.cancel-slot", 11);

            if (rawSlot == acceptSlot) {
                String homeName = confirmGui.getHomeName();
                plugin.getHomeManager().deletePlayerHome(player, homeName);

                String prefix = plugin.getConfig().getString("messages.prefix", "&#FFF000&lTHUNDERMC &8▶ ");
                String deletedMsg = plugin.getConfig().getString("messages.deleted", "&c✘ Hogar &f{home} &celiminado correctamente.")
                        .replace("{home}", homeName);
                player.sendMessage(ColorUtil.color(prefix + deletedMsg));

                plugin.getAnimationManager().openAnimated(player);
            } else if (rawSlot == cancelSlot) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.0f);
                plugin.getAnimationManager().openAnimated(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof HomesGui || holder instanceof ConfirmDeleteGui) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof HomesGui) {
            plugin.getAnimationManager().cancelAnimation(event.getPlayer().getUniqueId());
        }
    }
}
