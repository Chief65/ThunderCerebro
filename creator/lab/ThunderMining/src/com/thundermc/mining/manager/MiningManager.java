package com.thundermc.mining.manager;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.config.MiningNodeType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class MiningManager {

    private final ThunderMiningPlugin plugin;
    private final Map<String, NodeInstance> nodes = new ConcurrentHashMap<>();
    private final Set<String> coolingDownKeys = ConcurrentHashMap.newKeySet();
    private final File storageFile;

    private BukkitTask particleTask;
    private BukkitTask regenTask;

    public MiningManager(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
        this.storageFile = new File(plugin.getDataFolder(), "nodes.yml");
        loadNodes();
        startTasks();
    }

    public void loadNodes() {
        nodes.clear();
        coolingDownKeys.clear();
        if (!storageFile.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(storageFile);
        List<String> entries = cfg.getStringList("nodes");
        for (String entry : entries) {
            String[] parts = entry.split(":");
            if (parts.length != 5) continue;
            try {
                String world = parts[0];
                int x = Integer.parseInt(parts[1]);
                int y = Integer.parseInt(parts[2]);
                int z = Integer.parseInt(parts[3]);
                String typeId = parts[4].toLowerCase();
                NodeInstance inst = new NodeInstance(world, x, y, z, typeId);
                nodes.put(inst.key(), inst);

                // Asegurar que tras un reinicio/crash el bloque no quede atrapado en bedrock
                MiningNodeType type = plugin.getConfigManager().getType(typeId);
                if (type != null) {
                    World w = Bukkit.getWorld(world);
                    if (w != null && w.isChunkLoaded(x >> 4, z >> 4)) {
                        Block b = w.getBlockAt(x, y, z);
                        if (b.getType() == type.cooldownMaterial()) {
                            b.setType(type.blockMaterial(), false);
                        }
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        }
        plugin.getLogger().info("Cargados " + nodes.size() + " nodos persistentes.");
    }

    public void saveNodesAsync() {
        List<String> serialized = new ArrayList<>(nodes.size());
        for (NodeInstance inst : nodes.values()) {
            serialized.add(inst.key() + ":" + inst.getTypeId());
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> writeToFile(serialized));
    }

    public void saveNodesSync() {
        List<String> serialized = new ArrayList<>(nodes.size());
        for (NodeInstance inst : nodes.values()) {
            serialized.add(inst.key() + ":" + inst.getTypeId());
        }
        writeToFile(serialized);
    }

    private void writeToFile(List<String> serialized) {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("nodes", serialized);
        try {
            cfg.save(storageFile);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar nodes.yml: " + e.getMessage());
        }
    }

    public void registerNode(Location loc, MiningNodeType type) {
        if (loc == null || loc.getWorld() == null) return;
        NodeInstance inst = new NodeInstance(
                loc.getWorld().getName(),
                loc.getBlockX(),
                loc.getBlockY(),
                loc.getBlockZ(),
                type.id()
        );
        nodes.put(inst.key(), inst);
        coolingDownKeys.remove(inst.key());
        loc.getBlock().setType(type.blockMaterial(), false);
    }

    public boolean unregisterNode(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        String key = NodeInstance.keyOf(loc);
        coolingDownKeys.remove(key);
        return nodes.remove(key) != null;
    }

    public NodeInstance getNode(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return nodes.get(NodeInstance.keyOf(loc));
    }

    public NodeInstance getNodeByKey(String key) {
        return key != null ? nodes.get(key) : null;
    }

    public Collection<NodeInstance> getAllNodes() {
        return Collections.unmodifiableCollection(nodes.values());
    }

    public void triggerCooldown(NodeInstance inst, MiningNodeType type) {
        long end = System.currentTimeMillis() + (type.cooldownSeconds() * 1000L);
        inst.setCooldownEndMillis(end);
        coolingDownKeys.add(inst.key());
        Location loc = inst.toLocation();
        if (loc != null) {
            loc.getBlock().setType(type.cooldownMaterial(), false);
        }
    }

    public void restoreAllCooldowns() {
        for (String key : new ArrayList<>(coolingDownKeys)) {
            NodeInstance inst = nodes.get(key);
            if (inst == null) continue;
            MiningNodeType type = plugin.getConfigManager().getType(inst.getTypeId());
            if (type == null) continue;
            Location loc = inst.toLocation();
            if (loc != null) {
                loc.getBlock().setType(type.blockMaterial(), false);
            }
            inst.setCooldownEndMillis(0L);
        }
        coolingDownKeys.clear();
    }

    public void startTasks() {
        stopTasks();

        // Regen check cada 10 ticks (0.5s) solo sobre nodos en cooldown
        regenTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (coolingDownKeys.isEmpty()) return;
            long now = System.currentTimeMillis();
            Iterator<String> it = coolingDownKeys.iterator();
            while (it.hasNext()) {
                String key = it.next();
                NodeInstance inst = nodes.get(key);
                if (inst == null) {
                    it.remove();
                    continue;
                }
                if (!inst.isOnCooldown()) {
                    MiningNodeType type = plugin.getConfigManager().getType(inst.getTypeId());
                    if (type == null) {
                        it.remove();
                        continue;
                    }
                    Location loc = inst.toLocation();
                    if (loc != null && loc.getWorld().isChunkLoaded(inst.getX() >> 4, inst.getZ() >> 4)) {
                        it.remove();
                        loc.getBlock().setType(type.blockMaterial(), false);
                    }
                }
            }
        }, 10L, 10L);

        int interval = plugin.getConfigManager().getParticleIntervalTicks();
        int maxDist = plugin.getConfigManager().getParticleViewDistance();
        double maxDistSq = (double) maxDist * maxDist;

        particleTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (nodes.isEmpty()) return;
            Collection<? extends Player> online = Bukkit.getOnlinePlayers();
            if (online.isEmpty()) return;

            for (NodeInstance inst : nodes.values()) {
                if (inst.isOnCooldown()) continue;
                MiningNodeType type = plugin.getConfigManager().getType(inst.getTypeId());
                if (type == null || !type.particlesEnabled() || type.particles().isEmpty()) continue;

                World world = Bukkit.getWorld(inst.getWorldName());
                if (world == null || !world.isChunkLoaded(inst.getX() >> 4, inst.getZ() >> 4)) continue;

                double cx = inst.getX() + 0.5;
                double cy = inst.getY() + 0.5;
                double cz = inst.getZ() + 0.5;

                boolean hasViewer = false;
                for (Player p : online) {
                    if (p.getWorld() != world) continue;
                    Location pl = p.getLocation();
                    double dx = pl.getX() - cx;
                    double dy = pl.getY() - cy;
                    double dz = pl.getZ() - cz;
                    if (dx * dx + dy * dy + dz * dz <= maxDistSq) {
                        hasViewer = true;
                        break;
                    }
                }
                if (!hasViewer) continue;

                for (MiningNodeType.ParticleSpec ps : type.particles()) {
                    if (ps.chance() < 1.0 && java.util.concurrent.ThreadLocalRandom.current().nextDouble() > ps.chance()) {
                        continue;
                    }
                    if (ps.dustOptions() != null) {
                        world.spawnParticle(
                                ps.type(),
                                cx, cy, cz,
                                ps.count(),
                                ps.offset(), ps.offset(), ps.offset(),
                                ps.speed(),
                                ps.dustOptions()
                        );
                    } else {
                        world.spawnParticle(
                                ps.type(),
                                cx, cy, cz,
                                ps.count(),
                                ps.offset(), ps.offset(), ps.offset(),
                                ps.speed()
                        );
                    }
                }
            }
        }, interval, interval);
    }

    public void stopTasks() {
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
        if (regenTask != null) {
            regenTask.cancel();
            regenTask = null;
        }
    }

    public int getTotalNodes() {
        return nodes.size();
    }

    public Map<String, Integer> getNodeCountsByType() {
        Map<String, Integer> counts = new TreeMap<>();
        for (NodeInstance inst : nodes.values()) {
            counts.merge(inst.getTypeId(), 1, Integer::sum);
        }
        return counts;
    }

    public boolean isInMiningZone(Player player) {
        if (player == null) return false;
        double radius = plugin.getConfig().getDouble("settings.zone-radius", 35.0);
        double radiusSq = radius * radius;
        Location pl = player.getLocation();
        String worldName = pl.getWorld().getName();
        for (NodeInstance inst : nodes.values()) {
            if (!inst.getWorldName().equals(worldName)) continue;
            double dx = pl.getX() - (inst.getX() + 0.5);
            double dy = pl.getY() - (inst.getY() + 0.5);
            double dz = pl.getZ() - (inst.getZ() + 0.5);
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                return true;
            }
        }
        return false;
    }
}
