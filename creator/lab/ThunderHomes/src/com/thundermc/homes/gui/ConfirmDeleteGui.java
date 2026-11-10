package com.thundermc.homes.gui;

import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class ConfirmDeleteGui implements InventoryHolder {

    private final ThunderHomes plugin;
    private final Player player;
    private final String homeName;
    private final Inventory inventory;

    public ConfirmDeleteGui(ThunderHomes plugin, Player player, String homeName) {
        this.plugin = plugin;
        this.player = player;
        this.homeName = homeName;
        String title = ColorUtil.color(plugin.getConfig().getString("confirmation-menu.title", "&0&l|&r &0Casas ▶ &8Eliminar hogar"));
        int size = plugin.getConfig().getInt("confirmation-menu.size", 27);
        this.inventory = Bukkit.createInventory(this, size, title);
        buildItems();
    }

    private void buildItems() {
        ItemStack filler = createItem(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }

        // Cancelar (Slot 11)
        int cancelSlot = plugin.getConfig().getInt("confirmation-menu.cancel-slot", 11);
        inventory.setItem(cancelSlot, createItem(
                Material.RED_STAINED_GLASS_PANE,
                "&#FF0000ᴄᴀɴᴄᴇʟᴀʀ",
                List.of("&7▶ Click para cancelar")
        ));

        // Aceptar (Slot 15)
        int acceptSlot = plugin.getConfig().getInt("confirmation-menu.accept-slot", 15);
        inventory.setItem(acceptSlot, createItem(
                Material.LIME_STAINED_GLASS_PANE,
                "&#00FC00ᴀᴄᴇᴘᴛᴀʀ",
                List.of("&7▶ Click para eliminar")
        ));

        // Info (Slot 13)
        int infoSlot = plugin.getConfig().getInt("confirmation-menu.info-slot", 13);
        Location loc = plugin.getHomeManager().getHomeLocation(player, homeName);
        List<String> lore = new ArrayList<>();
        lore.add("&8ᴇꜱᴛᴀʙʟᴇᴄɪᴅᴏ");
        lore.add("");
        lore.add("&8 ᴜʙɪᴄᴀᴄɪᴏɴ");
        lore.add("&8 ● &fMundo: &7" + (loc != null && loc.getWorld() != null ? loc.getWorld().getName() : "world"));
        lore.add("&8 ● &fX: &7" + (loc != null ? (int) loc.getX() : 0));
        lore.add("&8 ● &fY: &7" + (loc != null ? (int) loc.getY() : 0));
        lore.add("&8 ● &fZ: &7" + (loc != null ? (int) loc.getZ() : 0));
        lore.add("");

        inventory.setItem(infoSlot, createItem(
                Material.LIME_BED,
                "&c⌂ Hogar &8▶ &f" + homeName,
                lore
        ));
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name));
            if (lore != null) {
                meta.setLore(ColorUtil.colorList(lore));
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public Player getPlayer() {
        return player;
    }

    public String getHomeName() {
        return homeName;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
