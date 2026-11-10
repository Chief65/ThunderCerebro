package com.thunderstudios.koth.effects;

import com.thunderstudios.koth.config.KothConfig;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class ZoneBoundaryDisplay {

    private final List<BlockDisplay> displays = new ArrayList<>();
    private final BlockData limeGlass = Material.LIME_STAINED_GLASS.createBlockData();
    private final BlockData redGlass = Material.RED_STAINED_GLASS.createBlockData();
    private final BlockData orangeGlass = Material.ORANGE_STAINED_GLASS.createBlockData();

    public void spawn(KothConfig config) {
        remove();

        if (config.hasBoxZone()) {
            spawnBoxDisplays(config.getPos1(), config.getPos2());
        } else if (config.getCenterLocation() != null) {
            spawnCylinderDisplays(config.getCenterLocation(), config.getCaptureRadius());
        }
    }

    private void spawnBoxDisplays(Location pos1, Location pos2) {
        World world = pos1.getWorld();
        if (world == null) return;

        double minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        double maxX = Math.max(pos1.getBlockX(), pos2.getBlockX()) + 1.0;
        double minY = Math.min(pos1.getBlockY(), pos2.getBlockY()) + 0.005;
        double minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        double maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ()) + 1.0;

        float sizeX = (float) (maxX - minX);
        float sizeZ = (float) (maxZ - minZ);
        float wallHeight = 0.25f; // Reducido a la mitad: rasante al suelo
        float wallThickness = 0.04f;

        // 1. Pared Norte (sobre eje X, en minZ)
        displays.add(createWall(world, new Location(world, minX, minY, minZ), new Vector3f(sizeX, wallHeight, wallThickness)));

        // 2. Pared Sur (sobre eje X, en maxZ)
        displays.add(createWall(world, new Location(world, minX, minY, maxZ - wallThickness), new Vector3f(sizeX, wallHeight, wallThickness)));

        // 3. Pared Oeste (sobre eje Z, en minX)
        displays.add(createWall(world, new Location(world, minX, minY, minZ), new Vector3f(wallThickness, wallHeight, sizeZ)));

        // 4. Pared Este (sobre eje Z, en maxX)
        displays.add(createWall(world, new Location(world, maxX - wallThickness, minY, minZ), new Vector3f(wallThickness, wallHeight, sizeZ)));
    }

    private void spawnCylinderDisplays(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) return;

        int sides = 12;
        float wallHeight = 0.25f;
        float wallThickness = 0.04f;

        double angleStep = (2 * Math.PI) / sides;
        float segmentWidth = (float) (2 * radius * Math.sin(Math.PI / sides));

        for (int i = 0; i < sides; i++) {
            double angle = i * angleStep;
            double midAngle = angle + (angleStep / 2.0);
            double x = center.getX() + Math.cos(midAngle) * radius;
            double z = center.getZ() + Math.sin(midAngle) * radius;

            float yaw = (float) Math.toDegrees(-midAngle + (Math.PI / 2.0));
            Location loc = new Location(world, x, center.getY() + 0.005, z, yaw, 0);

            BlockDisplay bd = createWall(world, loc, new Vector3f(segmentWidth, wallHeight, wallThickness));
            displays.add(bd);
        }
    }

    private BlockDisplay createWall(World world, Location loc, Vector3f scale) {
        return world.spawn(loc, BlockDisplay.class, d -> {
            d.setBlock(limeGlass); // Inicia VERDE
            d.setBillboard(Display.Billboard.FIXED);
            d.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new AxisAngle4f(),
                    scale,
                    new AxisAngle4f()
            ));
            d.setGlowColorOverride(Color.LIME);
            d.setGlowing(true);
            d.setPersistent(false);
            d.setInvulnerable(true);
        });
    }

    public void updateState(boolean capturing, boolean contested) {
        if (displays.isEmpty()) return;

        BlockData targetBlock;
        Color glowColor;

        if (capturing) {
            if (contested) {
                targetBlock = orangeGlass;
                glowColor = Color.ORANGE;
            } else {
                targetBlock = redGlass; // ROJO durante captura activa
                glowColor = Color.RED;
            }
        } else {
            // VERDE sin captura
            targetBlock = limeGlass;
            glowColor = Color.LIME;
        }

        for (BlockDisplay bd : displays) {
            if (bd != null && bd.isValid()) {
                bd.setBlock(targetBlock);
                bd.setGlowColorOverride(glowColor);
            }
        }
    }

    public void remove() {
        for (BlockDisplay bd : displays) {
            if (bd != null && bd.isValid()) {
                bd.remove();
            }
        }
        displays.clear();
    }
}
