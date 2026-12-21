package com.thunderstudios.probe;

import com.thunderstudios.probe.bot.BotManager;
import com.thunderstudios.probe.bot.BotProtectionListener;
import com.thunderstudios.probe.bot.ScenarioType;
import com.thunderstudios.probe.bot.nms.NmsBotAdapter;
import com.thunderstudios.probe.bot.nms.Paper12111BotAdapter;
import com.thunderstudios.probe.command.ProbeCommand;
import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import com.thunderstudios.probe.diagnostics.ActionProfiler;
import com.thunderstudios.probe.diagnostics.EconomyInvariantAuditor;
import com.thunderstudios.probe.diagnostics.EventConflictAuditor;
import com.thunderstudios.probe.diagnostics.LeakTracker;
import com.thunderstudios.probe.diagnostics.Log4jInterceptor;
import com.thunderstudios.probe.diagnostics.PermissionAuditor;
import com.thunderstudios.probe.diagnostics.PluginResolver;
import com.thunderstudios.probe.diagnostics.TickWatchdog;
import com.thunderstudios.probe.report.ReportExporter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class ThunderProbePlugin extends JavaPlugin {

    private ProbeConfig probeConfig;
    private TelemetryDatabase database;
    private ReportExporter reportExporter;
    private PluginResolver pluginResolver;
    private ActionProfiler actionProfiler;
    private TickWatchdog tickWatchdog;
    private Log4jInterceptor logInterceptor;
    private EventConflictAuditor eventConflictAuditor;
    private LeakTracker leakTracker;
    private PermissionAuditor permissionAuditor;
    private EconomyInvariantAuditor economyAuditor;
    private NmsBotAdapter botAdapter;
    private BotManager botManager;

    private final AtomicLong activeRunId = new AtomicLong(-1L);
    private final AtomicBoolean stressRunActive = new AtomicBoolean(false);
    private volatile int activeRunPeakBots = 0;
    private volatile int activeRunPeakReal = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.probeConfig = new ProbeConfig(getConfig(), getDataFolder());

        File dbFile = new File(getDataFolder(), "telemetry.db");
        File reportsDir = new File(getDataFolder(), "reports");
        this.database = new TelemetryDatabase(dbFile, getLogger());
        try {
            this.database.initialize();
        } catch (Exception e) {
            getLogger().severe("[ThunderProbe] Error critico inicializando SQLite: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        this.reportExporter = new ReportExporter(database, reportsDir);

        this.pluginResolver = new PluginResolver();
        this.pluginResolver.refreshIndex();

        this.actionProfiler = new ActionProfiler();
        this.eventConflictAuditor = new EventConflictAuditor();
        this.leakTracker = new LeakTracker(probeConfig, database);
        this.permissionAuditor = new PermissionAuditor(probeConfig);
        this.economyAuditor = new EconomyInvariantAuditor(probeConfig, database);
        this.economyAuditor.hook();

        this.botAdapter = new Paper12111BotAdapter(getLogger());
        this.botManager = new BotManager(
                this, probeConfig, database, botAdapter,
                actionProfiler, economyAuditor, pluginResolver,
                activeRunId::get
        );
        this.botManager.setCallbacks(
                reason -> stopActiveStressRun("ABORTED_CIRCUIT_BREAKER", reason),
                () -> stopActiveStressRun("COMPLETED", null)
        );
        this.botManager.startLoops();
        Bukkit.getPluginManager().registerEvents(new BotProtectionListener(botManager, database, activeRunId::get), this);

        this.tickWatchdog = new TickWatchdog(
                this, probeConfig, database, pluginResolver,
                activeRunId::get,
                botManager::getActiveBotCount,
                botManager::getActiveScenarioName,
                botManager::getTotalPacketsSuppressed
        );
        this.tickWatchdog.start();

        this.logInterceptor = new Log4jInterceptor(probeConfig, database, pluginResolver, activeRunId::get);
        this.logInterceptor.attach();

        // Register /tprobe command
        PluginCommand cmd = getCommand("tprobe");
        if (cmd != null) {
            ProbeCommand handler = new ProbeCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        // Start passive background monitoring run once server finishes enabling all plugins
        Bukkit.getScheduler().runTaskLater(this, () -> {
            pluginResolver.refreshIndex();
            economyAuditor.hook();
            startPassiveSession();
            // Run an initial passive HandlerList & Permission audit 3 seconds after boot (only if still passive)
            Bukkit.getScheduler().runTaskLater(this, () -> {
                long rid = activeRunId.get();
                if (rid > 0 && !stressRunActive.get()) {
                    eventConflictAuditor.runAudit(rid, database);
                    permissionAuditor.runAudit(rid, database, null);
                }
            }, 60L);
        }, 20L);

        getLogger().info("============================================================");
        getLogger().info("ThunderProbe v1.0.0 habilitado");
        getLogger().info("Modo configurado: " + probeConfig.getConfiguredMode()
                + " | Modo efectivo: " + probeConfig.getEffectiveMode()
                + " | SANDBOX_UNLOCK.flag: " + (probeConfig.isSandboxFlagPresent() ? "PRESENTE" : "AUSENTE"));
        getLogger().info("Vault Economy Hook: " + (economyAuditor.isHooked() ? "ACTIVO" : "NO DETECTADO")
                + " | Max Bots: " + probeConfig.getMaxBots()
                + " | Heap Circuit Breaker: " + probeConfig.getThrottleHeapPercent() + "% / " + probeConfig.getCriticalHeapPercent() + "%");
        getLogger().info("SQLite DB: " + dbFile.getAbsolutePath());
        getLogger().info("============================================================");
    }

    @Override
    public void onDisable() {
        long rid = activeRunId.get();
        if (botManager != null) {
            botManager.shutdown();
        }
        if (tickWatchdog != null) {
            tickWatchdog.stop();
        }
        if (logInterceptor != null) {
            logInterceptor.detach();
        }
        if (database != null && rid > 0) {
            if (actionProfiler != null) {
                database.replaceActionLatencies(rid, actionProfiler.snapshotAndReset(false));
            }
            database.finishRun(rid, stressRunActive.get() ? "INTERRUPTED_SHUTDOWN" : "CLOSED_SHUTDOWN",
                    null, activeRunPeakBots, activeRunPeakReal, 100);
            try {
                if (reportExporter != null) {
                    reportExporter.exportRun(rid);
                }
            } catch (Throwable ignored) {}
            database.flushAndClose();
        }
    }

    public synchronized long startPassiveSession() {
        try {
            long prev = activeRunId.get();
            if (prev > 0 && !stressRunActive.get()) {
                return prev;
            }
            int maxHeapMb = (int) (Runtime.getRuntime().maxMemory() / (1024L * 1024L));
            int pluginCount = Bukkit.getPluginManager().getPlugins().length;
            long id = database.createRun("PASSIVE", "PASSIVE_MONITOR", 0,
                    Bukkit.getVersion(), maxHeapMb, pluginCount);
            activeRunId.set(id);
            stressRunActive.set(false);
            return id;
        } catch (Exception e) {
            getLogger().warning("[ThunderProbe] No se pudo iniciar sesion pasiva: " + e.getMessage());
            return -1L;
        }
    }

    public synchronized long startStressRun(ScenarioType scenario, int bots, int durationSec, Location anchor) throws Exception {
        if (!probeConfig.isActiveSandbox()) {
            throw new IllegalStateException("Modo ACTIVE_SANDBOX bloqueado. Verifica config.yml (mode: ACTIVE_SANDBOX) y crea plugins/ThunderProbe/SANDBOX_UNLOCK.flag.");
        }
        if (stressRunActive.get()) {
            throw new IllegalStateException("Ya hay una prueba de estres activa (Run #" + activeRunId.get() + "). Ejecuta /tprobe stop primero.");
        }

        // Close previous passive run cleanly before opening a dedicated stress run
        long prev = activeRunId.get();
        if (prev > 0) {
            database.finishRun(prev, "SUPERSEDED_BY_STRESS", null, 0, Bukkit.getOnlinePlayers().size(), 100);
        }

        pluginResolver.refreshIndex();
        actionProfiler.reset();
        tickWatchdog.resetCounters();
        logInterceptor.resetCounters();
        economyAuditor.reset();
        activeRunPeakBots = 0;
        activeRunPeakReal = Math.max(0, Bukkit.getOnlinePlayers().size() - botManager.getActiveBotCount());

        int maxHeapMb = (int) (Runtime.getRuntime().maxMemory() / (1024L * 1024L));
        int pluginCount = Bukkit.getPluginManager().getPlugins().length;
        int cappedBots = Math.min(bots, probeConfig.getMaxBots());

        long runId = database.createRun("ACTIVE_SANDBOX", scenario.name(), cappedBots,
                Bukkit.getVersion(), maxHeapMb, pluginCount);
        activeRunId.set(runId);
        stressRunActive.set(true);

        // Capture baseline BEFORE spawning bots
        leakTracker.captureBaseline();
        eventConflictAuditor.runAudit(runId, database);

        // Start bots & scenario
        botManager.startScenario(scenario, cappedBots, durationSec, anchor);

        // Once first bots are online (~3s), run non-OP permission audit using a real synthetic bot
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (activeRunId.get() == runId) {
                Player nonOpBot = botManager.getAnyNonOpBot();
                permissionAuditor.runAudit(runId, database, nonOpBot);
            }
        }, 60L);

        return runId;
    }

    public synchronized void stopActiveStressRun(String status, String abortReason) {
        if (!stressRunActive.compareAndSet(true, false)) {
            botManager.despawnAll();
            return;
        }
        final long runId = activeRunId.get();
        leakTracker.updatePeak();
        int botsBeforeDespawn = Math.max(botManager.getActiveBotCount(), botManager.getPeakBotsThisRun());
        int realNow = Math.max(0, Bukkit.getOnlinePlayers().size() - botManager.getActiveBotCount());
        activeRunPeakBots = Math.max(activeRunPeakBots, botsBeforeDespawn);
        activeRunPeakReal = Math.max(activeRunPeakReal, realNow);

        // Flush action latencies and despawn all bots
        database.replaceActionLatencies(runId, actionProfiler.snapshotAndReset(true));
        botManager.despawnAll();

        int delaySec = probeConfig.getPostCleanupDelaySeconds();
        getLogger().info("[ThunderProbe] Run #" + runId + " finalizado (" + status + "). Evaluando fugas y exportando reporte en " + delaySec + "s...");

        // Schedule post-cleanup leak audit & final report export
        Bukkit.getScheduler().runTaskLater(this, () -> {
            leakTracker.evaluatePostCleanup(runId);
            database.finishRun(runId, status, abortReason, activeRunPeakBots, activeRunPeakReal, 100);

            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                try {
                    ReportExporter.ExportedReport report = reportExporter.exportRun(runId);
                    getLogger().info("[ThunderProbe] Reporte Run #" + runId + " exportado (Health=" + report.healthScore()
                            + "/100, Spikes=" + report.spikeHits() + ", Exceptions=" + report.uniqueExceptions()
                            + ", Findings=" + report.findingsCount() + "): " + report.markdownFile().getName());
                } catch (Exception e) {
                    getLogger().warning("[ThunderProbe] Error exportando reporte Run #" + runId + ": " + e.getMessage());
                }
            });

            // Re-open passive monitoring run if no new stress run started
            if (!stressRunActive.get()) {
                startPassiveSession();
            }
        }, delaySec * 20L);
    }

    public void reloadProbeConfig() {
        reloadConfig();
        this.probeConfig = new ProbeConfig(getConfig(), getDataFolder());
        getLogger().info("[ThunderProbe] Config recargada. Modo efectivo: " + probeConfig.getEffectiveMode());
    }

    public ProbeConfig getProbeConfig() { return probeConfig; }
    public TelemetryDatabase getDatabase() { return database; }
    public ReportExporter getReportExporter() { return reportExporter; }
    public PluginResolver getPluginResolver() { return pluginResolver; }
    public TickWatchdog getTickWatchdog() { return tickWatchdog; }
    public Log4jInterceptor getLogInterceptor() { return logInterceptor; }
    public EventConflictAuditor getEventConflictAuditor() { return eventConflictAuditor; }
    public LeakTracker getLeakTracker() { return leakTracker; }
    public PermissionAuditor getPermissionAuditor() { return permissionAuditor; }
    public EconomyInvariantAuditor getEconomyAuditor() { return economyAuditor; }
    public BotManager getBotManager() { return botManager; }
    public long getActiveRunId() { return activeRunId.get(); }
    public boolean isStressRunActive() { return stressRunActive.get(); }
}
