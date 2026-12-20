package com.thundermc.levels.command;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public class AdminCommand implements CommandExecutor, TabCompleter {

    private final ThunderLevelsPlugin plugin;

    public AdminCommand(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("thunderlevels.admin")) {
            sender.sendMessage(TextUtil.legacy("&cNo tienes permiso."));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(TextUtil.legacy("&eUso: /tl <setlevel|addxp|setxp|info|reload>"));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            plugin.reloadPlugin();
            sender.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&aConfiguración recargada."));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(TextUtil.legacy("&cEspecifica un jugador."));
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
            return true;
        }

        PlayerLevelData data = plugin.getLevelManager().getPlayerData(target.getUniqueId());

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "info" -> {
                Tier tier = plugin.getLevelManager().getTierForLevel(data.getLevel());
                long req = plugin.getLevelManager().getXpRequired(data.getLevel());
                sender.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&f" + target.getName()
                        + " &8| &7Nivel: &e" + data.getLevel()
                        + " &8(" + (tier != null ? tier.name() : "-") + ")"
                        + " &8| &7XP: &f" + data.getXp() + "/" + req));
            }
            case "setlevel" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /tl setlevel <jugador> <nivel>"));
                    return true;
                }
                int parsed;
                try {
                    parsed = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(TextUtil.legacy("&cNivel inválido: &f" + args[2]));
                    return true;
                }
                int lvl = Math.max(1, Math.min(plugin.getLevelManager().getMaxLevel(), parsed));
                data.setLevel(lvl);
                data.setXp(0L);
                sender.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&aNivel de &f" + target.getName() + " &afijado a &e" + lvl));
            }
            case "addxp" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /tl addxp <jugador> <cantidad>"));
                    return true;
                }
                long amt;
                try {
                    amt = Long.parseLong(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(TextUtil.legacy("&cCantidad de XP inválida: &f" + args[2]));
                    return true;
                }
                if (amt <= 0) {
                    sender.sendMessage(TextUtil.legacy("&cLa cantidad de XP debe ser mayor a 0."));
                    return true;
                }
                plugin.getLevelManager().addXp(target, amt);
                sender.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&aAñadidos &e" + amt + " XP &aa &f" + target.getName()));
            }
            case "setxp" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /tl setxp <jugador> <cantidad>"));
                    return true;
                }
                long amt;
                try {
                    amt = Long.parseLong(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(TextUtil.legacy("&cCantidad de XP inválida: &f" + args[2]));
                    return true;
                }
                amt = Math.max(0L, amt);
                data.setXp(amt);
                sender.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&aXP de &f" + target.getName() + " &afijada a &e" + amt));
            }
            default -> sender.sendMessage(TextUtil.legacy("&eUso: /tl <setlevel|addxp|setxp|info|reload>"));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("setlevel", "addxp", "setxp", "info", "reload");
        }
        return null;
    }
}
