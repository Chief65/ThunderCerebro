package com.thundermc.levels.gui;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.manager.LevelManager;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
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

    private static final int[] TIER_SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8, 53};

    private final ThunderLevelsPlugin plugin;

    public NivelGui(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, int tierIndex) {
        LevelManager lm = plugin.getLevelManager();
        List<Tier> tiers = lm.getTiers();
        if (tiers.isEmpty()) return;

        PlayerLevelData data = lm.getPlayerData(player.getUniqueId());
        if (tierIndex < 0 || tierIndex >= tiers.size()) {
            Tier current = lm.getTierForLevel(data.getLevel());
            tierIndex = Math.max(0, tiers.indexOf(current));
        }

        Tier selected = tiers.get(tierIndex);
        NivelHolder holder = new NivelHolder(tierIndex);
        Inventory inv = Bukkit.createInventory(holder, 54,
                TextUtil.legacy("&8Progresión: " + selected.formatLegacy("&l" + selected.name())));
        holder.setInventory(inv);

        // Background glass
        ItemStack filler = makeItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        // Top row (slots 0..8) + slot 53: Tier selector tabs
        for (int i = 0; i < Math.min(tiers.size(), TIER_SLOTS.length); i++) {
            Tier t = tiers.get(i);
            boolean active = (i == tierIndex);
            List<String> lore = new ArrayList<>();
            lore.add("&7Niveles: &f" + t.minLevel() + " - " + t.maxLevel());
            if (t.ascensionCost() > 0) {
                lore.add("&7Coste de ascensión: &a$" + lm.formatMoney(t.ascensionCost()));
            }
            lore.add("");
            lore.add(active ? "&e▶ Viendo esta franja" : "&7Clic para ver sus niveles");

            ItemStack tab = makeItem(t.icon(),
                    t.formatLegacy("&l" + t.name()) + (t.symbol().isEmpty() ? "" : " &f" + t.symbol()),
                    lore);
            if (active) {
                ItemMeta m = tab.getItemMeta();
                m.setEnchantmentGlintOverride(true);
                tab.setItemMeta(m);
            }
            inv.setItem(TIER_SLOTS[i], tab);
        }

        // Center 20 level slots (rows 2-4: slots 10..16, 19..25, 28..33)
        int[] levelSlots = {
                10, 11, 12, 13, 14, 15, 16,
                19, 20, 21, 22, 23, 24, 25,
                28, 29, 30, 31, 32, 33
        };

        int playerLvl = data.getLevel();
        for (int offset = 0; offset < 20 && offset < levelSlots.length; offset++) {
            int lvl = selected.minLevel() + offset;
            if (lvl > selected.maxLevel()) break;

            long req = lm.getXpRequired(lvl);
            Material mat;
            String status;
            if (lvl < playerLvl || (lvl == lm.getMaxLevel() && playerLvl >= lm.getMaxLevel())) {
                mat = Material.LIME_STAINED_GLASS_PANE;
                status = "&a✔ Completado";
            } else if (lvl == playerLvl) {
                mat = Material.YELLOW_STAINED_GLASS_PANE;
                status = "&e▶ Nivel Actual (" + data.getXp() + "/" + req + " XP)";
            } else {
                mat = Material.RED_STAINED_GLASS_PANE;
                status = "&c✖ Bloqueado (" + req + " XP requeridos)";
            }

            List<String> lore = new ArrayList<>();
            lore.add(status);
            List<String> rewards = plugin.getConfig().getStringList("level-rewards." + lvl);
            if (!rewards.isEmpty()) {
                lore.add("&6✦ Incluye recompensa de hito");
            }

            String lvlSym = selected.symbolForLevel(lvl);
            inv.setItem(levelSlots[offset], makeItem(mat,
                    selected.formatLegacy("&lNivel " + lvl) + (lvlSym.isEmpty() ? "" : " &f" + lvlSym),
                    lore));
        }

        // Bottom info & Ascension button (slots 48, 49, 50)
        Tier currentTier = lm.getTierForLevel(playerLvl);
        long curReq = lm.getXpRequired(playerLvl);
        double pct = curReq <= 0 ? 100.0 : Math.min(100.0, (data.getXp() * 100.0) / curReq);

        String curSym = currentTier != null ? currentTier.symbolForLevel(playerLvl) : "";
        List<String> infoLore = List.of(
                "&7Nivel actual: " + (currentTier != null ? currentTier.formatLegacy("&l" + playerLvl) + (curSym.isEmpty() ? "" : " &f" + curSym) : "&f" + playerLvl),
                "&7Franja: " + (currentTier != null ? currentTier.formatLegacy(currentTier.name()) : "-"),
                "&7XP: &f" + data.getXp() + " / " + curReq + " &8(" + String.format("%.1f%%", pct) + ")",
                "&7Progreso: " + TextUtil.progressBar(pct / 100.0, 14)
        );
        inv.setItem(48, makeItem(Material.BOOK, "&e&lTu Progreso", infoLore));

        if (lm.isAscensionReady(data)) {
            Tier next = lm.getNextTier(currentTier);
            String nextName = next != null ? next.formatLegacy("&l" + next.name()) : "";
            String costStr = next != null ? lm.formatMoney(next.ascensionCost()) : "0";
            inv.setItem(50, makeItem(Material.NETHER_STAR, "&a&l¡ASCENDER A " + nextName + "&a&l!", List.of(
                    "&7Has completado la franja " + (currentTier != null ? currentTier.name() : ""),
                    "&7Coste: &a$" + costStr,
                    "",
                    "&e▶ Clic para ascender ahora"
            )));
        } else {
            Tier next = lm.getNextTier(currentTier);
            String costStr = next != null ? lm.formatMoney(next.ascensionCost()) : "-";
            inv.setItem(50, makeItem(Material.BARRIER, "&7Ascensión de Franja", List.of(
                    next == null ? "&dHas alcanzado la franja máxima." : "&7Disponible al completar el nivel &f" + (currentTier != null ? currentTier.maxLevel() : 10),
                    next == null ? "" : "&7Próximo coste: &a$" + costStr
            )));
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof NivelHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        for (int i = 0; i < TIER_SLOTS.length; i++) {
            if (slot == TIER_SLOTS[i] && i < plugin.getLevelManager().getTiers().size()) {
                open(player, i);
                return;
            }
        }

        if (slot == 50 && plugin.getLevelManager().isAscensionReady(
                plugin.getLevelManager().getPlayerData(player.getUniqueId()))) {
            if (plugin.getLevelManager().tryAscend(player)) {
                open(player, -1);
            }
        }
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacy(name));
            if (!lore.isEmpty()) {
                List<net.kyori.adventure.text.Component> comps = new ArrayList<>();
                for (String l : lore) {
                    comps.add(TextUtil.legacy(l));
                }
                meta.lore(comps);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static class NivelHolder implements InventoryHolder {
        private final int tierIndex;
        private Inventory inventory;

        public NivelHolder(int tierIndex) {
            this.tierIndex = tierIndex;
        }

        public int getTierIndex() { return tierIndex; }
        public void setInventory(Inventory inventory) { this.inventory = inventory; }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
}
