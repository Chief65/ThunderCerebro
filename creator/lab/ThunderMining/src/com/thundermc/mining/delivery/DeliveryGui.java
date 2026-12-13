package com.thundermc.mining.delivery;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class DeliveryGui implements InventoryHolder {

    public static final int[] CONTRACT_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private final ThunderMiningPlugin plugin;
    private final Inventory inventory;

    public DeliveryGui(ThunderMiningPlugin plugin, Player viewer) {
        this.plugin = plugin;
        String title = plugin.getConfig().getString("deliveries.menu-title", "&0&l|&r &0Navidad » &8Entregas");
        this.inventory = Bukkit.createInventory(this, 27, ItemBuilder.color(title));
        render(viewer);
    }

    public void render(Player viewer) {
        ItemStack filler = createPane(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) {
            inventory.setItem(i, filler);
        }

        ChristmasDeliveryManager.DeliveryContract[] slots = plugin.getDeliveryManager().getOrCreateSlots();
        ItemStack reqTemplate = plugin.getDeliveryManager().getRequiredItemTemplate();
        ItemStack tokTemplate = plugin.getDeliveryManager().getRewardTokenTemplate();
        int have = reqTemplate != null ? ItemBuilder.countMatchingItems(viewer, reqTemplate) : 0;
        String reqName = reqTemplate != null ? ItemBuilder.plainName(reqTemplate) : "Mineral";
        String tokName = ItemBuilder.plainName(tokTemplate);

        long now = System.currentTimeMillis();
        for (int i = 0; i < ChristmasDeliveryManager.SLOT_COUNT; i++) {
            ChristmasDeliveryManager.DeliveryContract c = slots[i];
            if (c == null) continue;

            long secLeft = Math.max(0L, (c.nextRefreshMs - now) / 1000L);
            String timeStr = String.format("%02d:%02d", secLeft / 60, secLeft % 60);

            Material iconMat;
            if (c.completed) {
                iconMat = Material.GRAY_DYE;
            } else {
                iconMat = switch (c.size) {
                    case SMALL -> Material.LIME_SHULKER_BOX;
                    case MEDIUM -> Material.ORANGE_SHULKER_BOX;
                    case LARGE -> Material.RED_SHULKER_BOX;
                    case SPECIAL -> Material.NETHER_STAR;
                };
            }

            ItemStack item = new ItemStack(iconMat);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(ItemBuilder.color(c.size.getStyledTitle()));
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(ItemBuilder.color("&8&m-----------------------"));
                if (c.completed) {
                    lore.add(ItemBuilder.color("&c✖ Completada por &f" + c.completedBy));
                    lore.add(ItemBuilder.color("&7Nuevo contrato en: &e" + timeStr));
                } else {
                    String colorProg = have >= c.reqAmount ? "&a" : "&c";
                    lore.add(ItemBuilder.color("&7Requiere: &f" + c.reqAmount + "x " + reqName));
                    lore.add(ItemBuilder.color("&7Tienes: " + colorProg + have + " &8/ &f" + c.reqAmount));
                    lore.add(ItemBuilder.color(""));
                    lore.add(ItemBuilder.color("&7Recompensa: &e" + c.rewardTokens + "x " + tokName));
                    lore.add(ItemBuilder.color("&7Renovación en: &f" + timeStr));
                    lore.add(ItemBuilder.color(""));
                    lore.add(ItemBuilder.color(have >= c.reqAmount ? "&a▶ Clic para entregar" : "&c✖ Te faltan minerales"));
                }
                lore.add(ItemBuilder.color("&8&m-----------------------"));
                meta.lore(lore);
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
                item.setItemMeta(meta);
            }
            inventory.setItem(CONTRACT_SLOTS[i], item);
        }
    }

    private ItemStack createPane(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(ItemBuilder.color(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
