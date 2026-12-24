package com.thundermc.spawncore.command;

import com.thundermc.spawncore.ThunderSpawnCorePlugin;
import com.thundermc.spawncore.model.SpawnPoint;
import com.thundermc.spawncore.module.PointsHologramModule;
import com.thundermc.spawncore.util.SmallCapsUtil;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class SpawnCoreCommand implements CommandExecutor, TabCompleter {

    private final ThunderSpawnCorePlugin plugin;

    public SpawnCoreCommand(ThunderSpawnCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("thundermc.spawncore.admin")) {
            sender.sendMessage(SmallCapsUtil.legacy("&c✖ Sin permisos."));
            return true;
        }
        String prefix = plugin.getPrefix();
        PointsHologramModule mod = plugin.getPointsModule();

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reloadCore();
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&aCore del Spawn recargado y hologramas sincronizados."));
            }
            case "sync" -> {
                int n = mod.syncAllToFancyHolograms();
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&aSincronizados &e" + n + " &ahologramas en FancyHolograms."));
            }
            case "importar", "import", "importar_atlas" -> {
                int imported = mod.importFromThunderAtlas();
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&aImportados &e" + imported + " &apuntos desde ThunderAtlas con hologramas y colores aleatorios."));
            }
            case "lista", "list", "puntos" -> {
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&fPuntos del Spawn (&e" + mod.getPoints().size() + "&f):"));
                if (mod.getPoints().isEmpty()) {
                    sender.sendMessage(SmallCapsUtil.legacy(" &7No hay puntos aún. Usa &e/tsc crear <nombre> &7para marcar uno."));
                    return true;
                }
                for (SpawnPoint pt : mod.getPoints()) {
                    String vis = pt.isVisible() ? "&a●" : "&8○";
                    Component line = SmallCapsUtil.legacy(" " + vis + " &f" + SmallCapsUtil.toSmallCaps(pt.getDisplayName())
                            + " &8(&7" + pt.getId() + "&8) &#" + pt.getHexColor() + "■ #" + pt.getHexColor()
                            + " &8[" + (int) pt.getX() + ", " + (int) pt.getY() + ", " + (int) pt.getZ() + "] ")
                            .append(SmallCapsUtil.legacy("&b[TP]")
                                    .clickEvent(ClickEvent.runCommand("/tsc tp " + pt.getId()))
                                    .hoverEvent(HoverEvent.showText(SmallCapsUtil.legacy("&7Click para teletransportarte a &f" + pt.getDisplayName()))))
                            .append(Component.text(" "))
                            .append(SmallCapsUtil.legacy("&e[Color]")
                                    .clickEvent(ClickEvent.runCommand("/tsc color " + pt.getId() + " random"))
                                    .hoverEvent(HoverEvent.showText(SmallCapsUtil.legacy("&7Generar otro color hexadecimal aleatorio"))))
                            .append(Component.text(" "))
                            .append(SmallCapsUtil.legacy("&c[X]")
                                    .clickEvent(ClickEvent.suggestCommand("/tsc borrar " + pt.getId()))
                                    .hoverEvent(HoverEvent.showText(SmallCapsUtil.legacy("&cClick para borrar este punto"))));
                    sender.sendMessage(line);
                }
            }
            case "crear", "marcar", "add", "nuevo" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores pueden crear puntos en su posición.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc crear <nombre del punto>"));
                    return true;
                }
                String displayName = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                SpawnPoint created = mod.createPoint(displayName, player.getLocation(), null, null);
                if (created == null) {
                    player.sendMessage(SmallCapsUtil.legacy("&c✖ No se pudo crear el punto."));
                    return true;
                }
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.35f);
                player.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Punto creado: &f" + SmallCapsUtil.toSmallCaps(created.getDisplayName())
                        + " &8(ID: &e" + created.getId() + "&8)"));
                player.sendMessage(SmallCapsUtil.legacy(" &7Subrayado: &#" + created.getHexColor() + "&m              "
                        + " &8(&#" + created.getHexColor() + "#" + created.getHexColor() + "&8 | Escala: &f" + created.getScale() + "&8)"));
                if (!mod.isFancyHologramsAvailable()) {
                    player.sendMessage(SmallCapsUtil.legacy(" &c⚠ FancyHolograms no detectado activo; el punto quedó guardado para sincronizar."));
                }
            }
            case "tp", "ir" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc tp <id>"));
                    return true;
                }
                SpawnPoint pt = mod.getPoint(args[1]);
                if (pt == null) {
                    player.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                Location dest = pt.toLocation();
                if (dest == null) {
                    player.sendMessage(SmallCapsUtil.legacy("&c✖ Mundo no cargado: &f" + pt.getWorldName()));
                    return true;
                }
                // Teletransportar justo debajo del holograma para aterrizar en el punto
                dest.subtract(0, Math.min(mod.getHeightOffset(), 2.5), 0);
                player.teleport(dest);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.25f);
                player.sendMessage(SmallCapsUtil.legacy(prefix + "&7Teletransportado a &f" + SmallCapsUtil.toSmallCaps(pt.getDisplayName()) + "&7."));
            }
            case "mover", "pos" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Solo jugadores.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc mover <id>"));
                    return true;
                }
                if (!mod.movePoint(args[1], player.getLocation())) {
                    player.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.4f);
                player.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Punto &e" + args[1] + " &amovido sobre tu posición."));
            }
            case "altura", "y" -> {
                if (args.length < 3) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc altura <id> <+/-bloques>"));
                    return true;
                }
                double delta;
                try {
                    delta = Double.parseDouble(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(SmallCapsUtil.legacy("&cNúmero inválido: &f" + args[2]));
                    return true;
                }
                if (!mod.nudgeHeight(args[1], delta)) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Altura de &e" + args[1] + " &aajustada en &f" + delta + " &abloques."));
            }
            case "renombrar", "rename" -> {
                if (args.length < 3) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc renombrar <id> <nuevo nombre>"));
                    return true;
                }
                String newName = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
                if (!mod.renamePoint(args[1], newName)) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Punto &e" + args[1] + " &arenombrado a &f" + SmallCapsUtil.toSmallCaps(newName)));
            }
            case "color" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc color <id> [random|#RRGGBB]"));
                    return true;
                }
                String raw = args.length >= 3 ? args[2] : "random";
                String applied = mod.recolorPoint(args[1], raw);
                if (applied == null) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado o hex/degradado inválido (usa random, rainbow, #RRGGBB o #HEX1:#HEX2)."));
                    return true;
                }
                if (applied.contains(":") || "RAINBOW".equals(applied)) {
                    sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Degradado de &e" + args[1]
                            + " &aactualizado: " + SmallCapsUtil.applyHexGradient("              ", "&m", applied) + "&r &8(&f" + applied + "&8)"));
                } else {
                    sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Color de &e" + args[1]
                            + " &aactualizado: &#" + applied + "&m              &r &8(&#" + applied + "#" + applied + "&8)"));
                }
            }
            case "alturaall", "yall" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc alturaall <+/-bloques>"));
                    return true;
                }
                double delta;
                try {
                    delta = Double.parseDouble(args[1]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(SmallCapsUtil.legacy("&cNúmero inválido: &f" + args[1]));
                    return true;
                }
                int n = mod.nudgeAllHeight(delta);
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Altura de &e" + n + " &apuntos ajustada en &f" + delta + " &abloques."));
            }
            case "escalaall", "scaleall" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc escalaall <0.5 - 35.0>"));
                    return true;
                }
                float scale;
                try {
                    scale = Float.parseFloat(args[1]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(SmallCapsUtil.legacy("&cEscala inválida: &f" + args[1]));
                    return true;
                }
                int n = mod.rescaleAll(scale);
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Escala de &e" + n + " &apuntos (y default) fijada en &f" + scale));
            }
            case "separacion", "gap", "lineaoffset" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc separacion <-0.50 a 0.0> &8(Actual: &f" + mod.getUnderlineYOffset() + "&8)"));
                    return true;
                }
                float offset;
                try {
                    offset = Float.parseFloat(args[1]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(SmallCapsUtil.legacy("&cValor inválido: &f" + args[1]));
                    return true;
                }
                float applied = mod.setUnderlineYOffset(offset);
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Separación de la línea de color fijada en &f" + applied + " &aen todos los hologramas."));
            }
            case "estilo", "style" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc estilo <fino|grueso|alto|pin> &8(Actual: &f" + mod.getUnderlineStyle() + "&8)"));
                    return true;
                }
                if (!mod.setUnderlineStyle(args[1])) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Estilo inválido. Usa: fino, grueso, alto o pin."));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Estilo de línea cambiado a &e" + mod.getUnderlineStyle() + " &aen todos los hologramas."));
            }
            case "escala", "scale" -> {
                if (args.length < 3) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc escala <id> <0.5 - 10.0>"));
                    return true;
                }
                float scale;
                try {
                    scale = Float.parseFloat(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(SmallCapsUtil.legacy("&cEscala inválida: &f" + args[2]));
                    return true;
                }
                if (!mod.rescalePoint(args[1], scale)) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&a✔ Escala de &e" + args[1] + " &afijada en &f" + scale));
            }
            case "ocultar", "hide" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc ocultar <id>"));
                    return true;
                }
                if (!mod.setVisible(args[1], false)) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&7Holograma de &e" + args[1] + " &7ocultado."));
            }
            case "mostrar", "show" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc mostrar <id>"));
                    return true;
                }
                if (!mod.setVisible(args[1], true)) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&aHolograma de &e" + args[1] + " &amostrado."));
            }
            case "ocultarall", "hideall" -> {
                int n = mod.setAllVisible(false);
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&7Ocultados &e" + n + " &7hologramas de ubicación."));
            }
            case "mostrarall", "showall" -> {
                int n = mod.setAllVisible(true);
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&aMostrados &e" + n + " &ahologramas de ubicación."));
            }
            case "borrar", "eliminar", "delete", "remove" -> {
                if (args.length < 2) {
                    sender.sendMessage(SmallCapsUtil.legacy("&eUso: /tsc borrar <id>"));
                    return true;
                }
                if (!mod.deletePoint(args[1])) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c✖ Punto no encontrado: &f" + args[1]));
                    return true;
                }
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&c✖ Punto &f" + args[1] + " &cy su holograma eliminados."));
            }
            case "borrarall", "clearall" -> {
                if (args.length < 2 || !args[1].equalsIgnoreCase("confirmar")) {
                    sender.sendMessage(SmallCapsUtil.legacy("&c⚠ Para borrar TODOS los puntos y hologramas escribe: &e/tsc borrarall confirmar"));
                    return true;
                }
                int n = mod.deleteAll();
                sender.sendMessage(SmallCapsUtil.legacy(prefix + "&c✖ Eliminados &f" + n + " &cpuntos y sus hologramas."));
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(SmallCapsUtil.legacy("&#FEEB00&lTHUNDERSPAWNCORE &8| &7Gestión de Puntos & Hologramas:"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc crear <nombre> &8- &fCrea punto + FancyHologram (Small Caps + subrayado hex aleatorio)"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc lista &8- &fLista interactiva con botones [TP], [Color] y [X]"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc tp <id> &8- &fTeletransporte rápido al punto"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc mover <id> &8- &fMueve punto y holograma sobre ti"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc altura <id> <+/-n> &8- &fSube o baja el holograma"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc renombrar <id> <nombre> &8- &fCambia el nombre en Small Caps"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc color <id> [random|#HEX] &8- &fCambia el color del subrayado"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc escala <id> <valor> &8/ &eescalaall <valor> &8- &fAjusta tamaño (default 9.0)"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc altura <id> <+/-n> &8/ &ealturaall <+/-n> &8- &fSube o baja hologramas (creación +3)"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc separacion <-0.50..0.0> &8- &fAcerca/aleja la línea de color respecto al texto"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc estilo <fino|grueso|alto|pin> &8- &fCambia el grosor/pin de la línea"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc ocultar|mostrar <id> &8/ &eocultarall|mostrarall &8- &fAlterna visibilidad"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc borrar <id> &8/ &eborrarall confirmar &8- &fElimina punto y holograma"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc importar &8- &fImporta las zonas de ThunderAtlas como hologramas"));
        sender.sendMessage(SmallCapsUtil.legacy(" &e/tsc sync &8/ &ereload &8- &fResincroniza con FancyHolograms"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("thundermc.spawncore.admin")) return out;

        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("crear", "lista", "tp", "mover", "altura", "alturaall", "renombrar", "color",
                    "escala", "escalaall", "separacion", "estilo", "ocultar", "mostrar", "ocultarall", "mostrarall",
                    "borrar", "borrarall", "importar", "sync", "reload")) {
                if (s.startsWith(pref)) out.add(s);
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String pref = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("estilo") || sub.equals("style")) {
                for (String s : List.of("fino", "grueso", "alto", "pin")) {
                    if (s.startsWith(pref)) out.add(s);
                }
            } else if (sub.equals("escalaall") || sub.equals("scaleall")) {
                for (String s : List.of("8.0", "10.0", "12.0", "16.0")) {
                    if (s.startsWith(pref)) out.add(s);
                }
            } else if (sub.equals("separacion") || sub.equals("gap") || sub.equals("lineaoffset")) {
                for (String s : List.of("-0.12", "-0.14", "-0.16", "-0.20")) {
                    if (s.startsWith(pref)) out.add(s);
                }
            } else if (sub.equals("alturaall") || sub.equals("yall")) {
                for (String s : List.of("+5", "+10", "+15", "-5")) {
                    if (s.startsWith(pref)) out.add(s);
                }
            } else if (List.of("tp", "ir", "mover", "pos", "altura", "y", "renombrar", "rename", "color",
                    "escala", "scale", "ocultar", "hide", "mostrar", "show", "borrar", "eliminar", "delete").contains(sub)) {
                for (SpawnPoint pt : plugin.getPointsModule().getPoints()) {
                    if (pt.getId().startsWith(pref)) out.add(pt.getId());
                }
            } else if (sub.equals("borrarall") && "confirmar".startsWith(pref)) {
                out.add("confirmar");
            }
        } else if (args.length == 3) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String pref = args[2].toLowerCase(Locale.ROOT);
            if (sub.equals("color") && "random".startsWith(pref)) {
                out.add("random");
            } else if (sub.equals("escala")) {
                for (String s : List.of("1.5", "2.0", "2.5", "3.5", "5.0")) {
                    if (s.startsWith(pref)) out.add(s);
                }
            } else if (sub.equals("altura")) {
                for (String s : List.of("+1", "+2", "+5", "-1", "-2")) {
                    if (s.startsWith(pref)) out.add(s);
                }
            }
        }
        return out;
    }
}
