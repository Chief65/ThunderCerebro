package com.thunderstudios.raidboss;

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

public class RaidBossCommand implements CommandExecutor, TabCompleter {

    private final RaidBossManager manager;

    public RaidBossCommand(RaidBossManager manager) {
        this.manager = manager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden ejecutar este comando.");
            return true;
        }

        if (command.getName().equalsIgnoreCase("setboss")) {
            manager.setBossSpawn(player);
            return true;
        }

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "wand" -> manager.giveSelectionWand(player);
            case "pos1" -> manager.setPos1(player, null);
            case "pos2" -> manager.setPos2(player, null);
            case "setboss", "setspawn", "setcenter", "here" -> manager.setBossSpawn(player);
            case "start", "spawn" -> manager.startEncounter(player);
            case "stop" -> {
                if (!manager.isActive()) {
                    player.sendMessage("§8[§6🎃§8] §cNo hay ningún encuentro activo.");
                } else {
                    manager.stopEncounter("Detenido manualmente por " + player.getName());
                }
            }
            case "phase" -> {
                if (!manager.isActive()) {
                    if (!manager.startEncounter(player)) return true;
                }
                int targetPhase = 3;
                if (args.length >= 2) {
                    try {
                        targetPhase = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }
                manager.forcePhase(targetPhase);
            }
            case "event" -> {
                if (!manager.isActive()) {
                    if (!manager.startEncounter(player)) {
                        return true;
                    }
                }
                if (args.length < 2) {
                    player.sendMessage("§8[§6🎃§8] §eUsa: §f/raidboss event <lava|shockwave|minions|weakpoints|swords|storm|tornado>");
                    return true;
                }
                switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "lava" -> manager.triggerRisingLavaEvent();
                    case "shockwave", "fly" -> manager.triggerShockwaveLaunchEvent();
                    case "minions", "mobs" -> manager.triggerHunterSwarmEvent();
                    case "weakpoints", "crystals" -> manager.triggerWeakPointsEvent();
                    case "swords" -> manager.triggerLerfingSwordRainEvent();
                    case "storm", "lightning" -> manager.triggerLerfingStormEvent();
                    case "tornado" -> manager.triggerLerfingTornadoEvent();
                    default -> player.sendMessage("§8[§6🎃§8] §cEvento desconocido. Opciones: lava, shockwave, minions, weakpoints, swords, storm, tornado.");
                }
            }
            case "status" -> player.sendMessage(manager.getStatusMessage());
            default -> sendHelp(player);
        }
        return true;
    }

    private void sendHelp(Player player) {
        player.sendMessage("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        player.sendMessage("§6§l🎃 JINETE CALABAZA (RAID BOSS 3 FASES + LERFING) 🎃");
        player.sendMessage(" §e/setboss §8— §fSituar el Trono del Jinete en tu posición");
        player.sendMessage(" §e/raidboss wand §8— §fRecibir Cetro selector de región y trono");
        player.sendMessage(" §e/raidboss start §8— §fIniciar el encuentro (Fase 1 sentado)");
        player.sendMessage(" §e/raidboss phase <1|2|3> §8— §fSaltar de fase (Fase 3 = Sale a cazar)");
        player.sendMessage(" §e/raidboss event <lava|shockwave|minions|weakpoints|swords|storm|tornado>");
        player.sendMessage(" §e/raidboss stop §8— §fDetener el encuentro y restaurar mapa");
        player.sendMessage("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("setboss")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return Arrays.asList("setboss", "wand", "pos1", "pos2", "start", "phase", "stop", "event", "status");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("phase")) {
            return Arrays.asList("1", "2", "3");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("event")) {
            return Arrays.asList("lava", "shockwave", "minions", "weakpoints", "swords", "storm", "tornado");
        }
        return Collections.emptyList();
    }
}
