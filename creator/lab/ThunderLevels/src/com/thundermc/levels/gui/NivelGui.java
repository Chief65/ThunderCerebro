package com.thundermc.levels.gui;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.manager.LevelManager;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class NivelGui implements Listener {

    private static final int LEVELS_PER_PAGE = 45;
    private final ThunderLevelsPlugin plugin;

    public NivelGui(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, int page) {
        LevelManager lm = plugin.getLevelManager();
        PlayerLevelData data = lm.getPlayerData(player.getUniqueId());
        int maxLevel = lm.getMaxLevel();
        int maxPage = Math.max(0, (maxLevel - 1) / LEVELS_PER_PAGE);

        int playerLvl = data.getLevel();
        if (page < 0 || page > maxPage) {
            page = Math.max(0, Math.min(maxPage, (playerLvl - 1) / LEVELS_PER_PAGE));
        }

        String navGlyph = (page > 0 && page < maxPage) ? "\uEF07"
                : (page > 0 ? "\uEF08" : "\uEF06");
        // Fondo de navbar en fila 5 (176x176 1:1) + retorno -122px (\uED26\uED25\uED24\uED23\uED21) + título centrado
        Component title = Component.text("\uED23" + navGlyph + "\uED26\uED25\uED24\uED23\uED21", NamedTextColor.WHITE)
                .append(Component.text("Niveles (" + (page + 1) + "/" + (maxPage + 1) + ")", NamedTextColor.DARK_GRAY));

        NivelHolder holder = new NivelHolder(page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        int startLvl = page * LEVELS_PER_PAGE + 1;
        for (int slot = 0; slot < LEVELS_PER_PAGE; slot++) {
            int lvl = startLvl + slot;
            if (lvl > maxLevel) break;

            long req = lm.getXpRequired(lvl);
            String state;
            String status;
            String titleColor;

            if (lvl < playerLvl || (lvl == maxLevel && playerLvl >= maxLevel)) {
                state = "unlocked";
                status = "&a✔ Desbloqueado";
                titleColor = "&a";
            } else if (lvl == playerLvl) {
                state = "current";
                status = "&e▶ En curso &8(" + TextUtil.formatCompact(data.getXp()) + "/" + TextUtil.formatCompact(req) + " EXP)";
                titleColor = "&e";
            } else {
                state = "locked";
                status = "&7✖ Bloqueado &8(" + TextUtil.formatCompact(req) + " EXP)";
                titleColor = "&7";
            }

            List<String> lore = new ArrayList<>();
            lore.add(status);
            List<String> rewards = plugin.getConfig().getStringList("level-rewards." + lvl);
            if (!rewards.isEmpty()) {
                lore.add("&6✦ Incluye recompensa de nivel");
            }

            Material mat = switch (state) {
                case "unlocked" -> Material.LIME_STAINED_GLASS_PANE;
                case "current" -> Material.YELLOW_STAINED_GLASS_PANE;
                default -> Material.GRAY_STAINED_GLASS_PANE;
            };
            ItemStack item = createStackItem(mat, titleColor + "⭐ Nivel " + lvl, lore, lvl, "current".equals(state));
            inv.setItem(slot, item);
        }

        // Navbar inferior (Fila 5: slots 45, 49, 53; el resto cubierto por el fondo del texturepack)
        if (page > 0) {
            inv.setItem(45, createIaItem(
                    "thunder_levels:arrow_back",
                    Material.ARROW,
                    "&e← Página Anterior",
                    List.of("&7Ir a la página " + page)));
        }

        long curReq = lm.getXpRequired(playerLvl);
        double pct = curReq <= 0 ? 100.0 : Math.min(100.0, (data.getXp() * 100.0) / curReq);
        inv.setItem(49, makeItem(Material.EXPERIENCE_BOTTLE, "&7⭐ &fTu Progreso", List.of(
                "&7Nivel actual: &7⭐ &f" + playerLvl + "/" + maxLevel,
                "&7EXP: &8" + TextUtil.formatCompact(data.getXp()) + "/" + TextUtil.formatCompact(curReq) + " &8(" + String.format("%.1f%%", pct) + ")",
                "&7Progreso: " + TextUtil.progressBar(pct / 100.0, 14)
        )));

        if (page < maxPage) {
            inv.setItem(53, createIaItem(
                    "thunder_levels:arrow_next",
                    Material.ARROW,
                    "&ePágina Siguiente →",
                    List.of("&7Ir a la página " + (page + 2))));
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof NivelHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        int maxPage = Math.max(0, (plugin.getLevelManager().getMaxLevel() - 1) / LEVELS_PER_PAGE);
        int page = holder.getPage();

        if (slot == 45 && page > 0) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            open(player, page - 1);
        } else if (slot == 53 && page < maxPage) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            open(player, page + 1);
        }
    }

    private ItemStack createStackItem(Material mat, String name, List<String> lore, int level, boolean glow) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacy(name));
            List<Component> colored = new ArrayList<>(lore.size());
            for (String l : lore) colored.add(TextUtil.legacy(l));
            meta.lore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            if (level <= 99) {
                meta.setMaxStackSize(99);
            }
            item.setItemMeta(meta);
        }
        item.setAmount(level <= 99 ? Math.max(1, level) : 1);
        return item;
    }

    private ItemStack createIaItem(String iaId, Material fallback, String name, List<String> lore) {
        ItemStack item = null;
        try {
            Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object custom = cs.getMethod("getInstance", String.class).invoke(null, iaId);
            if (custom != null) {
                Object raw = cs.getMethod("getItemStack").invoke(custom);
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    item = stack.clone();
                }
            }
        } catch (Throwable ignored) {
        }
        if (item == null) {
            return makeItem(fallback, name, lore);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacy(name));
            List<Component> colored = new ArrayList<>(lore.size());
            for (String l : lore) colored.add(TextUtil.legacy(l));
            meta.lore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacy(name));
            List<Component> colored = new ArrayList<>(lore.size());
            for (String l : lore) colored.add(TextUtil.legacy(l));
            meta.lore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static class NivelHolder implements InventoryHolder {
        private final int page;
        private Inventory inv;

        public NivelHolder(int page) {
            this.page = page;
        }

        public int getPage() {
            return page;
        }

        public void setInventory(Inventory inv) {
            this.inv = inv;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inv;
        }
    }
}
