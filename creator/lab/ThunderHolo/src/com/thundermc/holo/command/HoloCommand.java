package com.thundermc.holo.command;

import com.thundermc.holo.ThunderHoloPlugin;
import com.thundermc.holo.manager.HoloManager;
import com.thundermc.holo.model.HoloEntry;
import com.thundermc.holo.model.HoloGroup;
import com.thundermc.holo.util.HoloTextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class HoloCommand implements CommandExecutor, TabCompleter {

    private final ThunderHoloPlugin plugin;

    public HoloCommand(ThunderHoloPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("thundermc.holo.admin")) {
            sender.sendMessage(HoloTextUtil.legacy("&c✖ Sin permisos."));
            return true;
        }

        String prefix = plugin.getPrefix();
        HoloManager mgr = plugin.getHoloManager();

        if (args.length == 0) {
            sendHelp(sender, mgr);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                mgr.reload();
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&aConfiguración, grupos y hologramas recargados y sincronizados."));
            }
            case "sync" -> {
                int n = mgr.syncAllToFancyHolograms();
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&aSincronizados &e" + n + " &ahologramas con FancyHolograms."));
            }
            case "usargrupo", "ug", "selgrupo" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(HoloTextUtil.legacy(prefix + "&7Grupo activo actual: &e" + mgr.getActiveGroup(player.getUniqueId())
                            + " &8| &7Uso: &e/tholo usargrupo <grupo>"));
                    return true;
                }
                String g = mgr.setActiveGroup(player.getUniqueId(), args[1]);
                player.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Grupo activo fijado en &e" + g + "&a. Todo &f/tholo c <nombre> &airá a este grupo."));
            }
            case "crear", "c", "add", "nuevo" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores pueden crear hologramas en su posición.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(HoloTextUtil.legacy("&eUso: /tholo crear <nombre> &8(Grupo activo: &e" + mgr.getActiveGroup(player.getUniqueId()) + "&8)"));
                    return true;
                }
                String displayName = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                String activeGroup = mgr.getActiveGroup(player.getUniqueId());
                createAndNotify(player, mgr, prefix, displayName, activeGroup);
            }
            case "crearg", "cg", "creargrupo" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores pueden crear hologramas en su posición.");
                    return true;
                }
                if (args.length < 3) {
                    player.sendMessage(HoloTextUtil.legacy("&eUso: /tholo crearg <grupo> <nombre>"));
                    return true;
                }
                String group = args[1];
                String displayName = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
                createAndNotify(player, mgr, prefix, displayName, group);
            }
            case "grupo" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo grupo <id> <nuevoGrupo>"));
                    return true;
                }
                if (!mgr.setHologramGroup(args[1], args[2])) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Holograma &e" + args[1] + " &amovido al grupo &b" + HoloTextUtil.slugify(args[2], "default")));
            }
            case "grupos", "groups" -> {
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&fGrupos registrados (&e" + mgr.getGroups().size() + "&f):"));
                for (HoloGroup g : mgr.getGroups()) {
                    int count = mgr.getHologramsByGroup(g.getId()).size();
                    Component line = HoloTextUtil.legacy(" &8• &b" + g.getId() + " &8(&e" + count + " &7holos | escala &f" + g.getScale() + "&8) ")
                            .append(HoloTextUtil.legacy("&e[Ver]")
                                    .clickEvent(ClickEvent.runCommand("/tholo lista " + g.getId()))
                                    .hoverEvent(HoverEvent.showText(HoloTextUtil.legacy("&7Listar hologramas de " + g.getId()))))
                            .append(Component.text(" "))
                            .append(HoloTextUtil.legacy("&a[Usar]")
                                    .clickEvent(ClickEvent.runCommand("/tholo usargrupo " + g.getId()))
                                    .hoverEvent(HoverEvent.showText(HoloTextUtil.legacy("&7Seleccionar como grupo activo"))));
                    sender.sendMessage(line);
                }
            }
            case "lista", "list", "l" -> {
                Collection<HoloEntry> list = args.length >= 2 ? mgr.getHologramsByGroup(args[1]) : mgr.getHolograms();
                String title = args.length >= 2 ? "Grupo &b" + args[1] : "Todos los hologramas";
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&f" + title + " (&e" + list.size() + "&f):"));
                if (list.isEmpty()) {
                    sender.sendMessage(HoloTextUtil.legacy(" &7No hay hologramas. Usa &e/tholo c <nombre> &7para crear uno."));
                    return true;
                }
                for (HoloEntry e : list) {
                    String vis = e.isVisible() ? "&a●" : "&8○";
                    Component line = HoloTextUtil.legacy(" " + vis + " &f" + e.getDisplayName()
                            + " &8(&7" + e.getId() + "&8 | &b" + e.getGroupId() + "&8) "
                            + "&8[" + (int) e.getX() + ", " + (int) e.getY() + ", " + (int) e.getZ() + "] ")
                            .append(HoloTextUtil.legacy("&b[TP]")
                                    .clickEvent(ClickEvent.runCommand("/tholo tp " + e.getId()))
                                    .hoverEvent(HoverEvent.showText(HoloTextUtil.legacy("&7Teletransportarte a " + e.getId()))))
                            .append(Component.text(" "))
                            .append(HoloTextUtil.legacy("&e[Mover]")
                                    .clickEvent(ClickEvent.suggestCommand("/tholo mover " + e.getId()))
                                    .hoverEvent(HoverEvent.showText(HoloTextUtil.legacy("&7Mover a tu posición actual"))))
                            .append(Component.text(" "))
                            .append(HoloTextUtil.legacy("&c[X]")
                                    .clickEvent(ClickEvent.suggestCommand("/tholo borrar " + e.getId()))
                                    .hoverEvent(HoverEvent.showText(HoloTextUtil.legacy("&cBorrar holograma"))));
                    sender.sendMessage(line);
                }
            }
            case "tp", "ir" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(HoloTextUtil.legacy("&eUso: /tholo tp <id>"));
                    return true;
                }
                HoloEntry e = mgr.getHologram(args[1]);
                if (e == null) {
                    player.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                Location dest = e.toLocation();
                if (dest == null) {
                    player.sendMessage(HoloTextUtil.legacy("&c✖ Mundo no cargado: &f" + e.getWorldName()));
                    return true;
                }
                dest.subtract(0, Math.min(mgr.getDefaultHeightOffset(), 2.0), 0);
                player.teleport(dest);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.25f);
                player.sendMessage(HoloTextUtil.legacy(prefix + "&7Teletransportado a &f" + e.getDisplayName() + "&7."));
            }
            case "mover", "pos" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(HoloTextUtil.legacy("&eUso: /tholo mover <id>"));
                    return true;
                }
                if (!mgr.moveHologram(args[1], player.getLocation())) {
                    player.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.4f);
                player.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Holograma &e" + args[1] + " &amovido a tu posición."));
            }
            case "altura", "y" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo altura <id> <+/-bloques>"));
                    return true;
                }
                Double delta = parseDouble(sender, args[2]);
                if (delta == null) return true;
                if (!mgr.nudgeHeight(args[1], delta)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Altura de &e" + args[1] + " &aajustada en &f" + delta + " &abloques."));
            }
            case "alturagrupo", "ygrupo" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo alturagrupo <grupo> <+/-bloques>"));
                    return true;
                }
                Double delta = parseDouble(sender, args[2]);
                if (delta == null) return true;
                int n = mgr.nudgeGroupHeight(args[1], delta);
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Altura ajustada en &f" + delta + " &apara &e" + n + " &ahologramas del grupo &b" + args[1]));
            }
            case "escala", "scale" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo escala <id> <valor|reset>"));
                    return true;
                }
                Float scale = null;
                if (!args[2].equalsIgnoreCase("reset") && !args[2].equalsIgnoreCase("grupo")) {
                    Double val = parseDouble(sender, args[2]);
                    if (val == null) return true;
                    scale = val.floatValue();
                }
                if (!mgr.rescaleHologram(args[1], scale)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Escala de &e" + args[1] + " &afijada en &f" + (scale == null ? "heredada del grupo" : scale)));
            }
            case "escalagrupo", "scalegrupo" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo escalagrupo <grupo> <valor>"));
                    return true;
                }
                Double val = parseDouble(sender, args[2]);
                if (val == null) return true;
                int n = mgr.rescaleGroup(args[1], val.floatValue());
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Escala de grupo &b" + args[1] + " &afijada en &f" + val + " &8(&e" + n + " &7holos actualizados&8)"));
            }
            case "renombrar", "rename" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo renombrar <id> <nuevo nombre>"));
                    return true;
                }
                String newName = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
                if (!mgr.renameHologram(args[1], newName)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Holograma &e" + args[1] + " &arenombrado a &f" + newName));
            }
            case "linea", "setlinea" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo linea <id> <texto|reset>"));
                    return true;
                }
                String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
                List<String> lines = text.equalsIgnoreCase("reset") ? null : List.of(text);
                if (!mgr.setLines(args[1], lines)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Texto de &e" + args[1] + " &aactualizado."));
            }
            case "addlinea" -> {
                if (args.length < 3) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo addlinea <id> <texto>"));
                    return true;
                }
                String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
                if (!mgr.addLine(args[1], text)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Holograma no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Línea añadida a &e" + args[1] + "&a."));
            }
            case "ocultar", "hide" -> {
                if (args.length < 2 || !mgr.setVisible(args[1], false)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Uso: /tholo ocultar <id>"));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&7Holograma &e" + args[1] + " &7ocultado."));
            }
            case "mostrar", "show" -> {
                if (args.length < 2 || !mgr.setVisible(args[1], true)) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Uso: /tholo mostrar <id>"));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&aHolograma &e" + args[1] + " &amostrado."));
            }
            case "ocultargrupo" -> {
                if (args.length < 2) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo ocultargrupo <grupo>"));
                    return true;
                }
                int n = mgr.setGroupVisible(args[1], false);
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&7Ocultados &e" + n + " &7hologramas del grupo &b" + args[1]));
            }
            case "mostrargrupo" -> {
                if (args.length < 2) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo mostrargrupo <grupo>"));
                    return true;
                }
                int n = mgr.setGroupVisible(args[1], true);
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&aMostrados &e" + n + " &ahologramas del grupo &b" + args[1]));
            }
            case "borrar", "delete", "del" -> {
                if (args.length < 2 || !mgr.deleteHologram(args[1])) {
                    sender.sendMessage(HoloTextUtil.legacy("&c✖ Uso: /tholo borrar <id>"));
                    return true;
                }
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&c✔ Holograma &e" + args[1] + " &celiminado."));
            }
            case "borrargrupo" -> {
                if (args.length < 2) {
                    sender.sendMessage(HoloTextUtil.legacy("&eUso: /tholo borrargrupo <grupo>"));
                    return true;
                }
                int n = mgr.deleteGroup(args[1]);
                sender.sendMessage(HoloTextUtil.legacy(prefix + "&c✔ Eliminados &e" + n + " &chologramas del grupo &b" + args[1]));
            }
            default -> sendHelp(sender, mgr);
        }
        return true;
    }

    private void createAndNotify(Player player, HoloManager mgr, String prefix, String displayName, String group) {
        HoloEntry created = mgr.createHologram(displayName, group, player.getLocation());
        if (created == null) {
            player.sendMessage(HoloTextUtil.legacy("&c✖ No se pudo crear el holograma."));
            return;
        }
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.35f);
        player.sendMessage(HoloTextUtil.legacy(prefix + "&a✔ Holograma creado: &f" + created.getDisplayName()
                + " &8(ID: &e" + created.getId() + " &8| Grupo: &b" + created.getGroupId() + "&8)"));
        if (!mgr.isFancyHologramsAvailable()) {
            player.sendMessage(HoloTextUtil.legacy(" &c⚠ FancyHolograms no detectado; guardado en holograms.yml para sincronizar."));
        }
    }

    private Double parseDouble(CommandSender sender, String raw) {
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            sender.sendMessage(HoloTextUtil.legacy("&cNúmero inválido: &f" + raw));
            return null;
        }
    }

    private void sendHelp(CommandSender sender, HoloManager mgr) {
        String active = sender instanceof Player p ? mgr.getActiveGroup(p.getUniqueId()) : "default";
        sender.sendMessage(HoloTextUtil.legacy("&#FEEB00&lThunderHolo &8| &7Grupo activo: &b" + active));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo c <nombre> &8- Crea holograma en tu posición (grupo activo)"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo cg <grupo> <nombre> &8- Crea holograma directo en un grupo"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo usargrupo <grupo> &8- Fija el grupo activo de tu sesión"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo grupo <id> <grupo> &8- Cambia un holograma de grupo"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo lista [grupo] &8| &e/tholo grupos &8- Lista holos y grupos"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo mover <id> &8| &e/tholo tp <id> &8| &e/tholo borrar <id>"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo altura <id> <+/-y> &8| &e/tholo alturagrupo <grupo> <+/-y>"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo escala <id> <val|reset> &8| &e/tholo escalagrupo <grupo> <val>"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo linea <id> <texto|reset> &8| &e/tholo addlinea <id> <texto>"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo ocultar/mostrar <id> &8| &e/tholo ocultargrupo/mostrargrupo <grupo>"));
        sender.sendMessage(HoloTextUtil.legacy(" &e/tholo sync &8| &e/tholo reload &8- Sincroniza con FancyHolograms"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("thundermc.holo.admin")) return List.of();
        HoloManager mgr = plugin.getHoloManager();

        if (args.length == 1) {
            return filterPrefix(args[0], List.of(
                    "crear", "crearg", "usargrupo", "grupo", "grupos", "lista",
                    "tp", "mover", "altura", "alturagrupo", "escala", "escalagrupo",
                    "renombrar", "linea", "addlinea", "ocultar", "mostrar",
                    "ocultargrupo", "mostrargrupo", "borrar", "borrargrupo", "sync", "reload"
            ));
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            if (List.of("usargrupo", "ug", "selgrupo", "crearg", "cg", "creargrupo", "lista", "list", "l",
                    "alturagrupo", "ygrupo", "escalagrupo", "scalegrupo", "ocultargrupo", "mostrargrupo", "borrargrupo").contains(sub)) {
                return filterPrefix(args[1], mgr.getGroups().stream().map(HoloGroup::getId).toList());
            }
            if (List.of("grupo", "tp", "ir", "mover", "pos", "altura", "y", "escala", "scale",
                    "renombrar", "rename", "linea", "setlinea", "addlinea", "ocultar", "hide",
                    "mostrar", "show", "borrar", "delete", "del").contains(sub)) {
                return filterPrefix(args[1], mgr.getHolograms().stream().map(HoloEntry::getId).toList());
            }
        }

        if (args.length == 3 && sub.equals("grupo")) {
            return filterPrefix(args[2], mgr.getGroups().stream().map(HoloGroup::getId).toList());
        }

        return List.of();
    }

    private List<String> filterPrefix(String token, List<String> options) {
        String low = token.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(low)) out.add(opt);
        }
        return out;
    }
}
