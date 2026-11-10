package com.thundermc.nophysics.command;

import com.thundermc.nophysics.ThunderNoPhysics;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class NoPhysicsCommand implements CommandExecutor, TabCompleter {

    private final ThunderNoPhysics plugin;

    public NoPhysicsCommand(ThunderNoPhysics plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thundernophysics.admin")) {
            sender.sendMessage(plugin.parseMessage("messages.no-permission"));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(plugin.parseMessage("messages.status", "{worlds}", String.join(", ", plugin.getDisabledWorlds())));
            sender.sendMessage(plugin.parseMessage("messages.prefix")
                    .append(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                            .deserialize("<gray>Uso: </gray><yellow>/" + label + " [reload | list | toggle <mundo>]</yellow>")));
            return true;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            plugin.loadConfiguration();
            sender.sendMessage(plugin.parseMessage("messages.reload-success"));
            return true;
        }

        if (sub.equals("list")) {
            Set<String> worlds = plugin.getDisabledWorlds();
            String listStr = worlds.isEmpty() ? "Ninguno" : String.join(", ", worlds);
            sender.sendMessage(plugin.parseMessage("messages.status", "{worlds}", listStr));
            return true;
        }

        if (sub.equals("toggle")) {
            String targetWorld;
            if (args.length >= 2) {
                targetWorld = args[1];
            } else if (sender instanceof Player player) {
                targetWorld = player.getWorld().getName();
            } else {
                sender.sendMessage(plugin.parseMessage("messages.prefix")
                        .append(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                                .deserialize("<red>Debes especificar un mundo desde la consola.</red>")));
                return true;
            }

            boolean added = plugin.toggleWorld(targetWorld);
            if (added) {
                sender.sendMessage(plugin.parseMessage("messages.world-added", "{world}", targetWorld));
            } else {
                sender.sendMessage(plugin.parseMessage("messages.world-removed", "{world}", targetWorld));
            }
            return true;
        }

        sender.sendMessage(plugin.parseMessage("messages.prefix")
                .append(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                        .deserialize("<red>Subcomando desconocido. Usa: reload, list o toggle [mundo].</red>")));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("thundernophysics.admin")) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            List<String> subs = Arrays.asList("reload", "list", "toggle");
            List<String> res = new ArrayList<>();
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase())) {
                    res.add(s);
                }
            }
            return res;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("toggle")) {
            List<String> res = new ArrayList<>();
            for (World w : Bukkit.getWorlds()) {
                if (w.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                    res.add(w.getName());
                }
            }
            return res;
        }

        return Collections.emptyList();
    }
}
