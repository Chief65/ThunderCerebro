package com.thundermc.drops.ceremony;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.model.DropTier;
import com.thundermc.drops.model.PendingDrop;
import com.thundermc.drops.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Orquestador de aperturas de Lootboxes (ceremonia 2D animada dentro de menú).
 * Soporta los 6 tipos acumulables en Bóveda (Super, Rara, Épica, Mítica, Divina y Jefes)
 * más aperturas inmediatas y consumo de cofres físicos con Click Derecho.
 */
public class DropCeremonyManager implements Listener {

    private final ThunderDropsPlugin plugin;
    private final Map<UUID, Queue<DropTier>> immediateQueue = new ConcurrentHashMap<>();

    public DropCeremonyManager(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isInCeremony(UUID uuid) {
        return plugin.getCeremonyGui().isInCeremony(uuid);
    }

    public int getQueuedCount(UUID uuid) {
        Queue<DropTier> q = immediateQueue.get(uuid);
        return q != null ? q.size() : 0;
    }

    /**
     * Abre la primera Lootbox disponible en la Bóveda (priorizando Super, luego el resto).
     */
    public boolean startAnyFromVault(Player player) {
        if (player == null || !player.isOnline()) return false;
        var data = plugin.getDropManager().getPlayerData(player.getUniqueId());
        for (DropTier tier : DropTier.values()) {
            if (data.getCount(tier) > 0) {
                return startFromVault(player, tier);
            }
        }
        player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix() + "&cNo tienes Lootboxes en tu Bóveda."));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
        return false;
    }

    /**
     * Abre 1 Lootbox del tipo indicado consumida atómicamente de la Bóveda.
     */
    public boolean startFromVault(Player player, DropTier tier) {
        if (player == null || !player.isOnline()) return false;
        DropTier eff = tier != null ? tier : DropTier.SUPER;
        if (isInCeremony(player.getUniqueId())) {
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix() + "&eYa tienes una apertura en curso."));
            return false;
        }

        PendingDrop pending = plugin.getDropManager().beginOpeningFromVault(player, eff);
        if (pending == null) {
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix()
                    + "&cNo tienes " + eff.getColor() + eff.getDisplayName() + " &cen tu Bóveda."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        plugin.getCeremonyGui().openCeremony(player, pending);
        return true;
    }

    /**
     * Apertura INMEDIATA de una Lootbox (para /lbadmin open o cofres físicos).
     */
    public void startImmediate(Player player, DropTier tier) {
        if (player == null || !player.isOnline()) return;
        DropTier eff = tier != null ? tier : DropTier.SUPER;
        UUID uuid = player.getUniqueId();

        if (isInCeremony(uuid)) {
            immediateQueue.computeIfAbsent(uuid, k -> new ConcurrentLinkedQueue<>()).add(eff);
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix()
                    + "&e¡" + eff.getColor() + eff.getDisplayName()
                    + " &een cola! Se abrirá automáticamente al terminar la actual."));
            return;
        }

        PendingDrop pending = plugin.getDropManager().beginImmediateOpening(player, eff);
        plugin.getCeremonyGui().openCeremony(player, pending);
    }

    public boolean launchNextQueuedImmediate(Player player) {
        if (player == null || !player.isOnline()) return false;
        Queue<DropTier> q = immediateQueue.get(player.getUniqueId());
        if (q == null || q.isEmpty()) return false;
        DropTier next = q.poll();
        if (next == null) return false;
        PendingDrop pending = plugin.getDropManager().beginImmediateOpening(player, next);
        plugin.getCeremonyGui().openCeremony(player, pending);
        return true;
    }

    public void checkNextQueuedImmediate(Player player) {
        if (player == null || !player.isOnline()) return;
        Queue<DropTier> q = immediateQueue.get(player.getUniqueId());
        if (q == null || q.isEmpty()) return;
        DropTier next = q.poll();
        if (next != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !isInCeremony(player.getUniqueId())) {
                    startImmediate(player, next);
                }
            }, 4L);
        }
    }

    public void shutdown() {
        immediateQueue.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!e.getAction().name().startsWith("RIGHT_CLICK")) return;
        if (e.getItem() == null) return;

        DropTier tier = plugin.getDropManager().readPhysicalDropTier(e.getItem());
        if (tier == null) return;

        e.setCancelled(true);
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getAmount() > 1) {
            hand.setAmount(hand.getAmount() - 1);
        } else {
            p.getInventory().setItemInMainHand(null);
        }
        startImmediate(p, tier);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        plugin.getCeremonyGui().handleQuit(e.getPlayer());
        Queue<DropTier> q = immediateQueue.remove(uuid);
        if (q != null) {
            for (DropTier tier : q) {
                plugin.getDropManager().beginImmediateOpening(e.getPlayer(), tier);
            }
        }
    }
}
