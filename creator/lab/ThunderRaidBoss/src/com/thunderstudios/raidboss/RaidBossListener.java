package com.thunderstudios.raidboss;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Locale;

public class RaidBossListener implements Listener {

    private final RaidBossManager manager;

    public RaidBossListener(RaidBossManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission("thunderraidboss.admin") && !player.isOp()) return;

        String raw = event.getMessage().trim().toLowerCase(Locale.ROOT);
        if (raw.equals("//pos 1") || raw.equals("/pos 1")) {
            event.setCancelled(true);
            manager.setPos1(player, null);
        } else if (raw.equals("//pos1")) {
            manager.setPos1(player, null);
        } else if (raw.equals("//pos 2") || raw.equals("/pos 2")) {
            event.setCancelled(true);
            manager.setPos2(player, null);
        } else if (raw.equals("//pos2")) {
            manager.setPos2(player, null);
        }
    }

    @EventHandler
    public void onWandInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!manager.isSelectionWand(event.getItem())) return;

        event.setCancelled(true);
        Action action = event.getAction();
        if (action == Action.LEFT_CLICK_BLOCK && event.getClickedBlock() != null) {
            manager.setPos1(player, event.getClickedBlock().getLocation());
        } else if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            manager.setPos2(player, event.getClickedBlock().getLocation());
        } else if ((action == Action.RIGHT_CLICK_AIR || action == Action.LEFT_CLICK_AIR) && player.isSneaking()) {
            manager.setBossSpawn(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Player attacker = resolveAttacker(event.getDamager());

        // 1. Golpe a un Punto Débil (Cristal)
        if (manager.isWeakPointEntity(victim)) {
            event.setCancelled(true);
            if (attacker != null) {
                manager.handleWeakPointHit(attacker, victim);
            }
            return;
        }

        // 2. Golpe directo al Jefe Principal
        if (manager.isBossEntity(victim)) {
            event.setDamage(0.0); // Evitar que muera por vida vanilla; el manager controla la barra de salud
            if (attacker != null) {
                manager.handleDirectHitOnBoss(attacker, Math.max(4.0, event.getOriginalDamage(EntityDamageEvent.DamageModifier.BASE)));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGeneralEntityDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (manager.isBossEntity(e) && !(event instanceof EntityDamageByEntityEvent)) {
            // El jefe estático no sufre daño ambiental (lava, rayos propios, sofocación)
            event.setCancelled(true);
            return;
        }
        if (manager.isWeakPointEntity(e) && !(event instanceof EntityDamageByEntityEvent)) {
            event.setCancelled(true);
            return;
        }
        if (e instanceof Player player && event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            if (manager.hasFallImmunity(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onCrystalExplode(EntityExplodeEvent event) {
        if (manager.isWeakPointEntity(event.getEntity())) {
            event.blockList().clear();
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMinionDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (manager.isMinionEntity(entity)) {
            event.getDrops().clear();
            event.setDroppedExp(15);
            manager.handleMinionDeath(entity, entity.getKiller());
        }
    }

    private Player resolveAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
