package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * Log4j2 Root Logger Appender that captures ERROR/FATAL logs and WARN exceptions across all plugins,
 * deduplicates them by fingerprint, attributes the culprit plugin, and persists asynchronously.
 */
public final class Log4jInterceptor extends AbstractAppender {

    private final ProbeConfig config;
    private final TelemetryDatabase db;
    private final PluginResolver resolver;
    private final LongSupplier runIdSupplier;
    private final AtomicBoolean attached = new AtomicBoolean(false);
    private final AtomicInteger totalCaptured = new AtomicInteger(0);

    public Log4jInterceptor(ProbeConfig config, TelemetryDatabase db, PluginResolver resolver, LongSupplier runIdSupplier) {
        super("ThunderProbeLogInterceptor", null, null, true, Property.EMPTY_ARRAY);
        this.config = config;
        this.db = db;
        this.resolver = resolver;
        this.runIdSupplier = runIdSupplier;
    }

    public void attach() {
        if (!config.isLogCaptureEnabled()) return;
        if (!attached.compareAndSet(false, true)) return;
        start();
        Logger root = (Logger) LogManager.getRootLogger();
        root.addAppender(this);
    }

    public void detach() {
        if (!attached.compareAndSet(true, false)) return;
        try {
            Logger root = (Logger) LogManager.getRootLogger();
            root.removeAppender(this);
        } catch (Throwable ignored) {}
        try {
            stop();
        } catch (Throwable ignored) {}
    }

    @Override
    public void append(LogEvent event) {
        if (event == null || !attached.get()) return;

        Level level = event.getLevel();
        Throwable thrown = event.getThrown();

        boolean capture = false;
        if (level.isMoreSpecificThan(Level.ERROR)) {
            capture = true;
        } else if (config.isCaptureWarnExceptions() && level == Level.WARN && thrown != null) {
            capture = true;
        }
        if (!capture) return;

        long runId = runIdSupplier.getAsLong();
        if (runId <= 0) return;

        String loggerName = event.getLoggerName() != null ? event.getLoggerName() : "root";
        String msg = event.getMessage() != null ? event.getMessage().getFormattedMessage() : "";
        if (msg == null) msg = "";

        // Avoid recursive self-logging loops
        if (msg.contains("[ThunderProbe-SQLite]")) return;

        String excClass = thrown != null ? thrown.getClass().getName() : "LogError";
        PluginResolver.ResolvedCulprit culprit;
        String stackText;

        if (thrown != null) {
            Throwable rootCause = unwrapCause(thrown);
            excClass = rootCause.getClass().getName();
            culprit = resolver.resolveFromStack(rootCause.getStackTrace(), loggerName);
            stackText = buildThrowableTrace(thrown, 26);
        } else {
            String plugin = resolver.resolveLoggerName(loggerName);
            culprit = new PluginResolver.ResolvedCulprit(plugin, loggerName);
            stackText = "";
        }

        String normalizedMsg = msg.replaceAll("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b", "<UUID>")
                .replaceAll("\\d+", "<N>");
        if (normalizedMsg.length() > 140) {
            normalizedMsg = normalizedMsg.substring(0, 140);
        }
        String fingerprint = culprit.plugin() + "|" + excClass + "|" + culprit.frame() + "|" + normalizedMsg.hashCode();

        totalCaptured.incrementAndGet();
        db.upsertPluginException(
                runId,
                level.name(),
                loggerName,
                culprit.plugin(),
                excClass,
                msg.length() > 400 ? msg.substring(0, 400) : msg,
                fingerprint,
                stackText
        );
    }

    private static Throwable unwrapCause(Throwable t) {
        Throwable cur = t;
        int depth = 0;
        while (cur.getCause() != null && cur.getCause() != cur && depth < 8) {
            cur = cur.getCause();
            depth++;
        }
        return cur;
    }

    private static String buildThrowableTrace(Throwable t, int maxLines) {
        StringBuilder sb = new StringBuilder();
        Throwable cur = t;
        int depth = 0;
        while (cur != null && depth < 3) {
            if (depth > 0) sb.append("Caused by: ");
            sb.append(cur.getClass().getName()).append(": ").append(cur.getMessage()).append('\n');
            sb.append(PluginResolver.stackToCompactString(cur.getStackTrace(), maxLines / (depth + 1))).append('\n');
            cur = cur.getCause();
            depth++;
        }
        return sb.toString();
    }

    public int getTotalCaptured() { return totalCaptured.get(); }
    public void resetCounters() { totalCaptured.set(0); }
}
