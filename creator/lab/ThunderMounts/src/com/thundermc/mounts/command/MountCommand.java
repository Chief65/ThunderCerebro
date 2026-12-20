package com.thundermc.mounts.command;

import com.thundermc.mounts.ThunderMounts;
import com.thundermc.mounts.gui.MountGui;
import com.thundermc.mounts.model.MountData;
import com.thundermc.mounts.model.MountSkin;
import com.thundermc.mounts.model.MountTier;
import com.thundermc.mounts.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public class MountCommand implements CommandExecutor, TabCompleter {

    private final ThunderMounts plugin;

    public MountCommand(ThunderMounts plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            if (args.length >= 2 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("reload")) {
                plugin.reloadConfig();
                sender.sendMessage("ThunderMounts recargado.");
                return true;
            }
            sender.sendMessage("Solo jugadores pueden usar /montura.");
            return true;
        }

        if (args.length == 0) {
            if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
                MountGui.openSkins(player, plugin);
            } else {
                MountGui.openMain(player, plugin);
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "showroom", "visor", "tienda", "concesionario" -> {
                MountSkin start = args.length >= 2 ? MountSkin.fromId(args[1]) : null;
                plugin.getShowroomManager().enterShowroom(player, start);
            }
            case "salir", "exit" -> {
                if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
                    plugin.getShowroomManager().exitShowroom(player, true);
                } else {
                    player.sendMessage(TextUtil.color("&7No estás dentro del Showroom 3D."));
                }
            }
            case "skins", "armario" -> MountGui.openSkins(player, plugin);
            case "subir", "mejorar", "upgrade" -> plugin.getMountManager().upgradeLevel(player);
            case "invocar", "spawn" -> {
                if (args.length >= 2) {
                    plugin.getMountManager().spawnMount(player, MountSkin.fromId(args[1]));
                } else {
                    plugin.getMountManager().spawnMount(player);
                }
            }
            case "guardar", "despawn", "dismount" -> {
                if (plugin.getMountManager().hasActiveMount(player)) {
                    plugin.getMountManager().despawnMount(player, true);
                } else {
                    player.sendMessage(TextUtil.color("&c✖ No tienes ningún corcel activo."));
                }
            }
            case "admin" -> handleAdmin(player, args);
            default -> MountGui.openMain(player, plugin);
        }
        return true;
    }

    private void handleAdmin(Player player, String[] args) {
        if (!player.hasPermission("thundermounts.admin")) {
            player.sendMessage(TextUtil.color("&c✖ Sin permisos."));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(TextUtil.color("&#FEEB00&lTHUNDERMOUNTS ADMIN:"));
            player.sendMessage(TextUtil.color(" &e/montura admin setpreview &8- &7Fija la cámara y fondo exacto de la preview"));
            player.sendMessage(TextUtil.color(" &e/montura admin setpedestal &8- &7(Opcional) Fija el punto/ángulo exacto del caballo"));
            player.sendMessage(TextUtil.color(" &e/montura admin clearpedestal &8- &7Vuelve a colocar el caballo automático frente a cámara"));
            player.sendMessage(TextUtil.color(" &e/montura admin setlevel <jugador> <1-30> &8- &7Ajusta nivel"));
            player.sendMessage(TextUtil.color(" &e/montura admin unlock <jugador> <skin|all> &8- &7Desbloquea skin"));
            player.sendMessage(TextUtil.color(" &e/montura admin reset <jugador> &8- &7Reinicia estamina y cooldown"));
            player.sendMessage(TextUtil.color(" &e/montura admin reload &8- &7Recarga config.yml"));
            return;
        }

        String aSub = args[1].toLowerCase(Locale.ROOT);
        switch (aSub) {
            case "setpreview", "setshowroom", "setviewer", "setcam" -> {
                plugin.getShowroomManager().setPreviewLocation(player.getLocation());
                player.sendMessage(TextUtil.color("&a✔ Punto de cámara y fondo de la Preview fijado en tu posición y mirada exactas."));
            }
            case "setpedestal", "setplatform", "sethorse" -> {
                plugin.getShowroomManager().setPedestalLocation(player.getLocation());
                player.sendMessage(TextUtil.color("&a✔ Pedestal exacto del caballo fijado aquí (mirará en la dirección que estás mirando)."));
            }
            case "clearpedestal" -> {
                plugin.getShowroomManager().clearManualPedestal();
                player.sendMessage(TextUtil.color("&a✔ Pedestal manual eliminado; el caballo se encuadrará automáticamente frente a tu cámara."));
            }
            case "setlevel" -> {
                if (args.length < 4) {
                    player.sendMessage(TextUtil.color("&eUso: /montura admin setlevel <jugador> <1-30>"));
                    return;
                }
                Player target = Bukkit.getPlayer(args[2]);
                if (target == null) {
                    player.sendMessage(TextUtil.color("&c✖ Jugador no encontrado."));
                    return;
                }
                try {
                    int lvl = MountTier.clampLevel(Integer.parseInt(args[3]));
                    MountData md = plugin.getMountManager().getMountData(target);
                    md.setLevel(lvl);
                    plugin.getMountManager().saveDataAsync();
                    player.sendMessage(TextUtil.color("&a✔ Nivel del corcel de &f" + target.getName() + " &afijado a &eNv." + lvl + "&a."));
                } catch (NumberFormatException ex) {
                    player.sendMessage(TextUtil.color("&c✖ Nivel inválido (1–30)."));
                }
            }
            case "unlock" -> {
                if (args.length < 4) {
                    player.sendMessage(TextUtil.color("&eUso: /montura admin unlock <jugador> <skin|all>"));
                    return;
                }
                Player target = Bukkit.getPlayer(args[2]);
                if (target == null) {
                    player.sendMessage(TextUtil.color("&c✖ Jugador no encontrado."));
                    return;
                }
                MountData md = plugin.getMountManager().getMountData(target);
                if (args[3].equalsIgnoreCase("all")) {
                    for (MountSkin s : MountSkin.values()) md.unlockSkin(s);
                    plugin.getMountManager().saveDataAsync();
                    player.sendMessage(TextUtil.color("&a✔ Todas las skins desbloqueadas para &f" + target.getName() + "&a."));
                } else {
                    MountSkin skin = MountSkin.fromId(args[3]);
                    md.unlockSkin(skin);
                    plugin.getMountManager().saveDataAsync();
                    player.sendMessage(TextUtil.color("&a✔ Skin &f" + skin.getDisplayName() + " &adesbloqueada para &f" + target.getName() + "&a."));
                }
            }
            case "reset" -> {
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /montura admin reset <jugador>"));
                    return;
                }
                Player target = Bukkit.getPlayer(args[2]);
                if (target == null) {
                    player.sendMessage(TextUtil.color("&c✖ Jugador no encontrado."));
                    return;
                }
                MountData md = plugin.getMountManager().getMountData(target);
                md.resetStamina(plugin.getMountManager().getMaxStaminaSeconds());
                plugin.getMountManager().saveDataAsync();
                player.sendMessage(TextUtil.color("&a✔ Estamina y descanso reiniciados para &f" + target.getName() + "&a."));
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getEconomyBridge().hookAll();
                plugin.getShowroomManager().clearUiCache();
                player.sendMessage(TextUtil.color("&a✔ Configuración de ThunderMounts recargada."));
            }
            default -> player.sendMessage(TextUtil.color("&c✖ Subcomando admin desconocido."));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("showroom", "skins", "subir", "invocar", "guardar", "salir"));
            if (sender.hasPermission("thundermounts.admin")) subs.add("admin");
            return filter(subs, args[0]);
        }
        if (args.length == 2) {
            String s = args[0].toLowerCase(Locale.ROOT);
            if (s.equals("showroom") || s.equals("invocar") || s.equals("spawn")) {
                List<String> ids = new ArrayList<>();
                for (MountSkin sk : MountSkin.values()) ids.add(sk.getId());
                return filter(ids, args[1]);
            }
            if (s.equals("admin") && sender.hasPermission("thundermounts.admin")) {
                return filter(List.of("setpreview", "setpedestal", "clearpedestal", "setlevel", "unlock", "reset", "reload"), args[1]);
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("admin") && sender.hasPermission("thundermounts.admin")) {
            String aSub = args[1].toLowerCase(Locale.ROOT);
            if (aSub.equals("setlevel") || aSub.equals("unlock") || aSub.equals("reset")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                return filter(names, args[2]);
            }
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("unlock")) {
            List<String> ids = new ArrayList<>();
            ids.add("all");
            for (MountSkin sk : MountSkin.values()) ids.add(sk.getId());
            return filter(ids, args[3]);
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> list, String query) {
        String q = query.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : list) {
            if (s.toLowerCase(Locale.ROOT).startsWith(q)) out.add(s);
        }
        return out;
    }
}
