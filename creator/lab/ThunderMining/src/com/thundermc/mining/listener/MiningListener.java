package com.thundermc.mining.listener;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.config.MiningEventConfig;
import com.thundermc.mining.config.MiningNodeType;
import com.thundermc.mining.manager.MiningEventManager;
import com.thundermc.mining.manager.NodeInstance;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class MiningListener implements Listener {

    private final ThunderMiningPlugin plugin;

    public MiningListener(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Location loc = block.getLocation();
        NodeInstance node = plugin.getMiningManager().getNode(loc);
        if (node == null) return;

        Player player = event.getPlayer();
        MiningNodeType type = plugin.getConfigManager().getType(node.getTypeId());
        if (type == null) return;

        // Si el admin está en Creativo agachado (shift) puede romper y eliminar el nodo
        if (player.getGameMode() == GameMode.CREATIVE && player.isSneaking() && player.hasPermission("thundermining.admin")) {
            plugin.getMiningManager().unregisterNode(loc);
            plugin.getMiningManager().saveNodesAsync();
            player.sendMessage(ItemBuilder.color("&#FEEB00&lMINERIA &8» &cNodo eliminado manualmente."));
            return;
        }

        // Si está en cooldown (bedrock), cancelar siempre
        if (node.isOnCooldown() || block.getType() == type.cooldownMaterial()) {
            event.setCancelled(true);
            String cdMsg = plugin.getConfigManager().getActionbarCooldown();
            if (cdMsg != null && !cdMsg.isEmpty()) {
                player.sendActionBar(ItemBuilder.color(
                        cdMsg.replace("%seconds%", String.valueOf(Math.max(1, node.getRemainingSeconds())))
                ));
            }
            return;
        }

        // Bypass de WorldGuard y protecciones para nodos activos
        event.setCancelled(true);
        event.setDropItems(false);
        event.setExpToDrop(0);

        MiningEventManager.NodeOverlay overlay = plugin.getEventManager().consumeOverlay(node.key());
        MiningEventConfig activeEv = plugin.getEventManager().getActiveEvent();

        if (overlay == MiningEventManager.NodeOverlay.BOMB && activeEv != null) {
            Location center = loc.clone().add(0.5, 0.5, 0.5);
            player.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
            player.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
            if (activeEv.bombDamage() > 0) {
                player.damage(activeEv.bombDamage());
            }
            player.sendActionBar(ItemBuilder.color("&c💥 ¡Has picado una BOMBA!"));
            plugin.getMiningManager().triggerCooldown(node, type);
            return;
        }

        if (overlay == MiningEventManager.NodeOverlay.SPECIAL && activeEv != null) {
            int sMin = activeEv.specialMinAmount();
            int sMax = activeEv.specialMaxAmount();
            int sAmount = (sMin >= sMax) ? sMin : ThreadLocalRandom.current().nextInt(sMin, sMax + 1);
            ItemStack reward = activeEv.specialReward().clone();
            reward.setAmount(sAmount);

            Map<Integer, ItemStack> leftover = player.getInventory().addItem(reward);
            if (!leftover.isEmpty()) {
                for (ItemStack extra : leftover.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), extra);
                }
            }
            player.playSound(loc.clone().add(0.5, 0.5, 0.5), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.2f);
            player.sendActionBar(ItemBuilder.color("&#FFD031&l✦ TESORO &8» &f+" + sAmount + "x " + ItemBuilder.plainName(reward)));
            plugin.getMiningManager().triggerCooldown(node, type);
            return;
        }

        // Calcular cantidad (+ multiplicador de evento si aplica) y entregar drop directo al inventario
        int min = type.minAmount();
        int max = type.maxAmount();
        int baseAmount = (min >= max) ? min : ThreadLocalRandom.current().nextInt(min, max + 1);
        int multiplier = plugin.getEventManager().getActiveMultiplier();
        int amount = baseAmount * multiplier;

        ItemStack drop = type.dropTemplate().clone();
        drop.setAmount(amount);

        Map<Integer, ItemStack> leftover = player.getInventory().addItem(drop);
        if (!leftover.isEmpty()) {
            for (ItemStack extra : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), extra);
            }
            String fullMsg = plugin.getConfigManager().getInventoryFullMessage();
            if (fullMsg != null && !fullMsg.isEmpty()) {
                player.sendMessage(ItemBuilder.color(fullMsg));
            }
        }

        // Sonidos satisfactorios
        for (MiningNodeType.SoundSpec ss : type.sounds()) {
            float pitch = ss.pitchMin();
            if (ss.pitchMax() > ss.pitchMin()) {
                pitch = ss.pitchMin() + ThreadLocalRandom.current().nextFloat() * (ss.pitchMax() - ss.pitchMin());
            }
            player.playSound(loc.clone().add(0.5, 0.5, 0.5), ss.sound(), ss.volume(), pitch);
        }

        // ActionBar de recompensa
        String dropMsg = plugin.getConfigManager().getActionbarDrop();
        if (dropMsg != null && !dropMsg.isEmpty()) {
            String formatted = dropMsg
                    .replace("%amount%", String.valueOf(amount))
                    .replace("%item_name%", ItemBuilder.plainName(drop));
            player.sendActionBar(ItemBuilder.color(formatted));
        }

        // Convertir a cooldown (bedrock)
        plugin.getMiningManager().triggerCooldown(node, type);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> plugin.getMiningManager().getNode(b.getLocation()) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> plugin.getMiningManager().getNode(b.getLocation()) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) {
            if (plugin.getMiningManager().getNode(b.getLocation()) != null) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) {
            if (plugin.getMiningManager().getNode(b.getLocation()) != null) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
