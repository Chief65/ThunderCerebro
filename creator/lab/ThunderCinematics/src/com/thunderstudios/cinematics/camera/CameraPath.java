package com.thunderstudios.cinematics.camera;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;

public interface CameraPath {

    Location getCameraLocation(double progress, Location focalPoint, World world);

    static Location calculateLookAt(Location cameraPos, Location target) {
        Vector dir = target.toVector().subtract(cameraPos.toVector());
        double dx = dir.getX();
        double dy = dir.getY();
        double dz = dir.getZ();
        double distanceXZ = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, distanceXZ));

        Location result = cameraPos.clone();
        result.setYaw(yaw);
        result.setPitch(pitch);
        return result;
    }
}
