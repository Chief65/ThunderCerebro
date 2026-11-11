package com.thunderstudios.bosses.gui;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.ActiveBossFight;
import com.thunderstudios.bosses.model.BossDefinition;
import com.thunderstudios.bosses.model.WeeklyPlayerStats;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class BossMenuGUI implements Listener {

    private final ThunderBossesPlugin plugin;
    public static final String TITLE = "§8§l⚡ JEFES DE THUNDERMC ⚡";

    public BossMenuGUI(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, LegacyComponentSerializer.legacySection().deserialize(TITLE));

        // Decoracion con paneles oscuros
        ItemStack blackGlass = createItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        ItemStack orangeGlass = createItem(Material.ORANGE_STAINED_GLASS_PANE, " ");

        for (int i = 0; i < 54; i++) {
            inv.setItem(i, blackGlass);
        }
        int[] borders = new int[]{0, 1, 7, 8, 9, 17, 36, 44, 45, 46, 52, 53};
        for (int slot : borders) {
            inv.setItem(slot, orangeGlass);
        }

        // Obtener jefe principal (Ignis o el primero disponible)
        BossDefinition boss = plugin.getConfigManager().getBoss("ignis");
        if (boss == null && !plugin.getConfigManager().getAllBosses().isEmpty()) {
            boss = plugin.getConfigManager().getAllBosses().iterator().next();
        }

        if (boss != null) {
            // Comprobar si esta en combate
            BossDefinition finalBoss = boss;
            ActiveBossFight activeFight = plugin.getDamageTracker().getActiveFights().stream()
                    .filter(f -> f.getDefinition().getId().equalsIgnoreCase(finalBoss.getId()))
                    .findFirst().orElse(null);

            // 1. Slot 13: Info del Jefe
            ItemStack bossIcon = new ItemStack(Material.WITHER_SKELETON_SKULL);
            ItemMeta bMeta = bossIcon.getItemMeta();
            bMeta.displayName(LegacyComponentSerializer.legacySection().deserialize(boss.getDisplayName()));

            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(LegacyComponentSerializer.legacySection().deserialize(boss.getDescription()));
            lore.add(Component.empty());

            if (activeFight != null && !activeFight.isFinished()) {
                int remSec = activeFight.getRemainingSeconds();
                lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Estado: §a§l⚔ EN COMBATE ACTIVO"));
                lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Salud Restante: §c" + String.format(Locale.US, "%,.0f", activeFight.getHealth()) + " §7/ §c" + String.format(Locale.US, "%,.0f", activeFight.getMaxHealth()) + " ❤"));
                lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Tiempo Límite: §e" + (remSec / 60) + "m " + (remSec % 60) + "s"));
            } else {
                long nextSpawn = plugin.getBossSpawnManager().getNextSpawnTime(boss.getId());
                long diffSec = Math.max(0, (nextSpawn - System.currentTimeMillis()) / 1000L);
                long mins = diffSec / 60;
                long secs = diffSec % 60;
                lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Estado: §e⏳ ESPERANDO INVOCACIÓN"));
                lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Próxima Invocación: §f" + mins + "m " + secs + "s"));
            }

            Location sLoc = boss.getSpawnLocation();
            if (sLoc != null && sLoc.getWorld() != null) {
                lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Ubicación: §e" + sLoc.getWorld().getName() + " §8(§f" + sLoc.getBlockX() + ", " + sLoc.getBlockY() + ", " + sLoc.getBlockZ() + "§8)"));
            }
            lore.add(LegacyComponentSerializer.legacySection().deserialize("§7Vida Máxima: §c" + String.format(Locale.US, "%,.0f", boss.getMaxHealth()) + " ❤"));
            lore.add(Component.empty());
            lore.add(LegacyComponentSerializer.legacySection().deserialize("§6§l🏆 Recompensas por Combate:"));
            lore.add(LegacyComponentSerializer.legacySection().deserialize("  §e🥇 Top 1: §f2x Llaves Alien + $5,000"));
            lore.add(LegacyComponentSerializer.legacySection().deserialize("  §f🥈 Top 2: §f1x Llave Alien + $3,000"));
            lore.add(LegacyComponentSerializer.legacySection().deserialize("  §c🥉 Top 3: §f$1,500"));
            lore.add(LegacyComponentSerializer.legacySection().deserialize("  §7🎖 Top 10: §f$500 | §aParticipación: §f$150"));

            bMeta.lore(lore);
            bMeta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            bossIcon.setItemMeta(bMeta);
            inv.setItem(13, bossIcon);

            // 2. Slot 22: Tu Posicion Semanal
            int seasonId = plugin.getSeasonManager().getCurrentSeasonId();
            WeeklyPlayerStats stats = plugin.getDatabaseManager().getPlayerStats(seasonId, boss.getId(), player.getUniqueId());
            int rankKills = plugin.getDatabaseManager().getPlayerRankKills(seasonId, boss.getId(), player.getUniqueId());
            int rankDamage = plugin.getDatabaseManager().getPlayerRankDamage(seasonId, boss.getId(), player.getUniqueId());

            ItemStack statsItem = new ItemStack(Material.BOOK);
            ItemMeta sMeta = statsItem.getItemMeta();
            sMeta.displayName(LegacyComponentSerializer.legacySection().deserialize("§e§l📊 TU ESTADÍSTICA SEMANAL"));

            List<Component> sLore = new ArrayList<>();
            sLore.add(Component.empty());
            sLore.add(LegacyComponentSerializer.legacySection().deserialize("§7Temporada Activa: §e#" + seasonId));
            sLore.add(LegacyComponentSerializer.legacySection().deserialize("§7Tus Asesinatos: §a" + stats.getKills() + " bajas §8(" + (rankKills > 0 ? "§eRank #" + rankKills : "§7Sin rank") + "§8)"));
            sLore.add(LegacyComponentSerializer.legacySection().deserialize("§7Tu Daño Infligido: §c" + String.format(Locale.US, "%,.0f", stats.getTotalDamage()) + " DMG §8(" + (rankDamage > 0 ? "§eRank #" + rankDamage : "§7Sin rank") + "§8)"));
            sLore.add(Component.empty());
            sLore.add(LegacyComponentSerializer.legacySection().deserialize("§8Los 10 mejores se llevan llaves y dinero semanalmente."));

            sMeta.lore(sLore);
            statsItem.setItemMeta(sMeta);
            inv.setItem(22, statsItem);
        }

        // 3. Slot 31: Buzon de Recompensas
        int pending = plugin.getMailboxManager().getUnclaimedCount(player.getUniqueId());
        ItemStack mailbox = new ItemStack(pending > 0 ? Material.CHEST : Material.ENDER_CHEST);
        ItemMeta mMeta = mailbox.getItemMeta();
        mMeta.displayName(LegacyComponentSerializer.legacySection().deserialize("&#FEEB00&l📬 BUZÓN DE RECOMPENSAS"));

        List<Component> mLore = new ArrayList<>();
        mLore.add(Component.empty());
        if (pending > 0) {
            mLore.add(LegacyComponentSerializer.legacySection().deserialize("§a¡Tienes §e" + pending + " §arecompensas pendientes por reclamar!"));
        } else {
            mLore.add(LegacyComponentSerializer.legacySection().deserialize("§7No tienes premios pendientes en tu buzón."));
        }
        mLore.add(Component.empty());
        mLore.add(LegacyComponentSerializer.legacySection().deserialize("§e▶ Clic izquierdo para abrir tu buzón"));

        mMeta.lore(mLore);
        mailbox.setItemMeta(mMeta);
        inv.setItem(31, mailbox);

        // Slot 49: Salir
        ItemStack exitItem = createItem(Material.BARRIER, "§c§lCerrar");
        inv.setItem(49, exitItem);

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 1.0f, 1.0f);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!event.getView().title().equals(LegacyComponentSerializer.legacySection().deserialize(TITLE))) return;

        event.setCancelled(true);
        int slot = event.getRawSlot();

        if (slot == 31) {
            // Abrir buzon
            plugin.getMailboxGUI().open(player);
        } else if (slot == 49) {
            player.closeInventory();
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
