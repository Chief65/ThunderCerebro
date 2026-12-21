package com.thundermc.drops.command;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.manager.DropManager;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropTier;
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

    private static final List<String> TIER_SUGGESTIONS = List.of("super", "rara", "epica", "mitica", "divina", "jefes");

    private final ThunderDropsPlugin plugin;

    public DropsCommand(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("lootbox") || name.equals("drops")) {
            return handlePlayer(sender, args);
        }
        return handleAdmin(sender, args);
    }

    private boolean handlePlayer(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden abrir Lootboxes.");
            return true;
        }
        if (args.length == 0) {
            plugin.getDropsGui().openVault(player, 1);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "abrir", "open" -> {
                if (args.length >= 2) {
                    DropTier tier = DropTier.fromId(args[1]);
                    if (tier != null) {
                        plugin.getCeremonyManager().startFromVault(player, tier);
                        return true;
                    }
                }
                plugin.getCeremonyManager().startAnyFromVault(player);
            }
            case "odds", "premios", "probabilidades" -> plugin.getDropsGui().openOdds(player, DropRarity.SUPER, 1);
            case "2", "p2", "jefes" -> plugin.getDropsGui().openVault(player, 2);
            default -> plugin.getDropsGui().openVault(player, 1);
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
            sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&eUso: /lbadmin <give|giveall|open|item|stats|reload>"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                dm.loadConfig();
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aLootbox recargado correctamente."));
            }
            case "give" -> {
                // Todas las calidades y Jefes son acumulables en la Bóveda:
                // /lbadmin give <jugador> <cantidad> -> Super
                // /lbadmin give <jugador> <super|rara|epica|mitica|divina|jefes> [cantidad]
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /lbadmin give <jugador> <super|rara|epica|mitica|divina|jefes|cantidad> [cantidad]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }

                DropTier tier = args.length >= 3 ? DropTier.fromId(args[2]) : DropTier.SUPER;
                int amt = 1;
                if (args.length >= 3 && tier == null) {
                    try {
                        amt = Integer.parseInt(args[2]);
                        tier = DropTier.SUPER;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cValor inválido: " + args[2] + ". Usa cantidad o super|rara|epica|mitica|divina|jefes."));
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

                dm.giveDrops(target, tier, amt, true);
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aEntregadas &f+" + amt + " "
                        + tier.getColor() + tier.getDisplayName() + " &aa la Bóveda de &e" + target.getName()));
            }
            case "giveall" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /lbadmin giveall <super|rara|epica|mitica|divina|jefes|cantidad> [cantidad]"));
                    return true;
                }
                DropTier tier = DropTier.fromId(args[1]);
                int amt = 1;
                if (tier == null) {
                    try {
                        amt = Integer.parseInt(args[1]);
                        tier = DropTier.SUPER;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cValor inválido: " + args[1]));
                        return true;
                    }
                } else if (args.length >= 3) {
                    try {
                        amt = Integer.parseInt(args[2]);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cCantidad inválida: " + args[2]));
                        return true;
                    }
                }
                if (amt <= 0 || amt > 100) {
                    sender.sendMessage(TextUtil.legacy("&cCantidad permitida: 1 a 100."));
                    return true;
                }
                int count = 0;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    dm.giveDrops(p, tier, amt, true);
                    count++;
                }
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aLootbox Party enviada a &e" + count
                        + " jugadores &8(" + tier.getColor() + tier.getDisplayName() + " x" + amt + "&8)"));
            }
            case "open" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /lbadmin open <jugador> [super|rara|epica|mitica|divina|jefes]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }
                DropTier tier = args.length >= 3 ? DropTier.fromId(args[2]) : DropTier.SUPER;
                if (tier == null) {
                    sender.sendMessage(TextUtil.legacy("&cTipo inválido. Usa: super, rara, epica, mitica, divina o jefes."));
                    return true;
                }
                plugin.getCeremonyManager().startImmediate(target, tier);
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aApertura inmediata " + tier.getColor()
                        + tier.getDisplayName() + " &ainiciada para &e" + target.getName()));
            }
            case "item" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /lbadmin item <jugador> [super|rara|epica|mitica|divina|jefes] [cantidad]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }
                DropTier tier = args.length >= 3 ? DropTier.fromId(args[2]) : DropTier.SUPER;
                int amt = 1;
                if (args.length >= 3 && tier == null) {
                    try {
                        amt = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
                        tier = DropTier.SUPER;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.legacy("&cTipo o cantidad inválida: " + args[2]));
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
                ItemStack chest = dm.createPhysicalDropItem(tier, amt);
                Map<Integer, ItemStack> overflow = target.getInventory().addItem(chest);
                for (ItemStack extra : overflow.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), extra);
                }
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&aEntregada " + tier.getColor()
                        + tier.getDisplayName() + " &afísica x" + amt + " a &e" + target.getName()));
            }
            case "stats" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.legacy("&cUso: /lbadmin stats <jugador>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(TextUtil.legacy("&cJugador no encontrado en línea."));
                    return true;
                }
                PlayerDropData d = dm.getPlayerData(target.getUniqueId());
                sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&e" + target.getName()
                        + " &8| &7Bóveda: &#3CDB10S:" + d.getSuperCount()
                        + " &#1DC8FFR:" + d.getRaraCount()
                        + " &#732AE2E:" + d.getEpicCount()
                        + " &#D02626M:" + d.getMiticaCount()
                        + " &#EFFF00D:" + d.getDivineCount()
                        + " &#FF6A1AJ:" + d.getJefesCount()
                        + " &8| &7Abiertas: &f" + d.getTotalOpened()
                        + " &8| &7Pity: &d" + d.getPityEpic() + "/" + dm.getEpicPityThreshold()
                        + " &c" + d.getPityMythic() + "/" + dm.getMythicPityThreshold()));
            }
            default -> sender.sendMessage(TextUtil.legacy(dm.getPrefix() + "&eUso: /lbadmin <give|giveall|open|item|stats|reload>"));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (name.equals("lootbox") || name.equals("drops")) {
            if (args.length == 1) {
                for (String s : List.of("abrir", "odds", "jefes")) {
                    if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
                }
            } else if (args.length == 2 && (args[0].equalsIgnoreCase("abrir") || args[0].equalsIgnoreCase("open"))) {
                for (String s : TIER_SUGGESTIONS) {
                    if (s.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(s);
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
            for (String s : TIER_SUGGESTIONS) {
                if (s.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) out.add(s);
            }
        }
        return out;
    }
}
