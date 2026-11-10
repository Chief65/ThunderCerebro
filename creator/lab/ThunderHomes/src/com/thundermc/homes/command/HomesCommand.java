package com.thundermc.homes.command;

import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.util.ColorUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class HomesCommand implements CommandExecutor, TabCompleter {

    private final ThunderHomes plugin;

    public HomesCommand(ThunderHomes plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("thunderhomes")) {
            if (!sender.hasPermission("thunderhomes.admin") && !sender.hasPermission("thundermc.homes.admin")) {
                sender.sendMessage(ColorUtil.color("&cNo tienes permiso para ejecutar este comando."));
                return true;
            }

            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                plugin.reloadConfig();
                plugin.getHomeManager().loadConfiguration();
                sender.sendMessage(ColorUtil.color("&#FFF000&lTHUNDERMC &8▶ &aConfiguración de ThunderHomes recargada con éxito."));
                return true;
            }

            sender.sendMessage(ColorUtil.color("&#FFF000&lTHUNDERMC &8▶ &eUso: /thunderhomes reload"));
            return true;
        }

        // Comando /homes o /casas
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede ser ejecutado por jugadores.");
            return true;
        }

        plugin.getAnimationManager().openAnimated(player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("thunderhomes") && args.length == 1) {
            List<String> list = new ArrayList<>();
            if ("reload".startsWith(args[0].toLowerCase())) {
                list.add("reload");
            }
            return list;
        }
        return List.of();
    }
}
