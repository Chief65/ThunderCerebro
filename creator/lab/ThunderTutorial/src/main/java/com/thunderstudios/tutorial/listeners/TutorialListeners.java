package com.thunderstudios.tutorial.listeners;

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import com.thunderstudios.tutorial.storage.PlayerProgressStore.Stage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.*;

public class TutorialListeners implements Listener {

    private final ThunderTutorialPlugin plugin;

    public TutorialListeners(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Stage stage = plugin.getProgressStore().getStage(player.getUniqueId());

        if (stage == Stage.NEW && plugin.getConfig().getBoolean("cinematic.auto-start-on-first-join", true)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getIntroCinematic().startIntro(player);
                }
            }, 25L);
        } else if (stage == Stage.CINEMATIC || stage == Stage.CRYPT_INTRO) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getCryptManager().enterCrypt(player);
                }
            }, 15L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        plugin.getIntroCinematic().stopCinematic(p, true);
        plugin.getDialogueManager().stopDialogue(p, false);
        plugin.getRefugeGuide().clearGuideBar(p);
        com.thunderstudios.tutorial.util.ScoreboardCompat.setVisible(p, true);
    }

    @EventHandler
    public void onStopSpectating(PlayerStopSpectatingEntityEvent event) {
        Player p = event.getPlayer();
        if (!plugin.getIntroCinematic().isInCinematic(p.getUniqueId())) return;
        if (plugin.getIntroCinematic().canSkipNow(p.getUniqueId())) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> plugin.getIntroCinematic().finishAndEnterCrypt(p));
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player p = event.getPlayer();
        if (plugin.getIntroCinematic().isInCinematic(p.getUniqueId())
                && plugin.getIntroCinematic().canSkipNow(p.getUniqueId())) {
            plugin.getIntroCinematic().finishAndEnterCrypt(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.getCryptManager().isStarterItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSkeletonDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Skeleton skel)) return;
        Player killer = skel.getKiller();
        if (killer == null) return;
        plugin.getCryptManager().handleSkeletonKill(killer);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Stage stage = plugin.getProgressStore().getStage(p.getUniqueId());
        if (stage == Stage.CINEMATIC || stage == Stage.CRYPT_INTRO) {
            event.setCancelled(true);
            return;
        }
        if (stage == Stage.CRYPT_COMBAT) {
            double after = p.getHealth() - event.getFinalDamage();
            if (after <= 8.0) {
                plugin.getCryptManager().handleLowHealth(p);
            }
            if (after <= 1.0 && plugin.getConfig().getBoolean("crypt.prevent-death", true)) {
                event.setDamage(0);
                p.setHealth(6.0);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMoveZoneCheck(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }
        Player p = event.getPlayer();
        Stage stage = plugin.getProgressStore().getStage(p.getUniqueId());
        if (stage == Stage.REFUGE_MINE) {
            Location forgeLoc = plugin.loadLocation("locations.refuge.forge", null);
            if (forgeLoc != null && forgeLoc.getWorld().equals(p.getWorld())
                    && forgeLoc.distanceSquared(p.getLocation()) <= 16.0) {
                plugin.getRefugeGuide().triggerForgeNoMoney(p);
            }
        } else if (stage == Stage.REFUGE_PORTAL) {
            Location portalLoc = plugin.loadLocation("locations.refuge.portal", null);
            if (portalLoc != null && portalLoc.getWorld().equals(p.getWorld())
                    && portalLoc.distanceSquared(p.getLocation()) <= 20.0) {
                plugin.getRefugeGuide().triggerPortalBriefing(p);
            }
        }
    }
}
