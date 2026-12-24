package com.thundermc.atlas.command;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class AtlasCommand implements CommandExecutor, TabCompleter {

    private static final List<String> COLOR_PRESETS = List.of(
            "gold", "red", "cyan", "blue", "green", "purple", "ice", "gray"
    );

    private final ThunderAtlasPlugin plugin;

    public AtlasCommand(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);

        if (cmd.equals("warps")) {
            if (args.length >= 1) {
                String wSub = args[0].toLowerCase(Locale.ROOT);
                if (wSub.equals("guia") || wSub.equals("ruta") || wSub.equals("gps")) {
                    return handleGuiaCommand(sender, args, 1);
                }
                if (wSub.equals("guiastop") || wSub.equals("stopguia") || wSub.equals("cancelarguia")) {
                    return handleGuiaStopCommand(sender, args, 1);
                }
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Solo jugadores pueden usar /warps.");
                return true;
            }
            if (args.length >= 1) {
                AtlasZone z = plugin.getZoneManager().getZone(args[0]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Zona no encontrada: &f" + args[0]));
                    return true;
                }
                plugin.getTeleportEffectManager().teleportToZone(player, z);
                return true;
            }
            plugin.getGuiManager().openWarpsHubMenu(player);
            return true;
        }

        // /mapa ...
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Usa: /mapa reload");
                return true;
            }
            plugin.getGuiManager().openWarpsHubMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            if (!sender.hasPermission("thunderatlas.admin")) {
                sender.sendMessage(TextUtil.color("&c✖ Sin permisos."));
                return true;
            }
            plugin.reloadConfig();
            plugin.getZoneManager().reload();
            plugin.getHandMapManager().reload();
            sender.sendMessage(TextUtil.color("&#FEEB00&lTHUNDERATLAS &8| &aConfiguración y zonas recargadas (" + plugin.getZoneManager().getZones().size() + " zonas)."));
            return true;
        }

        if (sub.equals("guia") || sub.equals("ruta") || sub.equals("gps")) {
            return handleGuiaCommand(sender, args, 1);
        }
        if (sub.equals("guiastop") || sub.equals("stopguia") || sub.equals("cancelarguia")) {
            return handleGuiaStopCommand(sender, args, 1);
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este subcomando solo puede usarse dentro del juego.");
            return true;
        }

        switch (sub) {
            case "warps", "lista" -> plugin.getGuiManager().openWarpsHubMenu(player);
            case "item", "hand", "fisico" -> plugin.getHandMapManager().giveHandMap(player);
            case "intro" -> plugin.getCinematicTourManager().startFullIntroTour(player, false);
            case "skip", "salir", "stop" -> {
                if (plugin.getCinematicTourManager().isInCinematic(player.getUniqueId())) {
                    plugin.getCinematicTourManager().stopCinematic(player, false);
                } else if (plugin.getNavigationManager().isNavigating(player.getUniqueId())) {
                    plugin.getNavigationManager().stopRoute(player, true);
                } else {
                    player.sendMessage(TextUtil.color("&7No estás en ninguna cinemática ni guía activa."));
                }
            }
            case "guiastop", "stopguia", "cancelarguia" -> {
                if (plugin.getNavigationManager().isNavigating(player.getUniqueId())) {
                    plugin.getNavigationManager().stopRoute(player, true);
                } else {
                    player.sendMessage(TextUtil.color("&7No tienes ninguna guía de ruta activa."));
                }
            }
            case "guia", "ruta", "gps" -> {
                if (args.length < 2) {
                    if (plugin.getNavigationManager().isNavigating(player.getUniqueId())) {
                        plugin.getNavigationManager().stopRoute(player, true);
                    } else {
                        plugin.getGuiManager().openWarpsMenu(player);
                    }
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Zona no encontrada: &f" + args[1]));
                    return true;
                }
                plugin.getNavigationManager().toggleRoute(player, z);
            }
            case "tour", "cinematica" -> {
                if (args.length < 2) {
                    plugin.getCinematicTourManager().startFullIntroTour(player, false);
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Zona no encontrada: &f" + args[1]));
                    return true;
                }
                plugin.getCinematicTourManager().startSingleZonePreview(player, z);
            }
            case "tp", "warp", "ir" -> {
                if (args.length < 2) {
                    plugin.getGuiManager().openWarpsMenu(player);
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Zona no encontrada: &f" + args[1]));
                    return true;
                }
                plugin.getTeleportEffectManager().teleportToZone(player, z);
            }
            case "editar", "editor" -> {
                if (!checkAdmin(player)) return true;
                plugin.getGuiManager().openMapEditor(player, null);
            }
            case "puntos", "list" -> {
                if (!checkAdmin(player)) return true;
                player.sendMessage(TextUtil.color("&#FEEB00&lTHUNDERATLAS &8| &fPuntos registrados (" + plugin.getZoneManager().getZones().size() + "):"));
                for (AtlasZone z : plugin.getZoneManager().getZones()) {
                    player.sendMessage(TextUtil.color(
                            " &8• &f" + z.getId() + " &8→ &" + z.getHexColor() + z.getName()
                                    + " &8| &7Slot 2D: &e" + z.getMapSlot()
                                    + " &8| &7XYZ: &f" + (int) z.getWarpX() + ", " + (int) z.getWarpY() + ", " + (int) z.getWarpZ()
                    ));
                }
            }
            case "marcar", "crear", "add", "punto" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 2) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa marcar <nombre del punto>"));
                    return true;
                }
                String displayName = joinArgs(args, 1);
                AtlasZone created = plugin.getZoneManager().createZone(displayName, player.getLocation());
                if (created == null) {
                    player.sendMessage(TextUtil.color("&c✖ No se pudo crear el punto."));
                    return true;
                }
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.35f);
                player.sendMessage(TextUtil.color(
                        "&a✔ Punto &" + created.getHexColor() + "&l" + created.getName()
                                + " &acreado &8(ID: &f" + created.getId()
                                + "&8 | Slot 2D: &e" + created.getMapSlot()
                                + "&8 | WarpSlot: &e" + created.getWarpSlot() + "&8)."
                ));
                player.sendMessage(TextUtil.color("&7Usa &e/mapa editar &7para ajustar su pin en el mapa 2D o &e/mapa color " + created.getId() + " <color>&7."));
            }
            case "mover", "setwarp", "pos" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 2) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa mover <id> [--fijo]"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1] + " &7(usa /mapa puntos)"));
                    return true;
                }
                boolean keepSlot = args.length >= 3 && args[2].equalsIgnoreCase("--fijo");
                plugin.getZoneManager().saveWarpLocation(z, player.getLocation(), !keepSlot);
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.3f);
                player.sendMessage(TextUtil.color(
                        "&a✔ Punto &" + z.getHexColor() + z.getName()
                                + " &amovido a tu posición exacta &8(Slot 2D: &e" + z.getMapSlot() + "&8)."
                ));
            }
            case "renombrar", "rename", "nombre" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa renombrar <id> <nuevo nombre>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                String newName = joinArgs(args, 2);
                plugin.getZoneManager().renameZone(z, newName);
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
                player.sendMessage(TextUtil.color("&a✔ Punto &f" + z.getId() + " &arenombrado a &" + z.getHexColor() + "&l" + z.getName() + "&a."));
            }
            case "subtitulo", "subtitle" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa subtitulo <id> <texto>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                String subText = joinArgs(args, 2);
                plugin.getZoneManager().setZoneSubtitle(z, subText);
                player.sendMessage(TextUtil.color("&a✔ Subtítulo de &" + z.getHexColor() + z.getName() + " &aactualizado."));
            }
            case "color" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa color <id> <gold|red|cyan|blue|green|purple|ice|gray|#HEX>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                if (!plugin.getZoneManager().setZoneColor(z, args[2])) {
                    player.sendMessage(TextUtil.color("&c✖ Color inválido. Usa: gold, red, cyan, blue, green, purple, ice, gray o #RRGGBB."));
                    return true;
                }
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
                player.sendMessage(TextUtil.color("&a✔ Color de &" + z.getHexColor() + "&l" + z.getName() + " &aactualizado a &" + z.getHexColor() + z.getHexColor() + "&a."));
            }
            case "slot" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa slot <id> <0-44>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                try {
                    int slot = Integer.parseInt(args[2]);
                    if (slot < 0 || slot >= 45) {
                        player.sendMessage(TextUtil.color("&c✖ El slot del mapa 2D debe estar entre 0 y 44."));
                        return true;
                    }
                    plugin.getZoneManager().setZoneMapSlot(z, slot);
                    player.sendMessage(TextUtil.color("&a✔ Pin de &" + z.getHexColor() + z.getName() + " &amovido al slot &e" + slot + "&a."));
                } catch (NumberFormatException ex) {
                    player.sendMessage(TextUtil.color("&c✖ Número de slot inválido: &f" + args[2]));
                }
            }
            case "warpslot" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa warpslot <id> <9-44>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                try {
                    int slot = Integer.parseInt(args[2]);
                    if (slot < 9 || slot >= 45) {
                        player.sendMessage(TextUtil.color("&c✖ El slot del menú /warps debe estar entre 9 y 44."));
                        return true;
                    }
                    plugin.getZoneManager().setZoneWarpSlot(z, slot);
                    player.sendMessage(TextUtil.color("&a✔ Tarjeta de &" + z.getHexColor() + z.getName() + " &amovida al slot &e" + slot + " &ade /warps."));
                } catch (NumberFormatException ex) {
                    player.sendMessage(TextUtil.color("&c✖ Número de slot inválido: &f" + args[2]));
                }
            }
            case "borrar", "eliminar", "delete", "remove" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 2) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa borrar <id>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                String oldName = z.getName();
                plugin.getZoneManager().deleteZone(z.getId());
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.9f);
                player.sendMessage(TextUtil.color("&c✖ Punto &f" + oldName + " &8(" + z.getId() + ") &celiminado permanentemente."));
            }
            case "setcam" -> {
                if (!checkAdmin(player)) return true;
                if (args.length < 3) {
                    player.sendMessage(TextUtil.color("&eUso: /mapa setcam <zona> <start|end|focus>"));
                    return true;
                }
                AtlasZone z = plugin.getZoneManager().getZone(args[1]);
                if (z == null) {
                    player.sendMessage(TextUtil.color("&c✖ Zona no encontrada: &f" + args[1]));
                    return true;
                }
                String pt = args[2].toLowerCase(Locale.ROOT);
                if (!pt.equals("start") && !pt.equals("end") && !pt.equals("focus")) {
                    player.sendMessage(TextUtil.color("&c✖ Punto inválido. Usa: start, end o focus."));
                    return true;
                }
                plugin.getZoneManager().saveCameraPoint(z, pt, player.getLocation());
                player.sendMessage(TextUtil.color("&a✔ Cámara (&f" + pt + "&a) de &" + z.getHexColor() + z.getName() + " &aguardada."));
            }
            default -> {
                AtlasZone z = plugin.getZoneManager().getZone(sub);
                if (z != null) {
                    plugin.getTeleportEffectManager().teleportToZone(player, z);
                } else {
                    sendHelp(player);
                }
            }
        }
        return true;
    }

    private boolean handleGuiaCommand(CommandSender sender, String[] args, int zoneArgIdx) {
        if (args.length <= zoneArgIdx) {
            if (sender instanceof Player player) {
                if (plugin.getNavigationManager().isNavigating(player.getUniqueId())) {
                    plugin.getNavigationManager().stopRoute(player, true);
                } else {
                    plugin.getGuiManager().openWarpsHubMenu(player);
                }
            } else {
                sender.sendMessage("Uso: /mapa guia <zona> <jugador>");
            }
            return true;
        }

        AtlasZone z = plugin.getZoneManager().getZone(args[zoneArgIdx]);
        if (z == null) {
            sender.sendMessage(TextUtil.color("&c✖ Zona no encontrada: &f" + args[zoneArgIdx]));
            return true;
        }

        int playerArgIdx = zoneArgIdx + 1;
        if (args.length > playerArgIdx) {
            if (!sender.hasPermission("thunderatlas.admin")) {
                sender.sendMessage(TextUtil.color("&c✖ Sin permisos para activar guía a otros jugadores."));
                return true;
            }
            Player target = org.bukkit.Bukkit.getPlayerExact(args[playerArgIdx]);
            if (target == null) {
                sender.sendMessage(TextUtil.color("&c✖ Jugador no conectado: &f" + args[playerArgIdx]));
                return true;
            }
            plugin.getNavigationManager().startRoute(target, z);
            sender.sendMessage(TextUtil.color("&a✔ Guía hacia &f" + z.getName() + " &aactivada para &e" + target.getName() + "&a."));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Uso desde consola: /mapa guia <zona> <jugador>");
            return true;
        }
        plugin.getNavigationManager().toggleRoute(player, z);
        return true;
    }

    private boolean handleGuiaStopCommand(CommandSender sender, String[] args, int playerArgIdx) {
        if (args.length > playerArgIdx) {
            if (!sender.hasPermission("thunderatlas.admin")) {
                sender.sendMessage(TextUtil.color("&c✖ Sin permisos."));
                return true;
            }
            Player target = org.bukkit.Bukkit.getPlayerExact(args[playerArgIdx]);
            if (target == null) {
                sender.sendMessage(TextUtil.color("&c✖ Jugador no conectado: &f" + args[playerArgIdx]));
                return true;
            }
            plugin.getNavigationManager().stopRoute(target, true);
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Uso desde consola: /mapa guiastop <jugador>");
            return true;
        }
        if (plugin.getNavigationManager().isNavigating(player.getUniqueId())) {
            plugin.getNavigationManager().stopRoute(player, true);
        } else {
            player.sendMessage(TextUtil.color("&7No tienes ninguna guía de ruta activa."));
        }
        return true;
    }

    private boolean checkAdmin(Player player) {
        if (!player.hasPermission("thunderatlas.admin")) {
            player.sendMessage(TextUtil.color("&c✖ Sin permisos."));
            return false;
        }
        return true;
    }

    private String joinArgs(String[] args, int startIdx) {
        return String.join(" ", Arrays.copyOfRange(args, startIdx, args.length)).trim();
    }

    private void sendHelp(Player player) {
        player.sendMessage(TextUtil.color("&#FEEB00&lTHUNDERATLAS &8| &7Comandos:"));
        player.sendMessage(TextUtil.color(" &e/mapa &8- &fAbre el Mapa Interactivo 2D"));
        player.sendMessage(TextUtil.color(" &e/warps &8- &fAbre el Menú de Warps"));
        player.sendMessage(TextUtil.color(" &e/mapa intro &8- &fTour Cinemático completo"));
        player.sendMessage(TextUtil.color(" &e/mapa tour <zona> &8- &fCinemática de una zona"));
        player.sendMessage(TextUtil.color(" &e/mapa tp <zona> &8- &fViaje rápido fluido"));
        player.sendMessage(TextUtil.color(" &e/mapa item &8- &fRecibe el Mapa 2D físico"));
        if (player.hasPermission("thunderatlas.admin")) {
            player.sendMessage(TextUtil.color("&#FEEB00&lEDITOR ADMIN:"));
            player.sendMessage(TextUtil.color(" &e/mapa editar &8- &fAbre el Editor Visual de pines en el Mapa 2D"));
            player.sendMessage(TextUtil.color(" &e/mapa marcar <nombre> &8- &fCrea un punto nuevo donde estás"));
            player.sendMessage(TextUtil.color(" &e/mapa mover <id> &8- &fActualiza posición y slot del punto"));
            player.sendMessage(TextUtil.color(" &e/mapa renombrar <id> <nombre> &8- &fCambia el nombre"));
            player.sendMessage(TextUtil.color(" &e/mapa color <id> <color> &8- &fCambia color y pin"));
            player.sendMessage(TextUtil.color(" &e/mapa slot <id> <0-44> &8- &fAjusta slot manual en el mapa 2D"));
            player.sendMessage(TextUtil.color(" &e/mapa borrar <id> &8- &fElimina un punto"));
            player.sendMessage(TextUtil.color(" &e/mapa puntos &8- &fLista todos los puntos e IDs"));
            player.sendMessage(TextUtil.color(" &e/mapa setcam <id> <start|end|focus> &8- &fAjusta cámara"));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String cmd = command.getName().toLowerCase(Locale.ROOT);

        if (cmd.equals("warps")) {
            if (args.length == 1) {
                for (AtlasZone z : plugin.getZoneManager().getZones()) {
                    if (z.getId().startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(z.getId());
                }
            }
            return out;
        }

        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("warps", "tp", "guia", "guiastop", "tour", "intro", "item", "skip"));
            if (sender.hasPermission("thunderatlas.admin")) {
                subs.addAll(List.of(
                        "editar", "marcar", "mover", "renombrar", "subtitulo",
                        "color", "slot", "warpslot", "borrar", "puntos",
                        "setwarp", "setcam", "reload"
                ));
            }
            String pref = args[0].toLowerCase(Locale.ROOT);
            for (String s : subs) {
                if (s.startsWith(pref)) out.add(s);
            }
            for (AtlasZone z : plugin.getZoneManager().getZones()) {
                if (z.getId().startsWith(pref)) out.add(z.getId());
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (List.of("tp", "warp", "guia", "ruta", "gps", "tour", "mover", "setwarp", "pos", "renombrar", "rename", "nombre",
                    "subtitulo", "subtitle", "color", "slot", "warpslot", "borrar", "eliminar", "delete", "remove", "setcam").contains(sub)) {
                String pref = args[1].toLowerCase(Locale.ROOT);
                for (AtlasZone z : plugin.getZoneManager().getZones()) {
                    if (z.getId().startsWith(pref)) out.add(z.getId());
                }
            }
        } else if (args.length == 3) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String pref = args[2].toLowerCase(Locale.ROOT);
            if (sub.equals("setcam")) {
                for (String pt : List.of("start", "end", "focus")) {
                    if (pt.startsWith(pref)) out.add(pt);
                }
            } else if (sub.equals("color")) {
                for (String c : COLOR_PRESETS) {
                    if (c.startsWith(pref)) out.add(c);
                }
            } else if (sub.equals("mover") || sub.equals("setwarp")) {
                if ("--fijo".startsWith(pref)) out.add("--fijo");
            }
        }
        return out;
    }
}
