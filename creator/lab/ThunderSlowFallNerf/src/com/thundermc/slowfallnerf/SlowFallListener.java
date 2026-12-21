package com.thundermc.slowfallnerf;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.chancesd.pvpmanager.player.CombatPlayer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.potion.PotionEffectType;

final class SlowFallListener implements Listener {
    private record AttackRecord(UUID attackerId, long timestamp) {}

    private final ThunderSlowFallNerf plugin;
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, AttackRecord> recentAttackers = new ConcurrentHashMap<>();
    private final Map<UUID, Long> notifyThrottle = new ConcurrentHashMap<>();

    private long cooldownMillis;
    private boolean onlyInCombat;
    private boolean notifyTarget;
    private String targetMessage;
    private boolean notifyAttacker;
    private String attackerMessage;

    SlowFallListener(ThunderSlowFallNerf plugin) {
        this.plugin = plugin;
        reloadSettings();
    }

    void reloadSettings() {
        var cfg = plugin.getConfig();
        cooldownMillis = Math.max(1, cfg.getInt("cooldown-seconds", 60)) * 1000L;
        onlyInCombat = cfg.getBoolean("only-in-combat", true);
        notifyTarget = cfg.getBoolean("notify-target", true);
        targetMessage = cfg.getString("target-message", "&c⏳ &fNo recibes Caida Lenta porque estas en cooldown (&e%seconds%s&f)");
        notifyAttacker = cfg.getBoolean("notify-attacker", true);
        attackerMessage = cfg.getString("attacker-message", "&c⚠ &f%target% &7no recibe &bCaida Lenta &7porque esta en cooldown (&e%seconds%s&7)");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player target)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker != null && !attacker.getUniqueId().equals(target.getUniqueId())) {
            recentAttackers.put(target.getUniqueId(), new AttackRecord(attacker.getUniqueId(), System.currentTimeMillis()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player attacker)) return;
        boolean hasSlowFall = event.getPotion().getEffects().stream()
            .anyMatch(e -> PotionEffectType.SLOW_FALLING.equals(e.getType()));
        if (!hasSlowFall) return;
        long now = System.currentTimeMillis();
        for (var entity : event.getAffectedEntities()) {
            if (entity instanceof Player target && !attacker.getUniqueId().equals(target.getUniqueId())) {
                recentAttackers.put(target.getUniqueId(), new AttackRecord(attacker.getUniqueId(), now));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSlowFall(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player target)) return;
        var action = event.getAction();
        if (action != EntityPotionEffectEvent.Action.ADDED && action != EntityPotionEffectEvent.Action.CHANGED) return;
        if (event.getNewEffect() == null || !PotionEffectType.SLOW_FALLING.equals(event.getNewEffect().getType())) return;

        long now = System.currentTimeMillis();
        AttackRecord recent = recentAttackers.get(target.getUniqueId());
        boolean recentPvp = recent != null && (now - recent.timestamp()) <= 1500L;
        boolean inCombat = isInCombat(target);

        if (onlyInCombat && !inCombat && !recentPvp) return;

        Long until = cooldownUntil.get(target.getUniqueId());
        if (until != null && now < until) {
            event.setCancelled(true);
            long remainingSec = Math.max(1L, (until - now + 999L) / 1000L);
            if (notifyTarget && !targetMessage.isEmpty() && canNotify(target.getUniqueId(), now)) {
                target.sendActionBar(ThunderSlowFallNerf.color(targetMessage.replace("%seconds%", Long.toString(remainingSec))));
            }
            if (notifyAttacker && recentPvp && !attackerMessage.isEmpty()) {
                Player attacker = Bukkit.getPlayer(recent.attackerId());
                if (attacker != null && attacker.isOnline() && canNotify(attacker.getUniqueId(), now)) {
                    attacker.sendActionBar(ThunderSlowFallNerf.color(attackerMessage
                        .replace("%target%", target.getName())
                        .replace("%seconds%", Long.toString(remainingSec))));
                }
            }
            return;
        }

        cooldownUntil.put(target.getUniqueId(), now + cooldownMillis);
    }

    private boolean isInCombat(Player player) {
        if (!plugin.isPvpManagerEnabled()) return false;
        try {
            CombatPlayer cp = CombatPlayer.get(player);
            return cp != null && cp.isInCombat();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean canNotify(UUID id, long now) {
        Long last = notifyThrottle.get(id);
        if (last != null && (now - last) < 2000L) return false;
        notifyThrottle.put(id, now);
        return true;
    }

    void cleanup() {
        long now = System.currentTimeMillis();
        cooldownUntil.entrySet().removeIf(e -> e.getValue() <= now);
        recentAttackers.entrySet().removeIf(e -> (now - e.getValue().timestamp()) > 5000L);
        notifyThrottle.entrySet().removeIf(e -> (now - e.getValue()) > 10000L);
    }
}
