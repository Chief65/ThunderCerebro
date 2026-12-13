package com.thundermc.mining.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ItemBuilder {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private ItemBuilder() {
    }

    public static Component color(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            matcher.appendReplacement(sb, rep.toString());
        }
        matcher.appendTail(sb);
        String legacy = sb.toString().replace('&', '§');
        return LEGACY.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    public static String plainName(ItemStack item) {
        if (item == null) return "Item";
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName() && meta.displayName() != null) {
            return LEGACY.serialize(meta.displayName());
        }
        return item.getType().name();
    }

    public static ItemStack fromConfig(ConfigurationSection sec) {
        if (sec == null) {
            return new ItemStack(Material.STONE);
        }

        String iaId = sec.getString("itemsadder", "");
        if (!iaId.isEmpty() && Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")) {
            ItemStack iaItem = resolveItemsAdder(iaId);
            if (iaItem != null) {
                return iaItem;
            }
        }

        String matName = sec.getString("material", "STONE").toUpperCase();
        Material material = Material.matchMaterial(matName);
        if (material == null) material = Material.STONE;

        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        if (sec.contains("name")) {
            meta.displayName(color(sec.getString("name", "")));
        }

        if (sec.contains("lore")) {
            List<Component> lore = new ArrayList<>();
            for (String line : sec.getStringList("lore")) {
                lore.add(color(line));
            }
            meta.lore(lore);
        }

        if (sec.contains("custom-model-data")) {
            meta.setCustomModelData(sec.getInt("custom-model-data"));
        }

        if (sec.contains("item-model")) {
            String modelStr = sec.getString("item-model", "");
            if (!modelStr.isEmpty()) {
                NamespacedKey key = NamespacedKey.fromString(modelStr);
                if (key != null) {
                    try {
                        Method setItemModel = ItemMeta.class.getMethod("setItemModel", NamespacedKey.class);
                        setItemModel.invoke(meta, key);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        if (sec.getBoolean("glow", false)) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }

        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack resolveItemsAdder(String id) {
        try {
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Method getInstance = customStackClass.getMethod("getInstance", String.class);
            Object instance = getInstance.invoke(null, id);
            if (instance == null) return null;
            Method getItemStack = customStackClass.getMethod("getItemStack");
            Object result = getItemStack.invoke(instance);
            if (result instanceof ItemStack stack) {
                return stack.clone();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static int countMatchingItems(org.bukkit.entity.Player player, ItemStack template) {
        if (player == null || template == null) return 0;
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.isSimilar(template)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    public static void consumeMatchingItems(org.bukkit.entity.Player player, ItemStack template, int amount) {
        if (player == null || template == null || amount <= 0) return;
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || !stack.isSimilar(template)) continue;
            int take = Math.min(remaining, stack.getAmount());
            if (take >= stack.getAmount()) {
                contents[i] = null;
            } else {
                stack.setAmount(stack.getAmount() - take);
            }
            remaining -= take;
        }
        player.getInventory().setStorageContents(contents);
    }
}
