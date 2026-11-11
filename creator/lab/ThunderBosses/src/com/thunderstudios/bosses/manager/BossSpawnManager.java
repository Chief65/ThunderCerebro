package com.thunderstudios.bosses.manager;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.ActiveBossFight;
import com.thunderstudios.bosses.model.BossDefinition;
import com.thunderstudios.cinematics.api.CinematicAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.*;

public class BossSpawnManager {

    private final ThunderBossesPlugin plugin;
    private final Map<String, Long> nextSpawnTimeMap = new HashMap<>();
    private final Set<Integer> alertedAlertIntervals = new HashSet<>();
    private BukkitTask mainScheduleTask;

    public BossSpawnManager(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();

        // Inicializar tiempos de spawn
        for (BossDefinition boss : plugin.getConfigManager().getAllBosses()) {
            long next = System.currentTimeMillis() + (boss.getSpawnIntervalSeconds() * 1000L);
            nextSpawnTimeMap.put(boss.getId(), next);
        }

        // Tarea cada 1 segundo (20 ticks) para alertas y expiraciones
        mainScheduleTask = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    public void stop() {
        if (mainScheduleTask != null) {
            mainScheduleTask.cancel();
            mainScheduleTask = null;
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();

        // 1. Comprobar tiempo de combate de bosses activos
        for (ActiveBossFight fight : new ArrayList<>(plugin.getDamageTracker().getActiveFights())) {
            if (fight.isExpired()) {
                plugin.getDamageTracker().handleBossTimeout(fight.getBossEntity());
            } else {
                // Actualizar holograma sobre el boss vivo
                plugin.getBossHologramHook().updateCombatHologram(fight);
            }
        }

        // 2. Comprobar programacion de aparicion de cada jefe
        for (BossDefinition boss : plugin.getConfigManager().getAllBosses()) {
            // Si ya hay una batalla activa de este jefe, no iniciamos otra
            boolean hasActiveFight = plugin.getDamageTracker().getActiveFights().stream()
                    .anyMatch(f -> f.getDefinition().getId().equalsIgnoreCase(boss.getId()));
            if (hasActiveFight) continue;

            long spawnTime = nextSpawnTimeMap.getOrDefault(boss.getId(), 0L);
            long diffSec = (spawnTime - now) / 1000L;

            if (diffSec <= 0) {
                // Iniciar spawn
                startSpawnSequence(boss);
                long next = now + (boss.getSpawnIntervalSeconds() * 1000L);
                nextSpawnTimeMap.put(boss.getId(), next);
            } else {
                handleAlerts(boss, (int) diffSec);
            }
        }
    }

    private void handleAlerts(BossDefinition boss, int secondsLeft) {
        // Alertas de 10 min (600s), 5 min (300s), 1 min (60s)
        if (secondsLeft == 600 || secondsLeft == 300 || secondsLeft == 60) {
            int mins = secondsLeft / 60;
            Component title = LegacyComponentSerializer.legacySection().deserialize("§4§l⚡ ¡ALERTA DE JEFE! ⚡");
            Component subtitle = LegacyComponentSerializer.legacySection().deserialize(
                    "§e" + boss.getDisplayName() + " §7aparecerá en §f" + mins + " " + (mins == 1 ? "minuto" : "minutos") + "§7."
            );
            Title t = Title.title(title, subtitle, Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(400)));

            for (Player p : Bukkit.getOnlinePlayers()) {
                p.showTitle(t);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.75f);
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1.2f, 0.8f);
            }
        }

        // Cuenta regresiva 5s, 4s, 3s, 2s, 1s
        if (secondsLeft >= 1 && secondsLeft <= 5) {
            float pitch = 0.8f + ((5 - secondsLeft) * 0.25f);
            Component title = LegacyComponentSerializer.legacySection().deserialize("§4§l⚔ " + secondsLeft + " ⚔");
            Component subtitle = LegacyComponentSerializer.legacySection().deserialize("§e¡" + boss.getDisplayName() + " §eestá surgiendo!");
            Title t = Title.title(title, subtitle, Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(800), Duration.ofMillis(200)));

            for (Player p : Bukkit.getOnlinePlayers()) {
                p.showTitle(t);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.5f, pitch);
            }
        }
    }

    public void startSpawnSequence(BossDefinition boss) {
        Location spawnLoc = boss.getSpawnLocation();
        if (spawnLoc == null || spawnLoc.getWorld() == null) {
            plugin.getLogger().warning("No se puede spawnear a " + boss.getId() + ": ubicacion de spawn invalida.");
            return;
        }

        double radius = boss.getCinematicRadius();
        List<Player> viewers = new ArrayList<>();
        for (Player p : spawnLoc.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(spawnLoc) <= (radius * radius)) {
                viewers.add(p);
            }
        }

        // Si hay espectadores, reproducir la cinematica primero
        if (!viewers.isEmpty() && Bukkit.getPluginManager().isPluginEnabled("ThunderCinematics")) {
            CinematicAPI.play(boss.getCinematicId(), spawnLoc, viewers, () -> {
                spawnBossEntity(boss, spawnLoc);
            });
        } else {
            // Sin espectadores cercanos, spawnear directamente
            spawnBossEntity(boss, spawnLoc);
        }
    }

    public void spawnBossEntity(BossDefinition boss, Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        Entity spawnedEntity = null;

        // 1. Intentar spawnear via MythicMobs si esta disponible y configurado
        if (boss.getMobType().startsWith("mythic:") && Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) {
            try {
                String mythicName = boss.getMobType().substring("mythic:".length());
                io.lumine.mythic.bukkit.MythicBukkit mb = io.lumine.mythic.bukkit.MythicBukkit.inst();
                spawnedEntity = mb.getAPIHelper().spawnMythicMob(mythicName, loc);
            } catch (Throwable t) {
                plugin.getLogger().warning("Error al spawnear MythicMob " + boss.getMobType() + ": " + t.getMessage() + ". Usando fallback nativo.");
            }
        }

        // 2. Fallback nativo de Paper (Warden o Boss customizado)
        if (spawnedEntity == null) {
            EntityType type = EntityType.WARDEN;
            if (boss.getMobType().startsWith("native:")) {
                try {
                    type = EntityType.valueOf(boss.getMobType().substring("native:".length()).toUpperCase());
                } catch (IllegalArgumentException ignored) {}
            }

            spawnedEntity = world.spawn(loc, type.getEntityClass(), e -> {
                e.setCustomNameVisible(true);
                e.customName(LegacyComponentSerializer.legacySection().deserialize(boss.getDisplayName()));
                e.setPersistent(false);

                if (e instanceof LivingEntity living) {
                    try {
                        living.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(boss.getMaxHealth());
                        living.setHealth(boss.getMaxHealth());
                    } catch (Throwable ignored) {}
                }
            });
        }

        if (spawnedEntity != null) {
            plugin.getDamageTracker().registerFight(spawnedEntity, boss);
            plugin.getBossHologramHook().spawnCombatHologram(spawnedEntity, boss);

            Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(
                    "§c§l[!] " + boss.getDisplayName() + " §aha aparecido en §e" + loc.getWorld().getName() + " §7(" +
                            loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")§a. §e¡Tenéis " +
                            (boss.getCombatTimeLimitSeconds() / 60) + " minutos para vencerlo!"
            ));
        }
    }

    public long getNextSpawnTime(String bossId) {
        return nextSpawnTimeMap.getOrDefault(bossId.toLowerCase(), 0L);
    }

    public void setNextSpawnTime(String bossId, long timeMillis) {
        nextSpawnTimeMap.put(bossId.toLowerCase(), timeMillis);
    }
}
