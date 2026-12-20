package com.thundermc.mounts.listener;

import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import com.thundermc.mounts.ThunderMounts;
import com.thundermc.mounts.gui.MountGui;
import com.thundermc.mounts.model.ActiveMount;
import com.thundermc.mounts.model.MountData;
import com.thundermc.mounts.model.MountSkin;
import com.thundermc.mounts.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.AbstractHorseInventory;
import org.bukkit.inventory.EquipmentSlot;

public class MountListener implements Listener {

    private final ThunderMounts plugin;

    public MountListener(ThunderMounts plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        // Bloquear manipulacion de inventario mientras esta en el Showroom (salvo si abrio el Armario GUI)
        if (!(event.getInventory().getHolder() instanceof MountGui.MountGuiHolder holder)) {
            if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
                event.setCancelled(true);
            }
            return;
        }

        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= MountGui.GUI_SIZE) return;

        String action = holder.getAction(slot);
        if (action == null) return;

        if (action.equals("CLOSE")) {
            player.closeInventory();
            player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.7f, 1.0f);
            return;
        }
        if (action.equals("OPEN_MAIN")) {
            if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
                player.closeInventory();
            } else {
                MountGui.openMain(player, plugin);
            }
            return;
        }
        if (action.equals("OPEN_WARDROBE")) {
            MountGui.openSkins(player, plugin);
            return;
        }
        if (action.equals("OPEN_SHOWROOM")) {
            if (event.isRightClick() && holder.getViewType() == MountGui.ViewType.MAIN_STABLE) {
                MountGui.openSkins(player, plugin);
            } else {
                player.closeInventory();
                plugin.getShowroomManager().enterShowroom(player, null);
            }
            return;
        }
        if (action.equals("TOGGLE_SUMMON")) {
            if (plugin.getMountManager().hasActiveMount(player)) {
                plugin.getMountManager().despawnMount(player, true);
                MountGui.openMain(player, plugin);
            } else {
                player.closeInventory();
                plugin.getMountManager().spawnMount(player);
            }
            return;
        }
        if (action.equals("UPGRADE_LEVEL")) {
            plugin.getMountManager().upgradeLevel(player);
            MountGui.openMain(player, plugin);
            return;
        }
        if (action.startsWith("SKIN:")) {
            MountSkin skin = MountSkin.fromId(action.substring(5));
            MountData data = plugin.getMountManager().getMountData(player);
            if (event.isRightClick() || !data.hasUnlockedSkin(skin)) {
                player.closeInventory();
                plugin.getShowroomManager().enterShowroom(player, skin);
            } else {
                data.setSelectedSkin(skin);
                plugin.getMountManager().saveDataAsync();
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.35f);
                player.sendMessage(TextUtil.color("&#FEEB00&lMONTURAS &8| &a✔ Skin &" + skin.getRarity().getHex()
                        + "&l" + skin.getDisplayName() + " &aequipada."));
                if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
                    player.closeInventory();
                    plugin.getShowroomManager().enterShowroom(player, skin);
                } else {
                    MountGui.openSkins(player, plugin);
                }
            }
        }
    }

    // ==================== CONTROLES INTERACTIVOS DEL SHOWROOM 3D ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player p = event.getPlayer();
        if (!plugin.getShowroomManager().isInShowroom(p.getUniqueId())) return;

        event.setCancelled(true);
        Action a = event.getAction();
        if (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK
                || a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK) {
            plugin.getShowroomManager().handleScreenClick(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onStartSpectating(PlayerStartSpectatingEntityEvent event) {
        Player p = event.getPlayer();
        if (!plugin.getShowroomManager().isInShowroom(p.getUniqueId())) return;
        event.setCancelled(true);
        plugin.getShowroomManager().handleScreenClick(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player p = event.getPlayer();
        if (plugin.getShowroomManager().isInShowroom(p.getUniqueId())) {
            plugin.getShowroomManager().exitShowroom(p, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onArmSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = event.getPlayer();
        if (!plugin.getShowroomManager().isInShowroom(p.getUniqueId())) return;
        plugin.getShowroomManager().handleScreenClick(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.getShowroomManager().isInShowroom(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (plugin.getShowroomManager().isInShowroom(p.getUniqueId())) {
            event.setCancelled(true);
            plugin.getShowroomManager().recalibrateView(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShowroomDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && plugin.getShowroomManager().isInShowroom(p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // ==================== PROTECCION ANTI-ROBO Y ANTI-DUPE DE MONTURAS ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
            plugin.getShowroomManager().exitShowroom(player, true);
            return;
        }
        ActiveMount am = plugin.getMountManager().getActiveMount(player);
        if (am != null && am.getEntity().equals(event.getDismounted())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (plugin.getMountManager().hasActiveMount(player)) {
                    plugin.getMountManager().despawnMount(player, true);
                }
            });
        }
    }

    /** Evita abrir el inventario del caballo para impedir extraer/duplicar la armadura o silla */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpenHorseInventory(InventoryOpenEvent event) {
        if (!(event.getInventory() instanceof AbstractHorseInventory horseInv)) return;
        if (horseInv.getHolder() instanceof Entity holderEntity) {
            ActiveMount am = plugin.getMountManager().getMountByEntity(holderEntity);
            if (am != null) {
                event.setCancelled(true);
                if (event.getPlayer() instanceof Player p) {
                    p.sendActionBar(TextUtil.component("&7Usa &e/montura &7para gestionar tu corcel y armadura."));
                }
            }
        }
    }

    /** Cero drops si la montura muere en combate (elimina cualquier dupe de armadura de diamante/silla) */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMountDeath(EntityDeathEvent event) {
        ActiveMount am = plugin.getMountManager().getMountByEntity(event.getEntity());
        if (am != null) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            plugin.getMountManager().handleMountDeath(am);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityMount(EntityMountEvent event) {
        ActiveMount am = plugin.getMountManager().getMountByEntity(event.getMount());
        if (am != null && !event.getEntity().getUniqueId().equals(am.getPlayerUuid())) {
            event.setCancelled(true);
            if (event.getEntity() instanceof Player intruder) {
                intruder.sendMessage(TextUtil.color("&c&l¡ALTO! &7Este corcel no te pertenece."));
                intruder.playSound(intruder.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        ActiveMount am = plugin.getMountManager().getMountByEntity(event.getVehicle());
        if (am != null && !event.getEntered().getUniqueId().equals(am.getPlayerUuid())) {
            event.setCancelled(true);
            if (event.getEntered() instanceof Player intruder) {
                intruder.sendMessage(TextUtil.color("&c&l¡ALTO! &7Este corcel no te pertenece."));
                intruder.playSound(intruder.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (plugin.getShowroomManager().isInShowroom(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        ActiveMount am = plugin.getMountManager().getMountByEntity(event.getRightClicked());
        if (am != null && !event.getPlayer().getUniqueId().equals(am.getPlayerUuid())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(TextUtil.color("&c&l¡ALTO! &7Este corcel no te pertenece."));
            event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        plugin.getMountManager().despawnMount(p, false);
        if (plugin.getShowroomManager().isInShowroom(p.getUniqueId())) {
            plugin.getShowroomManager().exitShowroom(p, true);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                plugin.getShowroomManager().restoreIfCrashed(p);
            }
        }, 15L);
    }
}
