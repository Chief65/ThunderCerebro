package com.thunderstudios.koth.manager;

import com.thunderstudios.koth.ThunderKothPlugin;
import com.thunderstudios.koth.bossbar.KothBossBar;
import com.thunderstudios.koth.effects.InitiationCinematic;
import com.thunderstudios.koth.effects.KothFlag;
import com.thunderstudios.koth.effects.ZoneBoundaryDisplay;
import com.thunderstudios.koth.hologram.KothHologramHook;
import com.thunderstudios.koth.util.TextUtil;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class KothManager {

    public enum State {
        IDLE,
        CINEMATIC,
        ACTIVE
    }

    private final ThunderKothPlugin plugin;
    private final KothBossBar bossBar;
    private final KothHologramHook hologramHook;
    private final InitiationCinematic cinematic;
    private final ZoneBoundaryDisplay boundaryDisplay;
    private final KothFlag flag;

    private State state = State.IDLE;
    private BukkitTask activeTask;

    private Player currentCapper;
    private int capturedSeconds = 0;
    private int remainingDurationSeconds = 0;
    private boolean isContested = false;

    public KothManager(ThunderKothPlugin plugin) {
        this.plugin = plugin;
        this.bossBar = new KothBossBar();
        this.hologramHook = new KothHologramHook(plugin);
        this.cinematic = new InitiationCinematic(plugin);
        this.boundaryDisplay = new ZoneBoundaryDisplay();
        this.flag = new KothFlag();
    }

    public void initialize() {
        Location center = plugin.getKothConfig().getCenterLocation();
        if (center != null) {
            hologramHook.updateIdle(center);
        }
    }

    public boolean startKoth(boolean withCinematic) {
        if (state != State.IDLE) {
            return false;
        }

        Location center = plugin.getKothConfig().getCenterLocation();
        if (center == null || center.getWorld() == null) {
            plugin.getLogger().warning("No se puede iniciar el KotH: ubicación central no configurada.");
            return false;
        }

        this.remainingDurationSeconds = plugin.getKothConfig().getMaxDurationSeconds();
        this.capturedSeconds = 0;
        this.currentCapper = null;
        this.isContested = false;

        if (withCinematic) {
            this.state = State.CINEMATIC;
            cinematic.play(center, () -> {
                activateCaptureLoop(center);
            });
        } else {
            activateCaptureLoop(center);
        }

        return true;
    }

    private void activateCaptureLoop(Location center) {
        this.state = State.ACTIVE;
        this.bossBar.show();
        this.flag.spawn(center);
        this.boundaryDisplay.spawn(plugin.getKothConfig());
        this.hologramHook.updateActive(center, null, 0, plugin.getKothConfig().getCaptureTimeSeconds());

        // Bucle de captura por segundo
        this.activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (state != State.ACTIVE) {
                    cancel();
                    return;
                }
                tickSecond(center);
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void tickSecond(Location center) {
        remainingDurationSeconds--;
        if (remainingDurationSeconds <= 0) {
            endKothNoWinner();
            return;
        }

        List<Player> inZone = new ArrayList<>();
        for (Player p : center.getWorld().getPlayers()) {
            if (p.getGameMode() != GameMode.SPECTATOR) {
                if (plugin.getKothConfig().isInside(p.getLocation())) {
                    inZone.add(p);
                }
            }
        }

        this.isContested = inZone.size() > 1;

        if (inZone.isEmpty()) {
            if (currentCapper != null) {
                currentCapper.sendMessage(TextUtil.color("&c¡Has salido de la zona del KotH!"));
                currentCapper = null;
                capturedSeconds = 0;
            }
            flag.updateState(false, false);
            boundaryDisplay.updateState(false, false);
        } else if (inZone.size() == 1) {
            Player p = inZone.get(0);
            if (currentCapper == null || !currentCapper.equals(p)) {
                currentCapper = p;
                capturedSeconds = 1;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
                p.sendMessage(TextUtil.color("&a¡Has comenzado a capturar la colina del KotH!"));
            } else {
                capturedSeconds++;
                if (capturedSeconds % 5 == 0) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.2f);
                }
            }

            flag.updateState(true, false);
            boundaryDisplay.updateState(true, false);

            int req = plugin.getKothConfig().getCaptureTimeSeconds();
            if (capturedSeconds >= req) {
                declareWinner(currentCapper);
                return;
            }
        } else {
            // Disputado: múltiples contendientes
            flag.updateState(true, true);
            boundaryDisplay.updateState(true, true);
            for (Player p : inZone) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.8f);
            }
        }

        // Actualizar BossBar y Holograma
        int req = plugin.getKothConfig().getCaptureTimeSeconds();
        bossBar.update(plugin.getKothConfig().getKothName(), remainingDurationSeconds, currentCapper, capturedSeconds, req, isContested);
        hologramHook.updateActive(center, currentCapper, capturedSeconds, req);
    }

    private void declareWinner(Player winner) {
        stopCaptureTask();
        this.state = State.IDLE;

        Location center = plugin.getKothConfig().getCenterLocation();

        // 1. Efecto triunfal de victoria en el estandarte
        flag.playVictoryEffect();

        // 2. Broadcast de victoria en chat
        String banner = """
        &8&m====================================================
        &#FEEB00⚔ &l¡VICTORIA EN EL KOTH! ⚔
        &fEl jugador &#FFF275&l%winner% &fha conquistado la &#FF8B2D%koth%&f.
        &8&m====================================================
        """.replace("%winner%", winner.getName()).replace("%koth%", plugin.getKothConfig().getKothName());

        Bukkit.broadcast(TextUtil.parseComponent(banner));

        // 3. Título personal al vencedor
        Title victoryTitle = Title.title(
                TextUtil.parseComponent("&#FEEB00&l👑 ¡ERES EL REY DE LA COLINA! 👑"),
                TextUtil.parseComponent("&aHas dominado el KotH y reclamado sus tesoros"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(4000), Duration.ofMillis(1000))
        );
        winner.showTitle(victoryTitle);

        // 4. Recompensas de consola
        for (String cmd : plugin.getKothConfig().getRewardCommands()) {
            String parsed = cmd.replace("%player%", winner.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
        }

        // 5. Restablecer Holograma, Barrera y BossBar
        bossBar.hide();
        boundaryDisplay.remove();
        if (center != null) {
            hologramHook.updateIdle(center);
        }

        // 6. Retirar estandarte tras 10 segundos
        new BukkitRunnable() {
            @Override
            public void run() {
                flag.remove();
            }
        }.runTaskLater(plugin, 200L);
    }

    private void endKothNoWinner() {
        stopCaptureTask();
        this.state = State.IDLE;
        bossBar.hide();
        flag.remove();
        boundaryDisplay.remove();

        Location center = plugin.getKothConfig().getCenterLocation();
        if (center != null) {
            hologramHook.updateIdle(center);
        }

        Bukkit.broadcast(TextUtil.parseComponent(
                "&c&l[KotH] &7El tiempo del evento ha expirado sin un vencedor definitivo."
        ));
    }

    public boolean stopKoth() {
        if (state == State.IDLE) {
            return false;
        }

        stopCaptureTask();
        cinematic.cleanup();
        flag.remove();
        boundaryDisplay.remove();
        bossBar.hide();

        Location center = plugin.getKothConfig().getCenterLocation();
        if (center != null) {
            hologramHook.updateIdle(center);
        }

        this.state = State.IDLE;
        this.currentCapper = null;
        this.capturedSeconds = 0;
        this.isContested = false;

        Bukkit.broadcast(TextUtil.parseComponent(
                "&c&l[KotH] &7El evento ha sido detenido por un administrador."
        ));
        return true;
    }

    private void stopCaptureTask() {
        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
    }

    public void shutdown() {
        stopCaptureTask();
        cinematic.cleanup();
        flag.remove();
        boundaryDisplay.remove();
        bossBar.hide();
        hologramHook.cleanup();
    }

    public void cleanup() {
        shutdown();
    }

    public InitiationCinematic getCinematic() { return cinematic; }
    public KothFlag getFlag() { return flag; }
    public State getState() { return state; }
    public Player getCurrentCapper() { return currentCapper; }
    public int getCapturedSeconds() { return capturedSeconds; }
    public int getRemainingDurationSeconds() { return remainingDurationSeconds; }
}
