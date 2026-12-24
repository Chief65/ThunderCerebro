package com.thundermc.atlas.listener;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.gui.AtlasGuiManager;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;

public class AtlasListener implements Listener {

    private final ThunderAtlasPlugin plugin;

    public AtlasListener(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof AtlasGuiManager.AtlasHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        int invSize = e.getInventory().getSize();
        if (slot < 0 || slot >= invSize) return;

        if (holder.getViewType() == AtlasGuiManager.ViewType.WARPS_HUB) {
            if (slot < 45) {
                int col = slot % 9;
                int row = slot / 9;
                if (row >= 1 && row <= 4) {
                    if (col >= 1 && col <= 3) {
                        plugin.getGuiManager().openWarpsMenu(player, 0);
                    } else if (col >= 5 && col <= 7) {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                        player.closeInventory();
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (player.isOnline()) player.performCommand("pwarp");
                        });
                    }
                }
                return;
            }
            switch (slot) {
                case 49 -> {
                    player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.65f, 1.1f);
                    player.closeInventory();
                }
                case 53 -> {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.05f);
                    player.closeInventory();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (player.isOnline()) player.performCommand("menu");
                    });
                }
                default -> {}
            }
            return;
        }

        if (holder.getViewType() == AtlasGuiManager.ViewType.MAP_2D) {
            if (slot < 45) {
                AtlasZone zone = plugin.getZoneManager().getZoneByMapSlot(slot);
                if (zone != null) {
                    if (e.isRightClick()) {
                        plugin.getCinematicTourManager().startSingleZonePreview(player, zone);
                    } else {
                        plugin.getGuiManager().openWarpOptionsMenu(player, zone, 0);
                    }
                }
                return;
            }
            switch (slot) {
                case 45 -> plugin.getCinematicTourManager().startFullIntroTour(player, false);
                case 47 -> {
                    player.closeInventory();
                    plugin.getHandMapManager().giveHandMap(player);
                }
                case 49 -> {
                    if (player.hasPermission("thunderatlas.admin")) {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                        plugin.getGuiManager().openMapEditor(player, null);
                    }
                }
                case 51 -> plugin.getGuiManager().openWarpsMenu(player);
                case 53 -> {
                    player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.65f, 1.1f);
                    player.closeInventory();
                }
            }
        } else if (holder.getViewType() == AtlasGuiManager.ViewType.MAP_EDITOR) {
            if (!player.hasPermission("thunderatlas.admin")) {
                player.closeInventory();
                return;
            }
            handleEditorClick(player, holder, slot, e.isRightClick(), e.isShiftClick());
        } else if (holder.getViewType() == AtlasGuiManager.ViewType.WARP_OPTIONS) {
            AtlasZone zone = holder.getSelectedZoneId() != null
                    ? plugin.getZoneManager().getZone(holder.getSelectedZoneId())
                    : null;
            switch (slot) {
                case 19 -> {
                    if (zone == null) return;
                    var st = plugin.getTeleportEffectManager().evaluateDirectTp(player);
                    if (st.hasAccess()) {
                        plugin.getTeleportEffectManager().teleportToZone(player, zone);
                    } else if (st.meetsLevel()) {
                        if (plugin.getTeleportEffectManager().tryPurchaseTeleport(player)) {
                            plugin.getGuiManager().openWarpOptionsMenu(player, zone, holder.getPage());
                        }
                    } else {
                        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 0.95f);
                        player.sendMessage(TextUtil.color("&c✖ Necesitas &eNivel " + st.requiredLevel()
                                + " &cpara comprar el Teletransporte Directo &8(Tu nivel: &f" + st.currentLevel() + "&8)."));
                        player.sendMessage(TextUtil.color(" &7Usa el botón &eCómo Llegar &7para activar gratis las flechas guía."));
                    }
                }
                case 25 -> {
                    if (zone != null) {
                        plugin.getNavigationManager().toggleRoute(player, zone);
                    }
                }
                case 45 -> {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.0f);
                    plugin.getGuiManager().openWarpsMenu(player, holder.getPage());
                }
                case 49 -> {
                    player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.65f, 1.1f);
                    player.closeInventory();
                }
                case 53 -> {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.05f);
                    player.closeInventory();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (player.isOnline()) player.performCommand("menu");
                    });
                }
                default -> {}
            }
        } else {
            // WARPS_LIST: click en cualquier tarjeta (Filas 1..4) abre el submenú simple de opciones del warp
            if (slot < 45) {
                String zid = holder.getZoneIdAtSlot(slot);
                AtlasZone zone = zid != null ? plugin.getZoneManager().getZone(zid) : null;
                if (zone != null) {
                    plugin.getGuiManager().openWarpOptionsMenu(player, zone, holder.getPage());
                }
                return;
            }
            int totalPages = Math.max(1, (int) Math.ceil(plugin.getZoneManager().getZones().size() / 3.0));
            switch (slot) {
                case 45 -> {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.0f);
                    plugin.getGuiManager().openWarpsHubMenu(player);
                }
                case 48 -> {
                    if (holder.getPage() > 0) {
                        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.0f);
                        plugin.getGuiManager().openWarpsMenu(player, holder.getPage() - 1);
                    }
                }
                case 49 -> {
                    player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.65f, 1.1f);
                    player.closeInventory();
                }
                case 50 -> {
                    if (holder.getPage() + 1 < totalPages) {
                        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.2f);
                        plugin.getGuiManager().openWarpsMenu(player, holder.getPage() + 1);
                    }
                }
                case 53 -> {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.05f);
                    player.closeInventory();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (player.isOnline()) player.performCommand("menu");
                    });
                }
                default -> {}
            }
        }
    }

    private void handleEditorClick(Player player, AtlasGuiManager.AtlasHolder holder, int slot, boolean rightClick, boolean shiftClick) {
        String selectedId = holder.getSelectedZoneId();

        if (slot >= 45) {
            switch (slot) {
                case 45 -> {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.0f);
                    plugin.getGuiManager().openWarpsHubMenu(player);
                }
                case 47 -> {
                    if (selectedId != null) {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.8f);
                        plugin.getGuiManager().openMapEditor(player, null);
                    }
                }
                case 49 -> {
                    player.closeInventory();
                    player.sendMessage(TextUtil.color("&#FEEB00&lEDITOR ATLAS &8| &fComandos rápidos:"));
                    player.sendMessage(TextUtil.color(" &e/mapa marcar <nombre> &8- &7Crea un punto nuevo donde estás"));
                    player.sendMessage(TextUtil.color(" &e/mapa mover <id> &8- &7Actualiza el punto a tu posición actual"));
                    player.sendMessage(TextUtil.color(" &e/mapa renombrar <id> <nuevo nombre> &8- &7Cambia el nombre"));
                    player.sendMessage(TextUtil.color(" &e/mapa color <id> <gold|red|cyan|blue|green|purple|ice|gray>"));
                    player.sendMessage(TextUtil.color(" &e/mapa borrar <id> &8- &7Elimina un punto"));
                }
                case 51 -> plugin.getGuiManager().openWarpsMenu(player);
                case 53 -> {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.9f);
                    player.closeInventory();
                }
            }
            return;
        }

        AtlasZone clickedZone = plugin.getZoneManager().getZoneByMapSlot(slot);

        // Si ya había un pin seleccionado y hacemos click izquierdo sin shift -> mover / intercambiar casilla
        if (selectedId != null && !rightClick && !shiftClick) {
            AtlasZone selected = plugin.getZoneManager().getZone(selectedId);
            if (selected != null) {
                if (clickedZone != null && clickedZone.getId().equalsIgnoreCase(selected.getId())) {
                    // Deseleccionar
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.85f);
                    plugin.getGuiManager().openMapEditor(player, null);
                    return;
                }
                plugin.getZoneManager().setZoneMapSlot(selected, slot);
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
                player.sendMessage(TextUtil.color("&a✔ Pin de &" + selected.getHexColor() + selected.getName() + " &amovido al slot &e" + slot + "&a."));
                plugin.getGuiManager().openMapEditor(player, null);
                return;
            }
        }

        if (clickedZone == null) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            return;
        }

        // Shift + Click Der -> borrar punto
        if (rightClick && shiftClick) {
            String removedName = clickedZone.getName();
            String removedId = clickedZone.getId();
            plugin.getZoneManager().deleteZone(removedId);
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.9f);
            player.sendMessage(TextUtil.color("&c✖ Punto &f" + removedName + " &8(" + removedId + ") &celiminado del mapa."));
            plugin.getGuiManager().openMapEditor(player, null);
            return;
        }

        // Shift + Click Izq -> actualizar warp a la posición actual del admin
        if (!rightClick && shiftClick) {
            plugin.getZoneManager().saveWarpLocation(clickedZone, player.getLocation(), true);
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.35f);
            player.sendMessage(TextUtil.color("&a✔ Punto &" + clickedZone.getHexColor() + clickedZone.getName()
                    + " &aactualizado a tu posición (&f" + player.getLocation().getBlockX() + ", "
                    + player.getLocation().getBlockY() + ", " + player.getLocation().getBlockZ()
                    + "&a, slot &e" + clickedZone.getMapSlot() + "&a)."));
            plugin.getGuiManager().openMapEditor(player, null);
            return;
        }

        // Click Der -> teletransporte instantáneo de admin para inspeccionar
        if (rightClick) {
            player.closeInventory();
            Location dest = plugin.getZoneManager().resolveSafeWarpLocation(clickedZone);
            if (dest != null) {
                player.teleport(dest);
                player.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.25f);
                player.sendMessage(TextUtil.color("&#FEEB00&lEDITOR &8| &7Inspeccionando &" + clickedZone.getHexColor()
                        + clickedZone.getName() + " &8(ID: &f" + clickedZone.getId() + "&8)"));
            }
            return;
        }

        // Click Izq -> seleccionar pin
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.3f);
        plugin.getGuiManager().openMapEditor(player, clickedZone.getId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player player)) return;
        if (plugin.getCinematicTourManager().isInCinematic(player.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        plugin.getTeleportEffectManager().markCombat(player.getUniqueId());
        if (plugin.getTeleportEffectManager().isTeleporting(player.getUniqueId())) {
            plugin.getTeleportEffectManager().cancelTeleport(player, "Viaje cancelado al recibir daño.");
        }
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (!e.isSneaking()) return;
        Player p = e.getPlayer();
        if (plugin.getCinematicTourManager().isInCinematic(p.getUniqueId())) {
            plugin.getCinematicTourManager().stopCinematic(p, false);
        }
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (plugin.getCinematicTourManager().isInCinematic(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            plugin.getCinematicTourManager().stopCinematic(e.getPlayer(), false);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (plugin.getCinematicTourManager().isInCinematic(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        plugin.getTeleportEffectManager().cancelTeleport(p, null);
        plugin.getNavigationManager().removePlayer(p.getUniqueId());
        if (plugin.getCinematicTourManager().isInCinematic(p.getUniqueId())) {
            plugin.getCinematicTourManager().stopCinematic(p, false);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // Restauración de emergencia si hubo crash del servidor durante cinemática
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.getPlayerDataManager().applyPendingRestoreIfAny(p);

            if (plugin.getConfig().getBoolean("settings.auto-intro-on-first-join", false)
                    && !plugin.getPlayerDataManager().hasSeenIntro(p.getUniqueId())
                    && p.getWorld().getName().equalsIgnoreCase(plugin.getZoneManager().getDefaultWorldName())) {
                plugin.getCinematicTourManager().startFullIntroTour(p, true);
            }
        }, 25L);
    }
}
