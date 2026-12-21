package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Main-thread tick profiler & independent daemon freeze watchdog.
 * Captures exact Server thread stacktraces whenever a tick blocks longer than freezeThresholdMs.
 */
public final class TickWatchdog {

    private static final int TICK_RING_SIZE = 100;

    private final Plugin plugin;
    private final ProbeConfig config;
    private final TelemetryDatabase db;
    private final PluginResolver resolver;

    private final LongSupplier runIdSupplier;
    private final IntSupplier activeBotCountSupplier;
    private final Supplier<String> activeScenarioSupplier;
    private final LongSupplier packetsSuppressedSupplier;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile Thread mainServerThread;
    private volatile long lastTickHeartbeatNanos = System.nanoTime();
    private volatile long lastCaptureWallMs = 0L;

    private final double[] recentTickMs = new double[TICK_RING_SIZE];
    private int tickRingIdx = 0;
    private int tickRingCount = 0;
    private long prevTickNano = 0L;

    private long prevGcCount = 0L;
    private long prevGcTimeMs = 0L;
    private long prevPacketsSuppressed = 0L;

    private final AtomicInteger totalSpikesCaptured = new AtomicInteger(0);
    private final AtomicLong lastSampledMsptX100 = new AtomicLong(0);
    private final AtomicLong lastSampledP95X100 = new AtomicLong(0);
    private final AtomicLong lastSampledMaxX100 = new AtomicLong(0);

    private BukkitTask heartbeatTask;
    private BukkitTask samplerTask;
    private Thread watchdogThread;

    public TickWatchdog(Plugin plugin, ProbeConfig config, TelemetryDatabase db, PluginResolver resolver,
                        LongSupplier runIdSupplier, IntSupplier activeBotCountSupplier,
                        Supplier<String> activeScenarioSupplier, LongSupplier packetsSuppressedSupplier) {
        this.plugin = plugin;
        this.config = config;
        this.db = db;
        this.resolver = resolver;
        this.runIdSupplier = runIdSupplier;
        this.activeBotCountSupplier = activeBotCountSupplier;
        this.activeScenarioSupplier = activeScenarioSupplier;
        this.packetsSuppressedSupplier = packetsSuppressedSupplier;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        snapshotGcBaseline();
        prevPacketsSuppressed = packetsSuppressedSupplier.getAsLong();
        lastTickHeartbeatNanos = System.nanoTime();
        prevTickNano = System.nanoTime();

        // Main-thread 1-tick heartbeat
        heartbeatTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.nanoTime();
            if (mainServerThread == null) {
                mainServerThread = Thread.currentThread();
            }
            if (prevTickNano > 0L) {
                double intervalMs = (now - prevTickNano) / 1_000_000.0;
                // Record tick duration derived from Paper's native tick times when available
                long[] paperTicks = Bukkit.getServer().getTickTimes();
                double actualTickMs = (paperTicks != null && paperTicks.length > 0)
                        ? paperTicks[0] / 1_000_000.0
                        : intervalMs;
                synchronized (recentTickMs) {
                    recentTickMs[tickRingIdx] = actualTickMs;
                    tickRingIdx = (tickRingIdx + 1) % TICK_RING_SIZE;
                    if (tickRingCount < TICK_RING_SIZE) tickRingCount++;
                }
            }
            prevTickNano = now;
            lastTickHeartbeatNanos = now;
        }, 1L, 1L);

        // Periodic telemetry sample writer (every N seconds on main thread to read world counters cheaply, writes async to SQLite)
        long periodTicks = config.getSampleIntervalSeconds() * 20L;
        samplerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::capturePeriodicSample, periodTicks, periodTicks);

        // Independent daemon watchdog thread for real-time freeze stacktrace capture
        if (config.isWatchdogEnabled()) {
            watchdogThread = new Thread(this::watchdogLoop, "ThunderProbe-Watchdog");
            watchdogThread.setDaemon(true);
            watchdogThread.start();
        }
    }

    private void watchdogLoop() {
        final long pollMs = config.getWatchdogPollIntervalMs();
        final long thresholdMs = config.getFreezeThresholdMs();
        final long cooldownMs = config.getCaptureCooldownMs();

        while (running.get()) {
            try {
                Thread.sleep(pollMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }

            Thread main = this.mainServerThread;
            if (main == null || !running.get()) continue;

            // Normal tick cadence is 50ms; stall = time elapsed beyond 50ms budget since last tick heartbeat
            long elapsedMs = (System.nanoTime() - lastTickHeartbeatNanos) / 1_000_000L;
            long overBudgetMs = elapsedMs - 50L;
            if (overBudgetMs >= thresholdMs) {
                long nowWall = System.currentTimeMillis();
                if (nowWall - lastCaptureWallMs < cooldownMs) continue;
                lastCaptureWallMs = nowWall;

                long runId = runIdSupplier.getAsLong();
                if (runId <= 0) continue;

                StackTraceElement[] stack = main.getStackTrace();
                if (stack.length == 0) continue;

                // Filter idle server waiting on park/sleep between ticks
                String topMethod = stack[0].getClassName() + "." + stack[0].getMethodName();
                if (topMethod.contains("LockSupport.park") || topMethod.contains("Thread.sleep")) {
                    continue;
                }

                PluginResolver.ResolvedCulprit culprit = resolver.resolveFromStack(stack, "ServerThread");
                String compactStack = PluginResolver.stackToCompactString(stack, 28);
                String fp = culprit.plugin() + "|" + culprit.frame();

                totalSpikesCaptured.incrementAndGet();
                db.insertLagSpike(
                        runId,
                        elapsedMs,
                        culprit.plugin(),
                        culprit.frame(),
                        activeBotCountSupplier.getAsInt(),
                        activeScenarioSupplier.get(),
                        fp,
                        compactStack
                );
            }
        }
    }

    private void capturePeriodicSample() {
        long runId = runIdSupplier.getAsLong();
        if (runId <= 0) return;

        double[] tpsArr = Bukkit.getServer().getTPS();
        double tps1m = (tpsArr != null && tpsArr.length > 0) ? Math.min(20.0, tpsArr[0]) : 20.0;

        double msptAvg = Bukkit.getServer().getAverageTickTime();
        double msptP95;
        double msptMax;

        synchronized (recentTickMs) {
            if (tickRingCount == 0) {
                msptP95 = msptAvg;
                msptMax = msptAvg;
            } else {
                double[] copy = Arrays.copyOf(recentTickMs, tickRingCount);
                Arrays.sort(copy);
                int p95Idx = Math.min(tickRingCount - 1, (int) Math.ceil(tickRingCount * 0.95) - 1);
                msptP95 = copy[Math.max(0, p95Idx)];
                msptMax = copy[tickRingCount - 1];
            }
        }

        lastSampledMsptX100.set(Math.round(msptAvg * 100.0));
        lastSampledP95X100.set(Math.round(msptP95 * 100.0));
        lastSampledMaxX100.set(Math.round(msptMax * 100.0));

        Runtime rt = Runtime.getRuntime();
        int heapUsedMb = (int) ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L));
        int heapMaxMb = (int) (rt.maxMemory() / (1024L * 1024L));

        long[] gcNow = readGcStats();
        long gcCountDelta = Math.max(0L, gcNow[0] - prevGcCount);
        long gcTimeDelta = Math.max(0L, gcNow[1] - prevGcTimeMs);
        prevGcCount = gcNow[0];
        prevGcTimeMs = gcNow[1];

        int loadedChunks = 0;
        int totalEntities = 0;
        for (World w : Bukkit.getWorlds()) {
            loadedChunks += w.getLoadedChunks().length;
            totalEntities += w.getEntityCount();
        }

        int activeBots = activeBotCountSupplier.getAsInt();
        int realPlayers = Math.max(0, Bukkit.getOnlinePlayers().size() - activeBots);

        long currentSuppressed = packetsSuppressedSupplier.getAsLong();
        long suppressedDelta = Math.max(0L, currentSuppressed - prevPacketsSuppressed);
        prevPacketsSuppressed = currentSuppressed;

        db.updateRunPeaks(runId, activeBots, realPlayers);
        db.insertTickSample(
                runId, tps1m, msptAvg, msptP95, msptMax,
                heapUsedMb, heapMaxMb, gcCountDelta, gcTimeDelta,
                loadedChunks, totalEntities, activeBots, realPlayers, suppressedDelta
        );
    }

    private void snapshotGcBaseline() {
        long[] gc = readGcStats();
        prevGcCount = gc[0];
        prevGcTimeMs = gc[1];
    }

    private static long[] readGcStats() {
        long count = 0;
        long time = 0;
        List<GarbageCollectorMXBean> beans = ManagementFactory.getGarbageCollectorMXBeans();
        for (GarbageCollectorMXBean bean : beans) {
            long c = bean.getCollectionCount();
            long t = bean.getCollectionTime();
            if (c > 0) count += c;
            if (t > 0) time += t;
        }
        return new long[]{count, time};
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) return;
        if (heartbeatTask != null) heartbeatTask.cancel();
        if (samplerTask != null) samplerTask.cancel();
        if (watchdogThread != null) {
            watchdogThread.interrupt();
        }
    }

    public int getTotalSpikesCaptured() { return totalSpikesCaptured.get(); }
    public void resetCounters() { totalSpikesCaptured.set(0); }
    public double getLastMsptAvg() { return lastSampledMsptX100.get() / 100.0; }
    public double getLastMsptP95() { return lastSampledP95X100.get() / 100.0; }
    public double getLastMsptMax() { return lastSampledMaxX100.get() / 100.0; }
}
