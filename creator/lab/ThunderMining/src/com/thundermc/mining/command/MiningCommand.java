package com.thundermc.mining.command;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.config.MiningEventConfig;
import com.thundermc.mining.config.MiningNodeType;
import com.thundermc.mining.delivery.DeliveryGui;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class MiningCommand implements CommandExecutor, TabCompleter {

    private final ThunderMiningPlugin plugin;

    public MiningCommand(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("thundermining.admin")) {
            sender.sendMessage(ItemBuilder.color("&cNo tienes permiso para usar este comando."));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "scan" -> handleScan(sender, args);
            case "clear" -> handleClear(sender);
            case "reload" -> handleReload(sender);
            case "list" -> handleList(sender);
            case "give" -> handleGive(sender, args);
            case "event" -> handleEvent(sender, args);
            case "entregas" -> handleEntregas(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void handleScan(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ItemBuilder.color("&cEste comando solo puede ejecutarse in-game."));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(ItemBuilder.color("&cUso: /tmining scan <tipo_nodo> [material_origen]"));
            return;
        }
        MiningNodeType type = plugin.getConfigManager().getType(args[1]);
        if (type == null) {
            sender.sendMessage(ItemBuilder.color("&cTipo de nodo no encontrado: &f" + args[1]));
            return;
        }

        Material targetSource = type.sourceMaterial();
        if (args.length >= 3) {
            Material custom = Material.matchMaterial(args[2].toUpperCase());
            if (custom == null || !custom.isBlock()) {
                sender.sendMessage(ItemBuilder.color("&cMaterial inválido: &f" + args[2]));
                return;
            }
            targetSource = custom;
        }

        Region region = getWorldEditSelection(player);
        if (region == null) {
            sender.sendMessage(ItemBuilder.color("&cDebes tener una selección válida de WorldEdit primero."));
            return;
        }

        World world = player.getWorld();
        int count = 0;
        for (BlockVector3 vec : region) {
            Block block = world.getBlockAt(vec.x(), vec.y(), vec.z());
            if (block.getType() == targetSource) {
                plugin.getMiningManager().registerNode(block.getLocation(), type);
                count++;
            }
        }

        if (count > 0) {
            plugin.getMiningManager().saveNodesAsync();
        }
        sender.sendMessage(ItemBuilder.color(
                "&#FEEB00&lMINERIA &8» &aRegistrados &e" + count + " &anodos de tipo &f" + type.id()
                        + " &7(" + targetSource.name() + " → " + type.blockMaterial().name() + ")."
        ));
    }

    private void handleClear(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ItemBuilder.color("&cEste comando solo puede ejecutarse in-game."));
            return;
        }
        Region region = getWorldEditSelection(player);
        if (region == null) {
            sender.sendMessage(ItemBuilder.color("&cDebes tener una selección válida de WorldEdit primero."));
            return;
        }

        World world = player.getWorld();
        int removed = 0;
        for (BlockVector3 vec : region) {
            Location loc = new Location(world, vec.x(), vec.y(), vec.z());
            if (plugin.getMiningManager().unregisterNode(loc)) {
                removed++;
            }
        }
        if (removed > 0) {
            plugin.getMiningManager().saveNodesAsync();
        }
        sender.sendMessage(ItemBuilder.color("&#FEEB00&lMINERIA &8» &eEliminados &f" + removed + " &enodos de la selección."));
    }

    private void handleReload(CommandSender sender) {
        plugin.getEventManager().stopActiveEvent(false);
        plugin.getMiningManager().restoreAllCooldowns();
        plugin.getConfigManager().reload();
        plugin.getMiningManager().startTasks();
        plugin.getEventManager().startTasks();
        plugin.getDeliveryManager().clearAll();
        sender.sendMessage(ItemBuilder.color("&#FEEB00&lMINERIA &8» &aConfiguración recargada (&f"
                + plugin.getConfigManager().getTypeIds().size() + " tipos&a, &f"
                + plugin.getMiningManager().getTotalNodes() + " nodos&a, &f"
                + plugin.getConfigManager().getEventIds().size() + " eventos&a)."));
    }

    private void handleEvent(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ItemBuilder.color("&cUso: /tmining event <start <id>|stop|list>"));
            return;
        }
        String action = args[1].toLowerCase();
        switch (action) {
            case "list" -> {
                sender.sendMessage(ItemBuilder.color("&#FEEB00&lEVENTOS &8» &e"
                        + String.join(", ", plugin.getConfigManager().getEventIds())));
                MiningEventConfig act = plugin.getEventManager().getActiveEvent();
                if (act != null) {
                    sender.sendMessage(ItemBuilder.color(" &aActivo: &f" + act.id() + " &7(" + plugin.getEventManager().getRemainingSeconds() + "s)"));
                }
            }
            case "stop" -> {
                if (plugin.getEventManager().getActiveEvent() == null) {
                    sender.sendMessage(ItemBuilder.color("&cNo hay ningún evento activo."));
                    return;
                }
                plugin.getEventManager().stopActiveEvent(true);
                sender.sendMessage(ItemBuilder.color("&#FEEB00&lEVENTOS &8» &eEvento detenido."));
            }
            case "start" -> {
                if (args.length < 3) {
                    sender.sendMessage(ItemBuilder.color("&cUso: /tmining event start <id>"));
                    return;
                }
                MiningEventConfig ev = plugin.getConfigManager().getEvent(args[2]);
                if (ev == null) {
                    sender.sendMessage(ItemBuilder.color("&cEvento no encontrado: &f" + args[2]));
                    return;
                }
                plugin.getEventManager().startEvent(ev);
            }
            default -> sender.sendMessage(ItemBuilder.color("&cUso: /tmining event <start <id>|stop|list>"));
        }
    }

    private void handleEntregas(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ItemBuilder.color("&cEste comando solo puede ejecutarse in-game."));
            return;
        }
        player.openInventory(new DeliveryGui(plugin, player).getInventory());
    }

    private void handleList(CommandSender sender) {
        sender.sendMessage(ItemBuilder.color("&#FEEB00&lMINERIA &8» &fTipos disponibles: &e"
                + String.join(", ", plugin.getConfigManager().getTypeIds())));
        Map<String, Integer> counts = plugin.getMiningManager().getNodeCountsByType();
        if (counts.isEmpty()) {
            sender.sendMessage(ItemBuilder.color("&7No hay nodos registrados aún."));
        } else {
            counts.forEach((k, v) -> sender.sendMessage(ItemBuilder.color(" &8- &f" + k + "&7: &e" + v + " nodos")));
        }
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ItemBuilder.color("&cUso: /tmining give <jugador> <tipo_nodo> [cantidad]"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(ItemBuilder.color("&cJugador no conectado: &f" + args[1]));
            return;
        }
        MiningNodeType type = plugin.getConfigManager().getType(args[2]);
        if (type == null) {
            sender.sendMessage(ItemBuilder.color("&cTipo de nodo no encontrado: &f" + args[2]));
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Integer.parseInt(args[3]));
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack item = type.dropTemplate().clone();
        item.setAmount(amount);
        target.getInventory().addItem(item);
        sender.sendMessage(ItemBuilder.color("&#FEEB00&lMINERIA &8» &aEntregado &e" + amount + "x &f"
                + ItemBuilder.plainName(item) + " &aa &f" + target.getName()));
    }

    private Region getWorldEditSelection(Player player) {
        try {
            com.sk89q.worldedit.entity.Player wePlayer = BukkitAdapter.adapt(player);
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(wePlayer);
            return session.getSelection(wePlayer.getWorld());
        } catch (IncompleteRegionException | NullPointerException e) {
            return null;
        }
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(ItemBuilder.color("&#FEEB00&lThunderMining &8» &7Comandos:"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining scan <tipo> [bloque_origen] &8- &7Escanea selección WorldEdit"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining clear &8- &7Elimina nodos en selección WorldEdit"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining list &8- &7Lista tipos y nodos activos"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining give <jugador> <tipo> [cant] &8- &7Entrega el drop custom"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining event <start|stop|list> &8- &7Controla eventos de mina"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining entregas &8- &7Abre el menú de entregas navideñas"));
        sender.sendMessage(ItemBuilder.color(" &e/tmining reload &8- &7Recarga config.yml"));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("thundermining.admin")) return Collections.emptyList();
        if (args.length == 1) {
            return filterPrefix(List.of("scan", "clear", "list", "give", "event", "entregas", "reload"), args[0]);
        }
        String sub = args[0].toLowerCase();
        if (args.length == 2) {
            if (sub.equals("scan")) {
                return filterPrefix(plugin.getConfigManager().getTypeIds(), args[1]);
            }
            if (sub.equals("event")) {
                return filterPrefix(List.of("start", "stop", "list"), args[1]);
            }
            if (sub.equals("give")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                return filterPrefix(names, args[1]);
            }
        }
        if (args.length == 3) {
            if (sub.equals("event") && args[1].equalsIgnoreCase("start")) {
                return filterPrefix(plugin.getConfigManager().getEventIds(), args[2]);
            }
            if (sub.equals("give")) {
                return filterPrefix(plugin.getConfigManager().getTypeIds(), args[2]);
            }
            if (sub.equals("scan")) {
                return filterPrefix(List.of("EMERALD_BLOCK", "DIAMOND_BLOCK", "GOLD_BLOCK", "IRON_BLOCK", "LAPIS_BLOCK"), args[2]);
            }
        }
        return Collections.emptyList();
    }

    private List<String> filterPrefix(Collection<String> options, String prefix) {
        String low = prefix.toLowerCase();
        List<String> res = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase().startsWith(low)) res.add(opt);
        }
        return res;
    }
}
