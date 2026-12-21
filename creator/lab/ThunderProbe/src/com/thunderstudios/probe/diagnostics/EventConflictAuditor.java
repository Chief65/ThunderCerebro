package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.db.TelemetryDatabase;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredListener;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Inspects Bukkit/Paper HandlerLists to uncover plugin incompatibilities,
 * priority races on critical cancellable events, MONITOR-priority risks,
 * and hot-path listener saturation.
 */
public final class EventConflictAuditor {

    private static final Set<String> HOT_EVENTS = Set.of(
            "PlayerMoveEvent",
            "EntityMoveEvent",
            "InventoryClickEvent",
            "EntityDamageEvent",
            "EntityDamageByEntityEvent",
            "BlockPhysicsEvent",
            "ChunkLoadEvent",
            "ChunkUnloadEvent",
            "PlayerInteractEvent"
    );

    private static final Set<String> CRITICAL_CANCELLABLE_EVENTS = Set.of(
            "AsyncChatEvent",
            "AsyncPlayerChatEvent",
            "PlayerCommandPreprocessEvent",
            "InventoryClickEvent",
            "InventoryDragEvent",
            "PlayerInteractEvent",
            "EntityDamageByEntityEvent",
            "BlockBreakEvent",
            "BlockPlaceEvent",
            "PlayerJoinEvent",
            "PlayerTeleportEvent"
    );

    public AuditResult runAudit(long runId, TelemetryDatabase db) {
        List<TelemetryDatabase.EventConflictRow> conflicts = new ArrayList<>();
        Map<String, Integer> pluginListenerTotals = new HashMap<>();

        // Discover event class names via listener methods bound to each HandlerList
        for (HandlerList hl : HandlerList.getHandlerLists()) {
            RegisteredListener[] listeners = hl.getRegisteredListeners();
            if (listeners == null || listeners.length == 0) continue;

            String eventName = inferEventName(listeners);
            Map<EventPriority, List<String>> byPriority = new LinkedHashMap<>();
            List<String> distinctPlugins = new ArrayList<>();

            for (RegisteredListener rl : listeners) {
                String pName = rl.getPlugin().getName();
                pluginListenerTotals.merge(pName, 1, Integer::sum);
                if (!distinctPlugins.contains(pName)) {
                    distinctPlugins.add(pName);
                }
                byPriority.computeIfAbsent(rl.getPriority(), k -> new ArrayList<>()).add(pName);

                // Flag MONITOR listeners that do NOT ignoreCancelled on critical cancellable events
                if (rl.getPriority() == EventPriority.MONITOR
                        && !rl.isIgnoringCancelled()
                        && CRITICAL_CANCELLABLE_EVENTS.contains(eventName)) {
                    conflicts.add(new TelemetryDatabase.EventConflictRow(
                            eventName,
                            "WARN",
                            pName,
                            "MONITOR",
                            "-",
                            "-",
                            "Listener en MONITOR con ignoreCancelled=false en evento critico (riesgo de leer/mutar estado cancelado)."
                    ));
                }
            }

            // Flag hot-path listener saturation (e.g. >10 listeners on PlayerMoveEvent)
            if (HOT_EVENTS.contains(eventName) && listeners.length >= 10) {
                String severity = listeners.length >= 18 ? "HIGH" : "WARN";
                conflicts.add(new TelemetryDatabase.EventConflictRow(
                        eventName,
                        severity,
                        String.join(", ", distinctPlugins.subList(0, Math.min(4, distinctPlugins.size()))),
                        "TOTAL=" + listeners.length,
                        distinctPlugins.size() + " plugins",
                        "HOT_PATH",
                        "Saturacion de listeners en evento de alta frecuencia (" + listeners.length + " listeners activos)."
                ));
            }

            // Flag priority collisions on HIGHEST or MONITOR across multiple distinct plugins in critical events
            if (CRITICAL_CANCELLABLE_EVENTS.contains(eventName)) {
                checkPriorityCollision(eventName, EventPriority.HIGHEST, byPriority, conflicts, "HIGH");
                checkPriorityCollision(eventName, EventPriority.MONITOR, byPriority, conflicts, "WARN");
            }
        }

        if (runId > 0 && !conflicts.isEmpty()) {
            db.insertEventConflictsBatch(runId, conflicts);
        }

        List<Map.Entry<String, Integer>> topPlugins = pluginListenerTotals.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
                .limit(10)
                .toList();

        return new AuditResult(conflicts.size(), topPlugins);
    }

    private void checkPriorityCollision(String eventName, EventPriority priority,
                                        Map<EventPriority, List<String>> byPriority,
                                        List<TelemetryDatabase.EventConflictRow> out, String severity) {
        List<String> list = byPriority.get(priority);
        if (list == null) return;
        List<String> unique = list.stream().distinct().toList();
        if (unique.size() < 2) return;

        // Pairwise up to first 4 distinct plugins to avoid O(N^2) spam
        int cap = Math.min(unique.size(), 4);
        for (int i = 0; i < cap; i++) {
            for (int j = i + 1; j < cap; j++) {
                out.add(new TelemetryDatabase.EventConflictRow(
                        eventName,
                        severity,
                        unique.get(i),
                        priority.name(),
                        unique.get(j),
                        priority.name(),
                        "Colision de prioridad " + priority.name() + " en evento critico: orden de ejecucion no determinista entre plugins."
                ));
            }
        }
    }

    private static String inferEventName(RegisteredListener[] listeners) {
        // Inspect the registered listener class methods annotated with @EventHandler matching this HandlerList
        for (RegisteredListener rl : listeners) {
            Listener listener = rl.getListener();
            if (listener == null) continue;
            for (Method m : listener.getClass().getDeclaredMethods()) {
                if (m.getParameterCount() == 1 && org.bukkit.event.Event.class.isAssignableFrom(m.getParameterTypes()[0])) {
                    try {
                        Class<?> evtCls = m.getParameterTypes()[0];
                        Method getHL = evtCls.getMethod("getHandlerList");
                        Object hl = getHL.invoke(null);
                        if (hl instanceof HandlerList found) {
                            // Verify reference match
                            for (RegisteredListener candidate : found.getRegisteredListeners()) {
                                if (candidate == rl) {
                                    return evtCls.getSimpleName();
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
        return "UnknownEvent";
    }

    public record AuditResult(int totalConflicts, List<Map.Entry<String, Integer>> topListenerPlugins) {}
}
