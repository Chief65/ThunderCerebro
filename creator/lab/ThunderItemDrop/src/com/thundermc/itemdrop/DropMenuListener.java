package com.thundermc.itemdrop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DropMenuListener implements Listener {

    private final ThunderItemDrop plugin;
    private final ItemDatabaseManager databaseManager;

    public DropMenuListener(ThunderItemDrop plugin, ItemDatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClose(InventoryCloseEvent event) {
        Inventory inv = event.getInventory();
        if (!(inv.getHolder() instanceof DropMenuHolder holder)) {
            return;
        }
        if (holder.isProcessed()) {
            return;
        }
        holder.markProcessed();

        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("thunderitemdrop.admin")) {
            inv.clear();
            return;
        }

        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        int size = inv.getSize();
        for (int slot = 0; slot < size; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item != null && item.getType() != Material.AIR && item.getAmount() > 0) {
                items.put(slot, item.clone());
            }
        }

        if (items.isEmpty()) {
            player.sendMessage(Component.text("[ThunderItemDrop] ", NamedTextColor.GOLD)
                    .append(Component.text("Cofre vacio. No se guardo ningun objeto.", NamedTextColor.GRAY)));
            return;
        }

        boolean consumeOnSave = plugin.getConfig().getBoolean("consume-on-save", true);
        inv.clear();

        if (!consumeOnSave) {
            for (ItemStack item : items.values()) {
                Map<Integer, ItemStack> leftover = player.getInventory().addItem(item.clone());
                for (ItemStack drop : leftover.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
        }

        List<ItemDatabaseManager.SavedItemRecord> saved = databaseManager.saveBatch(
                player.getUniqueId(),
                holder.getBatchName(),
                holder.isManualBatch(),
                items
        );

        playSaveSound(player);

        player.sendMessage(Component.text("[ThunderItemDrop] ", NamedTextColor.GOLD)
                .append(Component.text("Guardados ", NamedTextColor.GREEN))
                .append(Component.text(saved.size() + " objetos", NamedTextColor.YELLOW))
                .append(Component.text(" en lote ", NamedTextColor.GREEN))
                .append(Component.text(holder.getBatchName(), NamedTextColor.AQUA))
                .append(Component.text(" (total DB: " + databaseManager.getItemCount() + ").", NamedTextColor.GRAY)));

        int previewLimit = Math.min(saved.size(), 8);
        StringBuilder idsPreview = new StringBuilder();
        for (int i = 0; i < previewLimit; i++) {
            if (i > 0) idsPreview.append(", ");
            idsPreview.append(saved.get(i).id);
        }
        if (saved.size() > previewLimit) {
            idsPreview.append(" ... (+").append(saved.size() - previewLimit).append(")");
        }
        player.sendMessage(Component.text("IDs: ", NamedTextColor.GRAY)
                .append(Component.text(idsPreview.toString(), NamedTextColor.WHITE)));
    }

    private void playSaveSound(Player player) {
        String soundName = plugin.getConfig().getString("sound-on-save", "ENTITY_EXPERIENCE_ORB_PICKUP");
        if (soundName == null || soundName.isBlank()) {
            return;
        }
        String keyStr = soundName.toLowerCase(Locale.ROOT).replace('_', '.');
        NamespacedKey key = NamespacedKey.minecraft(keyStr);
        Sound sound = Registry.SOUNDS.get(key);
        if (sound == null) {
            try {
                sound = Sound.valueOf(soundName.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return;
            }
        }
        player.playSound(player.getLocation(), sound, 0.8f, 1.15f);
    }
}
