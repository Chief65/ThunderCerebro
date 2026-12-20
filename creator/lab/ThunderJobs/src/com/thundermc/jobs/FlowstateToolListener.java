package com.thundermc.jobs;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.item.type.ItemType;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FlowstateToolListener extends PacketListenerAbstract {

    private final JobManager jobManager;
    private final Map<Material, Optional<Integer>> flameCmdCache = new ConcurrentHashMap<>();

    private static volatile boolean iaChecked = false;
    private static volatile Method iaGetInstance;
    private static volatile Method iaGetItemStack;

    public FlowstateToolListener(JobManager jobManager) {
        super(PacketListenerPriority.NORMAL);
        this.jobManager = jobManager;
    }

    public void preloadFlameTemplates() {
        flameCmdCache.clear();
        for (Material mat : new Material[]{
                Material.WOODEN_PICKAXE, Material.STONE_PICKAXE, Material.IRON_PICKAXE,
                Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE}) {
            resolveFlameCmd(mat);
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.SET_SLOT
                && event.getPacketType() != PacketType.Play.Server.WINDOW_ITEMS) {
            return;
        }

        UUID uuid = event.getUser() != null ? event.getUser().getUUID() : null;
        if (uuid == null) return;

        // Read-only volatile check — zero HashMap mutation or Bukkit API call on Netty thread
        if (!jobManager.isPlayerBoostActive(uuid)) return;

        if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
            WrapperPlayServerSetSlot packet = new WrapperPlayServerSetSlot(event);
            if (packet.getWindowId() != 0) return; // Solo inventario del jugador, nunca cofres/menus
            com.github.retrooper.packetevents.protocol.item.ItemStack replaced = applyFlameVisual(packet.getItem());
            if (replaced != null) {
                packet.setItem(replaced);
            }
        } else if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
            WrapperPlayServerWindowItems packet = new WrapperPlayServerWindowItems(event);
            if (packet.getWindowId() != 0) return; // Solo inventario del jugador
            List<com.github.retrooper.packetevents.protocol.item.ItemStack> items = packet.getItems();
            boolean changed = false;
            for (int i = 0; i < items.size(); i++) {
                com.github.retrooper.packetevents.protocol.item.ItemStack replaced = applyFlameVisual(items.get(i));
                if (replaced != null) {
                    items.set(i, replaced);
                    changed = true;
                }
            }
            if (changed) {
                packet.setItems(items);
            }
            com.github.retrooper.packetevents.protocol.item.ItemStack carried = applyFlameVisual(packet.getCarriedItem().orElse(null));
            if (carried != null) {
                packet.setCarriedItem(carried);
            }
        }
    }

    private com.github.retrooper.packetevents.protocol.item.ItemStack applyFlameVisual(
            com.github.retrooper.packetevents.protocol.item.ItemStack peItem) {
        if (peItem == null || peItem.isEmpty()) return null;

        // Fast pre-check before expensive Bukkit/NMS conversion (skips ~98% of items)
        Material pickaxeMat = toPickaxeMaterial(peItem.getType());
        if (pickaxeMat == null) return null;

        Optional<Integer> cmdOpt = flameCmdCache.get(pickaxeMat);
        if (cmdOpt == null || cmdOpt.isEmpty()) return null;

        ItemStack bukkit = SpigotConversionUtil.toBukkitItemStack(peItem);
        if (bukkit == null) return null;

        ItemMeta origMeta = bukkit.getItemMeta();
        if (origMeta != null && origMeta.hasCustomModelData()) {
            return null;
        }

        ItemStack visual = bukkit.clone();
        ItemMeta visualMeta = visual.getItemMeta();
        if (visualMeta == null) return null;

        visualMeta.setCustomModelData(cmdOpt.get());
        visual.setItemMeta(visualMeta);
        return SpigotConversionUtil.fromBukkitItemStack(visual);
    }

    private Material toPickaxeMaterial(ItemType type) {
        if (type == null) return null;
        if (type == ItemTypes.NETHERITE_PICKAXE) return Material.NETHERITE_PICKAXE;
        if (type == ItemTypes.DIAMOND_PICKAXE) return Material.DIAMOND_PICKAXE;
        if (type == ItemTypes.IRON_PICKAXE) return Material.IRON_PICKAXE;
        if (type == ItemTypes.GOLDEN_PICKAXE) return Material.GOLDEN_PICKAXE;
        if (type == ItemTypes.STONE_PICKAXE) return Material.STONE_PICKAXE;
        if (type == ItemTypes.WOODEN_PICKAXE) return Material.WOODEN_PICKAXE;
        return null;
    }

    private void resolveFlameCmd(Material mat) {
        String iaId = "thunder_jobs:" + mat.name().toLowerCase(Locale.ROOT) + "_flame";
        ItemStack iaItem = resolveIaStack(iaId);
        if (iaItem != null && iaItem.hasItemMeta()) {
            ItemMeta meta = iaItem.getItemMeta();
            if (meta != null && meta.hasCustomModelData()) {
                flameCmdCache.put(mat, Optional.of(meta.getCustomModelData()));
                return;
            }
        }
        flameCmdCache.put(mat, Optional.empty());
    }

    private static ItemStack resolveIaStack(String iaId) {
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
        if (iaGetInstance == null || iaGetItemStack == null) return null;
        try {
            Object stack = iaGetInstance.invoke(null, iaId);
            if (stack != null) {
                Object raw = iaGetItemStack.invoke(stack);
                if (raw instanceof ItemStack is && !is.getType().isAir()) {
                    return is;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void triggerTotemLightningPop(ThunderJobsPlugin plugin, Player player) {
        triggerTotemPopById(plugin, player, "thunder_jobs:flowstate_lightning");
    }

    public static void triggerTotemMedalPop(ThunderJobsPlugin plugin, Player player, int grade) {
        String iaId;
        if (grade >= 10) {
            iaId = "thunder_ranks:medal_amatista_11";
        } else {
            int clamped = Math.max(1, Math.min(9, grade));
            int tier = (clamped - 1) / 3;
            int sub = ((clamped - 1) % 3) + 2; // 02..04
            String tierName = switch (tier) {
                case 0 -> "bronce";
                case 1 -> "plata";
                default -> "oro";
            };
            iaId = String.format("thunder_ranks:medal_%s_%02d", tierName, sub);
        }
        triggerTotemPopById(plugin, player, iaId);
    }

    private static void triggerTotemPopById(ThunderJobsPlugin plugin, Player player, String iaId) {
        if (player == null || !player.isOnline()) return;
        try {
            ItemStack item = resolveIaStack(iaId);
            if (item == null || item.getType().isAir()) return;

            var peManager = PacketEvents.getAPI().getPlayerManager();
            var peItem = SpigotConversionUtil.fromBukkitItemStack(item);
            peManager.sendPacket(player, new WrapperPlayServerSetSlot(0, 0, 45, peItem));
            peManager.sendPacket(player, new WrapperPlayServerEntityStatus(player.getEntityId(), 35));
            stopTotemSound(player);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    stopTotemSound(player);
                    player.updateInventory();
                }
            }, 1L);
        } catch (Throwable ignored) {
        }
    }

    private static void stopTotemSound(Player player) {
        player.stopSound(Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS);
        player.stopSound(Sound.ITEM_TOTEM_USE, SoundCategory.MASTER);
    }
}
