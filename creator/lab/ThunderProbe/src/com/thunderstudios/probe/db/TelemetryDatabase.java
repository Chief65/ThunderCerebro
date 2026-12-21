package com.thunderstudios.probe.db;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

/**
 * Single-writer asynchronous SQLite telemetry database.
 * Guarantees zero SQL I/O on the Minecraft main server thread and prevents SQLITE_BUSY contention.
 */
public final class TelemetryDatabase {

    @FunctionalInterface
    public interface SqlTask<T> {
        T apply(Connection conn) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlVoidTask {
        void accept(Connection conn) throws SQLException;
    }

    private final File dbFile;
    private final Logger logger;
    private final ExecutorService dbExecutor;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicLong droppedWrites = new AtomicLong(0);
    private Connection connection;

    public TelemetryDatabase(File dbFile, Logger logger) {
        this.dbFile = dbFile;
        this.logger = logger;
        this.dbExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ThunderProbe-SQLite");
            t.setDaemon(true);
            return t;
        });
    }

    public void initialize() throws Exception {
        Class.forName("org.sqlite.JDBC");
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        submitSync(conn -> {
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL;");
                st.execute("PRAGMA synchronous=NORMAL;");
                st.execute("PRAGMA temp_store=MEMORY;");
                st.execute("PRAGMA busy_timeout=5000;");
                st.execute("PRAGMA foreign_keys=ON;");
            }
            createSchema(conn);
            return null;
        });
    }

    private Connection ensureConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        }
        return connection;
    }

    private void createSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS test_runs (
                    run_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    started_at_ms INTEGER NOT NULL,
                    ended_at_ms INTEGER,
                    mode TEXT NOT NULL,
                    scenario TEXT NOT NULL,
                    target_bots INTEGER NOT NULL,
                    peak_bots INTEGER DEFAULT 0,
                    real_players_peak INTEGER DEFAULT 0,
                    server_version TEXT NOT NULL,
                    max_heap_mb INTEGER NOT NULL,
                    plugin_count INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    abort_reason TEXT,
                    health_score INTEGER DEFAULT 100
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS tick_samples (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id INTEGER NOT NULL,
                    ts_ms INTEGER NOT NULL,
                    tps_1m REAL NOT NULL,
                    mspt_avg REAL NOT NULL,
                    mspt_p95 REAL NOT NULL,
                    mspt_max REAL NOT NULL,
                    heap_used_mb INTEGER NOT NULL,
                    heap_max_mb INTEGER NOT NULL,
                    gc_count_delta INTEGER NOT NULL,
                    gc_time_ms_delta INTEGER NOT NULL,
                    loaded_chunks INTEGER NOT NULL,
                    total_entities INTEGER NOT NULL,
                    active_bots INTEGER NOT NULL,
                    real_players INTEGER NOT NULL,
                    packets_suppressed_delta INTEGER NOT NULL,
                    FOREIGN KEY(run_id) REFERENCES test_runs(run_id) ON DELETE CASCADE
                );
            """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_tick_samples_run ON tick_samples(run_id, ts_ms);");

            st.execute("""
                CREATE TABLE IF NOT EXISTS lag_spikes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id INTEGER NOT NULL,
                    ts_ms INTEGER NOT NULL,
                    duration_ms INTEGER NOT NULL,
                    culprit_plugin TEXT NOT NULL,
                    culprit_frame TEXT NOT NULL,
                    active_bots INTEGER NOT NULL,
                    active_scenario TEXT NOT NULL,
                    fingerprint TEXT NOT NULL,
                    stacktrace TEXT NOT NULL,
                    FOREIGN KEY(run_id) REFERENCES test_runs(run_id) ON DELETE CASCADE
                );
            """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_lag_spikes_run ON lag_spikes(run_id, duration_ms DESC);");

            st.execute("""
                CREATE TABLE IF NOT EXISTS plugin_exceptions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id INTEGER NOT NULL,
                    first_seen_ms INTEGER NOT NULL,
                    last_seen_ms INTEGER NOT NULL,
                    level TEXT NOT NULL,
                    logger_name TEXT NOT NULL,
                    culprit_plugin TEXT NOT NULL,
                    exception_class TEXT NOT NULL,
                    message TEXT NOT NULL,
                    fingerprint TEXT NOT NULL,
                    occurrences INTEGER NOT NULL DEFAULT 1,
                    stacktrace TEXT NOT NULL,
                    UNIQUE(run_id, fingerprint),
                    FOREIGN KEY(run_id) REFERENCES test_runs(run_id) ON DELETE CASCADE
                );
            """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_exceptions_run ON plugin_exceptions(run_id, occurrences DESC);");

            st.execute("""
                CREATE TABLE IF NOT EXISTS event_conflicts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id INTEGER NOT NULL,
                    event_class TEXT NOT NULL,
                    severity TEXT NOT NULL,
                    plugin_a TEXT NOT NULL,
                    priority_a TEXT NOT NULL,
                    plugin_b TEXT NOT NULL,
                    priority_b TEXT NOT NULL,
                    detail TEXT NOT NULL,
                    FOREIGN KEY(run_id) REFERENCES test_runs(run_id) ON DELETE CASCADE
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS audit_findings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id INTEGER NOT NULL,
                    ts_ms INTEGER NOT NULL,
                    category TEXT NOT NULL,
                    severity TEXT NOT NULL,
                    culprit_plugin TEXT NOT NULL,
                    title TEXT NOT NULL,
                    details_json TEXT NOT NULL,
                    FOREIGN KEY(run_id) REFERENCES test_runs(run_id) ON DELETE CASCADE
                );
            """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_findings_run ON audit_findings(run_id, severity);");

            st.execute("""
                CREATE TABLE IF NOT EXISTS action_latencies (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id INTEGER NOT NULL,
                    action_type TEXT NOT NULL,
                    target TEXT NOT NULL,
                    invocations INTEGER NOT NULL,
                    errors INTEGER NOT NULL,
                    avg_ms REAL NOT NULL,
                    p95_ms REAL NOT NULL,
                    max_ms REAL NOT NULL,
                    FOREIGN KEY(run_id) REFERENCES test_runs(run_id) ON DELETE CASCADE
                );
            """);
        }
    }

    public void executeAsync(SqlVoidTask task) {
        if (closed.get()) {
            droppedWrites.incrementAndGet();
            return;
        }
        dbExecutor.execute(() -> {
            try {
                task.accept(ensureConnection());
            } catch (Throwable t) {
                logger.warning("[ThunderProbe-SQLite] Error en escritura asincrona: " + t.getMessage());
            }
        });
    }

    public <T> T submitSync(SqlTask<T> task) throws Exception {
        if (closed.get()) {
            throw new IllegalStateException("TelemetryDatabase is closed");
        }
        Callable<T> callable = () -> task.apply(ensureConnection());
        Future<T> future = dbExecutor.submit(callable);
        return future.get(15, TimeUnit.SECONDS);
    }

    public long createRun(String mode, String scenario, int targetBots, String serverVersion, int maxHeapMb, int pluginCount) throws Exception {
        return submitSync(conn -> {
            String sql = """
                INSERT INTO test_runs (started_at_ms, mode, scenario, target_bots, server_version, max_heap_mb, plugin_count, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'RUNNING')
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setString(2, mode);
                ps.setString(3, scenario);
                ps.setInt(4, targetBots);
                ps.setString(5, serverVersion);
                ps.setInt(6, maxHeapMb);
                ps.setInt(7, pluginCount);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getLong(1);
                    }
                }
            }
            throw new SQLException("Failed to obtain generated run_id");
        });
    }

    public void finishRun(long runId, String status, String abortReason, int peakBots, int realPlayersPeak, int healthScore) {
        executeAsync(conn -> {
            String sql = """
                UPDATE test_runs
                SET ended_at_ms = ?, status = ?, abort_reason = ?, peak_bots = ?, real_players_peak = ?, health_score = ?
                WHERE run_id = ?
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setString(2, status);
                ps.setString(3, abortReason);
                ps.setInt(4, peakBots);
                ps.setInt(5, realPlayersPeak);
                ps.setInt(6, healthScore);
                ps.setLong(7, runId);
                ps.executeUpdate();
            }
        });
    }

    public void updateRunPeaks(long runId, int peakBots, int realPlayersPeak) {
        executeAsync(conn -> {
            String sql = "UPDATE test_runs SET peak_bots = MAX(peak_bots, ?), real_players_peak = MAX(real_players_peak, ?) WHERE run_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, peakBots);
                ps.setInt(2, realPlayersPeak);
                ps.setLong(3, runId);
                ps.executeUpdate();
            }
        });
    }

    public void insertTickSample(long runId, double tps1m, double msptAvg, double msptP95, double msptMax,
                                 int heapUsedMb, int heapMaxMb, long gcCountDelta, long gcTimeMsDelta,
                                 int loadedChunks, int totalEntities, int activeBots, int realPlayers, long packetsSuppressedDelta) {
        executeAsync(conn -> {
            String sql = """
                INSERT INTO tick_samples
                (run_id, ts_ms, tps_1m, mspt_avg, mspt_p95, mspt_max, heap_used_mb, heap_max_mb,
                 gc_count_delta, gc_time_ms_delta, loaded_chunks, total_entities, active_bots, real_players, packets_suppressed_delta)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, runId);
                ps.setLong(2, System.currentTimeMillis());
                ps.setDouble(3, tps1m);
                ps.setDouble(4, msptAvg);
                ps.setDouble(5, msptP95);
                ps.setDouble(6, msptMax);
                ps.setInt(7, heapUsedMb);
                ps.setInt(8, heapMaxMb);
                ps.setLong(9, gcCountDelta);
                ps.setLong(10, gcTimeMsDelta);
                ps.setInt(11, loadedChunks);
                ps.setInt(12, totalEntities);
                ps.setInt(13, activeBots);
                ps.setInt(14, realPlayers);
                ps.setLong(15, packetsSuppressedDelta);
                ps.executeUpdate();
            }
        });
    }

    public void insertLagSpike(long runId, long durationMs, String culpritPlugin, String culpritFrame,
                               int activeBots, String activeScenario, String fingerprint, String stacktrace) {
        executeAsync(conn -> {
            String sql = """
                INSERT INTO lag_spikes (run_id, ts_ms, duration_ms, culprit_plugin, culprit_frame, active_bots, active_scenario, fingerprint, stacktrace)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, runId);
                ps.setLong(2, System.currentTimeMillis());
                ps.setLong(3, durationMs);
                ps.setString(4, culpritPlugin);
                ps.setString(5, culpritFrame);
                ps.setInt(6, activeBots);
                ps.setString(7, activeScenario);
                ps.setString(8, fingerprint);
                ps.setString(9, stacktrace);
                ps.executeUpdate();
            }
        });
    }

    public void upsertPluginException(long runId, String level, String loggerName, String culpritPlugin,
                                      String exceptionClass, String message, String fingerprint, String stacktrace) {
        executeAsync(conn -> {
            long now = System.currentTimeMillis();
            String sql = """
                INSERT INTO plugin_exceptions
                (run_id, first_seen_ms, last_seen_ms, level, logger_name, culprit_plugin, exception_class, message, fingerprint, occurrences, stacktrace)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)
                ON CONFLICT(run_id, fingerprint) DO UPDATE SET
                    last_seen_ms = excluded.last_seen_ms,
                    occurrences = plugin_exceptions.occurrences + 1
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, runId);
                ps.setLong(2, now);
                ps.setLong(3, now);
                ps.setString(4, level);
                ps.setString(5, loggerName);
                ps.setString(6, culpritPlugin);
                ps.setString(7, exceptionClass);
                ps.setString(8, message);
                ps.setString(9, fingerprint);
                ps.setString(10, stacktrace);
                ps.executeUpdate();
            }
        });
    }

    public void insertEventConflictsBatch(long runId, List<EventConflictRow> rows) {
        if (rows.isEmpty()) return;
        List<EventConflictRow> copy = new ArrayList<>(rows);
        executeAsync(conn -> {
            boolean prev = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM event_conflicts WHERE run_id = ?")) {
                    del.setLong(1, runId);
                    del.executeUpdate();
                }
                String sql = """
                    INSERT INTO event_conflicts (run_id, event_class, severity, plugin_a, priority_a, plugin_b, priority_b, detail)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    for (EventConflictRow r : copy) {
                        ps.setLong(1, runId);
                        ps.setString(2, r.eventClass());
                        ps.setString(3, r.severity());
                        ps.setString(4, r.pluginA());
                        ps.setString(5, r.priorityA());
                        ps.setString(6, r.pluginB());
                        ps.setString(7, r.priorityB());
                        ps.setString(8, r.detail());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(prev);
            }
        });
    }

    public void insertFinding(long runId, String category, String severity, String culpritPlugin, String title, String detailsJson) {
        executeAsync(conn -> {
            String sql = """
                INSERT INTO audit_findings (run_id, ts_ms, category, severity, culprit_plugin, title, details_json)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, runId);
                ps.setLong(2, System.currentTimeMillis());
                ps.setString(3, category);
                ps.setString(4, severity);
                ps.setString(5, culpritPlugin);
                ps.setString(6, title);
                ps.setString(7, detailsJson);
                ps.executeUpdate();
            }
        });
    }

    public void replaceActionLatencies(long runId, List<ActionLatencyRow> rows) {
        if (rows.isEmpty()) return;
        List<ActionLatencyRow> copy = new ArrayList<>(rows);
        executeAsync(conn -> {
            boolean prev = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM action_latencies WHERE run_id = ?")) {
                    del.setLong(1, runId);
                    del.executeUpdate();
                }
                String sql = """
                    INSERT INTO action_latencies (run_id, action_type, target, invocations, errors, avg_ms, p95_ms, max_ms)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    for (ActionLatencyRow r : copy) {
                        ps.setLong(1, runId);
                        ps.setString(2, r.actionType());
                        ps.setString(3, r.target());
                        ps.setInt(4, r.invocations());
                        ps.setInt(5, r.errors());
                        ps.setDouble(6, r.avgMs());
                        ps.setDouble(7, r.p95Ms());
                        ps.setDouble(8, r.maxMs());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(prev);
            }
        });
    }

    public List<RunSummaryRow> listRecentRuns(int limit) throws Exception {
        return submitSync(conn -> {
            List<RunSummaryRow> out = new ArrayList<>();
            String sql = """
                SELECT r.run_id, r.started_at_ms, r.ended_at_ms, r.mode, r.scenario, r.target_bots, r.peak_bots, r.status, r.health_score,
                       (SELECT COUNT(*) FROM lag_spikes ls WHERE ls.run_id = r.run_id) AS spike_count,
                       (SELECT COALESCE(SUM(pe.occurrences), 0) FROM plugin_exceptions pe WHERE pe.run_id = r.run_id) AS exc_count,
                       (SELECT COUNT(*) FROM audit_findings af WHERE af.run_id = r.run_id AND af.severity IN ('HIGH','CRITICAL')) AS crit_findings
                FROM test_runs r
                ORDER BY r.run_id DESC
                LIMIT ?
            """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new RunSummaryRow(
                            rs.getLong("run_id"),
                            rs.getLong("started_at_ms"),
                            rs.getLong("ended_at_ms"),
                            rs.getString("mode"),
                            rs.getString("scenario"),
                            rs.getInt("target_bots"),
                            rs.getInt("peak_bots"),
                            rs.getString("status"),
                            rs.getInt("health_score"),
                            rs.getInt("spike_count"),
                            rs.getInt("exc_count"),
                            rs.getInt("crit_findings")
                        ));
                    }
                }
            }
            return out;
        });
    }

    public void flushAndClose() {
        if (!closed.compareAndSet(false, true)) return;
        dbExecutor.execute(() -> {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException ignored) {}
            }
        });
        dbExecutor.shutdown();
        try {
            dbExecutor.awaitTermination(8, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    public File getDbFile() { return dbFile; }
    public long getDroppedWrites() { return droppedWrites.get(); }

    public record EventConflictRow(String eventClass, String severity, String pluginA, String priorityA, String pluginB, String priorityB, String detail) {}
    public record ActionLatencyRow(String actionType, String target, int invocations, int errors, double avgMs, double p95Ms, double maxMs) {}
    public record RunSummaryRow(long runId, long startedAtMs, long endedAtMs, String mode, String scenario,
                                int targetBots, int peakBots, String status, int healthScore,
                                int spikeCount, int exceptionCount, int criticalFindings) {}
}
