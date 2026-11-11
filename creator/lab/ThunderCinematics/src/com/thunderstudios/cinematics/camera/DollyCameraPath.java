package com.thunderstudios.cinematics.camera;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;

public class DollyCameraPath implements CameraPath {

    private final Vector startOffset;
    private final Vector endOffset;
    private final double focusOffsetY;

    public DollyCameraPath(Vector startOffset, Vector endOffset, double focusOffsetY) {
        this.startOffset = startOffset;
        this.endOffset = endOffset;
        this.focusOffsetY = focusOffsetY;
    }

    @Override
    public Location getCameraLocation(double progress, Location focalPoint, World world) {
        double smoothT = (1.0 - Math.cos(progress * Math.PI)) / 2.0;

        Vector currentOffset = startOffset.clone().multiply(1.0 - smoothT).add(endOffset.clone().multiply(smoothT));
        Location camLoc = focalPoint.clone().add(currentOffset);
        Location targetLoc = focalPoint.clone().add(0, focusOffsetY, 0);

        return CameraPath.calculateLookAt(camLoc, targetLoc);
    }
}
