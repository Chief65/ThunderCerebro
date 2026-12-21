package com.thundermc.atlas.manager;

import com.thundermc.atlas.ThunderAtlasPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerDataManager {

    private final ThunderAtlasPlugin plugin;
    private final File file;
    private final Map<UUID, Set<String>> discovered = new ConcurrentHashMap<>();
    private final Set<UUID> introSeen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> tpUnlocked = ConcurrentHashMap.newKeySet();
    private final Map<UUID, PendingRestore> pendingRestores = new ConcurrentHashMap<>();

    public record PendingRestore(String worldName, double x, double y, double z, float yaw, float pitch, GameMode gameMode) {}

    public PlayerDataManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        load();
    }

    public void load() {
        discovered.clear();
        introSeen.clear();
        tpUnlocked.clear();
        pendingRestores.clear();
        if (!file.exists()) return;

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yml.getConfigurationSection("players");
        if (sec == null) return;

        for (String key : sec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                ConfigurationSection pSec = sec.getConfigurationSection(key);
                if (pSec == null) continue;

                Set<String> set = ConcurrentHashMap.newKeySet();
                set.addAll(pSec.getStringList("discovered"));
                discovered.put(uuid, set);

                if (pSec.getBoolean("intro-seen", false)) {
                    introSeen.add(uuid);
                }
                if (pSec.getBoolean("tp-unlocked", false)) {
                    tpUnlocked.add(uuid);
                }

                ConfigurationSection rSec = pSec.getConfigurationSection("crash-restore");
                if (rSec != null) {
                    GameMode gm = GameMode.SURVIVAL;
                    try {
                        gm = GameMode.valueOf(rSec.getString("gamemode", "SURVIVAL"));
                    } catch (IllegalArgumentException ignored) {}
                    pendingRestores.put(uuid, new PendingRestore(
                            rSec.getString("world", "SpawnBrutal"),
                            rSec.getDouble("x", 0.5),
                            rSec.getDouble("y", 90.0),
                            rSec.getDouble("z", 0.5),
                            (float) rSec.getDouble("yaw", 0.0),
                            (float) rSec.getDouble("pitch", 0.0),
                            gm
                    ));
                }
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public synchronized void save() {
        YamlConfiguration yml = new YamlConfiguration();
        Set<UUID> all = new HashSet<>();
        all.addAll(discovered.keySet());
        all.addAll(introSeen);
        all.addAll(tpUnlocked);
        all.addAll(pendingRestores.keySet());

        for (UUID uuid : all) {
            String base = "players." + uuid + ".";
            Set<String> set = discovered.get(uuid);
            if (set != null && !set.isEmpty()) {
                yml.set(base + "discovered", new ArrayList<>(set));
            }
            if (introSeen.contains(uuid)) {
                yml.set(base + "intro-seen", true);
            }
            if (tpUnlocked.contains(uuid)) {
                yml.set(base + "tp-unlocked", true);
            }
            PendingRestore pr = pendingRestores.get(uuid);
            if (pr != null) {
                yml.set(base + "crash-restore.world", pr.worldName());
                yml.set(base + "crash-restore.x", pr.x());
                yml.set(base + "crash-restore.y", pr.y());
                yml.set(base + "crash-restore.z", pr.z());
                yml.set(base + "crash-restore.yaw", pr.yaw());
                yml.set(base + "crash-restore.pitch", pr.pitch());
                yml.set(base + "crash-restore.gamemode", pr.gameMode().name());
            }
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar players.yml: " + e.getMessage());
        }
    }

    public boolean hasDiscovered(UUID uuid, String zoneId) {
        Set<String> set = discovered.get(uuid);
        return set != null && set.contains(zoneId.toLowerCase(Locale.ROOT));
    }

    public boolean markDiscovered(UUID uuid, String zoneId) {
        Set<String> set = discovered.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet());
        return set.add(zoneId.toLowerCase(Locale.ROOT));
    }

    public int getDiscoveredCount(UUID uuid) {
        Set<String> set = discovered.get(uuid);
        return set == null ? 0 : set.size();
    }

    public boolean hasSeenIntro(UUID uuid) {
        return introSeen.contains(uuid);
    }

    public void markIntroSeen(UUID uuid) {
        introSeen.add(uuid);
    }

    public boolean hasPurchasedTeleport(UUID uuid) {
        return tpUnlocked.contains(uuid);
    }

    public void markPurchasedTeleport(UUID uuid) {
        if (tpUnlocked.add(uuid)) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, this::save);
        }
    }

    public void setCrashRestore(Player p) {
        Location l = p.getLocation();
        if (l.getWorld() == null) return;
        pendingRestores.put(p.getUniqueId(), new PendingRestore(
                l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), p.getGameMode()
        ));
    }

    public void clearCrashRestore(UUID uuid) {
        pendingRestores.remove(uuid);
    }

    public void applyPendingRestoreIfAny(Player p) {
        PendingRestore pr = pendingRestores.remove(p.getUniqueId());
        if (pr == null) return;
        p.setInvulnerable(false);
        p.setGameMode(pr.gameMode());
        p.setFlySpeed(0.1f);
        World w = Bukkit.getWorld(pr.worldName());
        if (w != null) {
            p.teleport(new Location(w, pr.x(), pr.y(), pr.z(), pr.yaw(), pr.pitch()));
        }
    }
}
