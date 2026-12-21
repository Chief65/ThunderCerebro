package com.thunderstudios.halloweencore.listener;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.gui.HalloweenGuiManager;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;

public class HalloweenEventListener implements Listener {

    private final ThunderHalloweenCorePlugin plugin;

    public HalloweenEventListener(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ==================== 1. MENUS GUI ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (!(topHolder instanceof HalloweenGuiManager.HalloweenMenuHolder menuHolder)) return;

        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        plugin.getGuiManager().handleMenuClick(player, menuHolder, event.getSlot(), event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (topHolder instanceof HalloweenGuiManager.HalloweenMenuHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== 2. CINEMATICA DE VALERIA ====================

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (plugin.getBoosterManager() != null) {
            plugin.getBoosterManager().handlePlayerJoin(event.getPlayer());
        }
        if (plugin.getTopHologramManager() != null) {
            plugin.getTopHologramManager().cachePlayerSkin(event.getPlayer());
        }
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.processSoulsRefund(event.getPlayer()), 20L);
    }

    @EventHandler
    public void onBoosterInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (plugin.getBoosterManager() != null
                && plugin.getBoosterManager().tryActivateBooster(event.getPlayer(), event.getItem())) {
            event.setCancelled(true);
            return;
        }
        org.bukkit.inventory.ItemStack hand = event.getItem();
        if (hand != null && !hand.getType().isAir()) {
            String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
            String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
            if (plugin.getBridge().matchesServerItem(hand, fragId)
                    || plugin.getBridge().matchesServerItem(hand, essId)) {
                event.setCancelled(true);
                Player p = event.getPlayer();
                long now = System.currentTimeMillis();
                Long last = eventItemActionBarCooldown.get(p.getUniqueId());
                if (last == null || (now - last) >= 2000L) {
                    eventItemActionBarCooldown.put(p.getUniqueId(), now);
                    p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, 1.6f);
                    p.sendActionBar(com.thunderstudios.halloweencore.util.ColorUtil.component(
                            "&#FF6A00🎃 &6Usa este objeto en &e&l/halloweenmarket"));
                }
            }
        }
    }

    private final java.util.Map<java.util.UUID, Long> eventItemActionBarCooldown = new java.util.concurrent.ConcurrentHashMap<>();

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (plugin.getCinematicManager().isInCinematic(p.getUniqueId())) {
            plugin.getCinematicManager().stopCinematic(p, false);
        }
    }

    @EventHandler
    public void onPlayerSneakInCinematic(PlayerToggleSneakEvent event) {
        Player p = event.getPlayer();
        if (event.isSneaking() && plugin.getCinematicManager().isInCinematic(p.getUniqueId())) {
            // Permite saltar la cinemática con SHIFT y abrir directamente el menú de Valeria
            plugin.getCinematicManager().stopCinematic(p, true);
        }
    }

    // ==================== 3. COFRES DE HALLOWEEN ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onCandyWandInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (plugin.getCandyHuntManager() != null
                && plugin.getCandyHuntManager().isWand(event.getItem())
                && player.hasPermission("thunderhalloween.admin")) {
            Block clicked = event.getClickedBlock();
            if (clicked != null && (event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.LEFT_CLICK_BLOCK)) {
                event.setCancelled(true);
                plugin.getCandyHuntManager().handleWandClick(player, clicked, event.getAction() == Action.LEFT_CLICK_BLOCK);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChestInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        if (plugin.getCandyHuntManager() != null) {
            if (plugin.getCandyHuntManager().isGuideBlock(clicked)) {
                event.setCancelled(true);
                plugin.getGuiManager().openCandyGuideMenu(event.getPlayer());
                return;
            }
            if (plugin.getCandyHuntManager().handleCandyInteract(event.getPlayer(), clicked)) {
                event.setCancelled(true);
                return;
            }
        }

        if (plugin.getGameplayManager().handleChestInteract(event.getPlayer(), clicked)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChestBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        if (plugin.getDatabase().getCandyAt(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()) != null) {
            if (!event.getPlayer().hasPermission("thunderhalloween.admin")) {
                event.setCancelled(true);
            }
            return;
        }
        if (plugin.getDatabase().getChestAt(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()) != null) {
            if (!event.getPlayer().hasPermission("thunderhalloween.admin")) {
                event.setCancelled(true);
            }
        }
    }

    // ==================== 4. COMBATE Y MUERTE DE MOBS Y JEFE ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Player attacker = resolvePlayerAttacker(event.getDamager());
        if (attacker == null) return;

        Entity victim = event.getEntity();
        if (plugin.getGameplayManager().isBossEntity(victim)) {
            plugin.getGameplayManager().recordBossDamage(attacker, Math.max(1.0, event.getFinalDamage()));
        } else if (plugin.getGameplayManager().isBossActiveNow()
                && victim instanceof LivingEntity le && plugin.getGameplayManager().isEventMythicMob(le)) {
            String name = le.getCustomName();
            if (name != null && name.toLowerCase().contains("minion calabaza")) {
                // Dañar minions del jefe cuenta como aporte solo mientras el jefe está activo (no en campamentos)
                plugin.getGameplayManager().recordBossDamage(attacker, Math.max(5.0, event.getFinalDamage()));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();

        if (plugin.getGameplayManager().isBossEntity(entity)) {
            plugin.getGameplayManager().handleBossVictory(killer);
            return;
        }

        if (killer != null && plugin.getGameplayManager().isEventMythicMob(entity)) {
            plugin.getGameplayManager().handleEventMobKill(killer, entity);
        }
    }

    private Player resolvePlayerAttacker(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) {
            return p;
        }
        if (damager instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player p) {
            return p;
        }
        return null;
    }
}
