package com.thundermc.drops.gui;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.manager.DropManager;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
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

    private static final String VAULT_GLYPH = "\uEF40";
    private static final String ODDS_GLYPH = "\uEF41";
    private static final int[] POOL_SLOTS = {
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final ThunderDropsPlugin plugin;

    public DropsGui(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Bóveda limpia estilo Brawl Stars: un único ThunderDrop protagonista centrado
     * con la cantidad disponible para abrir. (Los de calidad específica se abren al instante.)
     */
    public void openVault(Player player) {
        DropManager dm = plugin.getDropManager();
        PlayerDropData data = dm.getPlayerData(player.getUniqueId());
        int count = data.getStandardCount();
        boolean hasAny = count > 0;

        Component title = TextUtil.isBedrockPlayer(player)
                ? Component.text("ThunderDrops", NamedTextColor.DARK_GRAY)
                : TextUtil.centerGuiTitle(VAULT_GLYPH, "ThunderDrops");

        VaultHolder holder = new VaultHolder();
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        List<String> heroLore = new ArrayList<>();
        heroLore.add(" " + DropRarity.SUPER.getCanonicalLoreLine());
        heroLore.add("");
        heroLore.add("&74 toques con posibilidad de mejorar");
        heroLore.add("&7desde &#3CDB10Super &7hasta &#EFFF00Divina&7.");
        heroLore.add("");
        heroLore.add("&8• &#3CDB10Super: &f" + fmtPct(dm.getRarityChance(DropRarity.SUPER))
                + " &8| &#1DC8FFRara: &f" + fmtPct(dm.getRarityChance(DropRarity.RARA)));
        heroLore.add("&8• &#732AE2Épica: &f" + fmtPct(dm.getRarityChance(DropRarity.EPICA))
                + " &8| &#D02626Mítica: &f" + fmtPct(dm.getRarityChance(DropRarity.MITICA))
                + " &8| &#EFFF00Divina: &f" + fmtPct(dm.getRarityChance(DropRarity.DIVINA)));
        heroLore.add("");
        heroLore.add("&7Disponibles para abrir: " + (hasAny ? "&e&l" + count : "&80"));
        heroLore.add(hasAny ? "&e&l▶ CLICK PARA ABRIR" : "&c✖ No tienes ThunderDrops disponibles");

        String heroTitle = "&#3CDB10&l⚡ ThunderDrop" + (hasAny ? " &a(x" + count + ")" : " &8(0)");

        ItemStack bigOrb = TextUtil.makeItem(
                "thunder_drops:big_drop_super",
                Material.NETHER_STAR,
                heroTitle,
                heroLore,
                1,
                hasAny
        );
        ItemStack hover = TextUtil.makeItem(
                "thunder_drops:transparent_slot",
                Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                heroTitle,
                heroLore,
                1,
                false
        );

        // Tarjeta central 3x3 (cols 3..5, filas 0..2 -> centro slot 13)
        for (int r = 0; r < 3; r++) {
            for (int c = 3; c <= 5; c++) {
                int slot = r * 9 + c;
                inv.setItem(slot, slot == 13 ? bigOrb : hover);
            }
        }

        // Fila 4 centro (slot 40): botón directo + contador exacto (stack 1..99)
        inv.setItem(40, TextUtil.makeItem(
                "thunder_drops:drop_super",
                Material.LIME_DYE,
                hasAny ? "&a▶ Abrir ThunderDrop &8(x" + count + ")" : "&7Sin ThunderDrops disponibles",
                List.of(
                        "&7Tienes " + (hasAny ? "&e&l" + count : "&80") + " &7listos para abrir.",
                        hasAny ? "&eClick para iniciar apertura de 4 toques" : "&8Gánalos en Niveles, Trabajos y Eventos"
                ),
                Math.max(1, Math.min(99, count)),
                hasAny
        ));

        // Fila 5: Navbar (45 = Probabilidades, 49 = Progreso & Pity, 53 = Modo 3D/GUI)
        inv.setItem(45, TextUtil.makeItem(
                null,
                Material.KNOWLEDGE_BOOK,
                "&b✦ Probabilidades & Premios",
                List.of(
                        "&7Consulta las probabilidades exactas",
                        "&7de cada calidad y todos los premios.",
                        "",
                        "&e▶ Click para inspeccionar"
                ),
                1,
                false
        ));

        int epicTh = dm.getEpicPityThreshold();
        int mythicTh = dm.getMythicPityThreshold();
        double epicRatio = (double) data.getPityEpic() / epicTh;
        double mythicRatio = (double) data.getPityMythic() / mythicTh;

        inv.setItem(49, TextUtil.makeItem(
                null,
                Material.NETHER_STAR,
                "&e⚡ Tu Progreso & Garantía Pity",
                List.of(
                        "&7Total abiertos: &f" + data.getTotalOpened(),
                        "&8• &#3CDB10Super: &f" + data.getSuperWon()
                                + " &8| &#1DC8FFRara: &f" + data.getRaraWon()
                                + " &8| &#732AE2Épica: &f" + data.getEpicaWon(),
                        "&8• &#D02626Mítica: &f" + data.getMiticaWon()
                                + " &8| &#EFFF00Divina: &f" + data.getDivinaWon(),
                        "",
                        "&7Pity Épica+: &f" + data.getPityEpic() + "&8/" + epicTh + " " + TextUtil.progressBar(epicRatio, 10, "&#A84EDE"),
                        "&7Pity Mítica+: &f" + data.getPityMythic() + "&8/" + mythicTh + " " + TextUtil.progressBar(mythicRatio, 10, "&#D02626")
                ),
                1,
                false
        ));

        boolean fast = data.isFastGuiMode();
        inv.setItem(53, TextUtil.makeItem(
                null,
                fast ? Material.REPEATER : Material.SPYGLASS,
                "&6⚙ Modo: " + (fast ? "&eRápido (GUI)" : "&aCeremonia 3D"),
                List.of(
                        fast ? "&7Apertura de 4 clicks dentro de menú."
                                : "&7Orbe 3D flotante frente a ti con partículas",
                        fast ? "&7Ideal si abres muchos drops seguidos."
                                : "&7y explosión cinematográfica de premios.",
                        "",
                        "&e▶ Click para cambiar de modo"
                ),
                1,
                !fast
        ));

        player.openInventory(inv);
    }

    public void openOdds(Player player, DropRarity selected) {
        DropManager dm = plugin.getDropManager();
        DropRarity active = selected != null ? selected : DropRarity.SUPER;

        String label = "Premios · " + active.getDisplayName();
        Component title = TextUtil.isBedrockPlayer(player)
                ? Component.text(label, NamedTextColor.DARK_GRAY)
                : TextUtil.centerGuiTitle(ODDS_GLYPH, label);

        OddsHolder holder = new OddsHolder(active);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        DropRarity[] all = DropRarity.values();
        for (int i = 0; i < all.length; i++) {
            DropRarity r = all[i];
            boolean isSel = r == active;
            double pct = dm.getRarityChance(r);
            inv.setItem(2 + i, TextUtil.makeItem(
                    r.getIaOrbId(),
                    r.getFallbackMaterial(),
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
                    isSel
            ));
        }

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

        inv.setItem(45, TextUtil.makeItem(
                "thunder_levels:arrow_back",
                Material.ARROW,
                "&e← Volver a ThunderDrops",
                List.of("&7Regresar a tu menú de apertura"),
                1,
                false
        ));

        PlayerDropData data = dm.getPlayerData(player.getUniqueId());
        inv.setItem(49, TextUtil.makeItem(
                null,
                Material.EXPERIENCE_BOTTLE,
                "&6✦ Sistema Anti-Mala Suerte (Pity)",
                List.of(
                        "&7Cada apertura sin &#732AE2Épica+ &7suma +1.",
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
        if (holder instanceof VaultHolder) {
            boolean inHeroCard = slot >= 0 && slot < 27 && (slot % 9 >= 3 && slot % 9 <= 5);
            if (inHeroCard || slot == 40) {
                plugin.getCeremonyManager().startFromVault(player);
                return;
            }
            if (slot == 45) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                openOdds(player, DropRarity.SUPER);
            } else if (slot == 53) {
                PlayerDropData data = plugin.getDropManager().getPlayerData(player.getUniqueId());
                data.setFastGuiMode(!data.isFastGuiMode());
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.25f);
                openVault(player);
            }
        } else if (holder instanceof OddsHolder) {
            if (slot >= 2 && slot <= 6) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                openOdds(player, DropRarity.fromIndex(slot - 2));
            } else if (slot == 45) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                openVault(player);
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
        private Inventory inv;
        public void setInventory(Inventory inv) { this.inv = inv; }
        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }

    public static final class OddsHolder implements InventoryHolder {
        private final DropRarity selected;
        private Inventory inv;
        public OddsHolder(DropRarity selected) { this.selected = selected; }
        public DropRarity getSelected() { return selected; }
        public void setInventory(Inventory inv) { this.inv = inv; }
        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }
}
