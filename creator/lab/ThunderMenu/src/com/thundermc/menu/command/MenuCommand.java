package com.thundermc.menu.command;

import com.thundermc.menu.ThunderMenuPlugin;
import com.thundermc.menu.util.MenuUiUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MenuCommand implements CommandExecutor, TabCompleter {

    private final ThunderMenuPlugin plugin;

    public MenuCommand(ThunderMenuPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("thundermenu")) {
            if (!sender.hasPermission("thundermenu.admin")) {
                sender.sendMessage(MenuUiUtil.legacy("&cSin permisos."));
                return true;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                plugin.reloadMenuCore();
                sender.sendMessage(MenuUiUtil.legacy(plugin.getPrefix() + "&aThunderMenu recargado correctamente."));
            } else {
                sender.sendMessage(MenuUiUtil.legacy(plugin.getPrefix() + "&eUso: /thundermenu reload"));
            }
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden abrir el Menú General.");
            return true;
        }

        if (name.equals("perfil")) {
            plugin.getGeneralMenuGui().openProfile(player, 1);
            return true;
        }

        if (args.length > 0) {
            String arg = args[0].toLowerCase(Locale.ROOT);
            if (arg.equals("2") || arg.equals("pag2") || arg.equals("economia")) {
                plugin.getGeneralMenuGui().openMainPage(player, 2);
                return true;
            }
            if (arg.equals("perfil") || arg.equals("profile")) {
                plugin.getGeneralMenuGui().openProfile(player, 1);
                return true;
            }
        }

        plugin.getGeneralMenuGui().openMainPage(player, 1);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("thundermenu") && sender.hasPermission("thundermenu.admin") && args.length == 1) {
            if ("reload".startsWith(args[0].toLowerCase(Locale.ROOT))) out.add("reload");
        } else if (name.equals("menu") && args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("1", "2", "perfil")) {
                if (s.startsWith(pref)) out.add(s);
            }
        }
        return out;
    }
}
