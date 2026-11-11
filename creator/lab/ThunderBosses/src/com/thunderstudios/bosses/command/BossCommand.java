package com.thunderstudios.bosses.command;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BossCommand implements CommandExecutor {

    private final ThunderBossesPlugin plugin;

    public BossCommand(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cEste comando solo puede ser ejecutado por un jugador.");
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("mailbox")) {
            plugin.getMailboxGUI().open(player);
            return true;
        }

        plugin.getBossMenuGUI().open(player);
        return true;
    }
}
