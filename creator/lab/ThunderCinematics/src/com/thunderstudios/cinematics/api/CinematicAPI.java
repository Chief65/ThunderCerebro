package com.thunderstudios.cinematics.api;

import com.thunderstudios.cinematics.ThunderCinematics;
import com.thunderstudios.cinematics.engine.CinematicSession;
import com.thunderstudios.cinematics.scenes.CinematicScene;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CinematicAPI {

    private static final Map<String, CinematicScene> registeredScenes = new ConcurrentHashMap<>();

    public static void registerScene(CinematicScene scene) {
        if (scene != null) {
            registeredScenes.put(scene.getId().toLowerCase(), scene);
        }
    }

    public static CinematicScene getScene(String id) {
        if (id == null) return null;
        return registeredScenes.get(id.toLowerCase());
    }

    public static CinematicSession play(String sceneId, Location focalPoint, Collection<Player> viewers, Runnable onComplete) {
        CinematicScene scene = getScene(sceneId);
        if (scene == null) {
            ThunderCinematics.getInstance().getLogger().warning("Escena cinematica no encontrada: " + sceneId);
            return null;
        }
        return ThunderCinematics.getInstance().getEngine().playCinematic(scene, focalPoint, viewers, onComplete);
    }

    public static boolean isPlayerInCinematic(Player player) {
        return ThunderCinematics.getInstance().getEngine().isPlayerInCinematic(player);
    }

    public static void stopPlayer(Player player) {
        CinematicSession session = ThunderCinematics.getInstance().getEngine().getPlayerSession(player);
        if (session != null) {
            session.removePlayerMidScene(player);
        }
    }

    public static void stopAll() {
        ThunderCinematics.getInstance().getEngine().stop();
    }
}
