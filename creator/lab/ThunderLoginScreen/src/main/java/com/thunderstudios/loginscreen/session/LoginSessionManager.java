package com.thunderstudios.loginscreen.session;

import com.thunderstudios.loginscreen.ThunderLoginScreenPlugin;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LoginSessionManager {

    private final ThunderLoginScreenPlugin plugin;
    private final Map<UUID, LoginScreenSession> sessions = new ConcurrentHashMap<>();
    private BukkitTask tickTask;

    public LoginSessionManager(ThunderLoginScreenPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stopAll();
        tickTask = new BukkitRunnable() {
            @Override
            public void run() {
                for (LoginScreenSession session : new ArrayList<>(sessions.values())) {
                    try {
                        session.tick();
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Error en tick de LoginScreenSession: " + t.getMessage());
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public void stopAll() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (LoginScreenSession session : new ArrayList<>(sessions.values())) {
            try {
                session.cleanup(null);
            } catch (Throwable ignored) {
            }
        }
        sessions.clear();
    }

    public LoginScreenSession startSession(Player player, LoginScreenSession.ScreenMode mode, boolean playerOnRight) {
        stopSession(player, true);
        LoginScreenSession session = new LoginScreenSession(plugin, player, mode, playerOnRight);
        sessions.put(player.getUniqueId(), session);
        session.start();
        return session;
    }

    public void stopSession(Player player, boolean silent) {
        stopSession(player, silent, null);
    }

    public void stopSession(Player player, boolean silent, Location customDestination) {
        if (player == null) return;
        LoginScreenSession session = sessions.remove(player.getUniqueId());
        if (session != null) {
            session.cleanup(customDestination);
        }
    }

    public LoginScreenSession getSession(Player player) {
        if (player == null) return null;
        return sessions.get(player.getUniqueId());
    }

    public boolean hasSession(Player player) {
        return player != null && sessions.containsKey(player.getUniqueId());
    }
}
