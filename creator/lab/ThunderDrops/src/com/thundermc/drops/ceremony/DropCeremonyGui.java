package com.thundermc.drops.ceremony;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
import com.thundermc.drops.model.PendingDrop;
import com.thundermc.drops.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Ceremonia interactiva de 4 toques en inventario (27 slots) para jugadores Bedrock
 * o jugadores Java con Modo Rápido activado.
 */
public class DropCeremonyGui implements Listener {

    private final ThunderDropsPlugin plugin;

    public DropCeremonyGui(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    public void openCeremony(Player player, PendingDrop pending) {
        CeremonyHolder holder = new CeremonyHolder(pending);
        Component title = Component.text("⚡ ThunderDrop (0/4)", NamedTextColor.DARK_GRAY);
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);
        renderState(inv, holder);
        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.65f, 1.35f);
    }

    private void renderState(Inventory inv, CeremonyHolder holder) {
        inv.clear();
        DropRarity rarity = holder.getCurrentRarity();
        Material glass = glassForRarity(rarity);

        ItemStack border = TextUtil.makeItem(null, glass, " ", List.of(), 1, false);
        for (int i = 0; i < 27; i++) {
            if (i != 13 && i != 22) {
                inv.setItem(i, border);
            }
        }

        if (!holder.isCompleted()) {
            int tap = holder.getTapCount();
            StringBuilder pips = new StringBuilder("&e⚡ ");
            for (int i = 0; i < 4; i++) {
                pips.append(i < tap ? rarity.getLegacyColor() + "● " : "&8○ ");
            }
            ItemStack orb = TextUtil.makeItem(
                    rarity.getIaOrbId(),
                    rarity.getFallbackMaterial(),
                    rarity.getLegacyColor() + "&lThunderDrop " + rarity.getDisplayName() + " &8(" + tap + "/4)",
                    List.of(
                            " " + rarity.getCanonicalLoreLine(),
                            "",
                            "&7Progreso: " + pips.toString().trim(),
                            "",
                            tap == 3 ? "&6&l▶ ¡CLICK PARA ABRIR!" : "&e&l▶ ¡CLICK PARA TOCAR!"
                    ),
                    1,
                    tap > 0 || rarity.getIndex() >= DropRarity.EPICA.getIndex()
            );
            inv.setItem(13, orb);
            inv.setItem(22, TextUtil.makeItem(null, Material.GRAY_STAINED_GLASS_PANE, "&7Toca el orbe central (" + tap + "/4)", List.of(), 1, false));
        } else {
            DropReward reward = holder.getPending().reward();
            ItemStack rewardItem = TextUtil.makeItem(
                    reward.iaIconId(),
                    reward.iconMaterial(),
                    "&a&l¡PREMIO OBTENIDO!",
                    List.of(
                            " " + rarity.getCanonicalLoreLine(),
                            "",
                            "&f" + reward.displayName(),
                            "",
                            "&7Entregado directamente a tu cuenta."
                    ),
                    1,
                    true
            );
            inv.setItem(13, rewardItem);

            inv.setItem(22, TextUtil.makeItem(
                    "thunder_drops:drop_super",
                    Material.NETHER_STAR,
                    "&e⚡ Volver a la Bóveda",
                    List.of("&7Click para abrir otro ThunderDrop"),
                    1,
                    false
            ));
        }
    }

    private Material glassForRarity(DropRarity rarity) {
        return switch (rarity) {
            case SUPER -> Material.LIME_STAINED_GLASS_PANE;
            case RARA -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case EPICA -> Material.PURPLE_STAINED_GLASS_PANE;
            case MITICA -> Material.RED_STAINED_GLASS_PANE;
            case DIVINA -> Material.YELLOW_STAINED_GLASS_PANE;
        };
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof CeremonyHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        if (!holder.isCompleted()) {
            if (slot != 13) return;
            long now = System.currentTimeMillis();
            if (now - holder.getLastTapMs() < 160L) return;
            holder.setLastTapMs(now);

            DropRarity prev = holder.getCurrentRarity();
            int nextTap = holder.incrementTap();
            DropRarity next = holder.getCurrentRarity();
            boolean upgraded = next.getIndex() > prev.getIndex();

            if (nextTap < 4) {
                if (upgraded) {
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.85f, 1.35f);
                } else {
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_HIT, SoundCategory.PLAYERS, 0.9f, 0.85f + nextTap * 0.2f);
                }
                renderState(e.getInventory(), holder);
            } else {
                holder.markCompleted();
                plugin.getDropManager().completeOpening(player, holder.getPending());
                player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 0.85f, 1.2f);
                if (next.getIndex() >= DropRarity.MITICA.getIndex()) {
                    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.0f);
                }
                renderState(e.getInventory(), holder);
            }
        } else if (slot == 22) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
            player.closeInventory();
            plugin.getDropsGui().openVault(player);
            plugin.getCeremonyManager().checkNextQueuedImmediate(player);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof CeremonyHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof CeremonyHolder holder)) return;
        if (!holder.isCompleted() && e.getPlayer() instanceof Player player) {
            holder.markCompleted();
            plugin.getDropManager().completeOpening(player, holder.getPending());
            plugin.getCeremonyManager().checkNextQueuedImmediate(player);
        } else if (holder.isCompleted() && e.getPlayer() instanceof Player player) {
            plugin.getCeremonyManager().checkNextQueuedImmediate(player);
        }
    }

    public static final class CeremonyHolder implements InventoryHolder {
        private final PendingDrop pending;
        private Inventory inv;
        private int tapCount = 0;
        private long lastTapMs = 0L;
        private boolean completed = false;

        public CeremonyHolder(PendingDrop pending) {
            this.pending = pending;
        }

        public PendingDrop getPending() { return pending; }
        public int getTapCount() { return tapCount; }
        public int incrementTap() { return ++tapCount; }
        public DropRarity getCurrentRarity() { return pending.tapSteps()[Math.min(4, tapCount)]; }
        public long getLastTapMs() { return lastTapMs; }
        public void setLastTapMs(long ms) { this.lastTapMs = ms; }
        public boolean isCompleted() { return completed; }
        public void markCompleted() { this.completed = true; }
        public void setInventory(Inventory inv) { this.inv = inv; }

        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }
}
