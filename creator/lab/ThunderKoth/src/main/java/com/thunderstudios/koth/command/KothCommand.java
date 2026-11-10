package com.thunderstudios.koth.command;

import com.thunderstudios.koth.ThunderKothPlugin;
import com.thunderstudios.koth.manager.KothManager;
import com.thunderstudios.koth.util.TextUtil;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class KothCommand implements CommandExecutor, TabCompleter {

    private final ThunderKothPlugin plugin;

    public KothCommand(ThunderKothPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("thunderkoth.admin")) {
            sender.sendMessage(TextUtil.color("&cNo tienes permiso para administrar el KotH."));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "start" -> {
                if (plugin.getKothManager().getState() != KothManager.State.IDLE) {
                    sender.sendMessage(TextUtil.color("&cEl KotH ya está en curso o en preparación."));
                    return true;
                }
                boolean withCinematic = !(args.length > 1 && args[1].equalsIgnoreCase("quick"));
                boolean started = plugin.getKothManager().startKoth(withCinematic);
                if (started) {
                    if (withCinematic) {
                        sender.sendMessage(TextUtil.color("&a¡Iniciando KotH con cinemática del Gladiador, cuerno y rayo!"));
                    } else {
                        sender.sendMessage(TextUtil.color("&a¡Iniciando KotH en modo directo (sin cinemática)!"));
                    }
                } else {
                    sender.sendMessage(TextUtil.color("&cNo se pudo iniciar el KotH. Configura la zona con /koth pos1, /koth pos2 o /koth setcenter."));
                }
            }
            case "stop" -> {
                if (plugin.getKothManager().getState() == KothManager.State.IDLE) {
                    sender.sendMessage(TextUtil.color("&cNo hay ningún KotH activo en este momento."));
                    return true;
                }
                plugin.getKothManager().stopKoth();
                sender.sendMessage(TextUtil.color("&eEl evento KotH ha sido detenido y restablecido."));
            }
            case "pos1" -> {
                if (sender instanceof Player p) {
                    Location loc = p.getLocation();
                    plugin.getKothConfig().setPos1(loc);
                    p.sendMessage(TextUtil.color("&a✔ Posición 1 del KotH guardada: &f" +
                            loc.getWorld().getName() + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")"));
                    if (plugin.getKothConfig().hasBoxZone()) {
                        p.sendMessage(TextUtil.color("&2✔ ¡Zona cúbica completa! Usa /koth setcenter si deseas fijar un centro personalizado."));
                    }
                } else {
                    sender.sendMessage("Comando ejecutable solo por jugadores in-game.");
                }
            }
            case "pos2" -> {
                if (sender instanceof Player p) {
                    Location loc = p.getLocation();
                    plugin.getKothConfig().setPos2(loc);
                    p.sendMessage(TextUtil.color("&a✔ Posición 2 del KotH guardada: &f" +
                            loc.getWorld().getName() + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")"));
                    if (plugin.getKothConfig().hasBoxZone()) {
                        p.sendMessage(TextUtil.color("&2✔ ¡Zona cúbica completa! Usa /koth setcenter si deseas fijar un centro personalizado."));
                    }
                } else {
                    sender.sendMessage("Comando ejecutable solo por jugadores in-game.");
                }
            }
            case "setcenter", "setpos" -> {
                if (sender instanceof Player p) {
                    Location loc = p.getLocation();
                    plugin.getKothConfig().setCenterLocation(loc);
                    plugin.getKothManager().initialize();
                    p.sendMessage(TextUtil.color("&a✔ Centro del KotH establecido en tu posición: &f" +
                            loc.getWorld().getName() + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")"));
                } else {
                    sender.sendMessage("Comando ejecutable solo por jugadores in-game.");
                }
            }
            case "status" -> {
                KothManager km = plugin.getKothManager();
                sender.sendMessage(TextUtil.color("&8[&#FEEB00ThunderKotH&8] &7Estado actual: &e" + km.getState().name()));
                Location center = plugin.getKothConfig().getCenterLocation();
                if (center != null) {
                    sender.sendMessage(TextUtil.color("&8• &fCentro: &7" + center.getWorld().getName() + " " + center.getBlockX() + ", " + center.getBlockY() + ", " + center.getBlockZ()));
                }
                if (plugin.getKothConfig().hasBoxZone()) {
                    Location p1 = plugin.getKothConfig().getPos1();
                    Location p2 = plugin.getKothConfig().getPos2();
                    sender.sendMessage(TextUtil.color("&8• &fZona Cúbica: &aDefinida &7[P1: " + p1.getBlockX() + "," + p1.getBlockY() + "," + p1.getBlockZ() +
                            " | P2: " + p2.getBlockX() + "," + p2.getBlockY() + "," + p2.getBlockZ() + "]"));
                } else {
                    sender.sendMessage(TextUtil.color("&8• &fZona: &eRadio Cilíndrico (" + plugin.getKothConfig().getCaptureRadius() + " bloques)"));
                }

                if (km.getCurrentCapper() != null) {
                    sender.sendMessage(TextUtil.color("&8• &fDominando: &e" + km.getCurrentCapper().getName() + " &8(" + km.getCapturedSeconds() + "s)"));
                }
            }
            case "reload" -> {
                plugin.getKothConfig().load();
                plugin.getKothManager().initialize();
                sender.sendMessage(TextUtil.color("&aConfiguración de ThunderKotH recargada correctamente."));
            }
            default -> sendHelp(sender);
        }

        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(TextUtil.color("&8&m----------------------------------------"));
        sender.sendMessage(TextUtil.color("&#FEEB00⚔ &lComandos de ThunderKotH:"));
        sender.sendMessage(TextUtil.color("&e /koth pos1 &8- &7Fija la esquina 1 de la zona de captura"));
        sender.sendMessage(TextUtil.color("&e /koth pos2 &8- &7Fija la esquina 2 de la zona de captura"));
        sender.sendMessage(TextUtil.color("&e /koth setcenter &8- &7Fija el centro del KotH (bandera y holograma)"));
        sender.sendMessage(TextUtil.color("&e /koth start [quick] &8- &7Inicia el evento (con cinemática o directo)"));
        sender.sendMessage(TextUtil.color("&e /koth stop &8- &7Detiene el evento de inmediato"));
        sender.sendMessage(TextUtil.color("&e /koth status &8- &7Muestra el estado en vivo del punto y zona"));
        sender.sendMessage(TextUtil.color("&e /koth reload &8- &7Recarga la configuración"));
        sender.sendMessage(TextUtil.color("&8&m----------------------------------------"));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("thunderkoth.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            List<String> list = Arrays.asList("start", "stop", "pos1", "pos2", "setcenter", "setpos", "status", "reload");
            List<String> matches = new ArrayList<>();
            for (String s : list) {
                if (s.toLowerCase().startsWith(args[0].toLowerCase())) {
                    matches.add(s);
                }
            }
            return matches;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
            return List.of("quick");
        }
        return List.of();
    }
}
