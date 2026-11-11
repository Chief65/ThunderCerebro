package com.thunderstudios.cinematics.command;

import com.thunderstudios.cinematics.ThunderCinematics;
import com.thunderstudios.cinematics.api.CinematicAPI;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CinematicCommand implements CommandExecutor, TabCompleter {

    private final ThunderCinematics plugin;

    public CinematicCommand(ThunderCinematics plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thundercinematics.admin")) {
            sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§cNo tienes permisos para ejecutar este comando."));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("test")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cEste comando solo puede ser ejecutado por un jugador.");
                return true;
            }

            Block targetBlock = player.getTargetBlockExact(25);
            Location focalPoint;
            if (targetBlock != null) {
                focalPoint = targetBlock.getLocation().add(0.5, 1.0, 0.5);
            } else {
                focalPoint = player.getLocation().add(player.getLocation().getDirection().multiply(8)).setDirection(new org.bukkit.util.Vector(0,0,0));
            }

            player.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§6[Cinematics] §aIniciando cinemática de prueba de Boss en: §e" +
                    focalPoint.getBlockX() + ", " + focalPoint.getBlockY() + ", " + focalPoint.getBlockZ()));

            CinematicAPI.play("boss_summon", focalPoint, Collections.singletonList(player), () -> {
                player.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§6[Cinematics] §aPrueba completada con éxito."));
            });
            return true;
        }

        if (sub.equals("play")) {
            if (args.length < 2) {
                sender.sendMessage("§cUso: /cinematic play <escena> [radio]");
                return true;
            }

            String sceneId = args[1].toLowerCase();
            double radius = 30.0;
            if (args.length >= 3) {
                try {
                    radius = Double.parseDouble(args[2]);
                } catch (NumberFormatException ignored) {}
            }

            Location center;
            if (sender instanceof Player p) {
                center = p.getLocation();
            } else {
                sender.sendMessage("§cDebes especificar coordenadas desde consola.");
                return true;
            }

            List<Player> nearby = new ArrayList<>();
            for (Player targetPlayer : center.getWorld().getPlayers()) {
                if (targetPlayer.getLocation().distanceSquared(center) <= (radius * radius)) {
                    nearby.add(targetPlayer);
                }
            }

            if (nearby.isEmpty()) {
                sender.sendMessage("§cNo hay jugadores en un radio de " + radius + " bloques.");
                return true;
            }

            sender.sendMessage("§aReproduciendo escena §e" + sceneId + " §apara §e" + nearby.size() + " §ajugadores.");
            CinematicAPI.play(sceneId, center, nearby, () -> {
                sender.sendMessage("§aEscena §e" + sceneId + " §aculminada.");
            });
            return true;
        }

        if (sub.equals("stop")) {
            if (sender instanceof Player player && CinematicAPI.isPlayerInCinematic(player)) {
                CinematicAPI.stopPlayer(player);
                player.sendMessage("§eCinemática detenida.");
            } else {
                CinematicAPI.stopAll();
                sender.sendMessage("§eTodas las cinemáticas activas han sido detenidas.");
            }
            return true;
        }

        sendHelp(sender);
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§6§l=== ThunderCinematics v1.0.0 ==="));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/cinematic test §7- Prueba la cinemática de invocación de jefe frente a ti"));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/cinematic play <escena> [radio] §7- Reproduce una escena para jugadores cercanos"));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/cinematic stop §7- Detiene forzosamente las cinemáticas activas"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("test", "play", "stop", "help");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("play")) {
            return Collections.singletonList("boss_summon");
        }
        return Collections.emptyList();
    }
}
