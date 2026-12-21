package com.thundermc.drops.gui;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.manager.DropManager;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
import com.thundermc.drops.model.DropTier;
import com.thundermc.drops.model.PlayerDropData;
import com.thundermc.drops.util.TextUtil;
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
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DropsGui implements Listener {

    private static final String VAULT_P1_GLYPH = "\uEF40";
    private static final String ODDS_GLYPH = "\uEF41";
    private static final String VAULT_P2_GLYPH = "\uEF43";
    private static final String ICONIC_BOOK_MODEL = "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book";

    // Centros de las 3 tarjetas grandes 3x3 (filas 1..3 -> cols 0..2, 3..5, 6..8)
    private static final int[] CARD_CENTERS = {19, 22, 25};
    private static final int[] POOL_SLOTS = {
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final ThunderDropsPlugin plugin;

    public DropsGui(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    public void openVault(Player player) {
        openVault(player, 1);
    }

    /**
     * Bóveda de Lootboxes de 2 páginas (3 tarjetas grandes 3x3 por página):
     * - Página 1: Super | Rara | Épica
     * - Página 2: Mítica | Divina | Jefes (3 niveles de mejora)
     * Click directo en el sprite grande para abrir (sin botón pequeño adicional).
     */
    public void openVault(Player player, int rawPage) {
        int page = (rawPage == 2) ? 2 : 1;
        DropManager dm = plugin.getDropManager();
        PlayerDropData data = dm.getPlayerData(player.getUniqueId());
        boolean bedrock = TextUtil.isBedrockPlayer(player);

        String titleLabel = "Lootbox · Pág. " + page + "/2";
        String bgGlyph = page == 2 ? VAULT_P2_GLYPH : VAULT_P1_GLYPH;
        Component title = bedrock
                ? Component.text(titleLabel, NamedTextColor.DARK_GRAY)
                : TextUtil.centerGuiTitle(bgGlyph, titleLabel);

        VaultHolder holder = new VaultHolder(page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        DropTier[] pageTiers = DropTier.forPage(page);
        for (int idx = 0; idx < 3; idx++) {
            placeTierCard(inv, dm, data, pageTiers[idx], idx, bedrock);
        }

        // Slot 45: Probabilidades & Premios (Spyglass)
        inv.setItem(45, TextUtil.makeItem(
                null,
                Material.SPYGLASS,
                "&b✦ Probabilidades & Premios",
                List.of(
                        "&7Inspecciona las probabilidades exactas",
                        "&7de todas las calidades y de Jefes.",
                        "",
                        "&e▶ Click para inspeccionar"
                ),
                1,
                false
        ));

        // Slot 48 (Página 2): Página Anterior
        if (page == 2) {
            inv.setItem(48, TextUtil.makeItem(
                    bedrock ? null : "thunder_levels:arrow_back",
                    Material.ARROW,
                    "&e← Página Anterior &8(Pág. 1/2)",
                    List.of(
                            "&7Ver Lootboxes:",
                            " &8• &#3CDB10Super &8| &#1DC8FFRara &8| &#732AE2Épica",
                            "",
                            "&e▶ Click para volver"
                    ),
                    1,
                    false
            ));
        }

        // Slot 49: Tu Progreso & Garantía Pity
        int epicTh = dm.getEpicPityThreshold();
        int mythicTh = dm.getMythicPityThreshold();
        double epicRatio = (double) data.getPityEpic() / epicTh;
        double mythicRatio = (double) data.getPityMythic() / mythicTh;

        inv.setItem(49, TextUtil.makeItem(
                null,
                Material.NETHER_STAR,
                "&e✦ Tu Progreso & Garantía Pity",
                List.of(
                        "&7Total en Bóveda: &a&l" + data.getTotalDrops() + " &8| &7Abiertas: &f" + data.getTotalOpened(),
                        "&8• &#3CDB10Super: &f" + data.getSuperCount()
                                + " &8| &#1DC8FFRara: &f" + data.getRaraCount()
                                + " &8| &#732AE2Épica: &f" + data.getEpicCount(),
                        "&8• &#D02626Mítica: &f" + data.getMiticaCount()
                                + " &8| &#EFFF00Divina: &f" + data.getDivineCount()
                                + " &8| &#FF6A1AJefes: &f" + data.getJefesCount(),
                        "",
                        "&7Pity Épica+: &f" + data.getPityEpic() + "&8/" + epicTh + " " + TextUtil.progressBar(epicRatio, 10, "&#A84EDE"),
                        "&7Pity Mítica+: &f" + data.getPityMythic() + "&8/" + mythicTh + " " + TextUtil.progressBar(mythicRatio, 10, "&#D02626")
                ),
                1,
                false
        ));

        // Slot 50 (Página 1): Página Siguiente
        if (page == 1) {
            int p2Count = data.getMiticaCount() + data.getDivineCount() + data.getJefesCount();
            inv.setItem(50, TextUtil.makeItem(
                    bedrock ? null : "thunder_levels:arrow_next",
                    Material.ARROW,
                    "&ePágina Siguiente → &8(Pág. 2/2)",
                    List.of(
                            "&7Ver Lootboxes:",
                            " &8• &#D02626Mítica &8| &#EFFF00Divina &8| &#FF6A1AJefes",
                            p2Count > 0 ? "&a✦ Tienes " + p2Count + " disponibles en Pág. 2" : "&8Sin Lootboxes en Pág. 2",
                            "",
                            "&e▶ Click para avanzar"
                    ),
                    1,
                    false
            ));
        }

        // Slot 53: ¿Cómo funcionan las Lootboxes? (Iconic Book)
        inv.setItem(53, TextUtil.makeItemModel(
                ICONIC_BOOK_MODEL,
                Material.BOOK,
                bedrock,
                "&6✦ ¿Cómo funcionan las Lootboxes?",
                List.of(
                        "&7Puedes acumular Lootboxes de todas",
                        "&7las calidades y abrirlas haciendo",
                        "&eclick directo &7sobre su cofre.",
                        "",
                        "&8• &fLootboxes Normales &8(4 toques):",
                        "  &#3CDB10Super &8→ &#1DC8FFRara &8→ &#732AE2Épica &8→ &#D02626Mítica &8→ &#EFFF00Divina",
                        "&8• &#FF6A1ALootbox de Jefes &8(3 niveles):",
                        "  &#FF6A1ANv. I &8→ &#E61C5DNv. II &8→ &#FFB800Nv. III",
                        "",
                        "&7Si cierras el menú durante la apertura,",
                        "&7tu premio se entrega automáticamente."
                ),
                false
        ));

        player.openInventory(inv);
    }

    private void placeTierCard(Inventory inv, DropManager dm, PlayerDropData data,
                               DropTier tier, int cardIdx, boolean bedrock) {
        int count = data.getCount(tier);
        boolean hasAny = count > 0;
        int centerSlot = CARD_CENTERS[cardIdx];
        int startCol = cardIdx * 3;

        String cardTitle = hasAny
                ? (tier.getColor() + "&l" + tier.getDisplayName() + " &a(x" + count + ")")
                : ("&7&l" + tier.getDisplayName() + " &8(Vacía)");

        List<String> lore = buildCardLore(dm, tier, count, hasAny);

        String bigIaId = hasAny ? tier.getBigIaId() : "thunder_drops:big_lootbox_empty";
        String bedrockIaId = hasAny ? tier.getSmallIaId() : "thunder_drops:lootbox_empty";

        ItemStack centerItem = TextUtil.makeItem(
                bedrock ? bedrockIaId : bigIaId,
                hasAny ? Material.CHEST : Material.MINECART,
                cardTitle,
                lore,
                bedrock ? Math.max(1, Math.min(99, count)) : 1,
                false
        );

        ItemStack surroundItem = bedrock
                ? TextUtil.makeItem(null, hasAny ? tier.getBaseRarity().getPrimaryGlass() : Material.GRAY_STAINED_GLASS_PANE,
                        cardTitle, lore, 1, false)
                : TextUtil.makeItem("thunder_drops:transparent_slot", Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        cardTitle, lore, 1, false);

        // Esquina inferior derecha de la tarjeta 3x3 (slots 29, 32, 35): número de stack visible (0, 1 o 2..99)
        int cornerBadgeSlot = 3 * 9 + (startCol + 2);
        ItemStack cornerBadgeItem;
        if (bedrock) {
            cornerBadgeItem = surroundItem;
        } else if (count >= 2) {
            cornerBadgeItem = TextUtil.makeItem(
                    "thunder_drops:transparent_slot",
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    cardTitle,
                    lore,
                    Math.min(99, count),
                    false
            );
        } else if (count == 1) {
            cornerBadgeItem = TextUtil.makeItem(
                    "thunder_drops:count_one",
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    cardTitle,
                    lore,
                    1,
                    false
            );
        } else {
            cornerBadgeItem = TextUtil.makeItem(
                    "thunder_drops:count_zero",
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    cardTitle,
                    lore,
                    1,
                    false
            );
        }

        // Tarjeta 3x3 en filas 1..3 (slots 9..35)
        for (int r = 1; r <= 3; r++) {
            for (int c = startCol; c < startCol + 3; c++) {
                int slot = r * 9 + c;
                if (slot == centerSlot) {
                    inv.setItem(slot, centerItem);
                } else if (slot == cornerBadgeSlot) {
                    inv.setItem(slot, cornerBadgeItem);
                } else {
                    inv.setItem(slot, surroundItem);
                }
            }
        }
    }

    private List<String> buildCardLore(DropManager dm, DropTier tier, int count, boolean hasAny) {
        List<String> lore = new ArrayList<>();
        if (tier.isBoss()) {
            lore.add(" " + DropRarity.BOSS_1.getCanonicalLoreLine());
            lore.add("");
            lore.add("&7Botín exclusivo de Jefes con");
            lore.add("&e3 niveles de mejora &7en cada apertura.");
            lore.add("");
            lore.add("&8• &#FF6A1ANivel I &8(Guardián): &f" + fmtPct(dm.getRarityChance(DropRarity.BOSS_1)));
            lore.add("&8• &#E61C5DNivel II &8(Señor de Guerra): &f" + fmtPct(dm.getRarityChance(DropRarity.BOSS_2)));
            lore.add("&8• &#FFB800Nivel III &8(Soberano): &f" + fmtPct(dm.getRarityChance(DropRarity.BOSS_3)));
        } else {
            DropRarity base = tier.getBaseRarity();
            lore.add(" " + base.getCanonicalLoreLine());
            lore.add("");
            if (tier == DropTier.DIVINA) {
                lore.add("&7Calidad máxima &#EFFF00Divina &7garantizada");
                lore.add("&7con premios legendarios del servidor.");
            } else {
                lore.add("&74 toques con posibilidad de mejorar");
                lore.add("&7desde " + base.getLegacyColor() + base.getDisplayName() + " &7hasta &#EFFF00Divina&7.");
            }
            lore.add("");
            // Mostrar probabilidades normalizadas desde su piso mínimo
            double totalWeight = 0.0;
            for (DropRarity r : DropRarity.standardValues()) {
                if (r.getIndex() >= base.getIndex()) totalWeight += Math.max(0.0, dm.getRarityChance(r));
            }
            StringBuilder line = new StringBuilder();
            int shown = 0;
            for (DropRarity r : DropRarity.standardValues()) {
                if (r.getIndex() < base.getIndex()) continue;
                double pct = totalWeight > 0 ? (dm.getRarityChance(r) * 100.0 / totalWeight) : 0.0;
                if (shown > 0 && shown % 2 == 0) {
                    lore.add(line.toString());
                    line.setLength(0);
                }
                line.append(line.length() == 0 ? "&8• " : " &8| ")
                        .append(r.getLegacyColor()).append(r.getDisplayName())
                        .append(": &f").append(fmtPct(pct));
                shown++;
            }
            if (line.length() > 0) lore.add(line.toString());
        }

        lore.add("");
        lore.add("&7Disponibles: " + (hasAny ? "&e&l" + count : "&80"));
        lore.add(hasAny ? "&a&l▶ CLICK PARA ABRIR" : "&c✖ No tienes de este tipo");
        return lore;
    }

    public void openOdds(Player player, DropRarity selected) {
        openOdds(player, selected, 1);
    }

    public void openOdds(Player player, DropRarity selected, int returnPage) {
        DropManager dm = plugin.getDropManager();
        DropRarity active = selected != null ? selected : DropRarity.SUPER;
        boolean bossView = active.isBoss();

        String label = bossView ? "Lootbox · Jefes" : ("Lootbox · " + active.getDisplayName());
        Component title = TextUtil.isBedrockPlayer(player)
                ? Component.text(label, NamedTextColor.DARK_GRAY)
                : TextUtil.centerGuiTitle(ODDS_GLYPH, label);

        OddsHolder holder = new OddsHolder(active, returnPage);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Slots 1..5: 5 calidades estándar
        DropRarity[] stdAll = DropRarity.standardValues();
        for (int i = 0; i < stdAll.length; i++) {
            DropRarity r = stdAll[i];
            boolean isSel = !bossView && r == active;
            double pct = dm.getRarityChance(r);
            inv.setItem(1 + i, TextUtil.makeItem(
                    isSel ? r.getIaOpenChestId() : r.getIaChestId(),
                    Material.CHEST,
                    r.getLegacyColor() + "&l" + r.getDisplayName() + (isSel ? " &a✔" : ""),
                    List.of(
                            " " + r.getCanonicalLoreLine(),
                            "",
                            "&7Probabilidad base: &f" + fmtPct(pct),
                            "&7Premios en pool: &e" + dm.getRewardsForRarity(r).size(),
                            "",
                            isSel ? "&a▶ Seleccionada" : "&e▶ Click para ver pool"
                    ),
                    1,
                    false
            ));
        }

        // Slot 7: Pestaña dedicada a Lootbox de Jefes (3 Niveles)
        int totalBossRewards = dm.getRewardsForRarity(DropRarity.BOSS_1).size()
                + dm.getRewardsForRarity(DropRarity.BOSS_2).size()
                + dm.getRewardsForRarity(DropRarity.BOSS_3).size();
        inv.setItem(7, TextUtil.makeItem(
                bossView ? DropRarity.BOSS_3.getIaOpenChestId() : DropRarity.BOSS_1.getIaChestId(),
                Material.CHEST,
                "&#FF6A1A&lJefes &8(3 Niveles)" + (bossView ? " &a✔" : ""),
                List.of(
                        "&8• &#FF6A1ANv. I: &f" + fmtPct(dm.getRarityChance(DropRarity.BOSS_1)),
                        "&8• &#E61C5DNv. II: &f" + fmtPct(dm.getRarityChance(DropRarity.BOSS_2)),
                        "&8• &#FFB800Nv. III: &f" + fmtPct(dm.getRarityChance(DropRarity.BOSS_3)),
                        "&7Premios totales: &e" + totalBossRewards,
                        "",
                        bossView ? "&a▶ Seleccionada" : "&e▶ Click para ver botín de Jefes"
                ),
                1,
                false
        ));

        if (bossView) {
            // Mostrar todos los premios de Jefes (Nv. I, Nv. II y Nv. III) en el grid 7x3
            int slotCursor = 0;
            for (DropRarity br : DropRarity.bossValues()) {
                List<DropReward> pool = dm.getRewardsForRarity(br);
                double totalWeight = 0.0;
                for (DropReward rw : pool) totalWeight += rw.weight();
                double tierChance = dm.getRarityChance(br) / 100.0;

                for (DropReward rw : pool) {
                    if (slotCursor >= POOL_SLOTS.length) break;
                    double withinPct = totalWeight > 0 ? (rw.weight() * 100.0 / totalWeight) : 0.0;
                    double globalPct = withinPct * tierChance;

                    List<String> lore = new ArrayList<>();
                    lore.add(" " + br.getCanonicalLoreLine());
                    lore.add("");
                    lore.addAll(rw.lore());
                    lore.add("");
                    lore.add("&8• &7Peso en " + br.getDisplayName() + ": &e" + fmtPct(withinPct));
                    lore.add("&8• &7Probabilidad global: &f" + String.format(Locale.US, "%.2f%%", globalPct));

                    inv.setItem(POOL_SLOTS[slotCursor++], TextUtil.makeItem(
                            rw.iaIconId(),
                            rw.iconMaterial(),
                            rw.displayName(),
                            lore,
                            1,
                            br == DropRarity.BOSS_3
                    ));
                }
            }
        } else {
            List<DropReward> pool = dm.getRewardsForRarity(active);
            double totalWeight = 0.0;
            for (DropReward rw : pool) totalWeight += rw.weight();
            double rarityChance = dm.getRarityChance(active) / 100.0;

            for (int i = 0; i < Math.min(pool.size(), POOL_SLOTS.length); i++) {
                DropReward rw = pool.get(i);
                double withinPct = totalWeight > 0 ? (rw.weight() * 100.0 / totalWeight) : 0.0;
                double globalPct = withinPct * rarityChance;

                List<String> lore = new ArrayList<>();
                lore.add(" " + active.getCanonicalLoreLine());
                lore.add("");
                lore.addAll(rw.lore());
                lore.add("");
                lore.add("&8• &7Peso en " + active.getDisplayName() + ": &e" + fmtPct(withinPct));
                lore.add("&8• &7Probabilidad global: &f" + String.format(Locale.US, "%.2f%%", globalPct));

                inv.setItem(POOL_SLOTS[i], TextUtil.makeItem(
                        rw.iaIconId(),
                        rw.iconMaterial(),
                        rw.displayName(),
                        lore,
                        1,
                        active.getIndex() >= DropRarity.MITICA.getIndex()
                ));
            }
        }

        inv.setItem(45, TextUtil.makeItem(
                "thunder_levels:arrow_back",
                Material.ARROW,
                "&e← Volver a Lootbox",
                List.of("&7Regresar a tu bóveda de Lootboxes"),
                1,
                false
        ));

        PlayerDropData data = dm.getPlayerData(player.getUniqueId());
        inv.setItem(49, TextUtil.makeItem(
                null,
                Material.EXPERIENCE_BOTTLE,
                "&6✦ Sistema Anti-Mala Suerte (Pity)",
                List.of(
                        "&7Cada apertura estándar sin &#732AE2Épica+ &7suma +1.",
                        "&8• A las &f" + dm.getEpicPityThreshold() + " &8aperturas: &#732AE2Épica+ garantizada",
                        "&8• A las &f" + dm.getMythicPityThreshold() + " &8aperturas: &#D02626Mítica+ garantizada",
                        "",
                        "&7Tu contador Épica: &f" + data.getPityEpic() + "&8/" + dm.getEpicPityThreshold(),
                        "&7Tu contador Mítica: &f" + data.getPityMythic() + "&8/" + dm.getMythicPityThreshold()
                ),
                1,
                false
        ));

        player.openInventory(inv);
    }

    private String fmtPct(double val) {
        if (val == Math.floor(val)) return String.format(Locale.US, "%.0f%%", val);
        return String.format(Locale.US, "%.1f%%", val);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (!(holder instanceof VaultHolder) && !(holder instanceof OddsHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;

        if (holder instanceof VaultHolder vh) {
            int row = slot / 9;
            int col = slot % 9;
            // Click directo en cualquiera de las 3 tarjetas grandes 3x3 (filas 1..3)
            if (row >= 1 && row <= 3) {
                int cardIdx = col / 3; // 0, 1, 2
                DropTier clickedTier = DropTier.forPage(vh.getPage())[cardIdx];
                plugin.getCeremonyManager().startFromVault(player, clickedTier);
                return;
            }
            if (slot == 45) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                openOdds(player, vh.getPage() == 2 ? DropRarity.MITICA : DropRarity.SUPER, vh.getPage());
            } else if (slot == 48 && vh.getPage() == 2) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                openVault(player, 1);
            } else if (slot == 50 && vh.getPage() == 1) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                openVault(player, 2);
            } else if (slot == 53) {
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.1f);
            }
        } else if (holder instanceof OddsHolder oh) {
            if (slot >= 1 && slot <= 5) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                openOdds(player, DropRarity.fromStandardIndex(slot - 1), oh.getReturnPage());
            } else if (slot == 7) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                openOdds(player, DropRarity.BOSS_1, oh.getReturnPage());
            } else if (slot == 45) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                openVault(player, oh.getReturnPage());
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (holder instanceof VaultHolder || holder instanceof OddsHolder) {
            e.setCancelled(true);
        }
    }

    public static final class VaultHolder implements InventoryHolder {
        private final int page;
        private Inventory inv;

        public VaultHolder(int page) { this.page = page; }
        public int getPage() { return page; }
        public void setInventory(Inventory inv) { this.inv = inv; }
        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }

    public static final class OddsHolder implements InventoryHolder {
        private final DropRarity selected;
        private final int returnPage;
        private Inventory inv;

        public OddsHolder(DropRarity selected, int returnPage) {
            this.selected = selected;
            this.returnPage = returnPage;
        }
        public DropRarity getSelected() { return selected; }
        public int getReturnPage() { return returnPage; }
        public void setInventory(Inventory inv) { this.inv = inv; }
        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }
}
