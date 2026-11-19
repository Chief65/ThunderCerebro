package com.thunderstudios.raidboss;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Locale;

public class RaidBossListener implements Listener {

    private final ThunderRaidBossPlugin plugin;
    private final RaidBossManager manager;

    public RaidBossListener(ThunderRaidBossPlugin plugin, RaidBossManager manager) {
        this.plugin = plugin;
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
        if (manager.isEventZoneWand(event.getItem())) {
            event.setCancelled(true);
            Action action = event.getAction();
            if (action == Action.LEFT_CLICK_BLOCK && event.getClickedBlock() != null) {
                manager.setEventZonePos1(player, event.getClickedBlock().getLocation());
            } else if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
                manager.setEventZonePos2(player, event.getClickedBlock().getLocation());
            }
            return;
        }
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

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Player attacker = resolveAttacker(event.getDamager());

        // 1. Golpe a un Punto Débil (Calabaza de Ritual) — funciona incluso en regiones protegidas por WorldGuard
        if (manager.isWeakPointEntity(victim)) {
            event.setCancelled(true);
            if (attacker != null) {
                manager.handleWeakPointHit(attacker, victim);
            }
            return;
        }

        // 2. Golpe directo al Jefe Principal o a su Corcel/Asiento
        if (manager.isBossEntity(victim)) {
            if (attacker == null) {
                // Evitar que explosiones de Murciélagos o Bullets propios dañen al Jefe
                event.setCancelled(true);
                return;
            }
            if (!manager.isActive()) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(false);

            double rawDamage = Math.max(0.0, event.getFinalDamage());
            if (rawDamage <= 0.0) {
                rawDamage = Math.max(0.0, event.getDamage());
            }
            event.setDamage(0.0);

            if (victim instanceof LivingEntity le) {
                manager.lockEntityMaxHealth(le);
                if (le.getHealth() - event.getFinalDamage() <= 5.0) {
                    event.setCancelled(true);
                    le.playHurtAnimation(0);
                }
            }

            manager.handleDirectHitOnBoss(attacker, rawDamage);
            attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, true));

            if (!manager.isActive()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGeneralEntityDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (manager.isBossEntity(e) && !(event instanceof EntityDamageByEntityEvent)) {
            event.setCancelled(true);
            if (e instanceof LivingEntity le) {
                manager.lockEntityMaxHealth(le);
            }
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

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();

        // Si por cualquier comando o mecánica externa muere el Jefe directamente en Fase 3, cerrar y limpiar todo sin bugear el holograma
        if (manager.isBossEntity(entity)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            if (manager.isActive()) {
                manager.handleBossDefeated(entity.getKiller());
            }
            return;
        }

        if (manager.isMinionEntity(entity)) {
            event.getDrops().clear();
            event.setDroppedExp(15);
            manager.handleMinionDeath(entity, entity.getKiller());
        }
    }

    /**
     * Detecta automáticamente cualquier MinionCalabaza, MurcielagoExplosivo o Bullet de Lerfing
     * invocado por skills de MythicMobs (Invocar90Jinete..Invocar50Jinete, InvocarMurcielagos, lluviaespadasJinete, lluviatruenosJinete)
     * dentro de la arena para vincularlo al escudo/vida del jefe y limpiarlo al finalizar.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (!manager.isActive()) return;
        Entity spawned = event.getEntity();
        if (spawned instanceof Player) return;
        if (!manager.isInsideArena(spawned.getLocation())) return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!manager.isActive() || !spawned.isValid()) return;
            String mmType = manager.getMythicMobTypeName(spawned);
            if (mmType == null) return;

            String lower = mmType.toLowerCase(Locale.ROOT);
            String primaryMinion = plugin.getConfig().getString("boss.mythic-mobs.minion-primary", "MinionCalabaza").toLowerCase(Locale.ROOT);
            String secondaryMinion = plugin.getConfig().getString("boss.mythic-mobs.minion-secondary", "MurcielagoExplosivo").toLowerCase(Locale.ROOT);

            if (spawned instanceof LivingEntity le && (lower.equals(primaryMinion) || lower.equals(secondaryMinion)
                    || lower.equals("minioncalabaza") || lower.equals("murcielagoexplosivo"))) {
                if (!manager.isMinionEntity(le)) {
                    manager.registerSpawnedMinion(le);
                }
            } else if (lower.contains("bullet") || lower.contains("wave") || lower.contains("hurricane")
                    || lower.contains("tornado") || lower.contains("totem") || lower.equals("ghost_mist")
                    || lower.equals("ice_rain") || lower.equals("minioncalabaza_vuelo")) {
                manager.registerSpawnedBullet(spawned, mmType);
            }
        }, 1L);
    }

    private Player resolveAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
