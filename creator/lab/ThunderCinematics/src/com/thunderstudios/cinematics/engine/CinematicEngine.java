package com.thunderstudios.cinematics.engine;

import com.thunderstudios.cinematics.ThunderCinematics;
import com.thunderstudios.cinematics.scenes.CinematicScene;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class CinematicEngine {

    private final ThunderCinematics plugin;
    private final Map<UUID, CinematicSession> activeSessions = new ConcurrentHashMap<>();
    private final Map<UUID, CinematicSession> playerSessions = new ConcurrentHashMap<>();
    private BukkitTask mainLoopTask;

    public CinematicEngine(ThunderCinematics plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        mainLoopTask = new BukkitRunnable() {
            @Override
            public void run() {
                for (CinematicSession session : new ArrayList<>(activeSessions.values())) {
                    if (session.isActive()) {
                        session.tick();
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public void stop() {
        if (mainLoopTask != null) {
            mainLoopTask.cancel();
            mainLoopTask = null;
        }
        for (CinematicSession session : new ArrayList<>(activeSessions.values())) {
            session.end();
        }
        activeSessions.clear();
        playerSessions.clear();
    }

    public CinematicSession playCinematic(CinematicScene scene, Location focalPoint, Collection<Player> viewers, Runnable onComplete) {
        if (scene == null || focalPoint == null || viewers == null || viewers.isEmpty()) {
            return null;
        }

        // Remover a jugadores que ya estuvieran en otra cinematica
        for (Player p : viewers) {
            if (p != null && isPlayerInCinematic(p)) {
                CinematicSession oldSession = playerSessions.get(p.getUniqueId());
                if (oldSession != null) {
                    oldSession.removePlayerMidScene(p);
                }
            }
        }

        CinematicSession session = new CinematicSession(plugin, scene, focalPoint, viewers, onComplete);
        activeSessions.put(session.getId(), session);
        for (Player p : session.getViewers()) {
            playerSessions.put(p.getUniqueId(), session);
        }

        session.start();
        return session;
    }

    public void unregisterPlayer(UUID playerUuid) {
        if (playerUuid != null) {
            playerSessions.remove(playerUuid);
        }
    }

    public void unregisterSession(CinematicSession session) {
        if (session == null) return;
        activeSessions.remove(session.getId());
        playerSessions.values().removeIf(s -> s == session || s.getId().equals(session.getId()));
    }

    public boolean isPlayerInCinematic(Player player) {
        if (player == null) return false;
        return playerSessions.containsKey(player.getUniqueId());
    }

    public CinematicSession getPlayerSession(Player player) {
        if (player == null) return null;
        return playerSessions.get(player.getUniqueId());
    }

    public Collection<CinematicSession> getActiveSessions() {
        return Collections.unmodifiableCollection(activeSessions.values());
    }
}
