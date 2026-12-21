package com.thundermc.itemdrop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ItemDropCommand implements CommandExecutor, TabCompleter {

    private static final DateTimeFormatter BATCH_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneId.systemDefault());
    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "list", "get", "undo", "delete", "clear", "reload", "help"
    );

    private final ThunderItemDrop plugin;
    private final ItemDatabaseManager databaseManager;

    public ItemDropCommand(ThunderItemDrop plugin, ItemDatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {
        if (!sender.hasPermission("thunderitemdrop.admin")) {
            sender.sendMessage(Component.text("No tienes permiso para usar este comando.", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Solo jugadores pueden abrir el cofre de subida.", NamedTextColor.RED));
                return true;
            }
            openDropChest(player, "lote_" + BATCH_FMT.format(Instant.now()), false);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> sendHelp(sender);
            case "reload" -> {
                plugin.reloadConfig();
                databaseManager.load();
                sender.sendMessage(Component.text("[ThunderItemDrop] Recargado. Items en DB: "
                        + databaseManager.getItemCount(), NamedTextColor.GREEN));
            }
            case "list" -> handleList(sender, args.length > 1 ? args[1] : null);
            case "get" -> handleGet(sender, args);
            case "undo" -> handleUndo(sender);
            case "delete" -> handleDelete(sender, args);
            case "clear" -> handleClear(sender, args);
            default -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Solo jugadores pueden abrir el cofre de subida.", NamedTextColor.RED));
                    return true;
                }
                String cleanBatch = ItemDatabaseManager.sanitizeId(args[0]);
                if (cleanBatch.isEmpty()) {
                    cleanBatch = "lote_" + BATCH_FMT.format(Instant.now());
                    openDropChest(player, cleanBatch, false);
                } else {
                    openDropChest(player, cleanBatch, true);
                }
            }
        }
        return true;
    }

    private void openDropChest(Player player, String batchName, boolean manualBatch) {
        DropMenuHolder holder = new DropMenuHolder(batchName, manualBatch);
        Component title = Component.text("Subir Items ", NamedTextColor.GOLD, TextDecoration.BOLD)
                .append(Component.text("| ", NamedTextColor.DARK_GRAY))
                .append(Component.text(batchName, NamedTextColor.YELLOW));
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);
        player.openInventory(inv);
    }

    private void handleList(CommandSender sender, String batchFilter) {
        List<ItemDatabaseManager.ItemEntryMeta> entries = databaseManager.listEntries(batchFilter);
        if (entries.isEmpty()) {
            sender.sendMessage(Component.text("[ThunderItemDrop] No hay items guardados"
                    + (batchFilter != null ? " en el lote '" + batchFilter + "'" : "") + ".", NamedTextColor.GRAY));
            return;
        }
        sender.sendMessage(Component.text("[ThunderItemDrop] Items (" + entries.size() + "):", NamedTextColor.GOLD));
        int start = Math.max(0, entries.size() - 20);
        if (start > 0) {
            sender.sendMessage(Component.text("Mostrando los ultimos 20 de " + entries.size() + ":", NamedTextColor.GRAY));
        }
        for (int i = start; i < entries.size(); i++) {
            ItemDatabaseManager.ItemEntryMeta m = entries.get(i);
            String labelName = m.displayName.isEmpty() ? m.material : m.displayName;
            Component line = Component.text(" - ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(m.id, NamedTextColor.YELLOW)
                            .clickEvent(ClickEvent.runCommand("/itemdrop get " + m.id))
                            .hoverEvent(HoverEvent.showText(Component.text("Click para obtener " + m.id, NamedTextColor.GREEN))))
                    .append(Component.text(" (" + labelName + " x" + m.amount + ")", NamedTextColor.GRAY));
            sender.sendMessage(line);
        }
    }

    private void handleGet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Solo jugadores pueden recibir items.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Component.text("Uso: /itemdrop get <id>", NamedTextColor.RED));
            return;
        }
        String id = args[1];
        ItemStack item = databaseManager.getItem(id);
        if (item == null) {
            sender.sendMessage(Component.text("No existe el item '" + id + "'.", NamedTextColor.RED));
            return;
        }
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
        sender.sendMessage(Component.text("[ThunderItemDrop] Entregado: " + id, NamedTextColor.GREEN));
    }

    private void handleUndo(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Solo jugadores pueden deshacer su ultimo lote.", NamedTextColor.RED));
            return;
        }
        List<ItemDatabaseManager.SavedItemRecord> undone = databaseManager.undoLastBatch(player.getUniqueId());
        if (undone.isEmpty()) {
            sender.sendMessage(Component.text("[ThunderItemDrop] No tienes un lote reciente para deshacer.", NamedTextColor.GRAY));
            return;
        }
        boolean consumeOnSave = plugin.getConfig().getBoolean("consume-on-save", true);
        if (consumeOnSave) {
            for (ItemDatabaseManager.SavedItemRecord rec : undone) {
                Map<Integer, ItemStack> leftover = player.getInventory().addItem(rec.item.clone());
                for (ItemStack drop : leftover.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
        }
        sender.sendMessage(Component.text("[ThunderItemDrop] Deshecho el ultimo lote ("
                + undone.size() + " items eliminados de DB).", NamedTextColor.YELLOW));
    }

    private void handleDelete(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Uso: /itemdrop delete <id>", NamedTextColor.RED));
            return;
        }
        String id = args[1];
        if (databaseManager.deleteItem(id)) {
            sender.sendMessage(Component.text("[ThunderItemDrop] Eliminado '" + id + "' de la base de datos.", NamedTextColor.YELLOW));
        } else {
            sender.sendMessage(Component.text("No existe el item '" + id + "'.", NamedTextColor.RED));
        }
    }

    private void handleClear(CommandSender sender, String[] args) {
        if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
            sender.sendMessage(Component.text("Esto borrara toda la base de datos de ThunderItemDrop. "
                    + "Ejecuta /itemdrop clear confirm para confirmar.", NamedTextColor.RED));
            return;
        }
        databaseManager.clearAll();
        sender.sendMessage(Component.text("[ThunderItemDrop] Base de datos limpiada por completo.", NamedTextColor.YELLOW));
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Component.text("--- ThunderItemDrop ---", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("/itemdrop [lote] ", NamedTextColor.YELLOW)
                .append(Component.text("- Abre el cofre de 54 slots. Al cerrar guarda todo.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/itemdrop list [lote] ", NamedTextColor.YELLOW)
                .append(Component.text("- Lista items guardados (clicables).", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/itemdrop get <id> ", NamedTextColor.YELLOW)
                .append(Component.text("- Obtiene una copia exacta del item.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/itemdrop undo ", NamedTextColor.YELLOW)
                .append(Component.text("- Revierte tu ultimo lote subido.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/itemdrop delete <id> ", NamedTextColor.YELLOW)
                .append(Component.text("- Elimina un item concreto.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/itemdrop clear confirm ", NamedTextColor.YELLOW)
                .append(Component.text("- Vacia database.yml.", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("/itemdrop reload ", NamedTextColor.YELLOW)
                .append(Component.text("- Recarga config y database.yml.", NamedTextColor.GRAY)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command,
                                      String alias, String[] args) {
        if (!sender.hasPermission("thunderitemdrop.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : SUBCOMMANDS) {
                if (s.startsWith(prefix)) out.add(s);
            }
            return out;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("get") || args[0].equalsIgnoreCase("delete"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String id : databaseManager.getAllIds()) {
                if (id.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(id);
            }
            return out;
        }
        return Collections.emptyList();
    }
}
