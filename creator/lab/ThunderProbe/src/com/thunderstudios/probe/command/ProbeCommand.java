package com.thunderstudios.probe.command;

import com.thunderstudios.probe.ThunderProbePlugin;
import com.thunderstudios.probe.bot.ScenarioType;
import com.thunderstudios.probe.bot.nms.SyntheticBot;
import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import com.thunderstudios.probe.diagnostics.EventConflictAuditor;
import com.thunderstudios.probe.diagnostics.LeakTracker;
import com.thunderstudios.probe.report.ReportExporter;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ProbeCommand implements CommandExecutor, TabCompleter {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final String PREFIX = "&e&lThunderProbe &8» &f";

    private final ThunderProbePlugin plugin;

    public ProbeCommand(ThunderProbePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thunderprobe.admin")) {
            msg(sender, "&cSin permiso (&7thunderprobe.admin&c).");
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> handleStatus(sender);
            case "start" -> handleStart(sender, args);
            case "stop" -> handleStop(sender);
            case "spawn" -> handleSpawn(sender, args);
            case "despawn" -> handleDespawn(sender);
            case "botcmd" -> handleBotCmd(sender, args);
            case "audit" -> handleAudit(sender, args);
            case "report" -> handleReport(sender, args);
            case "runs" -> handleRuns(sender, args);
            case "cleanup" -> handleCleanup(sender);
            case "reload" -> handleReload(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        msg(sender, "&eComandos disponibles:");
        msg(sender, " &7/tprobe status &8- &fEstado live (TPS, MSPT, Heap, bots, spikes, errores)");
        msg(sender, " &7/tprobe start <escenario> <bots> [segundos] &8- &fInicia test de estres + DB");
        msg(sender, " &7/tprobe stop &8- &fDetiene test, evalua fugas y exporta reporte .md/.json");
        msg(sender, " &7/tprobe spawn <n> &8| &7/tprobe despawn &8- &fControl manual de bots");
        msg(sender, " &7/tprobe botcmd <all|Bot> <cmd...> &8- &fEjecuta comando desde bots");
        msg(sender, " &7/tprobe audit <conflicts|perms|leaks|all> &8- &fAuditoria pasiva inmediata");
        msg(sender, " &7/tprobe report [runId] &8- &fExporta informe Markdown + JSON");
        msg(sender, " &7/tprobe runs [limit] &8- &fLista ultimas sesiones en SQLite");
        msg(sender, " &7/tprobe cleanup &8- &fPurga playerdata/stats residuales de bots");
        msg(sender, " &7/tprobe reload &8- &fRecarga config.yml");
    }

    private void handleStatus(CommandSender sender) {
        ProbeConfig cfg = plugin.getProbeConfig();
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
        double heapPct = (usedMb * 100.0) / maxMb;
        double[] tps = Bukkit.getServer().getTPS();
        double tps1m = tps.length > 0 ? Math.min(20.0, tps[0]) : 20.0;
        int bots = plugin.getBotManager().getActiveBotCount();
        int real = Math.max(0, Bukkit.getOnlinePlayers().size() - bots);

        msg(sender, "&e=== Estado ThunderProbe ===");
        msg(sender, " &7Modo efectivo: &f" + cfg.getEffectiveMode()
                + " &8(config=" + cfg.getConfiguredMode() + ", flag=" + cfg.isSandboxFlagPresent() + ")");
        msg(sender, " &7Run activo: &f#" + plugin.getActiveRunId()
                + " &8| &7Estres: &f" + (plugin.isStressRunActive() ? "&aACTIVO (" + plugin.getBotManager().getActiveScenarioName() + ")" : "&7PASIVO"));
        msg(sender, String.format(Locale.US, " &7TPS(1m): &a%.2f &8| &7MSPT avg/p95/max: &f%.2f / %.2f / %.2f ms",
                tps1m, Bukkit.getServer().getAverageTickTime(),
                plugin.getTickWatchdog().getLastMsptP95(),
                plugin.getTickWatchdog().getLastMsptMax()));
        msg(sender, String.format(Locale.US, " &7Heap: &f%d / %d MB (%.1f%%) &8| &7Throttle: %s",
                usedMb, maxMb, heapPct, plugin.getBotManager().isThrottled() ? "&cSI" : "&aNO"));
        msg(sender, " &7Bots activos: &b" + bots + "/" + cfg.getMaxBots()
                + " &8| &7Jugadores reales: &a" + real
                + " &8| &7Pkts suprimidos: &7" + plugin.getBotManager().getTotalPacketsSuppressed());
        msg(sender, " &7Watchdog Spikes: &c" + plugin.getTickWatchdog().getTotalSpikesCaptured()
                + " &8| &7Excepciones Log4j: &c" + plugin.getLogInterceptor().getTotalCaptured());
    }

    private void handleStart(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "&cUso: &f/tprobe start <idle_join|movement_arena|gui_stress|command_burst|combat_pve|full_rpg> <bots> [segundos]");
            return;
        }
        ScenarioType scenario = ScenarioType.parse(args[1]);
        if (scenario == null) {
            msg(sender, "&cEscenario invalido. Opciones: &f" + Arrays.toString(ScenarioType.values()));
            return;
        }
        int bots;
        int duration = 60;
        try {
            bots = Integer.parseInt(args[2]);
            if (args.length >= 4) {
                duration = Integer.parseInt(args[3]);
            }
        } catch (NumberFormatException e) {
            msg(sender, "&cCantidad de bots y duracion deben ser numeros enteros.");
            return;
        }

        Location anchor = resolveAnchor(sender);
        if (anchor == null) {
            msg(sender, "&cNo se encontro ningun mundo cargado para anclar los bots.");
            return;
        }

        try {
            long runId = plugin.startStressRun(scenario, bots, duration, anchor);
            msg(sender, "&aRun #" + runId + " iniciado: &f" + scenario.name()
                    + " &7| Bots objetivo: &b" + Math.min(bots, plugin.getProbeConfig().getMaxBots())
                    + " &7| Duracion: &f" + (duration > 0 ? duration + "s" : "manual (/tprobe stop)")
                    + " &7| Ancla: &f" + anchor.getWorld().getName() + " (" + anchor.getBlockX() + "," + anchor.getBlockY() + "," + anchor.getBlockZ() + ")");
        } catch (Exception e) {
            msg(sender, "&cNo se pudo iniciar: &f" + e.getMessage());
        }
    }

    private void handleStop(CommandSender sender) {
        if (!plugin.isStressRunActive() && plugin.getBotManager().getActiveBotCount() == 0) {
            msg(sender, "&7No hay ninguna prueba de estres ni bots activos.");
            return;
        }
        long rid = plugin.getActiveRunId();
        plugin.stopActiveStressRun("STOPPED_BY_ADMIN", null);
        msg(sender, "&ePrueba Run #" + rid + " detenida. Bots desconectados; el informe .md/.json se exportara tras el chequeo de fugas ("
                + plugin.getProbeConfig().getPostCleanupDelaySeconds() + "s).");
    }

    private void handleSpawn(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "&cUso: /tprobe spawn <cantidad>");
            return;
        }
        int count;
        try {
            count = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            msg(sender, "&cCantidad invalida.");
            return;
        }
        Location anchor = resolveAnchor(sender);
        if (anchor == null) {
            msg(sender, "&cNo hay mundo disponible.");
            return;
        }
        try {
            int spawned = plugin.getBotManager().spawnBots(count, anchor);
            msg(sender, "&aSpawneados &b" + spawned + " &abots reales NMS en "
                    + anchor.getWorld().getName() + " (" + anchor.getBlockX() + "," + anchor.getBlockY() + "," + anchor.getBlockZ() + "). Total activos: &f"
                    + plugin.getBotManager().getActiveBotCount());
        } catch (Exception e) {
            msg(sender, "&cError: &f" + e.getMessage());
        }
    }

    private void handleDespawn(CommandSender sender) {
        int removed = plugin.getBotManager().despawnAll();
        msg(sender, "&eDesconectados &f" + removed + " &ebots sinteticos.");
    }

    private void handleBotCmd(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "&cUso: /tprobe botcmd <all|BotName> <comando...>");
            return;
        }
        String selector = args[1];
        String cmd = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        int count = plugin.getBotManager().executeBotCommand(selector, cmd);
        msg(sender, "&aComando &f/" + cmd + " &aejecutado por &b" + count + " &abot(s).");
    }

    private void handleAudit(CommandSender sender, String[] args) {
        String type = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "all";
        long runId = plugin.getActiveRunId();

        if (type.equals("conflicts") || type.equals("all")) {
            EventConflictAuditor.AuditResult res = plugin.getEventConflictAuditor().runAudit(runId, plugin.getDatabase());
            msg(sender, "&e[Conflicts] &fDetectados &c" + res.totalConflicts() + " &fconflictos/riesgos de HandlerList.");
            StringBuilder top = new StringBuilder();
            for (Map.Entry<String, Integer> e : res.topListenerPlugins()) {
                if (!top.isEmpty()) top.append(", ");
                top.append(e.getKey()).append("(").append(e.getValue()).append(")");
            }
            msg(sender, " &7Top listeners por plugin: &f" + top);
        }
        if (type.equals("perms") || type.equals("all")) {
            Player subject = plugin.getBotManager().getAnyNonOpBot();
            int findings = plugin.getPermissionAuditor().runAudit(runId, plugin.getDatabase(), subject);
            msg(sender, "&e[Perms] &fHallazgos de superficie de comandos: &c" + findings
                    + " &8(sujeto=" + (subject != null ? subject.getName() : "estatico") + ")");
        }
        if (type.equals("leaks") || type.equals("all")) {
            LeakTracker.Snapshot snap = LeakTracker.takeSnapshot("MANUAL_AUDIT");
            msg(sender, String.format(Locale.US, "&e[Snapshot] &fHeap=%d/%dMB | Chunks=%d | Entidades=%d (Displays=%d) | Tasks=%d | Hilos=%d",
                    snap.heapUsedMb(), snap.heapMaxMb(), snap.loadedChunks(),
                    snap.totalEntities(), snap.displayAndMarkerEntities(), snap.bukkitTasks(), snap.threads()));
        }
    }

    private void handleReport(CommandSender sender, String[] args) {
        long targetRun = plugin.getActiveRunId();
        if (args.length >= 2) {
            try {
                targetRun = Long.parseLong(args[1]);
            } catch (NumberFormatException e) {
                msg(sender, "&crunId invalido.");
                return;
            }
        }
        final long runId = targetRun;
        msg(sender, "&7Generando reporte .md y .json para Run #" + runId + "...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                ReportExporter.ExportedReport r = plugin.getReportExporter().exportRun(runId);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    msg(sender, "&aReporte Run #" + r.runId() + " listo | Health: &e" + r.healthScore() + "/100"
                            + " &8| &7Spikes=" + r.spikeHits() + " Exc=" + r.uniqueExceptions() + " Findings=" + r.findingsCount());
                    msg(sender, " &7MD: &fplugins/ThunderProbe/reports/" + r.markdownFile().getName());
                    msg(sender, " &7JSON: &fplugins/ThunderProbe/reports/" + r.jsonFile().getName());
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin, () -> msg(sender, "&cError exportando Run #" + runId + ": &f" + e.getMessage()));
            }
        });
    }

    private void handleRuns(CommandSender sender, String[] args) {
        int limit = 10;
        if (args.length >= 2) {
            try {
                limit = Math.max(1, Math.min(30, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {}
        }
        final int finalLimit = limit;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<TelemetryDatabase.RunSummaryRow> rows = plugin.getDatabase().listRecentRuns(finalLimit);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    msg(sender, "&e=== Ultimas " + rows.size() + " sesiones en telemetry.db ===");
                    for (TelemetryDatabase.RunSummaryRow r : rows) {
                        msg(sender, String.format(Locale.US,
                                " &7#%d &8[%s] &f%s &7(%s) | Bots:%d/%d | Score:&e%d &7| Spikes:&c%d &7Exc:&c%d &7Crit:&c%d &8[%s]",
                                r.runId(), TS.format(Instant.ofEpochMilli(r.startedAtMs())),
                                r.scenario(), r.mode(), r.peakBots(), r.targetBots(),
                                r.healthScore(), r.spikeCount(), r.exceptionCount(), r.criticalFindings(), r.status()));
                    }
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin, () -> msg(sender, "&cError consultando SQLite: &f" + e.getMessage()));
            }
        });
    }

    private void handleCleanup(CommandSender sender) {
        if (plugin.getBotManager().getActiveBotCount() > 0) {
            plugin.getBotManager().despawnAll();
        }
        int purged = plugin.getBotManager().purgeOrphanedPlayerdata();
        msg(sender, "&aLimpieza completada. Archivos playerdata/stats de bots eliminados: &f" + purged);
    }

    private void handleReload(CommandSender sender) {
        plugin.reloadProbeConfig();
        msg(sender, "&aConfiguracion recargada. Modo efectivo: &e" + plugin.getProbeConfig().getEffectiveMode());
    }

    private Location resolveAnchor(CommandSender sender) {
        if (sender instanceof Player p) {
            return p.getLocation().clone();
        }
        List<World> worlds = Bukkit.getWorlds();
        return worlds.isEmpty() ? null : worlds.get(0).getSpawnLocation().clone();
    }

    private static void msg(CommandSender sender, String text) {
        sender.sendMessage(LEGACY.deserialize(PREFIX + text));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("thunderprobe.admin")) return List.of();
        if (args.length == 1) {
            return filter(List.of("status", "start", "stop", "spawn", "despawn", "botcmd", "audit", "report", "runs", "cleanup", "reload"), args[0]);
        }
        if (args.length == 2) {
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "start" -> filter(Arrays.stream(ScenarioType.values()).map(e -> e.name().toLowerCase(Locale.ROOT)).toList(), args[1]);
                case "audit" -> filter(List.of("all", "conflicts", "perms", "leaks"), args[1]);
                case "spawn" -> List.of("3", "5", "8", "12");
                case "botcmd" -> {
                    List<String> names = new ArrayList<>();
                    names.add("all");
                    for (SyntheticBot b : plugin.getBotManager().getActiveBots()) names.add(b.getName());
                    yield filter(names, args[1]);
                }
                default -> List.of();
            };
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("start")) {
            return List.of("4", "8", "12", "16");
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("start")) {
            return List.of("30", "60", "120", "300");
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }
}
