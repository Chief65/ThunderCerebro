package com.thunderstudios.halloweencore.harvest;

import org.bukkit.Location;
import org.bukkit.Material;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class HarvestZone {

    private final String id;
    private final String worldName;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;

    private final Material soilMaterial;
    private final Material cropMaterial;
    private final Set<Material> targetMaterials;
    private final int regenDelaySeconds;
    private final int scarecrowCooldownSeconds;

    private UUID activeScarecrowUuid;
    private long lastScarecrowSpawnMs;
    private UUID activeCrowUuid;
    private long lastCrowSpawnMs;

    public HarvestZone(String id, String worldName, int x1, int y1, int z1, int x2, int y2, int z2,
                       Material soilMaterial, Material cropMaterial, List<String> targets,
                       int regenDelaySeconds, int scarecrowCooldownSeconds) {
        this.id = id;
        this.worldName = worldName;
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);

        this.soilMaterial = soilMaterial != null ? soilMaterial : Material.FARMLAND;
        this.cropMaterial = cropMaterial != null ? cropMaterial : Material.CRIMSON_ROOTS;

        Set<Material> set = new HashSet<>();
        if (targets != null) {
            for (String s : targets) {
                Material m = Material.matchMaterial(s);
                if (m != null) set.add(m);
            }
        }
        if (set.isEmpty()) {
            set.add(Material.ORANGE_CONCRETE);
        }
        this.targetMaterials = Collections.unmodifiableSet(set);

        this.regenDelaySeconds = Math.max(1, regenDelaySeconds);
        this.scarecrowCooldownSeconds = Math.max(30, scarecrowCooldownSeconds);
    }

    public boolean contains(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) return false;
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public boolean containsOrSoil(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) return false;
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        return x >= minX && x <= maxX
                && y >= (minY - 1) && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public long getGrowthIntervalTicks(int maxAge) {
        int steps = Math.max(1, maxAge);
        return Math.max(1L, (regenDelaySeconds * 20L) / steps);
    }

    public String getId() { return id; }
    public String getWorldName() { return worldName; }
    public int getMinX() { return minX; }
    public int getMinY() { return minY; }
    public int getMinZ() { return minZ; }
    public int getMaxX() { return maxX; }
    public int getMaxY() { return maxY; }
    public int getMaxZ() { return maxZ; }
    public Material getSoilMaterial() { return soilMaterial; }
    public Material getCropMaterial() { return cropMaterial; }
    public Set<Material> getTargetMaterials() { return targetMaterials; }
    public int getRegenDelaySeconds() { return regenDelaySeconds; }
    public int getScarecrowCooldownSeconds() { return scarecrowCooldownSeconds; }

    public UUID getActiveScarecrowUuid() { return activeScarecrowUuid; }
    public void setActiveScarecrowUuid(UUID activeScarecrowUuid) { this.activeScarecrowUuid = activeScarecrowUuid; }
    public long getLastScarecrowSpawnMs() { return lastScarecrowSpawnMs; }
    public void setLastScarecrowSpawnMs(long lastScarecrowSpawnMs) { this.lastScarecrowSpawnMs = lastScarecrowSpawnMs; }
    public UUID getActiveCrowUuid() { return activeCrowUuid; }
    public void setActiveCrowUuid(UUID activeCrowUuid) { this.activeCrowUuid = activeCrowUuid; }
    public long getLastCrowSpawnMs() { return lastCrowSpawnMs; }
    public void setLastCrowSpawnMs(long lastCrowSpawnMs) { this.lastCrowSpawnMs = lastCrowSpawnMs; }
}
