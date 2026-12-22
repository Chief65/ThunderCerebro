package com.thundermc.rtp;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public class RtpCommand implements CommandExecutor, TabCompleter {

    private final ThunderRTPPlugin plugin;

    public RtpCommand(ThunderRTPPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (cmd.getName().equalsIgnoreCase("rtp")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Solo jugadores pueden usar /rtp.");
                return true;
            }
            plugin.getRtpManager().startRtp(player);
            return true;
        }

        if (cmd.getName().equalsIgnoreCase("rtpworld")) {
            if (!sender.hasPermission("thunderrtp.admin")) {
                sender.sendMessage(TextUtil.legacy("&cNo tienes permiso para usar este comando."));
                return true;
            }
            String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "help";
            switch (sub) {
                case "set" -> {
                    if (!(sender instanceof Player player)) {
                        sender.sendMessage("Solo jugadores.");
                        return true;
                    }
                    plugin.getFloatingWorldManager().addNodeAt(player.getLocation());
                    player.sendMessage(TextUtil.legacy("&#3CDB10&lRTPWorld &8» &aCabeza flotante de mundo colocada en tu posición."));
                }
                case "remove" -> {
                    if (!(sender instanceof Player player)) {
                        sender.sendMessage("Solo jugadores.");
                        return true;
                    }
                    int count = plugin.getFloatingWorldManager().removeNearestNode(player.getLocation(), 5.0);
                    player.sendMessage(count > 0
                            ? TextUtil.legacy("&#FEEB00&lRTPWorld &8» &eEliminadas &f" + count + " &ecabezas cercanas.")
                            : TextUtil.legacy("&#FF3B3B&lRTPWorld &8» &cNo hay ninguna cabeza flotante en un radio de 5 bloques."));
                }
                case "menu" -> {
                    if (sender instanceof Player player) {
                        plugin.getMenuGui().open(player);
                    }
                }
                case "reload" -> {
                    plugin.reloadAll();
                    sender.sendMessage(TextUtil.legacy("&#3CDB10&lRTPWorld &8» &aConfiguración recargada."));
                }
                default -> sender.sendMessage(TextUtil.legacy("&#1DC8FF&lRTPWorld &8» &7Usa: &f/rtpworld <set|remove|menu|reload>"));
            }
            return true;
        }
        return false;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (cmd.getName().equalsIgnoreCase("rtpworld") && args.length == 1 && sender.hasPermission("thunderrtp.admin")) {
            return List.of("set", "remove", "menu", "reload");
        }
        return List.of();
    }
}
