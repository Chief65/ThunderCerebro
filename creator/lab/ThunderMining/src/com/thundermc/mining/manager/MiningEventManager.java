package com.thundermc.mining.manager;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.config.MiningEventConfig;
import com.thundermc.mining.config.MiningNodeType;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class MiningEventManager {

    public enum NodeOverlay {
        NONE,
        SPECIAL,
        BOMB
    }

    private final ThunderMiningPlugin plugin;
    private final Map<String, NodeOverlay> overlays = new ConcurrentHashMap<>();

    private MiningEventConfig activeEvent;
    private long activeEventEndMs;
    private long nextAutoEventMs = -1L;
    private BukkitTask tickTask;
    private BukkitTask autoTask;

    public MiningEventManager(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
        startTasks();
    }

    public void startTasks() {
        stopTasks();

        // Revisar fin de evento y particulas especiales cada 10 ticks (0.5s)
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (activeEvent == null) return;
            if (System.currentTimeMillis() >= activeEventEndMs) {
                stopActiveEvent(true);
                return;
            }
            if (activeEvent.type() == MiningEventConfig.EventType.SPECIAL_AND_BOMBS && !overlays.isEmpty()) {
                for (Map.Entry<String, NodeOverlay> entry : overlays.entrySet()) {
                    NodeInstance inst = plugin.getMiningManager().getNodeByKey(entry.getKey());
                    if (inst == null || inst.isOnCooldown()) continue;
                    Location loc = inst.toLocation();
                    if (loc == null || !loc.getWorld().isChunkLoaded(inst.getX() >> 4, inst.getZ() >> 4)) continue;

                    if (entry.getValue() == NodeOverlay.SPECIAL && activeEvent.specialParticle() != null) {
                        loc.getWorld().spawnParticle(activeEvent.specialParticle(),
                                loc.getX() + 0.5, loc.getY() + 0.6, loc.getZ() + 0.5,
                                2, 0.4, 0.4, 0.4, 0.02);
                    } else if (entry.getValue() == NodeOverlay.BOMB && activeEvent.bombParticle() != null) {
                        loc.getWorld().spawnParticle(activeEvent.bombParticle(),
                                loc.getX() + 0.5, loc.getY() + 0.6, loc.getZ() + 0.5,
                                2, 0.35, 0.35, 0.35, 0.01);
                    }
                }
            }
        }, 10L, 10L);

        // Rotacion automatica opcional
        if (plugin.getConfig().getBoolean("events.auto-rotate.enabled", false)) {
            long intervalMs = Math.max(60, plugin.getConfig().getInt("events.auto-rotate.interval-seconds", 600)) * 1000L;
            this.nextAutoEventMs = System.currentTimeMillis() + intervalMs;
            autoTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (activeEvent != null) return;
                if (System.currentTimeMillis() < nextAutoEventMs) return;
                List<MiningEventConfig> all = new ArrayList<>(plugin.getConfigManager().getAllEvents());
                if (all.isEmpty()) return;
                MiningEventConfig chosen = all.get(ThreadLocalRandom.current().nextInt(all.size()));
                startEvent(chosen);
                this.nextAutoEventMs = System.currentTimeMillis() + intervalMs;
            }, 20L, 20L);
        } else {
            this.nextAutoEventMs = -1L;
        }
    }

    public void stopTasks() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (autoTask != null) {
            autoTask.cancel();
            autoTask = null;
        }
    }

    public boolean startEvent(MiningEventConfig event) {
        if (event == null) return false;
        if (activeEvent != null) {
            stopActiveEvent(false);
        }

        this.activeEvent = event;
        this.activeEventEndMs = System.currentTimeMillis() + (event.durationSeconds() * 1000L);
        overlays.clear();

        if (event.type() == MiningEventConfig.EventType.SPECIAL_AND_BOMBS) {
            List<NodeInstance> candidates = new ArrayList<>();
            for (NodeInstance inst : plugin.getMiningManager().getAllNodes()) {
                if (!inst.isOnCooldown()) {
                    candidates.add(inst);
                }
            }
            Collections.shuffle(candidates);

            int idx = 0;
            int specialsPlaced = 0;
            while (idx < candidates.size() && specialsPlaced < event.specialCount()) {
                NodeInstance inst = candidates.get(idx++);
                Location loc = inst.toLocation();
                if (loc != null) {
                    loc.getBlock().setType(event.specialMaterial(), false);
                    overlays.put(inst.key(), NodeOverlay.SPECIAL);
                    specialsPlaced++;
                }
            }

            int bombsPlaced = 0;
            while (idx < candidates.size() && bombsPlaced < event.bombCount()) {
                NodeInstance inst = candidates.get(idx++);
                Location loc = inst.toLocation();
                if (loc != null) {
                    loc.getBlock().setType(event.bombMaterial(), false);
                    overlays.put(inst.key(), NodeOverlay.BOMB);
                    bombsPlaced++;
                }
            }
        }

        String startMsg = plugin.getConfig().getString("events.announce-start",
                "&#FEEB00&lEVENTO MINA &8» &f¡Ha comenzado %event% &7(%duration%s)&f!");
        String formatted = startMsg
                .replace("%event%", event.displayName())
                .replace("%duration%", String.valueOf(event.durationSeconds()));

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(ItemBuilder.color(formatted));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.4f);
        }
        return true;
    }

    public void stopActiveEvent(boolean announce) {
        if (activeEvent == null) return;
        MiningEventConfig ended = activeEvent;

        for (String key : new ArrayList<>(overlays.keySet())) {
            NodeInstance inst = plugin.getMiningManager().getNodeByKey(key);
            if (inst != null && !inst.isOnCooldown()) {
                MiningNodeType type = plugin.getConfigManager().getType(inst.getTypeId());
                Location loc = inst.toLocation();
                if (type != null && loc != null) {
                    loc.getBlock().setType(type.blockMaterial(), false);
                }
            }
        }
        overlays.clear();
        activeEvent = null;
        activeEventEndMs = 0L;
        if (plugin.getConfig().getBoolean("events.auto-rotate.enabled", false)) {
            long intervalMs = Math.max(60, plugin.getConfig().getInt("events.auto-rotate.interval-seconds", 600)) * 1000L;
            this.nextAutoEventMs = System.currentTimeMillis() + intervalMs;
        }

        if (announce) {
            String endMsg = plugin.getConfig().getString("events.announce-end",
                    "&#FEEB00&lEVENTO MINA &8» &7El evento %event% &7ha finalizado.");
            String formatted = endMsg.replace("%event%", ended.displayName());
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendMessage(ItemBuilder.color(formatted));
            }
        }
    }

    public NodeOverlay consumeOverlay(String nodeKey) {
        NodeOverlay ov = overlays.remove(nodeKey);
        return ov != null ? ov : NodeOverlay.NONE;
    }

    public MiningEventConfig getActiveEvent() {
        return activeEvent;
    }

    public int getActiveMultiplier() {
        if (activeEvent != null && activeEvent.type() == MiningEventConfig.EventType.MULTIPLIER) {
            return Math.max(1, activeEvent.multiplier());
        }
        return 1;
    }

    public long getRemainingSeconds() {
        if (activeEvent == null) return 0L;
        long diff = activeEventEndMs - System.currentTimeMillis();
        return diff <= 0 ? 0L : (diff + 999L) / 1000L;
    }

    public long getRemainingMillis() {
        if (activeEvent == null) return 0L;
        return Math.max(0L, activeEventEndMs - System.currentTimeMillis());
    }

    public long getNextAutoEventSeconds() {
        if (nextAutoEventMs < 0) return -1L;
        long diff = nextAutoEventMs - System.currentTimeMillis();
        return diff <= 0 ? 0L : (diff + 999L) / 1000L;
    }
}
