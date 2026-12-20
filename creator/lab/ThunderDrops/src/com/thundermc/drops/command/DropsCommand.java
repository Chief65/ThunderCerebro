package com.thundermc.drops.command;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.manager.DropManager;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.PlayerDropData;
import com.thundermc.drops.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DropsCommand implements CommandExecutor, TabCompleter {

    private final ThunderDropsPlugin plugin;

    public DropsCommand(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("drops")) {
            return handlePlayer(sender, args);
        }
        return handleAdmin(sender, args);
    }

    private boolean handlePlayer(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden abrir ThunderDrops.");
            return true;
        }
        if (args.length == 0) {
            plugin.getDropsGui().openVault(player);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "abrir", "open" -> plugin.getCeremonyManager().startFromVault(player);
            case "odds", "premios", "probabilidades" -> plugin.getDropsGui().openOdds(player, DropRarity.SUPER);
            case "modo", "mode" -> {
                PlayerDropData data = plugin.getDropManager().getPlayerData(player.getUniqueId());
                boolean next = !data.isFastGuiMode();
                data.setFastGuiMode(next);
                player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix()
                        + "&7Modo de apertura cambiado a: " + (next ? "&eRápido (GUI)" : "&aCeremonia 3D Interactiva")));
            }
            default -> plugin.getDropsGui().openVault(player);
        }
        return true;
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("thunderdrops.admin")) {
            sender.sendMessage(TextUtil.legacy("&cNo tienes permiso."));
            return true;
        }
        DropManager dm = plugin.getDropManager();
        if (args.length == 0) {
            sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&eUso: /td <give|giveall|open|item|stats|reload>"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                dm.loadConfig();
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aThunderDrops recargado correctamente."));
            }
            case "give" -> {
                // Formas válidas:
                // /td give <jugador> <cantidad>                   -> guarda ThunderDrops estándar en Bóveda
                // /td give <jugador> <super|rara|epica|mitica|divina> [cantidad]
                //   -> si es super: guarda en Bóveda; si es rara/epica/mitica/divina: apertura inmediata (no guardable!)
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /td give <jugador> <cantidad|rareza> [cantidad]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }

                DropRarity rar = args.length >= 3 ? parseRarityAlias(args[2]) : DropRarity.SUPER;
                int amt = 1;
                if (args.length >= 3 && rar == null) {
                    // args[2] es cantidad numérica directa para ThunderDrop estándar
                    try {
                        amt = Integer.parseInt(args[2]);
                        rar = DropRarity.SUPER;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cValor inválido: " + args[2] + ". Usa cantidad o super|rara|epica|mitica|divina."));
                        return true;
                    }
                } else if (args.length >= 4) {
                    try {
                        amt = Integer.parseInt(args[3]);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cCantidad inválida: " + args[3]));
                        return true;
                    }
                }

                if (amt <= 0 || amt > 500) {
                    sender.sendMessage(TextUtil.legacy("&cLa cantidad debe estar entre 1 y 500."));
                    return true;
                }

                if (rar == DropRarity.SUPER) {
                    dm.giveStandardDrops(target, amt, true);
                    sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aEntregados &f+" + amt + " ThunderDrop(s) &aa la Bóveda de &e" + target.getName()));
                } else {
                    int cap = Math.min(amt, 10);
                    for (int i = 0; i < cap; i++) {
                        plugin.getCeremonyManager().startImmediate(target, rar);
                    }
                    sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aIniciada apertura inmediata de &f" + cap + "x " + rar.getLegacyColor() + "ThunderDrop " + rar.getDisplayName() + " &apara &e" + target.getName()));
                }
            }
            case "giveall" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /td giveall <cantidad|rara|epica|mitica|divina>"));
                    return true;
                }
                DropRarity rar = parseRarityAlias(args[1]);
                int amt = 1;
                if (rar == null) {
                    try {
                        amt = Integer.parseInt(args[1]);
                        rar = DropRarity.SUPER;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cValor inválido: " + args[1]));
                        return true;
                    }
                }
                if (amt <= 0 || amt > 100) {
                    sender.sendMessage(TextUtil.legacy("&cCantidad permitida: 1 a 100."));
                    return true;
                }
                int count = 0;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (rar == DropRarity.SUPER) {
                        dm.giveStandardDrops(p, amt, true);
                    } else {
                        plugin.getCeremonyManager().startImmediate(p, rar);
                    }
                    count++;
                }
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aDrop Party enviada a &e" + count + " jugadores &8(" + rar.getLegacyColor() + rar.getDisplayName() + " x" + amt + "&8)"));
            }
            case "open" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /td open <jugador> [super|rara|epica|mitica|divina]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }
                DropRarity rar = args.length >= 3 ? parseRarityAlias(args[2]) : DropRarity.SUPER;
                if (rar == null) {
                    sender.sendMessage(TextUtil.legacy("&cRareza inválida. Usa: super, rara, epica, mitica o divina."));
                    return true;
                }
                plugin.getCeremonyManager().startImmediate(target, rar);
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aApertura inmediata " + rar.getLegacyColor() + rar.getDisplayName() + " &ainiciada para &e" + target.getName()));
            }
            case "item" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /td item <jugador> [super|rara|epica|mitica|divina] [cantidad]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }
                DropRarity rar = args.length >= 3 ? parseRarityAlias(args[2]) : DropRarity.SUPER;
                int amt = 1;
                if (args.length >= 3 && rar == null) {
                    try {
                        amt = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
                        rar = DropRarity.SUPER;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cRareza o cantidad inválida: " + args[2]));
                        return true;
                    }
                } else if (args.length >= 4) {
                    try {
                        amt = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cCantidad inválida: " + args[3]));
                        return true;
                    }
                }
                ItemStack orb = dm.createPhysicalDropItem(rar, amt);
                Map<Integer, ItemStack> overflow = target.getInventory().addItem(orb);
                for (ItemStack extra : overflow.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), extra);
                }
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aEntregado orbe físico " + rar.getLegacyColor() + rar.getDisplayName() + " x" + amt + " &aa &e" + target.getName()));
            }
            case "stats" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /td stats <jugador>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }
                PlayerDropData d = dm.getPlayerData(target.getUniqueId());
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&e" + target.getName()
                        + " &8| &7Bóveda: &#3CDB10" + d.getStandardCount()
                        + " &8| &7Abiertos: &f" + d.getTotalOpened()
                        + " &8| &7Pity: &d" + d.getPityEpic() + "/" + dm.getEpicPityThreshold()
                        + " &c" + d.getPityMythic() + "/" + dm.getMythicPityThreshold()));
            }
            default -> sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&eUso: /td <give|giveall|open|item|stats|reload>"));
        }
        return true;
    }

    private DropRarity parseRarityAlias(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "super", "standard", "estandar", "normal" -> DropRarity.SUPER;
            case "rara", "raro", "rare" -> DropRarity.RARA;
            case "epica", "epico", "epic" -> DropRarity.EPICA;
            case "mitica", "mitico", "mythic" -> DropRarity.MITICA;
            case "divina", "divino", "divine" -> DropRarity.DIVINA;
            default -> null;
        };
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (name.equals("drops")) {
            if (args.length == 1) {
                for (String s : List.of("abrir", "odds", "modo")) {
                    if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
                }
            }
            return out;
        }
        if (!sender.hasPermission("thunderdrops.admin")) return out;
        if (args.length == 1) {
            for (String s : List.of("give", "giveall", "open", "item", "stats", "reload")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
            return out;
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("giveall") && !args[0].equalsIgnoreCase("reload")) {
            return null;
        }
        if ((args.length == 2 && args[0].equalsIgnoreCase("giveall"))
                || (args.length == 3 && List.of("give", "open", "item").contains(args[0].toLowerCase(Locale.ROOT)))) {
            for (String s : List.of("super", "rara", "epica", "mitica", "divina")) {
                if (s.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) out.add(s);
            }
        }
        return out;
    }
}
