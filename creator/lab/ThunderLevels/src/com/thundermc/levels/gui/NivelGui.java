package com.thundermc.levels.gui;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.manager.LevelManager;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class NivelGui implements Listener {

    private static final int LEVELS_PER_PAGE = 5;

    // 5 hitos separados en Fila 3 (cols 0, 2, 4, 6, 8 -> slots 27, 29, 31, 33, 35)
    // unidos por 4 conectores de línea de progresión en cols 1, 3, 5, 7 (slots 28, 30, 32, 34)
    private static final int[] EMBLEM_SLOTS = { 27, 29, 31, 33, 35 };
    private static final int[] CONNECTOR_SLOTS = { 28, 30, 32, 34 };
    private static final String[] ROMAN = { "I", "II", "III", "IV", "V" };
    private static final String[] MEDAL_TIER_KEYS = {
            "esmeralda", // Recluta (Verde)
            "zafiro",    // Caballero (Azul)
            "amatista",  // Paladín (Morado)
            "rubi",      // Campeón (Rojo)
            "oro"        // Supremo (Dorado Brillante)
    };

    private static final String[] TIER_PATH_GLYPHS = {
            "\uEF09", // Recluta (1-5)
            "\uEF0A", // Caballero (6-10)
            "\uEF0B", // Paladín (11-15)
            "\uEF0C", // Campeón (16-20)
            "\uEF0D"  // Supremo (21-25)
    };

    private static final String[] FALLBACK_TIER_NAMES = {
            "Recluta", "Caballero", "Paladín", "Campeón", "Supremo"
    };

    private final ThunderLevelsPlugin plugin;

    // Cached ItemsAdder reflection & template stacks
    private volatile boolean iaChecked = false;
    private volatile Method iaGetInstance;
    private volatile Method iaGetItemStack;
    private final Map<String, Optional<ItemStack>> iaTemplateCache = new ConcurrentHashMap<>();

    public NivelGui(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    public void clearCache() {
        iaTemplateCache.clear();
        iaChecked = false;
    }

    public void open(Player player, int page) {
        LevelManager lm = plugin.getLevelManager();
        PlayerLevelData data = lm.getPlayerData(player.getUniqueId());
        int maxLevel = lm.getMaxLevel();
        int maxPage = Math.max(0, (maxLevel - 1) / LEVELS_PER_PAGE);

        int playerLvl = Math.max(1, Math.min(maxLevel, data.getLevel()));
        int playerPage = Math.max(0, Math.min(maxPage, (playerLvl - 1) / LEVELS_PER_PAGE));
        if (page < 0 || page > maxPage) {
            page = playerPage;
        }

        List<Tier> tiers = lm.getTiers();
        Tier pageTier = page < tiers.size() ? tiers.get(page) : null;
        String tierName = pageTier != null ? pageTier.name()
                : FALLBACK_TIER_NAMES[Math.min(page, FALLBACK_TIER_NAMES.length - 1)];
        String titleLabel = "Honor · " + tierName + " (" + (page + 1) + "/" + (maxPage + 1) + ")";

        Component title;
        if (TextUtil.isBedrockPlayer(player)) {
            title = Component.text(titleLabel, NamedTextColor.DARK_GRAY);
        } else {
            String bgGlyph = TIER_PATH_GLYPHS[Math.min(page, TIER_PATH_GLYPHS.length - 1)];
            title = centerGuiTitle(bgGlyph, titleLabel);
        }

        NivelHolder holder = new NivelHolder(page, playerPage);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        int startLvl = page * LEVELS_PER_PAGE + 1;
        String medalKey = MEDAL_TIER_KEYS[Math.min(page, MEDAL_TIER_KEYS.length - 1)];
        String tierHex = pageTier != null ? pageTier.flatHex() : "#FFFFFF";

        // Fila 3 (slots 29..33): 5 Emblemas centrados juntos (stack = 1..5 para I..V; Iconic Lock si bloqueado)
        // Filas 0..2 quedan despejadas para el arte pixel-art de 3 líneas (castillo + personaje)
        for (int idx = 0; idx < EMBLEM_SLOTS.length; idx++) {
            int lvl = startLvl + idx;
            if (lvl > maxLevel) break;

            int slot = EMBLEM_SLOTS[idx];
            long req = lm.getXpRequired(lvl);
            boolean isUnlocked = lvl < playerLvl || (lvl == maxLevel && playerLvl >= maxLevel);
            boolean isCurrent = !isUnlocked && (lvl == playerLvl);
            boolean isLocked = !isUnlocked && !isCurrent;

            List<String> rewards = lm.getLevelRewards(lvl);
            boolean hasReward = !rewards.isEmpty();
            String subRankTitle = tierName + " " + ROMAN[idx];

            String status;
            if (isUnlocked) {
                status = "&a✔ Desbloqueado";
            } else if (isCurrent) {
                double pct = req <= 0 ? 100.0 : Math.min(100.0, (data.getXp() * 100.0) / req);
                status = "&e▶ En curso &8(" + TextUtil.formatCompact(data.getXp()) + "/" + TextUtil.formatCompact(req)
                        + " EXP · " + String.format(Locale.US, "%.1f%%", pct) + ")";
            } else {
                status = "&7✖ Bloqueado &8(" + TextUtil.formatCompact(req) + " EXP)";
            }

            List<String> lore = new ArrayList<>();
            lore.add(status);
            if (isCurrent && req > 0) {
                double ratio = Math.min(1.0, (double) data.getXp() / req);
                lore.add("&7Avance: " + TextUtil.progressBar(ratio, 12));
            }
            if (hasReward) {
                lore.add("");
                lore.add("&6✦ Recompensa automática:");
                for (String cmd : rewards) {
                    lore.add("  &e• &f" + formatRewardCommand(cmd));
                }
            }
            if (idx == 4) {
                lore.add("");
                lore.add("&6★ Cima del rango " + tierName);
            }

            // Si está bloqueado -> Iconic Lock; si está desbloqueado o en curso -> emblema oficial de thunder_ranks
            String itemId = isLocked
                    ? "thunder_levels:iconic_lock"
                    : String.format("thunder_ranks:medal_%s_%02d", medalKey, idx + 2);
            Material fallback = isLocked ? Material.IRON_BARS
                    : (isUnlocked ? Material.LIME_STAINED_GLASS_PANE : Material.YELLOW_STAINED_GLASS_PANE);
            String sym = pageTier != null ? pageTier.symbolForLevel(lvl) : "";
            String symPrefix = (!isLocked && sym != null && !sym.isEmpty()) ? "&f" + sym + " " : "";
            String titleName = isLocked
                    ? "&7✖ &7&l" + subRankTitle + " &8(Nivel " + lvl + ")"
                    : symPrefix + "&" + tierHex + "&l" + subRankTitle + " &8(Nivel " + lvl + ")";

            ItemStack emblemItem = createIaStackItem(
                    itemId,
                    fallback,
                    titleName,
                    lore,
                    idx + 1,
                    isCurrent || (lvl == maxLevel && isUnlocked)
            );
            inv.setItem(slot, emblemItem);

            // Conector de línea de progresión entre este hito (idx) y el siguiente (idx + 1)
            if (idx < CONNECTOR_SLOTS.length && lvl < maxLevel) {
                int connSlot = CONNECTOR_SLOTS[idx];
                String segState;
                String connStatus;
                double connPct;
                if (isUnlocked) {
                    segState = "full";
                    connPct = 100.0;
                    connStatus = "&a✔ Tramo completado";
                } else if (isCurrent) {
                    double ratio = req <= 0 ? 1.0 : Math.max(0.0, Math.min(1.0, (double) data.getXp() / req));
                    connPct = ratio * 100.0;
                    if (ratio >= 0.75) {
                        segState = "cur_full";
                    } else if (ratio >= 0.10) {
                        segState = "cur_half";
                    } else {
                        segState = "empty";
                    }
                    connStatus = "&e▶ En curso &8(" + TextUtil.formatCompact(data.getXp()) + "/"
                            + TextUtil.formatCompact(req) + " EXP · " + String.format(Locale.US, "%.1f%%", connPct) + ")";
                } else {
                    segState = "empty";
                    connPct = 0.0;
                    connStatus = "&7✖ Bloqueado";
                }
                Material connFallback = segState.equals("empty")
                        ? Material.GRAY_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE;
                String nextRoman = ROMAN[idx + 1];
                inv.setItem(connSlot, createIaStackItem(
                        "thunder_jobs:bar_mid_" + segState,
                        connFallback,
                        "&" + tierHex + tierName + " " + ROMAN[idx] + " &7→ &" + tierHex + nextRoman
                                + " &8(" + String.format(Locale.US, "%.0f%%", connPct) + ")",
                        List.of(connStatus),
                        1,
                        false
                ));
            }
        }

        // Navbar inferior (Fila 5: slots 45, 49, 53)
        if (page > 0) {
            String prevTierName = (page - 1) < tiers.size() ? tiers.get(page - 1).name()
                    : FALLBACK_TIER_NAMES[Math.min(page - 1, FALLBACK_TIER_NAMES.length - 1)];
            inv.setItem(45, createIaStackItem(
                    "thunder_levels:arrow_back",
                    Material.ARROW,
                    "&e← " + prevTierName + " (" + page + "/" + (maxPage + 1) + ")",
                    List.of("&7Ver rango anterior de Honor"),
                    1,
                    false
            ));
        }

        Tier playerTier = lm.getTierForLevel(playerLvl);
        long curReq = lm.getXpRequired(playerLvl);
        double pct = curReq <= 0 ? 100.0 : Math.min(100.0, (data.getXp() * 100.0) / curReq);
        List<String> infoLore = new ArrayList<>();
        infoLore.add("&7Honor actual: &e⭐ &f" + playerLvl + "&8/" + maxLevel);
        if (playerTier != null) {
            int subIdx = Math.max(0, Math.min(4, (playerLvl - 1) % LEVELS_PER_PAGE));
            infoLore.add("&7Rango: " + playerTier.formatLegacy(playerTier.name() + " " + ROMAN[subIdx]));
        }
        infoLore.add("&7EXP: &f" + TextUtil.formatCompact(data.getXp()) + "&8/" + TextUtil.formatCompact(curReq)
                + " &8(" + String.format(Locale.US, "%.1f%%", pct) + ")");
        infoLore.add("&7Progreso: " + TextUtil.progressBar(pct / 100.0, 14));
        if (page != playerPage) {
            infoLore.add("");
            infoLore.add("&e▶ Click para volver a tu rango actual");
        }
        inv.setItem(49, makeItem(Material.EXPERIENCE_BOTTLE, "&e⭐ &fTu Honor Imperial", infoLore));

        if (page < maxPage) {
            String nextTierName = (page + 1) < tiers.size() ? tiers.get(page + 1).name()
                    : FALLBACK_TIER_NAMES[Math.min(page + 1, FALLBACK_TIER_NAMES.length - 1)];
            inv.setItem(53, createIaStackItem(
                    "thunder_levels:arrow_next",
                    Material.ARROW,
                    "&e" + nextTierName + " (" + (page + 2) + "/" + (maxPage + 1) + ") →",
                    List.of("&7Ver siguiente rango de Honor"),
                    1,
                    false
            ));
        }

        player.openInventory(inv);
    }

    private String formatRewardCommand(String cmd) {
        if (cmd == null) return "Recompensa especial";
        String trimmed = cmd.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("eco give ")) {
            String[] parts = trimmed.split("\\s+");
            if (parts.length >= 4) {
                try {
                    double amt = Double.parseDouble(parts[3]);
                    return "&a+$" + plugin.getLevelManager().formatMoney(amt);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (lower.startsWith("xp add ")) {
            String[] parts = trimmed.split("\\s+");
            if (parts.length >= 4) {
                return "&b+" + parts[3] + " XP";
            }
        }
        return "Recompensa exclusiva";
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
        } else if (slot == 49 && page != holder.getPlayerPage()) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.25f);
            open(player, holder.getPlayerPage());
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof NivelHolder) {
            e.setCancelled(true);
        }
    }

    private Component centerGuiTitle(String bgGlyph, String text) {
        int textWidth = estimateMcTextWidth(text);
        int targetStartX = Math.max(8, 88 - (textWidth / 2));
        int backShift = Math.max(0, 177 - targetStartX);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(Component.text(text, NamedTextColor.DARK_GRAY));
    }

    private String negSpace(int pixels) {
        StringBuilder sb = new StringBuilder();
        int[] vals = {64, 32, 16, 8, 4, 2, 1};
        char[] glyphs = {'\uED26', '\uED25', '\uED24', '\uED23', '\uED22', '\uED21', '\uED20'};
        int rem = pixels;
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(glyphs[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    private int estimateMcTextWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case 'i', 'í', 'l', '!', '|', '.', ',', ':', ';', '\'', '·' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
        }
        return w;
    }

    private ItemStack resolveIaTemplate(String iaId) {
        Optional<ItemStack> cached = iaTemplateCache.get(iaId);
        if (cached != null) {
            return cached.map(ItemStack::clone).orElse(null);
        }
        if (!iaChecked) {
            iaChecked = true;
            try {
                Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
                iaGetInstance = cs.getMethod("getInstance", String.class);
                iaGetItemStack = cs.getMethod("getItemStack");
            } catch (Throwable ignored) {
                iaGetInstance = null;
                iaGetItemStack = null;
            }
        }
        if (iaGetInstance == null || iaGetItemStack == null) {
            return null;
        }
        try {
            Object custom = iaGetInstance.invoke(null, iaId);
            if (custom != null) {
                Object raw = iaGetItemStack.invoke(custom);
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    ItemStack copy = stack.clone();
                    iaTemplateCache.put(iaId, Optional.of(copy));
                    return copy.clone();
                }
            }
        } catch (Throwable ignored) {
        }
        iaTemplateCache.put(iaId, Optional.empty());
        return null;
    }

    private ItemStack createIaStackItem(String iaId, Material fallback, String name, List<String> lore, int amount, boolean glow) {
        ItemStack item = resolveIaTemplate(iaId);
        if (item == null) {
            item = new ItemStack(fallback);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacyNoItalic(name));
            List<Component> colored = new ArrayList<>(lore.size());
            for (String l : lore) colored.add(TextUtil.legacyNoItalic(l));
            meta.lore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            int clampedAmt = Math.max(1, Math.min(99, amount));
            if (clampedAmt > 1) {
                meta.setMaxStackSize(99);
            }
            item.setItemMeta(meta);
            item.setAmount(clampedAmt);
        }
        return item;
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacyNoItalic(name));
            List<Component> colored = new ArrayList<>(lore.size());
            for (String l : lore) colored.add(TextUtil.legacyNoItalic(l));
            meta.lore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static class NivelHolder implements InventoryHolder {
        private final int page;
        private final int playerPage;
        private Inventory inv;

        public NivelHolder(int page, int playerPage) {
            this.page = page;
            this.playerPage = playerPage;
        }

        public int getPage() {
            return page;
        }

        public int getPlayerPage() {
            return playerPage;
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
