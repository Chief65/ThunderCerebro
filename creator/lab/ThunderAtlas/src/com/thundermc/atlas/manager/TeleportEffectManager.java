package com.thundermc.atlas.manager;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class TeleportEffectManager {

    private final ThunderAtlasPlugin plugin;
    private final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> combatUntil = new ConcurrentHashMap<>();

    public TeleportEffectManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isTeleporting(UUID uuid) {
        return activeTeleports.containsKey(uuid);
    }

    public void markCombat(UUID uuid) {
        long lockMs = plugin.getConfig().getLong("settings.combat-lock-seconds", 5L) * 1000L;
        combatUntil.put(uuid, System.currentTimeMillis() + lockMs);
    }

    public void cancelTeleport(Player player, String reason) {
        BukkitTask task = activeTeleports.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
            if (reason != null && !reason.isEmpty() && player.isOnline()) {
                player.sendMessage(TextUtil.color("&c✖ " + reason));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            }
        }
    }

    public void cancelAll() {
        for (BukkitTask t : activeTeleports.values()) {
            t.cancel();
        }
        activeTeleports.clear();
    }

    public void teleportToZone(Player player, AtlasZone zone) {
        if (zone == null) return;
        UUID uuid = player.getUniqueId();

        if (plugin.getCinematicTourManager().isInCinematic(uuid)) {
            player.sendMessage(TextUtil.color("&c✖ Termina o salta la cinemática antes de teletransportarte."));
            return;
        }
        if (isTeleporting(uuid)) {
            player.sendMessage(TextUtil.color("&e⚡ Ya estás en medio de un viaje rápido."));
            return;
        }

        long now = System.currentTimeMillis();
        long cUntil = combatUntil.getOrDefault(uuid, 0L);
        if (now < cUntil && !player.hasPermission("thunderatlas.admin")) {
            long sec = Math.max(1L, (cUntil - now + 999L) / 1000L);
            player.sendMessage(TextUtil.color("&c✖ No puedes viajar en combate. Espera &f" + sec + "s&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        long cdUntil = cooldownUntil.getOrDefault(uuid, 0L);
        if (now < cdUntil && !player.hasPermission("thunderatlas.admin")) {
            long sec = Math.max(1L, (cdUntil - now + 999L) / 1000L);
            player.sendMessage(TextUtil.color("&c✖ Espera &f" + sec + "s &cantes de volver a usar el viaje rápido."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        World targetWorld = Bukkit.getWorld(zone.getWorldName());
        if (targetWorld == null) {
            player.sendMessage(TextUtil.color("&c✖ El mundo &f" + zone.getWorldName() + " &cno está cargado."));
            return;
        }

        player.closeInventory();
        long cdMs = plugin.getConfig().getLong("settings.teleport-cooldown-seconds", 3L) * 1000L;
        cooldownUntil.put(uuid, now + cdMs);

        // Pre-carga asíncrona del chunk destino durante la canalización (cero lagazos)
        int chunkX = ((int) Math.floor(zone.getWarpX())) >> 4;
        int chunkZ = ((int) Math.floor(zone.getWarpZ())) >> 4;
        CompletableFuture<Chunk> chunkFuture = targetWorld.getChunkAtAsync(chunkX, chunkZ, true);

        final Particle.DustOptions zoneDust = new Particle.DustOptions(zone.getParticleColor(), 1.35f);
        final Location origin = player.getLocation().clone();

        player.playSound(origin, Sound.BLOCK_BEACON_ACTIVATE, 0.65f, 1.35f);
        player.showTitle(Title.title(
                TextUtil.component("&" + zone.getHexColor() + "&l⚡ " + zone.getName()),
                TextUtil.component("&7Canalizando viaje rápido..."),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(900), Duration.ofMillis(250))
        ));

        BukkitTask task = new BukkitRunnable() {
            int tick = 0;
            final int chargeTicks = 18; // 0.9s fluido

            @Override
            public void run() {
                if (!player.isOnline()) {
                    activeTeleports.remove(uuid);
                    cancel();
                    return;
                }

                // Cancelar si se aleja demasiado en survival
                if (player.getWorld().equals(origin.getWorld())
                        && player.getLocation().distanceSquared(origin) > 6.25
                        && !player.hasPermission("thunderatlas.admin")) {
                    cancelTeleport(player, "Viaje cancelado por movimiento.");
                    return;
                }

                Location cur = player.getLocation();
                double progress = (double) tick / chargeTicks;

                // Doble hélice ascendente alrededor del jugador
                double angle = tick * 0.65;
                double radius = 1.15 * (1.0 - progress * 0.35);
                double yOff = progress * 2.1;
                for (int arm = 0; arm < 2; arm++) {
                    double a = angle + arm * Math.PI;
                    double px = cur.getX() + Math.cos(a) * radius;
                    double pz = cur.getZ() + Math.sin(a) * radius;
                    Location pLoc = new Location(cur.getWorld(), px, cur.getY() + yOff, pz);
                    cur.getWorld().spawnParticle(Particle.DUST, pLoc, 2, 0.04, 0.04, 0.04, 0, zoneDust);
                    if (tick % 2 == 0) {
                        cur.getWorld().spawnParticle(Particle.END_ROD, pLoc, 1, 0, 0, 0, 0.01);
                    }
                }

                if (tick % 4 == 0) {
                    player.playSound(cur, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, (float) (0.85 + progress * 0.85));
                }

                if (tick == chargeTicks - 3) {
                    // Breve transición visual suave
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 14, 0, false, false, false));
                }

                if (tick >= chargeTicks) {
                    if (!chunkFuture.isDone() && tick < chargeTicks + 20) {
                        tick++;
                        return;
                    }
                    activeTeleports.remove(uuid);
                    cancel();
                    completeArrival(player, zone, zoneDust);
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        activeTeleports.put(uuid, task);
    }

    private void completeArrival(Player player, AtlasZone zone, Particle.DustOptions zoneDust) {
        if (!player.isOnline()) return;

        Location dest = plugin.getZoneManager().resolveSafeWarpLocation(zone);
        if (dest == null) {
            player.sendMessage(TextUtil.color("&c✖ No se pudo resolver el destino de &f" + zone.getName()));
            return;
        }

        player.teleport(dest);
        player.setFallDistance(0f);

        // Descubrir zona al viajar
        plugin.getPlayerDataManager().markDiscovered(player.getUniqueId(), zone.getId());

        // Sonido fluido de llegada + timbre temático de la zona
        player.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.55f, 1.35f);
        player.playSound(dest, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.85f, 1.25f);
        playZoneSound(player, zone, 0.45f);

        // Título limpio de bienvenida a la zona
        player.showTitle(Title.title(
                TextUtil.component("&" + zone.getHexColor() + "&l✦ " + zone.getName() + " ✦"),
                TextUtil.component("&7" + zone.getSubtitle()),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1700), Duration.ofMillis(500))
        ));

        // Onda expansiva radial y columna de luz en llegada (12 ticks)
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= 12 || !player.isOnline()) {
                    cancel();
                    return;
                }
                double radius = 0.5 + t * 0.28;
                int points = 18;
                for (int i = 0; i < points; i++) {
                    double a = (2.0 * Math.PI * i) / points;
                    Location ring = dest.clone().add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius);
                    dest.getWorld().spawnParticle(Particle.DUST, ring, 1, 0, 0, 0, 0, zoneDust);
                    if (t == 0 && i % 2 == 0) {
                        dest.getWorld().spawnParticle(Particle.END_ROD, dest.clone().add(0, i * 0.22, 0), 1, 0.15, 0.05, 0.15, 0.02);
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    public static void playZoneSound(Player player, AtlasZone zone, float volume) {
        if (zone == null || zone.getSoundName() == null || zone.getSoundName().isEmpty()) return;
        try {
            Sound s = Sound.valueOf(zone.getSoundName().toUpperCase());
            player.playSound(player.getLocation(), s, volume, zone.getSoundPitch());
        } catch (IllegalArgumentException ignored) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, volume, 1.15f);
        }
    }
}
