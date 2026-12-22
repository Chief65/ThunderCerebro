package com.thundermc.rtp;

import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class RtpManager {

    private static final Set<Material> UNSAFE_BLOCKS = Set.of(
            Material.LAVA, Material.WATER, Material.MAGMA_BLOCK, Material.CACTUS,
            Material.FIRE, Material.SOUL_FIRE, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
            Material.SWEET_BERRY_BUSH, Material.POWDER_SNOW, Material.COBWEB,
            Material.VOID_AIR, Material.BEDROCK
    );

    private final ThunderRTPPlugin plugin;
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> pendingTasks = new ConcurrentHashMap<>();

    public RtpManager(ThunderRTPPlugin plugin) {
        this.plugin = plugin;
    }

    public void cancelAll() {
        for (BukkitTask t : pendingTasks.values()) {
            t.cancel();
        }
        pendingTasks.clear();
    }

    public void startRtp(Player player) {
        if (pendingTasks.containsKey(player.getUniqueId())) {
            player.sendMessage(TextUtil.legacy("&#FEEB00&lRTP &8» &eYa tienes un teletransporte en curso."));
            return;
        }

        if (!player.hasPermission("thunderrtp.bypass.cooldown")) {
            long cdSec = plugin.getConfig().getLong("rtp.cooldown-seconds", 30);
            Long last = cooldowns.get(player.getUniqueId());
            if (last != null) {
                long rem = cdSec - ((System.currentTimeMillis() - last) / 1000L);
                if (rem > 0) {
                    player.sendMessage(TextUtil.legacy("&#FF3B3B&lRTP &8» &cDebes esperar &e" + rem + "s &cpara volver a usar RTP."));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                    return;
                }
            }
        }

        String worldName = plugin.getConfig().getString("rtp.world", "world");
        World targetWorld = Bukkit.getWorld(worldName);
        if (targetWorld == null) {
            player.sendMessage(TextUtil.legacy("&#FF3B3B&lRTP &8» &cEl mundo &f" + worldName + " &cno está cargado."));
            return;
        }

        int countdown = Math.max(0, plugin.getConfig().getInt("animation.countdown-seconds", 3));
        boolean cancelOnMove = plugin.getConfig().getBoolean("animation.cancel-on-move", true);
        Location startLoc = player.getLocation().clone();

        player.sendMessage(TextUtil.legacy("&#1DC8FF&lRTP &8» &7Buscando zona segura en &f" + worldName + "&7..."));
        searchSafeLocation(targetWorld, 0, safeLoc -> {
            if (!player.isOnline()) return;
            if (safeLoc == null) {
                player.sendMessage(TextUtil.legacy("&#FF3B3B&lRTP &8» &cNo se encontró una ubicación segura. Inténtalo de nuevo."));
                return;
            }

            if (countdown <= 0) {
                executeTeleport(player, safeLoc);
                return;
            }

            final int totalTicks = countdown * 20;
            BukkitTask task = new BukkitRunnable() {
                int tick = 0;

                @Override
                public void run() {
                    if (!player.isOnline()) {
                        pendingTasks.remove(player.getUniqueId());
                        cancel();
                        return;
                    }
                    if (cancelOnMove && player.getWorld().equals(startLoc.getWorld())
                            && player.getLocation().distanceSquared(startLoc) > 1.8) {
                        pendingTasks.remove(player.getUniqueId());
                        player.sendMessage(TextUtil.legacy("&#FF3B3B&lRTP &8» &cTeletransporte cancelado porque te moviste."));
                        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.9f);
                        cancel();
                        return;
                    }

                    // Animación custom: doble hélice ascendente de partículas + pulso de sonido
                    Location pLoc = player.getLocation();
                    World pw = pLoc.getWorld();
                    if (pw != null) {
                        double angle = tick * 0.45;
                        double yOff = (tick / (double) totalTicks) * 2.1;
                        double rad = 1.05 - (tick / (double) totalTicks) * 0.35;
                        for (int k = 0; k < 2; k++) {
                            double th = angle + k * Math.PI;
                            double px = pLoc.getX() + Math.cos(th) * rad;
                            double pz = pLoc.getZ() + Math.sin(th) * rad;
                            pw.spawnParticle(Particle.END_ROD, px, pLoc.getY() + yOff, pz, 1, 0, 0, 0, 0);
                            pw.spawnParticle(Particle.PORTAL, px, pLoc.getY() + yOff * 0.8, pz, 2, 0.05, 0.05, 0.05, 0.02);
                        }
                    }

                    if (tick % 20 == 0) {
                        int remSec = countdown - (tick / 20);
                        if (remSec > 0) {
                            player.showTitle(Title.title(
                                    TextUtil.legacy("&#1DC8FF&lᴇxᴘʟᴏʀᴀɴᴅᴏ..."),
                                    TextUtil.legacy("&7Teletransporte en &#FEEB00&l" + remSec + "s"),
                                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(200))
                            ));
                            player.playSound(pLoc, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.85f + (countdown - remSec) * 0.25f);
                        }
                    }

                    if (tick >= totalTicks) {
                        pendingTasks.remove(player.getUniqueId());
                        cancel();
                        executeTeleport(player, safeLoc);
                        return;
                    }
                    tick += 2;
                }
            }.runTaskTimer(plugin, 0L, 2L);

            pendingTasks.put(player.getUniqueId(), task);
        });
    }

    private void executeTeleport(Player player, Location target) {
        cooldowns.put(player.getUniqueId(), System.currentTimeMillis());
        Location dest = target.clone();
        dest.setYaw(player.getLocation().getYaw());
        dest.setPitch(0.0f);

        player.teleportAsync(dest).thenAccept(ok -> {
            if (!ok || !player.isOnline()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                World w = dest.getWorld();
                if (w != null) {
                    // Explosión visual limpia de llegada
                    w.spawnParticle(Particle.TOTEM_OF_UNDYING, dest.clone().add(0, 1.0, 0), 28, 0.45, 0.7, 0.45, 0.18);
                    w.spawnParticle(Particle.END_ROD, dest.clone().add(0, 1.0, 0), 16, 0.5, 0.6, 0.5, 0.06);
                    for (int i = 0; i < 16; i++) {
                        double th = i * Math.PI * 2.0 / 16.0;
                        w.spawnParticle(Particle.CLOUD, dest.getX() + Math.cos(th) * 1.1, dest.getY() + 0.15,
                                dest.getZ() + Math.sin(th) * 1.1, 1, 0, 0.02, 0, 0.01);
                    }
                }
                player.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.15f);
                player.playSound(dest, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.65f, 1.35f);
                player.showTitle(Title.title(
                        TextUtil.legacy("&#3CDB10&l¡ᴀᴠᴇɴᴛᴜʀᴀ ɪɴɪᴄɪᴀᴅᴀ!"),
                        TextUtil.legacy("&7Has llegado a &f" + dest.getBlockX() + ", " + dest.getBlockY() + ", " + dest.getBlockZ()),
                        Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(400))
                ));
            });
        });
    }

    private void searchSafeLocation(World world, int attempt, java.util.function.Consumer<Location> callback) {
        int maxAttempts = Math.max(1, plugin.getConfig().getInt("rtp.max-attempts", 18));
        if (attempt >= maxAttempts) {
            callback.accept(null);
            return;
        }

        int minR = Math.max(0, plugin.getConfig().getInt("rtp.min-radius", 500));
        int maxR = Math.max(minR + 50, plugin.getConfig().getInt("rtp.max-radius", 4500));
        int cx = plugin.getConfig().getInt("rtp.center-x", 0);
        int cz = plugin.getConfig().getInt("rtp.center-z", 0);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double angle = rng.nextDouble(0.0, Math.PI * 2.0);
        double dist = minR + rng.nextDouble() * (maxR - minR);
        int bx = cx + (int) Math.round(Math.cos(angle) * dist);
        int bz = cz + (int) Math.round(Math.sin(angle) * dist);

        // Respetar WorldBorder del mundo si existe
        WorldBorder border = world.getWorldBorder();
        if (!border.isInside(new Location(world, bx, 64, bz))) {
            searchSafeLocation(world, attempt + 1, callback);
            return;
        }

        world.getChunkAtAsync(bx >> 4, bz >> 4, true).thenAccept(chunk -> {
            if (chunk == null) {
                Bukkit.getScheduler().runTask(plugin, () -> searchSafeLocation(world, attempt + 1, callback));
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                int topY = world.getHighestBlockYAt(bx, bz, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                if (topY <= world.getMinHeight() + 2 || topY >= world.getMaxHeight() - 3) {
                    searchSafeLocation(world, attempt + 1, callback);
                    return;
                }
                Block ground = world.getBlockAt(bx, topY, bz);
                Block feet = world.getBlockAt(bx, topY + 1, bz);
                Block head = world.getBlockAt(bx, topY + 2, bz);

                if (!ground.getType().isSolid() || UNSAFE_BLOCKS.contains(ground.getType())
                        || !feet.isPassable() || !head.isPassable()
                        || feet.isLiquid() || head.isLiquid()) {
                    searchSafeLocation(world, attempt + 1, callback);
                    return;
                }

                Location candidate = new Location(world, bx + 0.5, topY + 1.0, bz + 0.5);
                if (plugin.getConfig().getBoolean("rtp.respect-worldguard", true) && isInsideWorldGuardRegion(candidate)) {
                    searchSafeLocation(world, attempt + 1, callback);
                    return;
                }
                callback.accept(candidate);
            });
        });
    }

    private boolean isInsideWorldGuardRegion(Location loc) {
        if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) return false;
        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgClass.getMethod("getPlatform").invoke(wg);
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            Class<?> bukkitAdapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object weWorld = bukkitAdapter.getMethod("adapt", World.class).invoke(null, loc.getWorld());
            Object regions = container.getClass().getMethod("get", Class.forName("com.sk89q.worldedit.world.World")).invoke(container, weWorld);
            if (regions == null) return false;
            Class<?> bv3 = Class.forName("com.sk89q.worldedit.math.BlockVector3");
            Object vec = bv3.getMethod("at", int.class, int.class, int.class)
                    .invoke(null, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            Method getApplicable = regions.getClass().getMethod("getApplicableRegions", bv3);
            Object set = getApplicable.invoke(regions, vec);
            int size = (int) set.getClass().getMethod("size").invoke(set);
            return size > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
