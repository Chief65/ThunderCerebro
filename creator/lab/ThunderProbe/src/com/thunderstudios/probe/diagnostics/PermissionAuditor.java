package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Defensive command & permission surface auditor.
 * Distinguishes verified non-OP permission leaks (CRITICAL), custom plugins missing
 * declarative permissions (WARN), and known self-validating frameworks (INFO summary).
 */
public final class PermissionAuditor {

    private static final Set<String> KNOWN_INTERNAL_PERM_PLUGINS = Set.of(
            "essentials", "worldguard", "worldedit", "fastasyncworldedit", "mythicmobs",
            "luckperms", "placeholderapi", "tab", "shopguiplus", "deluxemenus",
            "fancynpcs", "fancyholograms", "executableitems", "score", "floodgate",
            "headdatabase", "excellentcrates", "itemsadder", "multiverse-core",
            "viaversion", "packetevents", "protocollib", "pvpmanager", "conditionalevents"
    );

    private final ProbeConfig config;

    public PermissionAuditor(ProbeConfig config) {
        this.config = config;
    }

    public int runAudit(long runId, TelemetryDatabase db, Player nonOpSubject) {
        Map<String, Command> known = Bukkit.getServer().getCommandMap().getKnownCommands();
        Set<Command> inspected = new HashSet<>();
        List<String> keywords = config.getSensitiveCommandKeywords();
        int findings = 0;
        int knownFrameworkInternalCount = 0;

        for (Map.Entry<String, Command> entry : known.entrySet()) {
            Command cmd = entry.getValue();
            if (cmd == null || !inspected.add(cmd)) continue;

            String cmdName = cmd.getName().toLowerCase(Locale.ROOT);
            String owner = (cmd instanceof PluginIdentifiableCommand pic)
                    ? pic.getPlugin().getName()
                    : "Bukkit/Paper";

            if (cmdName.equals("help") || cmdName.equals("msg") || cmdName.equals("tell") || cmdName.equals("list")) {
                continue;
            }

            boolean sensitive = matchesKeyword(cmdName, keywords)
                    || (cmd.getDescription() != null && matchesKeyword(cmd.getDescription().toLowerCase(Locale.ROOT), keywords));
            if (!sensitive) continue;

            String perm = cmd.getPermission();
            boolean missingPerm = (perm == null || perm.isBlank());
            boolean knownFramework = KNOWN_INTERNAL_PERM_PLUGINS.contains(owner.toLowerCase(Locale.ROOT));

            if (!missingPerm && nonOpSubject != null && !nonOpSubject.isOp()) {
                boolean subjectCanRun = false;
                try {
                    subjectCanRun = nonOpSubject.hasPermission(perm);
                } catch (Throwable ignored) {}

                if (subjectCanRun) {
                    findings++;
                    if (runId > 0) {
                        db.insertFinding(runId, "PERMISSION_SURFACE", "CRITICAL", owner,
                                "Comando sensible accesible para jugador default sin OP: /" + cmdName,
                                "{\"command\":\"/" + escape(cmdName) + "\",\"permission\":\"" + escape(perm) + "\",\"tested_subject\":\"" + escape(nonOpSubject.getName()) + "\"}");
                    }
                }
            } else if (missingPerm) {
                if (knownFramework) {
                    knownFrameworkInternalCount++;
                } else {
                    findings++;
                    if (runId > 0) {
                        db.insertFinding(runId, "PERMISSION_SURFACE", "WARN", owner,
                                "Comando sensible en plugin custom/local sin permiso en plugin.yml: /" + cmdName,
                                "{\"command\":\"/" + escape(cmdName) + "\",\"owner\":\"" + escape(owner) + "\",\"note\":\"Verificar chequeo hasPermission() interno en onCommand\"}");
                    }
                }
            }
        }

        if (knownFrameworkInternalCount > 0 && runId > 0) {
            db.insertFinding(runId, "PERMISSION_SURFACE", "INFO", "Ecosystem",
                    knownFrameworkInternalCount + " comandos de frameworks estandar validan permisos internamente (omitidos de alertas HIGH)",
                    "{\"internal_check_commands\":" + knownFrameworkInternalCount + "}");
        }
        return findings;
    }

    private static boolean matchesKeyword(String text, List<String> keywords) {
        for (String kw : keywords) {
            if (kw != null && !kw.isBlank() && text.contains(kw.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
