package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.db.TelemetryDatabase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Low-overhead latency histogram for profiled bot/plugin actions (commands, GUIs, combat, spawns).
 */
public final class ActionProfiler {

    private static final int RESERVOIR_SIZE = 512;

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public void record(String actionType, String target, double durationMs, boolean error) {
        String key = actionType + "|" + target;
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(actionType, target));
        b.record(durationMs, error);
    }

    public void reset() {
        buckets.clear();
    }

    public List<TelemetryDatabase.ActionLatencyRow> snapshotAndReset(boolean resetAfter) {
        List<TelemetryDatabase.ActionLatencyRow> rows = new ArrayList<>();
        for (Bucket b : buckets.values()) {
            rows.add(b.toRow());
        }
        if (resetAfter) {
            buckets.clear();
        }
        return rows;
    }

    private static final class Bucket {
        private final String actionType;
        private final String target;
        private final double[] ring = new double[RESERVOIR_SIZE];
        private int count = 0;
        private double sum = 0.0;
        private double max = 0.0;
        private final AtomicInteger errors = new AtomicInteger(0);

        Bucket(String actionType, String target) {
            this.actionType = actionType;
            this.target = target;
        }

        synchronized void record(double ms, boolean error) {
            ring[count % RESERVOIR_SIZE] = ms;
            count++;
            sum += ms;
            if (ms > max) max = ms;
            if (error) errors.incrementAndGet();
        }

        synchronized TelemetryDatabase.ActionLatencyRow toRow() {
            int sampleLen = Math.min(count, RESERVOIR_SIZE);
            double p95 = 0.0;
            if (sampleLen > 0) {
                double[] copy = Arrays.copyOf(ring, sampleLen);
                Arrays.sort(copy);
                int idx = Math.min(sampleLen - 1, (int) Math.ceil(sampleLen * 0.95) - 1);
                p95 = copy[Math.max(0, idx)];
            }
            double avg = count > 0 ? sum / count : 0.0;
            return new TelemetryDatabase.ActionLatencyRow(actionType, target, count, errors.get(), avg, p95, max);
        }
    }
}
