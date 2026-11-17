package com.thunderstudios.halloweencore.command;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class HalloweenCommand implements CommandExecutor, TabCompleter {

    private final ThunderHalloweenCorePlugin plugin;

    public HalloweenCommand(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ColorUtil.color(prefix + "&cUso en consola: /halloween <giveitem|spawnboss|addpoints|reload>"));
                return true;
            }
            plugin.getGuiManager().openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "menu" -> {
                if (sender instanceof Player p) {
                    plugin.getGuiManager().openMainMenu(p);
                }
                return true;
            }
            case "tienda", "shop" -> {
                if (sender instanceof Player p) {
                    plugin.getGuiManager().openShopMenu(p);
                }
                return true;
            }
            case "npcclick" -> {
                if (sender instanceof Player p) {
                    plugin.getCinematicManager().handleValeriaInteract(p);
                } else if (args.length >= 2) {
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target != null) {
                        plugin.getCinematicManager().handleValeriaInteract(target);
                    }
                }
                return true;
            }
            case "tops", "top" -> {
                if (sender instanceof Player p) {
                    plugin.getGuiManager().openTopsMenu(p);
                }
                return true;
            }
            case "rescate", "rescue", "comunidad" -> {
                if (sender instanceof Player p) {
                    plugin.getGuiManager().openRescueMenu(p);
                }
                return true;
            }
            case "cinematic", "cinematica" -> {
                if (sender instanceof Player p) {
                    plugin.getCinematicManager().startCinematic(p, true);
                }
                return true;
            }
        }

        // Subcomandos administrativos
        if (!sender.hasPermission("thunderhalloween.admin")) {
            sender.sendMessage(ColorUtil.color(prefix + "&cNo tienes permiso para ejecutar este subcomando."));
            return true;
        }

        switch (sub) {
            case "reload" -> {
                plugin.reloadCore();
                sender.sendMessage(ColorUtil.color(prefix + "&aConfiguración y caché de ItemEdit recargadas correctamente."));
            }
            case "nightmarket", "reroll" -> {
                plugin.getNightMarketManager().rerollNow();
                sender.sendMessage(ColorUtil.color(prefix + "&aNight Market de Halloween rotado manualmente (nuevos 5 ítems para las próximas 12h)."));
            }
            case "reset", "resetintro", "resetanimacion", "resetcinematica" -> {
                Player target = (args.length >= 2) ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cEspecifica un jugador válido."));
                    return true;
                }
                if (plugin.getCinematicManager().isInCinematic(target.getUniqueId())) {
                    plugin.getCinematicManager().stopCinematic(target, false);
                }
                HalloweenDatabase.PlayerStats st = plugin.getDatabase().getOrCreateStats(target.getUniqueId(), target.getName());
                st.valeriaIntroSeen = false;
                plugin.getDatabase().savePlayerAsync(st);
                target.playSound(target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
                sender.sendMessage(ColorUtil.color(prefix + "&aAnimación y diálogo inicial de &6Valeria &areseteados para &f" + target.getName() + "&a. Haz clic en Valeria para verla desde cero."));
            }
            case "resettruco", "resettrick" -> {
                Player target = (args.length >= 2) ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cEspecifica un jugador válido."));
                    return true;
                }
                HalloweenDatabase.PlayerStats st = plugin.getDatabase().getOrCreateStats(target.getUniqueId(), target.getName());
                st.lastTrickOrTreatMillis = 0L;
                plugin.getDatabase().savePlayerAsync(st);
                sender.sendMessage(ColorUtil.color(prefix + "&aCooldown diario de &6Truco o Trato &areseteado para &f" + target.getName() + "&a."));
            }
            case "setpoint", "setcam", "setloc", "punto" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    sendSetpointHelp(p, prefix);
                    return true;
                }
                String pointType = args[1].toLowerCase(Locale.ROOT);
                if (pointType.equals("list") || pointType.equals("lista")) {
                    sendPointsList(p, prefix);
                    return true;
                }
                String mode = (args.length >= 3) ? args[2] : "auto";
                String res = plugin.getCinematicManager().savePointFromPlayer(pointType, mode, p.getLocation());
                if (res == null) {
                    sendSetpointHelp(p, prefix);
                } else {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            // Atajos rápidos directos para cada punto
            case "setnpc", "setvaleria" -> {
                if (sender instanceof Player p) {
                    String res = plugin.getCinematicManager().savePointFromPlayer("npc", "fijo", p.getLocation());
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            case "setzonas", "setmobs", "setcofres" -> {
                if (sender instanceof Player p) {
                    String mode = (args.length >= 2) ? args[1] : "auto";
                    String res = plugin.getCinematicManager().savePointFromPlayer("zonas", mode, p.getLocation());
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            case "setboss", "setjefe" -> {
                if (sender instanceof Player p) {
                    String mode = (args.length >= 2) ? args[1] : "auto";
                    String res = plugin.getCinematicManager().savePointFromPlayer("boss", mode, p.getLocation());
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            case "setcaja", "setcrate", "setllave" -> {
                if (sender instanceof Player p) {
                    String mode = (args.length >= 2) ? args[1] : "auto";
                    String res = plugin.getCinematicManager().savePointFromPlayer("caja", mode, p.getLocation());
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            case "setretorno", "setreturn" -> {
                if (sender instanceof Player p) {
                    plugin.getConfig().set("valeria.cinematic.use-custom-return-location", true);
                    String res = plugin.getCinematicManager().savePointFromPlayer("retorno", "fijo", p.getLocation());
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            case "setbossspawn" -> {
                if (sender instanceof Player p) {
                    String res = plugin.getCinematicManager().savePointFromPlayer("bossspawn", "fijo", p.getLocation());
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                    p.sendMessage(ColorUtil.color(prefix + "&a" + res));
                }
            }
            case "spawnboss" -> {
                plugin.getGameplayManager().spawnHourlyBossNow();
                sender.sendMessage(ColorUtil.color(prefix + "&a¡Jefe de Halloween invocado manualmente y contador horario reiniciado!"));
            }
            case "finishboss" -> {
                Player killer = (sender instanceof Player p) ? p : null;
                plugin.getGameplayManager().handleBossVictory(killer);
                sender.sendMessage(ColorUtil.color(prefix + "&aVictoria de Jefe procesada y recompensas de Top Daño entregadas."));
            }
            case "giveitem", "give" -> {
                if (args.length < 2) {
                    sender.sendMessage(ColorUtil.color(prefix + "&eUso: /halloween giveitem <jugador> <fragmentoboss|esenciadeboss> [cantidad]"));
                    return true;
                }
                // Soporta tanto /halloween give <fragmento|esencia> [jugador] [cant] como /halloween giveitem <jugador> <id> <cant>
                Player target = Bukkit.getPlayerExact(args[1]);
                String itemId;
                int amount = 1;
                if (target != null && args.length >= 3) {
                    itemId = resolveItemAlias(args[2]);
                    if (args.length >= 4) {
                        try { amount = Integer.parseInt(args[3]); } catch (NumberFormatException ignored) {}
                    }
                } else {
                    itemId = resolveItemAlias(args[1]);
                    target = (args.length >= 3 && Bukkit.getPlayerExact(args[2]) != null)
                            ? Bukkit.getPlayerExact(args[2])
                            : (sender instanceof Player p ? p : null);
                    if (args.length >= 4) {
                        try { amount = Integer.parseInt(args[3]); } catch (NumberFormatException ignored) {}
                    } else if (args.length == 3 && Bukkit.getPlayerExact(args[2]) == null) {
                        try { amount = Integer.parseInt(args[2]); } catch (NumberFormatException ignored) {}
                    }
                }
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cJugador no encontrado."));
                    return true;
                }
                plugin.getBridge().giveServerItem(target, itemId, amount);
                sender.sendMessage(ColorUtil.color(prefix + "&aEntregado &e" + amount + "x " + itemId + " &aa &f" + target.getName() + "&a."));
            }
            case "addpoints" -> {
                if (args.length < 3) {
                    sender.sendMessage(ColorUtil.color(prefix + "&eUso: /halloween addpoints <jugador> <puntos>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(ColorUtil.color(prefix + "&cJugador no conectado: " + args[1]));
                    return true;
                }
                long pts = Long.parseLong(args[2]);
                HalloweenDatabase.PlayerStats st = plugin.getDatabase().getOrCreateStats(target.getUniqueId(), target.getName());
                st.points += pts;
                plugin.getDatabase().savePlayerAsync(st);
                sender.sendMessage(ColorUtil.color(prefix + "&aAñadidos &e" + pts + " Puntos &aa &f" + target.getName() + "&a."));
            }
            case "addprogress" -> {
                if (args.length < 3) {
                    sender.sendMessage(ColorUtil.color(prefix + "&eUso: /halloween addprogress <mobs|boss|money|souls> <cantidad>"));
                    return true;
                }
                String type = args[1].toLowerCase(Locale.ROOT);
                long val = Long.parseLong(args[2]);
                switch (type) {
                    case "mobs" -> plugin.getDatabase().addGlobalMobsKilled(val);
                    case "boss", "bosses" -> plugin.getDatabase().addGlobalBossKills(val);
                    case "money", "dinero" -> plugin.getDatabase().addGlobalMoneyDonated(val);
                    case "souls", "almas" -> plugin.getDatabase().addGlobalSoulsDonated(val);
                    default -> {
                        sender.sendMessage(ColorUtil.color(prefix + "&cTipo inválido. Usa: mobs, boss, money o souls."));
                        return true;
                    }
                }
                plugin.getGameplayManager().recalculateCommunityTiers();
                sender.sendMessage(ColorUtil.color(prefix + "&aAñadido progreso comunitario (&e+" + val + " " + type + "&a)."));
            }
            case "chest" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    p.sendMessage(ColorUtil.color(prefix + "&eUso: /halloween chest <add <id> | remove | list>"));
                    return true;
                }
                String action = args[1].toLowerCase(Locale.ROOT);
                if (action.equals("list")) {
                    p.sendMessage(ColorUtil.color(prefix + "&6Cofres de Halloween registrados (&e" + plugin.getDatabase().getAllChests().size() + "&6):"));
                    for (HalloweenDatabase.ChestNode c : plugin.getDatabase().getAllChests()) {
                        p.sendMessage(ColorUtil.color(" &8▪ &e" + c.id + " &7en &f" + c.world + " (" + c.x + ", " + c.y + ", " + c.z + ")"));
                    }
                    return true;
                }
                Block targetBlock = p.getTargetBlockExact(6);
                if (targetBlock == null || targetBlock.getType().isAir()) {
                    p.sendMessage(ColorUtil.color(prefix + "&cDebes mirar un bloque o cofre a menos de 6 bloques."));
                    return true;
                }
                if (action.equals("add")) {
                    String id = (args.length >= 3) ? args[2] : "cofre_" + (plugin.getDatabase().getAllChests().size() + 1);
                    plugin.getDatabase().addChest(id, targetBlock.getWorld().getName(), targetBlock.getX(), targetBlock.getY(), targetBlock.getZ());
                    p.sendMessage(ColorUtil.color(prefix + "&aCofre de Halloween &e" + id + " &aregistrado en &f(" + targetBlock.getX() + ", " + targetBlock.getY() + ", " + targetBlock.getZ() + ")&a."));
                } else if (action.equals("remove")) {
                    boolean ok = plugin.getDatabase().removeChestAt(targetBlock.getWorld().getName(), targetBlock.getX(), targetBlock.getY(), targetBlock.getZ());
                    p.sendMessage(ColorUtil.color(prefix + (ok ? "&aCofre de Halloween eliminado." : "&cEse bloque no es un Cofre de Halloween.")));
                }
            }
            case "zone" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    p.sendMessage(ColorUtil.color(prefix + "&eUso: /halloween zone <add <id> <mythicmob> [radio] [max] [seg] | remove <id> | list>"));
                    return true;
                }
                String action = args[1].toLowerCase(Locale.ROOT);
                if (action.equals("list")) {
                    p.sendMessage(ColorUtil.color(prefix + "&6Zonas de Mobs registradas (&e" + plugin.getDatabase().getAllZones().size() + "&6):"));
                    for (HalloweenDatabase.MobZone z : plugin.getDatabase().getAllZones()) {
                        p.sendMessage(ColorUtil.color(" &8▪ &e" + z.id + " &7(" + z.mythicMobId + ") en &f" + z.world + " " + (int) z.x + "," + (int) z.y + "," + (int) z.z + " &7r=" + z.radius + " max=" + z.maxMobs));
                    }
                    return true;
                }
                if (action.equals("add")) {
                    if (args.length < 4) {
                        p.sendMessage(ColorUtil.color(prefix + "&eUso: /halloween zone add <id> <mythicmob_id> [radio=8] [max_mobs=5] [intervalo_seg=25]"));
                        return true;
                    }
                    String id = args[2];
                    String mmId = args[3];
                    double radius = args.length >= 5 ? Double.parseDouble(args[4]) : 8.0;
                    int maxMobs = args.length >= 6 ? Integer.parseInt(args[5]) : 5;
                    int interval = args.length >= 7 ? Integer.parseInt(args[6]) : 25;
                    Location l = p.getLocation();
                    HalloweenDatabase.MobZone zone = new HalloweenDatabase.MobZone(
                            id, l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), radius, mmId, maxMobs, interval
                    );
                    plugin.getDatabase().addZone(zone);
                    p.sendMessage(ColorUtil.color(prefix + "&aZona de Mobs &e" + id + " &a(&f" + mmId + "&a) creada en tu posición."));
                } else if (action.equals("remove") && args.length >= 3) {
                    boolean ok = plugin.getDatabase().removeZone(args[2]);
                    p.sendMessage(ColorUtil.color(prefix + (ok ? "&aZona eliminada." : "&cZona no encontrada.")));
                }
            }
            default -> sendSetpointHelp(sender, prefix);
        }
        return true;
    }

    private String resolveItemAlias(String input) {
        String low = input.toLowerCase(Locale.ROOT);
        if (low.equals("fragmento") || low.equals("frag")) {
            return plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
        }
        if (low.equals("esencia") || low.equals("ess")) {
            return plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        }
        return input;
    }

    private void sendSetpointHelp(CommandSender sender, String prefix) {
        sender.sendMessage(ColorUtil.color("&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"));
        sender.sendMessage(ColorUtil.color(" &#FF6A00🎃 &6&lCOMANDOS DE CINEMÁTICA Y PUNTOS (/halloween)"));
        sender.sendMessage(ColorUtil.color(" &e/halloween reset &8- &7Resetea tu animación inicial de Valeria"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setnpc &8- &7Fija la cámara mirando a &6Valeria &7(Diálogo inicial)"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setzonas [auto|fijo|start|end] &8- &7Fija plano de &6Zonas/Cofres"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setboss [auto|fijo|start|end] &8- &7Fija plano de &6Jack Calabaza (Boss)"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setcaja [auto|fijo|start|end] &8- &7Fija plano de la &6Caja Halloween"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setretorno &8- &7Fija dónde reaparece el jugador tras la cinemática"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setbossspawn &8- &7Fija dónde spawnea el Jefe cada hora"));
        sender.sendMessage(ColorUtil.color(" &e/halloween setpoint list &8- &7Muestra todos los puntos configurados"));
        sender.sendMessage(ColorUtil.color("&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"));
    }

    private void sendPointsList(Player p, String prefix) {
        p.sendMessage(ColorUtil.color("&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"));
        p.sendMessage(ColorUtil.color(" &#FF6A00🎃 &6&lPUNTOS DE CINEMÁTICA CONFIGURADOS:"));
        ConfigurationSection npc = plugin.getConfig().getConfigurationSection("valeria.cinematic.npc-view");
        if (npc != null) {
            p.sendMessage(ColorUtil.color(" &8▪ &6Vista a Valeria (NPC): &f" + npc.getString("world", "Builds")
                    + " (" + npc.getDouble("x") + ", " + npc.getDouble("y") + ", " + npc.getDouble("z")
                    + " | yaw=" + npc.getDouble("yaw") + ", pitch=" + npc.getDouble("pitch") + ")"));
        }
        ConfigurationSection shots = plugin.getConfig().getConfigurationSection("valeria.cinematic.shots");
        if (shots != null) {
            for (String k : shots.getKeys(false)) {
                ConfigurationSection s = shots.getConfigurationSection(k);
                if (s == null) continue;
                p.sendMessage(ColorUtil.color(" &8▪ &ePlano [" + k.toUpperCase() + "]: &f" + s.getString("world", "Builds")
                        + " Start(" + s.getDouble("start.x") + ", " + s.getDouble("start.y") + ", " + s.getDouble("start.z") + ")"
                        + " -> End(" + s.getDouble("end.x") + ", " + s.getDouble("end.y") + ", " + s.getDouble("end.z") + ")"));
            }
        }
        p.sendMessage(ColorUtil.color("&8&m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> base = new ArrayList<>(Arrays.asList("menu", "tienda", "tops", "rescate", "cinematic"));
            if (sender.hasPermission("thunderhalloween.admin")) {
                base.addAll(Arrays.asList(
                        "reset", "resetintro", "resettruco", "setpoint", "setnpc", "setzonas", "setboss", "setcaja",
                        "setretorno", "setbossspawn", "spawnboss", "finishboss", "chest", "zone",
                        "give", "giveitem", "addpoints", "addprogress", "reload"
                ));
            }
            return filter(base, args[0]);
        }
        if (args.length == 2 && sender.hasPermission("thunderhalloween.admin")) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "setpoint", "setcam", "setloc", "punto" -> {
                    return filter(Arrays.asList("npc", "zonas", "boss", "caja", "retorno", "bossspawn", "list"), args[1]);
                }
                case "setzonas", "setboss", "setcaja" -> {
                    return filter(Arrays.asList("auto", "fijo", "start", "end"), args[1]);
                }
                case "chest" -> {
                    return filter(Arrays.asList("add", "remove", "list"), args[1]);
                }
                case "zone" -> {
                    return filter(Arrays.asList("add", "remove", "list"), args[1]);
                }
                case "addprogress" -> {
                    return filter(Arrays.asList("mobs", "boss", "money", "souls"), args[1]);
                }
                case "give" -> {
                    return filter(Arrays.asList("fragmento", "esencia", "fragmentoboss", "esenciadeboss"), args[1]);
                }
            }
        }
        if (args.length == 3 && sender.hasPermission("thunderhalloween.admin")) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("setpoint") || sub.equals("setcam") || sub.equals("setloc") || sub.equals("punto")) {
                return filter(Arrays.asList("auto", "fijo", "start", "end"), args[2]);
            }
        }
        return List.of();
    }

    private List<String> filter(List<String> list, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : list) {
            if (s.toLowerCase(Locale.ROOT).startsWith(p)) {
                out.add(s);
            }
        }
        return out;
    }
}
