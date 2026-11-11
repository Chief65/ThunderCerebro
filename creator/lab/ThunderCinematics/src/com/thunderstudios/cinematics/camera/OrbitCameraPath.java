package com.thunderstudios.cinematics.camera;

import org.bukkit.Location;
import org.bukkit.World;

public class OrbitCameraPath implements CameraPath {

    private final double startAngleRad;
    private final double endAngleRad;
    private final double startRadius;
    private final double endRadius;
    private final double startHeight;
    private final double endHeight;
    private final double focusOffsetY;

    public OrbitCameraPath(double startAngleDeg, double endAngleDeg,
                           double startRadius, double endRadius,
                           double startHeight, double endHeight,
                           double focusOffsetY) {
        this.startAngleRad = Math.toRadians(startAngleDeg);
        this.endAngleRad = Math.toRadians(endAngleDeg);
        this.startRadius = startRadius;
        this.endRadius = endRadius;
        this.startHeight = startHeight;
        this.endHeight = endHeight;
        this.focusOffsetY = focusOffsetY;
    }

    @Override
    public Location getCameraLocation(double progress, Location focalPoint, World world) {
        // Suavizado coseno (Ease-In-Out)
        double smoothT = (1.0 - Math.cos(progress * Math.PI)) / 2.0;

        double currentAngle = startAngleRad + (endAngleRad - startAngleRad) * smoothT;
        double currentRadius = startRadius + (endRadius - startRadius) * smoothT;
        double currentHeight = startHeight + (endHeight - startHeight) * smoothT;

        double camX = focalPoint.getX() + Math.cos(currentAngle) * currentRadius;
        double camY = focalPoint.getY() + currentHeight;
        double camZ = focalPoint.getZ() + Math.sin(currentAngle) * currentRadius;

        Location camLoc = new Location(world, camX, camY, camZ);
        Location targetLoc = focalPoint.clone().add(0, focusOffsetY, 0);

        return CameraPath.calculateLookAt(camLoc, targetLoc);
    }
}
