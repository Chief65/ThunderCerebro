package com.thunderstudios.bosses.listener;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.ActiveBossFight;
import io.lumine.mythic.bukkit.events.MythicMobDeathEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;

public class BossCombatListener implements Listener {

    private final ThunderBossesPlugin plugin;

    public BossCombatListener(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        ActiveBossFight fight = plugin.getDamageTracker().getFight(victim);
        if (fight != null && !fight.isFinished()) {
            double damage = event.getFinalDamage();
            plugin.getDamageTracker().handleDamage(victim, event.getDamager(), damage);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDeath(EntityDeathEvent event) {
        Entity entity = event.getEntity();
        ActiveBossFight fight = plugin.getDamageTracker().getFight(entity);
        if (fight != null && !fight.isFinished()) {
            Player killer = event.getEntity().getKiller();
            plugin.getDamageTracker().handleBossDefeat(entity, killer);
            plugin.getBossHologramHook().removeCombatHologram(entity.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMythicMobDeath(MythicMobDeathEvent event) {
        Entity entity = event.getEntity();
        ActiveBossFight fight = plugin.getDamageTracker().getFight(entity);
        if (fight != null && !fight.isFinished()) {
            Player killer = (event.getKiller() instanceof Player p) ? p : null;
            plugin.getDamageTracker().handleBossDefeat(entity, killer);
            plugin.getBossHologramHook().removeCombatHologram(entity.getUniqueId());
        }
    }
}
