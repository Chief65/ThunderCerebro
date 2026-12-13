package com.thundermc.levels.command;

import com.thundermc.levels.ThunderLevelsPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class NivelCommand implements CommandExecutor {

    private final ThunderLevelsPlugin plugin;

    public NivelCommand(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede usarse dentro del juego.");
            return true;
        }

        if (args.length > 0 && (args[0].equalsIgnoreCase("ascender") || args[0].equalsIgnoreCase("subir"))) {
            plugin.getLevelManager().tryAscend(player);
            return true;
        }

        plugin.getNivelGui().open(player, -1);
        return true;
    }
}
