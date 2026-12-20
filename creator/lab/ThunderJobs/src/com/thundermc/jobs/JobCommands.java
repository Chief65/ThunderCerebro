package com.thundermc.jobs;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class JobCommands implements CommandExecutor, TabCompleter {

    private final JobManager jobManager;
    private final JobMenu jobMenu;

    public JobCommands(JobManager jobManager, JobMenu jobMenu) {
        this.jobManager = jobManager;
        this.jobMenu = jobMenu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("trabajos")) {
            return handlePlayerCommand(sender, args);
        }
        if (cmd.equals("thunderjobs")) {
            return handleAdminCommand(sender, args);
        }
        return true;
    }

    private boolean handlePlayerCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede usarse dentro del juego.");
            return true;
        }
        if (args.length == 0) {
            jobMenu.open(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "join", "elegir" -> {
                if (args.length < 2) {
                    player.sendMessage(JobManager.color("&cUso: /trabajos join <minero|cazador|artesano>"));
                    return true;
                }
                JobType job = JobType.fromId(args[1]);
                if (job == null) {
                    player.sendMessage(JobManager.color("&cTrabajo inválido. Disponibles: minero, cazador, artesano."));
                    return true;
                }
                jobManager.setJob(player, job);
            }
            case "leave", "salir" -> jobManager.setJob(player, null);
            case "bossbar", "bar" -> {
                boolean enabled = jobManager.toggleBossBar(player);
                player.sendMessage(JobManager.color("&6&lTRABAJOS &8| &7BossBar " + (enabled ? "&aactivada" : "&coculta") + "&7."));
            }
            case "info", "stats" -> {
                PlayerJobData data = jobManager.getData(player.getUniqueId());
                double limit = jobManager.getDailyLimit();
                double remaining = Math.max(0.0, limit - data.getDailyEarned());
                player.sendMessage(JobManager.color(
                        "&6&lTRABAJOS &8| &7Trabajo: &e" + jobManager.getJobDisplayName(data.getActiveJob())
                                + " &8| &aGanado: &f$" + jobManager.formatMoney(data.getDailyEarned())
                                + " &8/ &e$" + jobManager.formatMoney(limit)
                                + " &8(&7Falta: &f$" + jobManager.formatMoney(remaining)
                                + "&8) &7Racha: &6" + data.getStreak() + "d"));
            }
            default -> jobMenu.open(player);
        }
        return true;
    }

    private boolean handleAdminCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("thunderjobs.admin")) {
            sender.sendMessage(JobManager.color("&cNo tienes permiso para usar este comando."));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(JobManager.color("&6ThunderJobs Admin &8| &7Usa: /thunderjobs <reload|reset <jugador>|info <jugador>|addxp <jugador> <cantidad> [trabajo]>"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                jobManager.loadConfig();
                jobMenu.clearCache();
                sender.sendMessage(JobManager.color("&aThunderJobs recargado correctamente."));
            }
            case "reset" -> {
                if (args.length < 2) {
                    sender.sendMessage(JobManager.color("&cUso: /thunderjobs reset <jugador>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(JobManager.color("&cJugador no encontrado o desconectado."));
                    return true;
                }
                jobManager.resetPlayerDaily(target.getUniqueId());
                sender.sendMessage(JobManager.color("&aLímite diario reiniciado para &f" + target.getName() + "&a."));
            }
            case "info" -> {
                if (args.length < 2) {
                    sender.sendMessage(JobManager.color("&cUso: /thunderjobs info <jugador>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(JobManager.color("&cJugador no encontrado o desconectado."));
                    return true;
                }
                PlayerJobData data = jobManager.getData(target.getUniqueId());
                sender.sendMessage(JobManager.color(
                        "&6" + target.getName() + " &8| &7Trabajo: &e" + jobManager.getJobDisplayName(data.getActiveJob())
                                + " &8| &aHoy: &f$" + jobManager.formatMoney(data.getDailyEarned())
                                + " / $" + jobManager.formatMoney(jobManager.getDailyLimit())
                                + " &8| &6Racha: &f" + data.getStreak() + "d"));
            }
            case "addxp", "addpo" -> {
                if (args.length < 3) {
                    sender.sendMessage(JobManager.color("&cUso: /thunderjobs addxp <jugador> <cantidad> [minero|cazador|artesano]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(JobManager.color("&cJugador no encontrado o desconectado."));
                    return true;
                }
                double amount;
                try {
                    amount = Double.parseDouble(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(JobManager.color("&cCantidad inválida: " + args[2]));
                    return true;
                }
                if (!Double.isFinite(amount) || amount <= 0 || amount > 10_000_000.0) {
                    sender.sendMessage(JobManager.color("&cLa cantidad debe ser un número finito entre 1 y 10,000,000."));
                    return true;
                }
                PlayerJobData data = jobManager.getData(target.getUniqueId());
                JobType job = args.length >= 4 ? JobType.fromId(args[3]) : data.getActiveJob();
                if (job == null) {
                    sender.sendMessage(JobManager.color("&cEl jugador no tiene trabajo activo. Especifica: minero, cazador o artesano."));
                    return true;
                }
                jobManager.addMasteryXp(target, data, job, amount);
                jobManager.sendProgressHud(target);
                sender.sendMessage(JobManager.color("&aAñadidos &b+" + jobManager.formatMoney(amount) + " PO &aa &f" + target.getName()
                        + " &7(" + jobManager.getJobDisplayName(job) + " -> " + PlayerJobData.formatRankAndRoman(data.getMasteryLevel(job)) + ")"));
            }
            default -> sender.sendMessage(JobManager.color("&cSubcomando desconocido. Usa: reload, reset, info, addxp."));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("trabajos")) {
            if (args.length == 1) {
                for (String s : List.of("join", "leave", "bossbar", "info")) {
                    if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
                }
            } else if (args.length == 2 && args[0].equalsIgnoreCase("join")) {
                for (JobType type : JobType.values()) {
                    if (type.getId().startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(type.getId());
                }
            }
        } else if (cmd.equals("thunderjobs") && sender.hasPermission("thunderjobs.admin")) {
            if (args.length == 1) {
                for (String s : List.of("reload", "reset", "info", "addxp", "addpo")) {
                    if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
                }
            } else if (args.length == 2 && (args[0].equalsIgnoreCase("reset") || args[0].equalsIgnoreCase("info")
                    || args[0].equalsIgnoreCase("addxp") || args[0].equalsIgnoreCase("addpo"))) {
                return null;
            } else if (args.length == 4 && (args[0].equalsIgnoreCase("addxp") || args[0].equalsIgnoreCase("addpo"))) {
                for (JobType type : JobType.values()) {
                    if (type.getId().startsWith(args[3].toLowerCase(Locale.ROOT))) out.add(type.getId());
                }
            }
        }
        return out;
    }
}
