package com.thunderstudios.tutorial.commands;

import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.ValyrExpression;
import com.thunderstudios.tutorial.storage.PlayerProgressStore.Stage;
import com.thunderstudios.tutorial.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public class TutorialCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of(
            "start", "stop", "exit", "skip", "setpoint", "advance", "testvoice", "reset", "reload"
    );

    private static final List<String> POINTS = List.of(
            "cinematic.stage",
            "crypt.spawn", "crypt.mob-spawn",
            "refuge.spawn", "refuge.forge", "refuge.portal"
    );

    private final ThunderTutorialPlugin plugin;

    public TutorialCommand(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &fUsa &e/tutorial <start|stop|skip|setpoint|advance|testvoice|reset|reload>"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "stop", "exit", "salir" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayer(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(ColorUtil.component("&cJugador no encontrado."));
                    return true;
                }
                if (args.length >= 2 && !sender.hasPermission("thundertutorial.admin") && !target.equals(sender)) {
                    return noPerm(sender);
                }
                Location ret = plugin.getIntroCinematic().getReturnLocation(target.getUniqueId());
                plugin.getIntroCinematic().stopCinematic(target, true);
                plugin.getDialogueManager().stopDialogue(target, true);
                plugin.getRefugeGuide().clearGuideBar(target);
                com.thunderstudios.tutorial.util.ScoreboardCompat.setVisible(target, true);
                plugin.getProgressStore().setStage(target.getUniqueId(), Stage.COMPLETED);
                if (ret != null) {
                    target.teleport(ret);
                } else {
                    Location refuge = plugin.loadLocation("locations.refuge.spawn", null);
                    if (refuge != null) target.teleport(refuge);
                }
                target.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aTutorial detenido. Has salido correctamente."));
                if (!target.equals(sender)) {
                    sender.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aTutorial detenido para &f" + target.getName()));
                }
            }
            case "skip" -> {
                if (!(sender instanceof Player p)) return true;
                if (plugin.getIntroCinematic().isInCinematic(p.getUniqueId())) {
                    plugin.getIntroCinematic().finishAndEnterCrypt(p);
                    p.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aIntro saltada."));
                } else {
                    p.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &7No estás en la cinemática."));
                }
            }
            case "start" -> {
                if (!sender.hasPermission("thundertutorial.admin")) return noPerm(sender);
                Player target = args.length >= 2 ? Bukkit.getPlayer(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(ColorUtil.component("&cJugador no encontrado."));
                    return true;
                }
                plugin.getIntroCinematic().startIntro(target);
                sender.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aIniciada intro para &f" + target.getName()));
            }
            case "setpoint" -> {
                if (!sender.hasPermission("thundertutorial.admin")) return noPerm(sender);
                if (!(sender instanceof Player p) || args.length < 2) {
                    sender.sendMessage(ColorUtil.component("&cUso: /tutorial setpoint <punto>"));
                    return true;
                }
                String point = args[1].toLowerCase(Locale.ROOT);
                savePoint(p, point);
            }
            case "advance" -> {
                if (!sender.hasPermission("thundertutorial.admin")) return noPerm(sender);
                if (args.length < 3) {
                    sender.sendMessage(ColorUtil.component("&cUso: /tutorial advance <jugador> <forge_nomoney|forge_lvl2|portal|complete>"));
                    return true;
                }
                Player target = Bukkit.getPlayer(args[1]);
                if (target == null) return true;
                switch (args[2].toLowerCase(Locale.ROOT)) {
                    case "forge_nomoney" -> plugin.getRefugeGuide().triggerForgeNoMoney(target);
                    case "forge_lvl2" -> plugin.getRefugeGuide().triggerForgeLevel2Done(target);
                    case "portal" -> plugin.getRefugeGuide().triggerPortalBriefing(target);
                    case "complete" -> {
                        plugin.getProgressStore().setStage(target.getUniqueId(), Stage.COMPLETED);
                        plugin.getRefugeGuide().clearGuideBar(target);
                    }
                }
            }
            case "testvoice" -> {
                if (!sender.hasPermission("thundertutorial.admin")) return noPerm(sender);
                if (!(sender instanceof Player p) || args.length < 2) {
                    sender.sendMessage(ColorUtil.component("&cUso: /tutorial testvoice <narrator_01|oink>"));
                    return true;
                }
                String key = args[1];
                if (key.equalsIgnoreCase("oink")) {
                    plugin.getDialogueManager().playValyrAndPlayer(
                            p,
                            "¡Oink, oink!", ValyrExpression.SARCASTIC,
                            com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.PigMood.PROUD_CHAT,
                            "Prueba de traducción de oinks de Valyr."
                    );
                } else {
                    p.playSound(
                            net.kyori.adventure.sound.Sound.sound(
                                    net.kyori.adventure.key.Key.key("thundertutorial:lore." + key),
                                    net.kyori.adventure.sound.Sound.Source.MASTER,
                                    1.0f, 1.0f
                            ),
                            net.kyori.adventure.sound.Sound.Emitter.self()
                    );
                    p.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aReproduciendo &e" + key));
                }
            }
            case "reset" -> {
                if (!sender.hasPermission("thundertutorial.admin")) return noPerm(sender);
                Player target = args.length >= 2 ? Bukkit.getPlayer(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) return true;
                plugin.getProgressStore().setStage(target.getUniqueId(), Stage.NEW);
                sender.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aProgreso reiniciado para &f" + target.getName()));
            }
            case "reload" -> {
                if (!sender.hasPermission("thundertutorial.admin")) return noPerm(sender);
                plugin.reloadConfig();
                plugin.getDialogueManager().reloadSprites();
                sender.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aConfiguración recargada."));
            }
            default -> sender.sendMessage(ColorUtil.component("&cSubcomando desconocido."));
        }
        return true;
    }

    private void savePoint(Player p, String point) {
        Location loc = p.getLocation();
        String path;
        if (point.startsWith("plano")) {
            String[] parts = point.split("\\.");
            if (parts.length != 2) {
                p.sendMessage(ColorUtil.component("&cUsa plano1.start, plano1.end, etc."));
                return;
            }
            String base = "locations.cinematic." + parts[0];
            plugin.getConfig().set(base + ".world", loc.getWorld().getName());
            path = base + "." + parts[1];
        } else {
            path = "locations." + point;
        }
        plugin.saveLocation(path, loc);
        p.sendMessage(ColorUtil.component("&#FEEB00ThunderTutorial &8» &aPunto &e" + point + " &aguardado en tus coordenadas."));
    }

    private boolean noPerm(CommandSender sender) {
        sender.sendMessage(ColorUtil.component("&cNo tienes permiso."));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return SUBS.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("setpoint")) {
            return POINTS.stream().filter(s -> s.startsWith(args[1].toLowerCase())).toList();
        }
        return List.of();
    }
}
