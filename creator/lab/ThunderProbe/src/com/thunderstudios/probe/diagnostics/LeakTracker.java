package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Marker;

import java.lang.management.ManagementFactory;
import java.util.Locale;

/**
 * Captures BASELINE, PEAK, and POST_CLEANUP JVM & World snapshots to detect
 * memory, chunk, entity (including Display/Marker), and Bukkit task leaks.
 */
public final class LeakTracker {

    private final ProbeConfig config;
    private final TelemetryDatabase db;

    private volatile Snapshot baseline;
    private volatile Snapshot peak;

    public LeakTracker(ProbeConfig config, TelemetryDatabase db) {
        this.config = config;
        this.db = db;
    }

    public Snapshot captureBaseline() {
        this.baseline = takeSnapshot("BASELINE");
        this.peak = this.baseline;
        return this.baseline;
    }

    public Snapshot updatePeak() {
        Snapshot now = takeSnapshot("PEAK");
        if (this.peak == null || now.heapUsedMb() > this.peak.heapUsedMb() || now.totalEntities() > this.peak.totalEntities()) {
            this.peak = now;
        }
        return now;
    }

    public LeakReport evaluatePostCleanup(long runId) {
        if (config.isActiveSandbox() && config.isHintGcInSandbox()) {
            System.gc();
        }
        Snapshot post = takeSnapshot("POST_CLEANUP");
        Snapshot base = this.baseline;
        if (base == null) {
            return new LeakReport(post, post, 0, 0, 0, 0, 0);
        }

        int heapDelta = post.heapUsedMb() - base.heapUsedMb();
        int chunkDelta = post.loadedChunks() - base.loadedChunks();
        int entityDelta = post.totalEntities() - base.totalEntities();
        int displayDelta = post.displayAndMarkerEntities() - base.displayAndMarkerEntities();
        int taskDelta = post.bukkitTasks() - base.bukkitTasks();

        if (runId > 0) {
            if (heapDelta > config.getMaxHeapGrowthMb()) {
                String sev = heapDelta > config.getMaxHeapGrowthMb() * 2 ? "CRITICAL" : "HIGH";
                db.insertFinding(runId, "MEMORY_LEAK", sev, "JVM/Plugins",
                        "Crecimiento residual de Heap tras desconectar bots (+" + heapDelta + " MB)",
                        String.format(Locale.US, "{\"baseline_mb\":%d,\"peak_mb\":%d,\"post_mb\":%d,\"delta_mb\":%d}",
                                base.heapUsedMb(), peak != null ? peak.heapUsedMb() : post.heapUsedMb(), post.heapUsedMb(), heapDelta));
            }
            if (chunkDelta > config.getMaxChunkGrowth()) {
                db.insertFinding(runId, "CHUNK_LEAK", "HIGH", "World/Plugins",
                        "Chunks sin descargar tras finalizar prueba (+" + chunkDelta + " chunks)",
                        String.format(Locale.US, "{\"baseline\":%d,\"post\":%d,\"delta\":%d}",
                                base.loadedChunks(), post.loadedChunks(), chunkDelta));
            }
            if (entityDelta > config.getMaxEntityGrowth() || displayDelta > 5) {
                db.insertFinding(runId, "ENTITY_LEAK", displayDelta > 5 ? "HIGH" : "WARN", "World/Plugins",
                        "Entidades residuales tras desconexion (+" + entityDelta + " totales, +" + displayDelta + " Display/Marker)",
                        String.format(Locale.US, "{\"baseline_entities\":%d,\"post_entities\":%d,\"display_delta\":%d}",
                                base.totalEntities(), post.totalEntities(), displayDelta));
            }
            if (taskDelta > config.getMaxTaskGrowth()) {
                db.insertFinding(runId, "TASK_LEAK", "HIGH", "Scheduler/Plugins",
                        "Tareas Bukkit activas no canceladas tras desconectar bots (+" + taskDelta + " tasks)",
                        String.format(Locale.US, "{\"baseline_tasks\":%d,\"post_tasks\":%d,\"delta\":%d}",
                                base.bukkitTasks(), post.bukkitTasks(), taskDelta));
            }
        }

        return new LeakReport(base, post, heapDelta, chunkDelta, entityDelta, displayDelta, taskDelta);
    }

    public static Snapshot takeSnapshot(String label) {
        Runtime rt = Runtime.getRuntime();
        int heapUsedMb = (int) ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L));
        int heapMaxMb = (int) (rt.maxMemory() / (1024L * 1024L));
        int chunks = 0;
        int entities = 0;
        int displays = 0;
        for (World w : Bukkit.getWorlds()) {
            chunks += w.getLoadedChunks().length;
            entities += w.getEntityCount();
            for (Entity e : w.getEntities()) {
                if (e instanceof Display || e instanceof Marker) {
                    displays++;
                }
            }
        }
        int tasks = Bukkit.getScheduler().getPendingTasks().size();
        int threads = ManagementFactory.getThreadMXBean().getThreadCount();
        return new Snapshot(label, heapUsedMb, heapMaxMb, chunks, entities, displays, tasks, threads);
    }

    public record Snapshot(String label, int heapUsedMb, int heapMaxMb, int loadedChunks,
                           int totalEntities, int displayAndMarkerEntities, int bukkitTasks, int threads) {}

    public record LeakReport(Snapshot baseline, Snapshot post, int heapDeltaMb, int chunkDelta,
                             int entityDelta, int displayDelta, int taskDelta) {}
}
