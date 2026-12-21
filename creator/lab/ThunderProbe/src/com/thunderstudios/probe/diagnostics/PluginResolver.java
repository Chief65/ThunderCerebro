package com.thunderstudios.probe.diagnostics;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Resolves stack traces, class names, and logger names back to the responsible Bukkit plugin.
 */
public final class PluginResolver {

    private final Map<String, String> packagePrefixToPlugin = new ConcurrentHashMap<>();
    private final Map<String, String> lowerNameToPlugin = new ConcurrentHashMap<>();
    private volatile List<Map.Entry<String, String>> sortedPrefixes = List.of();

    public void refreshIndex() {
        packagePrefixToPlugin.clear();
        lowerNameToPlugin.clear();

        for (Plugin plugin : Bukkit.getPluginManager().getPlugins()) {
            String name = plugin.getName();
            lowerNameToPlugin.put(name.toLowerCase(), name);

            String mainClass = plugin.getPluginMeta().getMainClass();
            if (mainClass != null && mainClass.contains(".")) {
                String pkg = mainClass.substring(0, mainClass.lastIndexOf('.'));
                registerPrefix(pkg, name);

                // Also register parent package if 3+ segments (e.g. com.thunderstudios.cosmetics)
                String[] parts = pkg.split("\\.");
                if (parts.length >= 3) {
                    String base3 = parts[0] + "." + parts[1] + "." + parts[2];
                    packagePrefixToPlugin.putIfAbsent(base3 + ".", name);
                }
            }
        }

        sortedPrefixes = packagePrefixToPlugin.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, String> e) -> e.getKey().length()).reversed())
                .collect(Collectors.toList());
    }

    private void registerPrefix(String pkg, String pluginName) {
        if (pkg == null || pkg.isBlank()) return;
        // Skip overly generic top-level prefixes
        if (pkg.equals("com") || pkg.equals("org") || pkg.equals("net") || pkg.equals("me") || pkg.equals("io")) return;
        packagePrefixToPlugin.put(pkg + ".", pluginName);
    }

    public ResolvedCulprit resolveFromStack(StackTraceElement[] stack, String fallbackLogger) {
        if (stack != null) {
            for (StackTraceElement el : stack) {
                String cls = el.getClassName();
                if (cls.startsWith("com.thunderstudios.probe.")) continue; // ignore self frames when looking for target
                String plugin = resolveClassName(cls);
                if (plugin != null) {
                    return new ResolvedCulprit(plugin, formatFrame(el));
                }
            }
            // Second pass: classify Paper / NMS / JVM / SQL / IO frames
            for (StackTraceElement el : stack) {
                String cls = el.getClassName();
                if (cls.startsWith("net.minecraft.") || cls.startsWith("io.papermc.") || cls.startsWith("org.bukkit.craftbukkit.")) {
                    return new ResolvedCulprit("Paper/NMS", formatFrame(el));
                }
            }
            if (stack.length > 0) {
                return new ResolvedCulprit(resolveLoggerName(fallbackLogger), formatFrame(stack[0]));
            }
        }
        return new ResolvedCulprit(resolveLoggerName(fallbackLogger), "unknown");
    }

    public String resolveClassName(String className) {
        if (className == null || className.isBlank()) return null;
        if (className.startsWith("java.") || className.startsWith("javax.") || className.startsWith("jdk.")
                || className.startsWith("sun.") || className.startsWith("net.minecraft.")
                || className.startsWith("org.bukkit.") || className.startsWith("io.papermc.")
                || className.startsWith("io.netty.") || className.startsWith("com.mojang.")) {
            return null;
        }
        for (Map.Entry<String, String> entry : sortedPrefixes) {
            if (className.startsWith(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    public String resolveLoggerName(String loggerName) {
        if (loggerName == null || loggerName.isBlank()) return "Server/Unknown";
        String byClass = resolveClassName(loggerName);
        if (byClass != null) return byClass;

        String clean = loggerName.trim().toLowerCase();
        if (lowerNameToPlugin.containsKey(clean)) {
            return lowerNameToPlugin.get(clean);
        }
        for (Map.Entry<String, String> e : lowerNameToPlugin.entrySet()) {
            if (clean.contains(e.getKey()) && e.getKey().length() >= 4) {
                return e.getValue();
            }
        }
        if (clean.startsWith("net.minecraft") || clean.startsWith("minecraft") || clean.contains("paper")) {
            return "Paper/NMS";
        }
        return "Server/Unknown";
    }

    public static String formatFrame(StackTraceElement el) {
        if (el == null) return "unknown";
        return el.getClassName() + "." + el.getMethodName()
                + (el.getLineNumber() >= 0 ? ":" + el.getLineNumber() : "");
    }

    public static String stackToCompactString(StackTraceElement[] stack, int maxLines) {
        if (stack == null || stack.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(maxLines, stack.length);
        for (int i = 0; i < limit; i++) {
            sb.append("  at ").append(stack[i]).append('\n');
        }
        if (stack.length > limit) {
            sb.append("  ... (").append(stack.length - limit).append(" more frames)");
        }
        return sb.toString();
    }

    public record ResolvedCulprit(String plugin, String frame) {}
}
