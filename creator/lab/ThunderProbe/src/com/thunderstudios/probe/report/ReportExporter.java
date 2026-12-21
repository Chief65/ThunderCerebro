package com.thunderstudios.probe.report;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.thunderstudios.probe.db.TelemetryDatabase;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Exports a complete SQLite test run into structured Markdown (.md) and JSON (.json)
 * artifacts optimized for root-cause plugin debugging and before/after regression diffs.
 */
public final class ReportExporter {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FILE_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneId.systemDefault());
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final TelemetryDatabase db;
    private final File reportsDir;

    public ReportExporter(TelemetryDatabase db, File reportsDir) {
        this.db = db;
        this.reportsDir = reportsDir;
    }

    public ExportedReport exportRun(long runId) throws Exception {
        if (!reportsDir.exists()) {
            reportsDir.mkdirs();
        }

        RunReportData data = db.submitSync(conn -> {
            RunReportData r = new RunReportData();
            r.runId = runId;

            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM test_runs WHERE run_id = ?")) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("No existe run_id=" + runId);
                    }
                    r.startedAtMs = rs.getLong("started_at_ms");
                    r.endedAtMs = rs.getLong("ended_at_ms");
                    r.mode = rs.getString("mode");
                    r.scenario = rs.getString("scenario");
                    r.targetBots = rs.getInt("target_bots");
                    r.peakBots = rs.getInt("peak_bots");
                    r.realPlayersPeak = rs.getInt("real_players_peak");
                    r.serverVersion = rs.getString("server_version");
                    r.maxHeapMb = rs.getInt("max_heap_mb");
                    r.pluginCount = rs.getInt("plugin_count");
                    r.status = rs.getString("status");
                    r.abortReason = rs.getString("abort_reason");
                }
            }

            // Aggregate tick samples
            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT COUNT(*) AS samples,
                       COALESCE(MIN(tps_1m), 20.0) AS tps_min,
                       COALESCE(AVG(tps_1m), 20.0) AS tps_avg,
                       COALESCE(AVG(mspt_avg), 0.0) AS mspt_avg,
                       COALESCE(MAX(mspt_p95), 0.0) AS mspt_p95_peak,
                       COALESCE(MAX(mspt_max), 0.0) AS mspt_max,
                       COALESCE(MIN(heap_used_mb), 0) AS heap_min_mb,
                       COALESCE(MAX(heap_used_mb), 0) AS heap_peak_mb,
                       COALESCE(SUM(gc_count_delta), 0) AS gc_total_count,
                       COALESCE(SUM(gc_time_ms_delta), 0) AS gc_total_ms,
                       COALESCE(MAX(loaded_chunks), 0) AS chunks_peak,
                       COALESCE(MAX(total_entities), 0) AS entities_peak,
                       COALESCE(SUM(packets_suppressed_delta), 0) AS packets_suppressed
                FROM tick_samples WHERE run_id = ?
            """)) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        r.sampleCount = rs.getInt("samples");
                        r.tpsMin = rs.getDouble("tps_min");
                        r.tpsAvg = rs.getDouble("tps_avg");
                        r.msptAvg = rs.getDouble("mspt_avg");
                        r.msptP95Peak = rs.getDouble("mspt_p95_peak");
                        r.msptMax = rs.getDouble("mspt_max");
                        r.heapMinMb = rs.getInt("heap_min_mb");
                        r.heapPeakMb = rs.getInt("heap_peak_mb");
                        r.gcTotalCount = rs.getLong("gc_total_count");
                        r.gcTotalMs = rs.getLong("gc_total_ms");
                        r.chunksPeak = rs.getInt("chunks_peak");
                        r.entitiesPeak = rs.getInt("entities_peak");
                        r.packetsSuppressed = rs.getLong("packets_suppressed");
                    }
                }
            }

            // Top lag spikes grouped by culprit + fingerprint
            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT culprit_plugin, culprit_frame, COUNT(*) AS hits,
                       MAX(duration_ms) AS max_ms, AVG(duration_ms) AS avg_ms,
                       MAX(stacktrace) AS sample_stack
                FROM lag_spikes
                WHERE run_id = ?
                GROUP BY culprit_plugin, fingerprint
                ORDER BY hits DESC, max_ms DESC
                LIMIT 25
            """)) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("culprit_plugin", rs.getString("culprit_plugin"));
                        m.put("culprit_frame", rs.getString("culprit_frame"));
                        m.put("hits", rs.getInt("hits"));
                        m.put("max_ms", rs.getLong("max_ms"));
                        m.put("avg_ms", round2(rs.getDouble("avg_ms")));
                        m.put("sample_stacktrace", rs.getString("sample_stack"));
                        r.lagSpikes.add(m);
                        r.totalSpikeHits += rs.getInt("hits");
                    }
                }
            }

            // Deduplicated console exceptions
            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT level, logger_name, culprit_plugin, exception_class, message, occurrences, stacktrace
                FROM plugin_exceptions
                WHERE run_id = ?
                ORDER BY occurrences DESC, last_seen_ms DESC
                LIMIT 40
            """)) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("level", rs.getString("level"));
                        m.put("logger_name", rs.getString("logger_name"));
                        m.put("culprit_plugin", rs.getString("culprit_plugin"));
                        m.put("exception_class", rs.getString("exception_class"));
                        m.put("message", rs.getString("message"));
                        m.put("occurrences", rs.getInt("occurrences"));
                        m.put("stacktrace", rs.getString("stacktrace"));
                        r.exceptions.add(m);
                        r.totalExceptionOccurrences += rs.getInt("occurrences");
                    }
                }
            }

            // Event conflicts
            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT event_class, severity, plugin_a, priority_a, plugin_b, priority_b, detail
                FROM event_conflicts
                WHERE run_id = ?
                ORDER BY CASE severity WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'WARN' THEN 3 ELSE 4 END, event_class
                LIMIT 60
            """)) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("event_class", rs.getString("event_class"));
                        m.put("severity", rs.getString("severity"));
                        m.put("plugin_a", rs.getString("plugin_a"));
                        m.put("priority_a", rs.getString("priority_a"));
                        m.put("plugin_b", rs.getString("plugin_b"));
                        m.put("priority_b", rs.getString("priority_b"));
                        m.put("detail", rs.getString("detail"));
                        r.eventConflicts.add(m);
                    }
                }
            }

            // Audit findings
            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT ts_ms, category, severity, culprit_plugin, title, details_json
                FROM audit_findings
                WHERE run_id = ?
                ORDER BY CASE severity WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'WARN' THEN 3 ELSE 4 END, ts_ms
                LIMIT 100
            """)) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("ts_ms", rs.getLong("ts_ms"));
                        m.put("category", rs.getString("category"));
                        m.put("severity", rs.getString("severity"));
                        m.put("culprit_plugin", rs.getString("culprit_plugin"));
                        m.put("title", rs.getString("title"));
                        m.put("details_json", rs.getString("details_json"));
                        r.findings.add(m);
                    }
                }
            }

            // Action latencies
            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT action_type, target, invocations, errors, avg_ms, p95_ms, max_ms
                FROM action_latencies
                WHERE run_id = ?
                ORDER BY p95_ms DESC, max_ms DESC
                LIMIT 40
            """)) {
                ps.setLong(1, runId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("action_type", rs.getString("action_type"));
                        m.put("target", rs.getString("target"));
                        m.put("invocations", rs.getInt("invocations"));
                        m.put("errors", rs.getInt("errors"));
                        m.put("avg_ms", round2(rs.getDouble("avg_ms")));
                        m.put("p95_ms", round2(rs.getDouble("p95_ms")));
                        m.put("max_ms", round2(rs.getDouble("max_ms")));
                        r.actionLatencies.add(m);
                    }
                }
            }

            r.healthScore = computeHealthScore(r);
            try (PreparedStatement upd = conn.prepareStatement("UPDATE test_runs SET health_score = ? WHERE run_id = ?")) {
                upd.setInt(1, r.healthScore);
                upd.setLong(2, runId);
                upd.executeUpdate();
            }
            return r;
        });

        String stamp = FILE_TS_FMT.format(Instant.ofEpochMilli(data.startedAtMs));
        File mdFile = new File(reportsDir, "run_" + runId + "_" + stamp + ".md");
        File jsonFile = new File(reportsDir, "run_" + runId + "_" + stamp + ".json");

        writeMarkdown(mdFile, data);
        writeJson(jsonFile, data);

        return new ExportedReport(runId, data.healthScore, mdFile, jsonFile, data.totalSpikeHits, data.exceptions.size(), data.findings.size());
    }

    public static int computeHealthScore(RunReportData r) {
        int score = 100;
        if (r.msptP95Peak > 50.0) score -= 25;
        else if (r.msptP95Peak > 35.0) score -= 12;
        else if (r.msptP95Peak > 25.0) score -= 5;

        if (r.tpsMin < 18.0) score -= 15;
        else if (r.tpsMin < 19.3) score -= 6;

        score -= Math.min(20, r.lagSpikes.size() * 4);
        score -= Math.min(25, r.exceptions.size() * 5);

        for (Map<String, Object> f : r.findings) {
            String sev = String.valueOf(f.get("severity"));
            if ("CRITICAL".equals(sev)) score -= 15;
            else if ("HIGH".equals(sev)) score -= 8;
            else if ("WARN".equals(sev)) score -= 2;
        }
        if (r.abortReason != null && !r.abortReason.isBlank()) {
            score -= 10;
        }
        return Math.max(0, Math.min(100, score));
    }

    private void writeJson(File file, RunReportData data) throws Exception {
        try (FileWriter fw = new FileWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(data, fw);
        }
    }

    private void writeMarkdown(File file, RunReportData r) throws Exception {
        long endTs = r.endedAtMs > 0 ? r.endedAtMs : System.currentTimeMillis();
        long durationSec = Math.max(1, (endTs - r.startedAtMs) / 1000L);

        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("# ThunderProbe — Informe Clinico de QA y Estres (Run #" + r.runId + ")");
            out.println();
            out.println("## 1. Resumen Ejecutivo");
            out.println("- **Health Score**: **" + r.healthScore + " / 100**");
            out.println("- **Estado**: `" + r.status + "`" + (r.abortReason != null && !r.abortReason.isBlank() ? " (`" + r.abortReason + "`)" : ""));
            out.println("- **Modo / Escenario**: `" + r.mode + "` / `" + r.scenario + "`");
            out.println("- **Inicio / Duracion**: `" + TS_FMT.format(Instant.ofEpochMilli(r.startedAtMs)) + "` (" + durationSec + "s, " + r.sampleCount + " muestras)");
            out.println("- **Servidor**: `" + r.serverVersion + "` (" + r.pluginCount + " plugins, Heap Max: `" + r.maxHeapMb + " MB`)");
            out.println("- **Carga**: Bots objetivo `" + r.targetBots + "` | Pico bots `" + r.peakBots + "` | Pico jugadores reales `" + r.realPlayersPeak + "`");
            out.println();

            out.println("## 2. Metricas de Rendimiento (TPS / MSPT / JVM / Mundo)");
            out.println("| Metrica | Valor |");
            out.println("|---|---|");
            out.printf(Locale.US, "| TPS (Min / Avg) | `%.2f` / `%.2f` |%n", r.tpsMin, r.tpsAvg);
            out.printf(Locale.US, "| MSPT (Avg / P95 Pico / Max) | `%.2f ms` / `%.2f ms` / `%.2f ms` |%n", r.msptAvg, r.msptP95Peak, r.msptMax);
            out.printf(Locale.US, "| Heap (Min / Pico / Max) | `%d MB` / `%d MB` / `%d MB` (%.1f%% pico) |%n",
                    r.heapMinMb, r.heapPeakMb, r.maxHeapMb, r.maxHeapMb > 0 ? (r.heapPeakMb * 100.0 / r.maxHeapMb) : 0.0);
            out.println("| GC Total (Ciclos / Tiempo Pausa) | `" + r.gcTotalCount + "` ciclos / `" + r.gcTotalMs + " ms` |");
            out.println("| Chunks Cargados (Pico) / Entidades (Pico) | `" + r.chunksPeak + "` chunks / `" + r.entitiesPeak + "` entidades |");
            out.println("| Paquetes Outbound Suprimidos (Bots) | `" + r.packetsSuppressed + "` |");
            out.println();

            out.println("## 3. Picos de Lag del Hilo Principal (Watchdog > umbral) — Total: " + r.totalSpikeHits);
            if (r.lagSpikes.isEmpty()) {
                out.println("_Sin freezes de hilo principal detectados durante esta sesion._");
            } else {
                out.println("| Plugin Culpable | Hits | Max (ms) | Avg (ms) | Frame Culpable |");
                out.println("|---|---:|---:|---:|---|");
                for (Map<String, Object> s : r.lagSpikes) {
                    out.printf(Locale.US, "| `%s` | %s | %s | %s | `%s` |%n",
                            s.get("culprit_plugin"), s.get("hits"), s.get("max_ms"), s.get("avg_ms"), s.get("culprit_frame"));
                }
                out.println();
                out.println("### Stacktraces de Muestra (Top 5 Picos)");
                int limit = Math.min(5, r.lagSpikes.size());
                for (int i = 0; i < limit; i++) {
                    Map<String, Object> s = r.lagSpikes.get(i);
                    out.println("#### Spike #" + (i + 1) + " — `" + s.get("culprit_plugin") + "` (max `" + s.get("max_ms") + " ms`, `" + s.get("hits") + "` hits)");
                    out.println("```text");
                    out.println(s.get("sample_stacktrace"));
                    out.println("```");
                }
            }
            out.println();

            out.println("## 4. Excepciones y Errores de Consola (Log4j) — Unicos: " + r.exceptions.size() + " | Total: " + r.totalExceptionOccurrences);
            if (r.exceptions.isEmpty()) {
                out.println("_Sin errores ni excepciones capturadas en consola durante esta sesion._");
            } else {
                out.println("| Plugin | Nivel | Ocurrencias | Excepcion | Mensaje |");
                out.println("|---|---|---:|---|---|");
                for (Map<String, Object> e : r.exceptions) {
                    String msg = String.valueOf(e.get("message")).replace("|", "\\|").replace("\n", " ");
                    if (msg.length() > 110) msg = msg.substring(0, 107) + "...";
                    out.printf("| `%s` | `%s` | %s | `%s` | %s |%n",
                            e.get("culprit_plugin"), e.get("level"), e.get("occurrences"), e.get("exception_class"), msg);
                }
                out.println();
                out.println("### Stacktraces de Excepciones (Top 8)");
                int limit = Math.min(8, r.exceptions.size());
                for (int i = 0; i < limit; i++) {
                    Map<String, Object> e = r.exceptions.get(i);
                    String st = String.valueOf(e.get("stacktrace"));
                    if (st != null && !st.isBlank()) {
                        out.println("#### Error #" + (i + 1) + " — `" + e.get("culprit_plugin") + "` (`" + e.get("occurrences") + "x`)");
                        out.println("```text");
                        out.println(st);
                        out.println("```");
                    }
                }
            }
            out.println();

            out.println("## 5. Hallazgos de Auditoria (Fugas, Concurrencia, GUIs, Economia, Permisos) — Total: " + r.findings.size());
            if (r.findings.isEmpty()) {
                out.println("_Sin anomalias detectadas en auditoria._");
            } else {
                out.println("| Severidad | Categoria | Plugin | Titulo | Detalle |");
                out.println("|---|---|---|---|---|");
                for (Map<String, Object> f : r.findings) {
                    String det = String.valueOf(f.get("details_json")).replace("|", "\\|").replace("\n", " ");
                    if (det.length() > 140) det = det.substring(0, 137) + "...";
                    out.printf("| **%s** | `%s` | `%s` | %s | `%s` |%n",
                            f.get("severity"), f.get("category"), f.get("culprit_plugin"), f.get("title"), det);
                }
            }
            out.println();

            out.println("## 6. Conflictos e Incompatibilidades de Eventos (HandlerList) — Total: " + r.eventConflicts.size());
            if (r.eventConflicts.isEmpty()) {
                out.println("_No se ejecutaron o no se detectaron conflictos de eventos._");
            } else {
                out.println("| Severidad | Evento | Plugin A (Prioridad) | Plugin B (Prioridad) | Detalle |");
                out.println("|---|---|---|---|---|");
                for (Map<String, Object> c : r.eventConflicts) {
                    out.printf("| **%s** | `%s` | `%s` (`%s`) | `%s` (`%s`) | %s |%n",
                            c.get("severity"), c.get("event_class"),
                            c.get("plugin_a"), c.get("priority_a"),
                            c.get("plugin_b"), c.get("priority_b"),
                            String.valueOf(c.get("detail")).replace("|", "\\|"));
                }
            }
            out.println();

            out.println("## 7. Latencias por Accion / Comando / GUI");
            if (r.actionLatencies.isEmpty()) {
                out.println("_Sin acciones sinteticamente perfiladas en esta sesion._");
            } else {
                out.println("| Tipo | Objetivo | Ejecuciones | Errores | Avg (ms) | P95 (ms) | Max (ms) |");
                out.println("|---|---|---:|---:|---:|---:|---:|");
                for (Map<String, Object> a : r.actionLatencies) {
                    out.printf(Locale.US, "| `%s` | `%s` | %s | %s | %s | %s | %s |%n",
                            a.get("action_type"), a.get("target"), a.get("invocations"), a.get("errors"),
                            a.get("avg_ms"), a.get("p95_ms"), a.get("max_ms"));
                }
            }
        }
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public record ExportedReport(long runId, int healthScore, File markdownFile, File jsonFile,
                                 int spikeHits, int uniqueExceptions, int findingsCount) {}

    public static final class RunReportData {
        public long runId;
        public long startedAtMs;
        public long endedAtMs;
        public String mode;
        public String scenario;
        public int targetBots;
        public int peakBots;
        public int realPlayersPeak;
        public String serverVersion;
        public int maxHeapMb;
        public int pluginCount;
        public String status;
        public String abortReason;
        public int healthScore;

        public int sampleCount;
        public double tpsMin;
        public double tpsAvg;
        public double msptAvg;
        public double msptP95Peak;
        public double msptMax;
        public int heapMinMb;
        public int heapPeakMb;
        public long gcTotalCount;
        public long gcTotalMs;
        public int chunksPeak;
        public int entitiesPeak;
        public long packetsSuppressed;

        public int totalSpikeHits;
        public int totalExceptionOccurrences;

        public final List<Map<String, Object>> lagSpikes = new ArrayList<>();
        public final List<Map<String, Object>> exceptions = new ArrayList<>();
        public final List<Map<String, Object>> eventConflicts = new ArrayList<>();
        public final List<Map<String, Object>> findings = new ArrayList<>();
        public final List<Map<String, Object>> actionLatencies = new ArrayList<>();
    }
}
