package com.thunderstudios.cinematics.scenes;

import com.thunderstudios.cinematics.engine.CinematicSession;
import org.bukkit.Location;

public interface CinematicScene {

    String getId();

    int getTotalTicks();

    void onStart(CinematicSession session);

    void onTick(CinematicSession session, int currentTick);

    Location getCameraLocation(CinematicSession session, int currentTick);

    void onEnd(CinematicSession session);
}
