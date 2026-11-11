package com.thunderstudios.bosses.gui;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.PlayerMailboxItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.*;

public class MailboxGUI implements Listener {

    private final ThunderBossesPlugin plugin;
    public static final String TITLE = "§8§l📬 TU BUZÓN DE PREMIOS 📬";
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("dd/MM/yyyy HH:mm");

    private final Map<UUID, Map<Integer, PlayerMailboxItem>> slotMap = new HashMap<>();

    public MailboxGUI(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, LegacyComponentSerializer.legacySection().deserialize(TITLE));
        List<PlayerMailboxItem> unclaimed = plugin.getDatabaseManager().getUnclaimedMailboxItems(player.getUniqueId());

        Map<Integer, PlayerMailboxItem> itemSlots = new HashMap<>();

        // Rellenar premios disponibles (slots 0 a 44)
        for (int i = 0; i < Math.min(45, unclaimed.size()); i++) {
            PlayerMailboxItem item = unclaimed.get(i);
            itemSlots.put(i, item);

            ItemStack icon = new ItemStack(Material.CHEST_MINECART);
            ItemMeta meta = icon.getItemMeta();
            meta.displayName(LegacyComponentSerializer.legacySection().deserialize(item.getTitle()));

            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Recibido el: §f" + DATE_FORMAT.format(new Date(item.getCreatedAt()))));
            lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Comandos / Ítems vinculados: §e" + item.getCommands().size()));
            lore.add(Component.empty());
            lore.add(LegacyComponentSerializer.legacySection().deserialize("§a▶ Clic izquierdo para reclamar"));

            meta.lore(lore);
            icon.setItemMeta(meta);
            inv.setItem(i, icon);
        }

        slotMap.put(player.getUniqueId(), itemSlots);

        // Barra inferior (slots 45 a 53)
        ItemStack grayGlass = createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int s = 45; s < 54; s++) {
            inv.setItem(s, grayGlass);
        }

        // Slot 48: Reclamar Todo
        if (!unclaimed.isEmpty()) {
            ItemStack claimAll = createItem(Material.EMERALD_BLOCK, "§a§lRECLAMAR TODO §7(" + unclaimed.size() + ")");
            inv.setItem(48, claimAll);
        } else {
            ItemStack emptyNotice = createItem(Material.BARRIER, "§7No tienes premios pendientes");
            inv.setItem(22, emptyNotice);
        }

        // Slot 49: Volver al menu principal
        ItemStack back = createItem(Material.ARROW, "§e§l◀ Volver al Menú de Jefes");
        inv.setItem(49, back);

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1.0f, 1.2f);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!event.getView().title().equals(LegacyComponentSerializer.legacySection().deserialize(TITLE))) return;

        event.setCancelled(true);
        int slot = event.getRawSlot();

        if (slot == 49) {
            // Volver
            plugin.getBossMenuGUI().open(player);
            return;
        }

        if (slot == 48) {
            // Reclamar todo
            int count = plugin.getMailboxManager().claimAll(player);
            if (count > 0) {
                player.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§a¡Has reclamado con éxito §e" + count + " §arecompensas!"));
                open(player); // Refrescar
            }
            return;
        }

        Map<Integer, PlayerMailboxItem> itemSlots = slotMap.get(player.getUniqueId());
        if (itemSlots != null && itemSlots.containsKey(slot)) {
            PlayerMailboxItem item = itemSlots.get(slot);
            if (plugin.getMailboxManager().claimItem(player, item)) {
                open(player); // Refrescar
            }
        }
    }

    private ItemStack createItem(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(LegacyComponentSerializer.legacySection().deserialize(name));
            item.setItemMeta(meta);
        }
        return item;
    }
}
