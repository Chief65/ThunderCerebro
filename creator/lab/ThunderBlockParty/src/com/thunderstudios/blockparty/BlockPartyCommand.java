package com.thunderstudios.blockparty;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class BlockPartyCommand implements CommandExecutor, TabCompleter {

    private final BlockPartyManager manager;

    public BlockPartyCommand(BlockPartyManager manager) {
        this.manager = manager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede ser ejecutado por un jugador.");
            return true;
        }

        String cmdName = command.getName().toLowerCase(Locale.ROOT);
        if (cmdName.equals("pos1")) {
            manager.setPos1(player);
            return true;
        }
        if (cmdName.equals("pos2")) {
            manager.setPos2(player);
            return true;
        }

        // /touchminigame sin argumentos inicia directamente (o muestra estado si ya está corriendo)
        if (args.length == 0) {
            if (manager.isRunning()) {
                player.sendMessage("§8[§6§lBlockParty§8] §eLa partida ya está en curso. Usa §f/touchminigame stop §epara detenerla.");
                player.sendMessage(manager.getStatusSummary());
            } else {
                manager.startMinigame(player, 1);
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "start" -> manager.startMinigame(player, 1);
            case "stop" -> {
                if (!manager.isRunning()) {
                    player.sendMessage("§8[§6§lBlockParty§8] §cNo hay ninguna partida en curso.");
                } else {
                    manager.stopMinigame("Detenida por " + player.getName());
                }
            }
            case "pos1" -> manager.setPos1(player);
            case "pos2" -> manager.setPos2(player);
            case "round" -> {
                int targetRound = 1;
                if (args.length >= 2) {
                    try {
                        targetRound = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (manager.isRunning()) {
                    manager.stopMinigame(null);
                }
                manager.startMinigame(player, targetRound);
            }
            case "status" -> player.sendMessage(manager.getStatusSummary());
            default -> {
                player.sendMessage("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
                player.sendMessage("§6§lBLOCK PARTY §8— §fComandos del Prototipo");
                player.sendMessage(" §e//pos 1 §7y §e//pos2 §8— §fSeleccionar esquinas de la arena");
                player.sendMessage(" §e/touchminigame §8— §fIniciar el minijuego inmediatamente");
                player.sendMessage(" §e/touchminigame round <1-5> §8— §fIniciar directamente en una ronda");
                player.sendMessage(" §e/touchminigame stop §8— §fDetener la partida y restaurar arena");
                player.sendMessage(" §e/touchminigame status §8— §fVer estado de la región y partida");
                player.sendMessage("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
            }
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!command.getName().equalsIgnoreCase("touchminigame")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return Arrays.asList("start", "stop", "pos1", "pos2", "round", "status");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("round")) {
            return Arrays.asList("1", "2", "3", "4", "5");
        }
        return Collections.emptyList();
    }
}
