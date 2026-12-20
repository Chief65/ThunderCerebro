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
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class CinematicTourManager {

    private static class ActiveTour {
        final UUID playerId;
        final Location originalLoc;
        final GameMode originalGameMode;
        final boolean originalAllowFlight;
        final boolean originalFlying;
        final boolean originalInvulnerable;
        final float originalFlySpeed;
        final boolean returnToPlazaOnFinish;
        BukkitTask task;

        ActiveTour(Player p, boolean returnToPlazaOnFinish) {
            this.playerId = p.getUniqueId();
            this.originalLoc = p.getLocation().clone();
            this.originalGameMode = p.getGameMode();
            this.originalAllowFlight = p.getAllowFlight();
            this.originalFlying = p.isFlying();
            this.originalInvulnerable = p.isInvulnerable();
            this.originalFlySpeed = p.getFlySpeed();
            this.returnToPlazaOnFinish = returnToPlazaOnFinish;
        }
    }

    private final ThunderAtlasPlugin plugin;
    private final Map<UUID, ActiveTour> activeTours = new ConcurrentHashMap<>();

    public CinematicTourManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isInCinematic(UUID uuid) {
        return activeTours.containsKey(uuid);
    }

    public void startFullIntroTour(Player player, boolean returnToPlaza) {
        List<AtlasZone> all = plugin.getZoneManager().getZoneList();
        if (all.isEmpty()) {
            player.sendMessage(TextUtil.color("&c✖ No hay zonas configuradas en el Atlas."));
            return;
        }
        startTour(player, all, true, returnToPlaza);
    }

    public void startSingleZonePreview(Player player, AtlasZone zone) {
        if (zone == null) return;
        startTour(player, List.of(zone), false, false);
    }

    private void startTour(Player player, List<AtlasZone> zones, boolean fullIntro, boolean returnToPlaza) {
        stopCinematic(player, false);
        plugin.getTeleportEffectManager().cancelTeleport(player, null);

        player.closeInventory();
        ActiveTour tour = new ActiveTour(player, returnToPlaza);
        activeTours.put(player.getUniqueId(), tour);
        plugin.getPlayerDataManager().setCrashRestore(player);

        // Entrar en modo cámara cinematográfica segura
        player.setInvulnerable(true);
        player.setGameMode(GameMode.SPECTATOR);
        player.setFlySpeed(0.0f);
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 14, 0, false, false, false));

        if (fullIntro) {
            for (String line : plugin.getConfig().getStringList("cinematic.intro-header")) {
                player.sendMessage(TextUtil.color(line));
            }
            plugin.getPlayerDataManager().markIntroSeen(player.getUniqueId());
        } else {
            player.sendMessage(TextUtil.color("&8[&e⚡&8] &7Iniciando presentación de &" + zones.get(0).getHexColor() + "&l" + zones.get(0).getName() + " &8(Pulsa &fShift &8para volver)"));
        }

        final int ticksPerZone = Math.max(80, plugin.getConfig().getInt("cinematic.ticks-per-zone", 150));
        final int charsPerTick = Math.max(1, plugin.getConfig().getInt("cinematic.chars-per-tick", 1));

        tour.task = new BukkitRunnable() {
            int zoneIndex = 0;
            int tickInZone = 0;
            int lastPrintedChatLine = -1;

            @Override
            public void run() {
                if (!player.isOnline() || !activeTours.containsKey(player.getUniqueId())) {
                    cancel();
                    return;
                }

                if (zoneIndex >= zones.size()) {
                    if (fullIntro) {
                        for (String line : plugin.getConfig().getStringList("cinematic.outro-footer")) {
                            player.sendMessage(TextUtil.color(line));
                        }
                    }
                    stopCinematic(player, true);
                    cancel();
                    return;
                }

                AtlasZone zone = zones.get(zoneIndex);
                World w = Bukkit.getWorld(zone.getWorldName());
                if (w == null) {
                    zoneIndex++;
                    tickInZone = 0;
                    lastPrintedChatLine = -1;
                    return;
                }

                // Inicio de cada plano de zona
                if (tickInZone == 0) {
                    plugin.getPlayerDataManager().markDiscovered(player.getUniqueId(), zone.getId());
                    TeleportEffectManager.playZoneSound(player, zone, 0.7f);
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.65f, 1.15f);

                    // Pre-cargar chunk de la siguiente zona en segundo plano
                    if (zoneIndex + 1 < zones.size()) {
                        AtlasZone next = zones.get(zoneIndex + 1);
                        World nw = Bukkit.getWorld(next.getWorldName());
                        if (nw != null) {
                            nw.getChunkAtAsync(((int) Math.floor(next.getCamStartX())) >> 4, ((int) Math.floor(next.getCamStartZ())) >> 4, true);
                        }
                    }

                    // Título limpio de presentación de la zona
                    String counter = zones.size() > 1 ? " &8(" + (zoneIndex + 1) + "/" + zones.size() + ")" : "";
                    player.showTitle(Title.title(
                            TextUtil.component("&" + zone.getHexColor() + "&l✦ " + zone.getName() + " ✦"),
                            TextUtil.component("&f" + zone.getSubtitle() + counter),
                            Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(2400), Duration.ofMillis(450))
                    ));

                    // Encabezado de la zona en el chat
                    player.sendMessage(TextUtil.color(""));
                    player.sendMessage(TextUtil.color(" &" + zone.getHexColor() + "&l┃ " + zone.getName() + " &8— &7" + zone.getSubtitle()));
                }

                // 1. Movimiento suave de cámara con smoothstep mirando al punto focal
                double u = Math.min(1.0, (double) tickInZone / Math.max(1, ticksPerZone - 1));
                double smooth = u * u * (3.0 - 2.0 * u);

                double cx = lerp(zone.getCamStartX(), zone.getCamEndX(), smooth);
                double cy = lerp(zone.getCamStartY(), zone.getCamEndY(), smooth);
                double cz = lerp(zone.getCamStartZ(), zone.getCamEndZ(), smooth);

                Location camLoc = computeLookAt(w, cx, cy, cz, zone.getCamFocusX(), zone.getCamFocusY(), zone.getCamFocusZ());
                player.teleport(camLoc);

                // 2. Narración Typewriter en ActionBar + aparición progresiva en el Chat
                List<String> lines = zone.getNarration();
                if (!lines.isEmpty()) {
                    int lineCount = lines.size();
                    int ticksPerLine = Math.max(30, ticksPerZone / lineCount);
                    int lineIdx = Math.min(lineCount - 1, tickInZone / ticksPerLine);
                    int tickInLine = tickInZone - (lineIdx * ticksPerLine);

                    String rawLine = lines.get(lineIdx);
                    String coloredLine = TextUtil.color("&f" + rawLine);
                    int totalVis = TextUtil.visibleLength(coloredLine);
                    int revealed = Math.min(totalVis, (tickInLine + 1) * charsPerTick);
                    boolean stillTyping = revealed < totalVis;

                    String prefix = TextUtil.color("&" + zone.getHexColor() + "&l" + zone.getName() + " &8» ");
                    String slice = TextUtil.typewriterSlice(coloredLine, revealed);
                    String cursor = stillTyping ? TextUtil.color("&7▌") : "";
                    player.sendActionBar(TextUtil.component(prefix + slice + cursor));

                    // Sonido tick-tick de máquina de escribir mientras se redacta la frase
                    if (stillTyping && tickInLine % 2 == 0) {
                        float jitter = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.14f;
                        player.playSound(camLoc, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.40f, 1.75f + jitter);
                        player.playSound(camLoc, Sound.UI_BUTTON_CLICK, 0.22f, 1.90f + jitter);
                    }

                    // Cuando termina de escribirse la línea (o al final del bloque), queda registrada en el chat
                    if (!stillTyping && lastPrintedChatLine < lineIdx) {
                        lastPrintedChatLine = lineIdx;
                        player.sendMessage(TextUtil.color(" &" + zone.getHexColor() + "┃ &f" + rawLine));
                        player.playSound(camLoc, Sound.ITEM_BOOK_PAGE_TURN, 0.55f, 1.15f);
                    }
                }

                // Breve fade entre zonas
                if (tickInZone == ticksPerZone - 6 && zoneIndex + 1 < zones.size()) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 14, 0, false, false, false));
                }

                tickInZone++;
                if (tickInZone >= ticksPerZone) {
                    zoneIndex++;
                    tickInZone = 0;
                    lastPrintedChatLine = -1;
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    public void stopCinematic(Player player, boolean completedNormally) {
        if (player == null) return;
        ActiveTour tour = activeTours.remove(player.getUniqueId());
        if (tour == null) return;

        if (tour.task != null) {
            tour.task.cancel();
        }

        plugin.getPlayerDataManager().clearCrashRestore(player.getUniqueId());

        if (player.isOnline()) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
            player.setFlySpeed(tour.originalFlySpeed);
            player.setGameMode(tour.originalGameMode);
            player.setAllowFlight(tour.originalAllowFlight);
            if (tour.originalAllowFlight) {
                player.setFlying(tour.originalFlying);
            }
            player.setInvulnerable(tour.originalInvulnerable);
            player.sendActionBar(TextUtil.component(""));

            Location dest = tour.originalLoc;
            if (completedNormally && tour.returnToPlazaOnFinish) {
                AtlasZone plaza = plugin.getZoneManager().getZone("plaza");
                if (plaza != null) {
                    Location safePlaza = plugin.getZoneManager().resolveSafeWarpLocation(plaza);
                    if (safePlaza != null) dest = safePlaza;
                }
            }
            if (dest != null && dest.getWorld() != null) {
                player.teleport(dest);
            }
            if (completedNormally) {
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.65f, 1.15f);
            } else {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.9f);
                player.sendMessage(TextUtil.color("&e⚡ Cinemática omitida."));
            }
        }
    }

    public void stopAll() {
        for (UUID uuid : new ArrayList<>(activeTours.keySet())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                stopCinematic(p, false);
            } else {
                ActiveTour t = activeTours.remove(uuid);
                if (t != null && t.task != null) t.task.cancel();
            }
        }
    }

    private double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private Location computeLookAt(World w, double x, double y, double z, double fx, double fy, double fz) {
        double dx = fx - x;
        double dy = fy - y;
        double dz = fz - z;
        double distXZ = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(0.001, distXZ)));
        return new Location(w, x, y, z, yaw, pitch);
    }
}
