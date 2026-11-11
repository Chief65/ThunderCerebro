package com.thunderstudios.cinematics.engine;

import com.thunderstudios.cinematics.ThunderCinematics;
import com.thunderstudios.cinematics.scenes.CinematicScene;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class CinematicSession {

    private final UUID id = UUID.randomUUID();
    private final ThunderCinematics plugin;
    private final CinematicScene scene;
    private final Location focalPoint;
    private final List<Player> viewers = new ArrayList<>();
    private final Map<UUID, PlayerStateBackup> backups = new ConcurrentHashMap<>();
    private final Runnable onComplete;

    private int currentTick = 0;
    private boolean active = false;

    public CinematicSession(ThunderCinematics plugin, CinematicScene scene, Location focalPoint, Collection<Player> players, Runnable onComplete) {
        this.plugin = plugin;
        this.scene = scene;
        this.focalPoint = focalPoint.clone();
        if (players != null) {
            for (Player p : players) {
                if (p != null && p.isOnline()) {
                    this.viewers.add(p);
                }
            }
        }
        this.onComplete = onComplete;
    }

    public void start() {
        if (viewers.isEmpty() || active) return;
        this.active = true;

        for (Player player : viewers) {
            // Respaldar estado original
            backups.put(player.getUniqueId(), new PlayerStateBackup(player));

            // Congelar e inmunizar
            player.setInvulnerable(true);
            player.setGameMode(GameMode.SPECTATOR);

            // Breve flash de transicion (10 ticks)
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 10, 1, false, false, false));
        }

        try {
            scene.onStart(this);
        } catch (Throwable t) {
            plugin.getLogger().severe("Error al iniciar escena cinematica " + scene.getId() + ": " + t.getMessage());
            t.printStackTrace();
            end();
        }
    }

    public void tick() {
        if (!active) return;
        currentTick++;

        // 1. Calcular posicion de la camara en este tick
        Location camLoc = null;
        try {
            camLoc = scene.getCameraLocation(this, currentTick);
        } catch (Throwable t) {
            plugin.getLogger().warning("Error calculando camara en tick " + currentTick + ": " + t.getMessage());
        }

        // 2. Mover a los espectadores a la posicion de camara
        if (camLoc != null) {
            for (Player player : viewers) {
                if (player.isOnline()) {
                    player.teleport(camLoc);
                }
            }
        }

        // 3. Ejecutar logica de la escena (particulas, sonidos, displays, titulos)
        try {
            scene.onTick(this, currentTick);
        } catch (Throwable t) {
            plugin.getLogger().warning("Error en onTick de escena cinematica: " + t.getMessage());
        }

        // 4. Comprobar culminacion
        if (currentTick >= scene.getTotalTicks()) {
            end();
        }
    }

    public void end() {
        if (!active) return;
        this.active = false;

        try {
            scene.onEnd(this);
        } catch (Throwable t) {
            plugin.getLogger().warning("Error en onEnd de escena cinematica: " + t.getMessage());
        }

        // 1. Desregistrar la sesion y jugadores en el motor PRIMERO
        plugin.getEngine().unregisterSession(this);

        // 2. Restaurar a todos los jugadores espectadores
        for (Player player : viewers) {
            restorePlayer(player);
        }
        viewers.clear();
        backups.clear();

        if (onComplete != null) {
            try {
                onComplete.run();
            } catch (Throwable t) {
                plugin.getLogger().warning("Error en callback onComplete de cinematica: " + t.getMessage());
            }
        }
    }

    public void restorePlayer(Player player) {
        if (player == null) return;
        plugin.getEngine().unregisterPlayer(player.getUniqueId());
        PlayerStateBackup backup = backups.remove(player.getUniqueId());
        if (backup != null && player.isOnline()) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
            backup.restore(player);
        }
    }

    public void removePlayerMidScene(Player player) {
        if (player == null) return;
        viewers.remove(player);
        restorePlayer(player);
        if (viewers.isEmpty()) {
            end();
        }
    }

    public UUID getId() {
        return id;
    }

    public CinematicScene getScene() {
        return scene;
    }

    public Location getFocalPoint() {
        return focalPoint;
    }

    public List<Player> getViewers() {
        return Collections.unmodifiableList(viewers);
    }

    public int getCurrentTick() {
        return currentTick;
    }

    public boolean isActive() {
        return active;
    }
}
