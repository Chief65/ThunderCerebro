package com.thundermc.jobs;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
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

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class FlowstateToolListener extends PacketListenerAbstract {

    private final JobManager jobManager;
    private final Map<Material, ItemMeta> flameMetaCache = new EnumMap<>(Material.class);

    public FlowstateToolListener(JobManager jobManager) {
        super(PacketListenerPriority.NORMAL);
        this.jobManager = jobManager;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.SET_SLOT
                && event.getPacketType() != PacketType.Play.Server.WINDOW_ITEMS) {
            return;
        }

        UUID uuid = event.getUser() != null ? event.getUser().getUUID() : null;
        if (uuid == null) return;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) return;

        PlayerJobData data = jobManager.getData(uuid);
        if (!data.isBoostActive()) return;

        if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
            WrapperPlayServerSetSlot packet = new WrapperPlayServerSetSlot(event);
            com.github.retrooper.packetevents.protocol.item.ItemStack peItem = packet.getItem();
            com.github.retrooper.packetevents.protocol.item.ItemStack replaced = applyFlameVisual(peItem);
            if (replaced != null) {
                packet.setItem(replaced);
            }
        } else if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
            WrapperPlayServerWindowItems packet = new WrapperPlayServerWindowItems(event);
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

        ItemStack bukkit = SpigotConversionUtil.toBukkitItemStack(peItem);
        if (bukkit == null || !isSupportedPickaxe(bukkit.getType())) return null;

        ItemMeta origMeta = bukkit.getItemMeta();
        if (origMeta != null && origMeta.hasCustomModelData()) {
            return null;
        }

        ItemMeta flameTemplate = getFlameTemplateMeta(bukkit.getType());
        if (flameTemplate == null || !flameTemplate.hasCustomModelData()) return null;

        ItemStack visual = bukkit.clone();
        ItemMeta visualMeta = visual.getItemMeta();
        if (visualMeta == null) return null;

        visualMeta.setCustomModelData(flameTemplate.getCustomModelData());
        visual.setItemMeta(visualMeta);
        return SpigotConversionUtil.fromBukkitItemStack(visual);
    }

    private boolean isSupportedPickaxe(Material mat) {
        return switch (mat) {
            case WOODEN_PICKAXE, STONE_PICKAXE, IRON_PICKAXE, GOLDEN_PICKAXE, DIAMOND_PICKAXE, NETHERITE_PICKAXE -> true;
            default -> false;
        };
    }

    private ItemMeta getFlameTemplateMeta(Material mat) {
        ItemMeta cached = flameMetaCache.get(mat);
        if (cached != null) return cached;

        String iaId = "thunder_jobs:" + mat.name().toLowerCase(Locale.ROOT) + "_flame";
        try {
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object stack = customStackClass.getMethod("getInstance", String.class).invoke(null, iaId);
            if (stack != null) {
                ItemStack iaItem = (ItemStack) customStackClass.getMethod("getItemStack").invoke(stack);
                if (iaItem != null && iaItem.hasItemMeta()) {
                    ItemMeta meta = iaItem.getItemMeta();
                    flameMetaCache.put(mat, meta);
                    return meta;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static void triggerTotemLightningPop(ThunderJobsPlugin plugin, Player player) {
        triggerTotemPopById(plugin, player, "thunder_jobs:flowstate_lightning");
    }

    public static void triggerTotemMedalPop(ThunderJobsPlugin plugin, Player player, int grade) {
        String iaId;
        if (grade >= 51) {
            iaId = "thunder_ranks:medal_amatista_11";
        } else {
            int clamped = Math.max(1, Math.min(50, grade));
            int tier = (clamped - 1) / 10;
            int sub = ((clamped - 1) % 10) + 2; // 02..11
            String tierName = switch (tier) {
                case 0 -> "bronce";
                case 1 -> "plata";
                case 2 -> "oro";
                case 3 -> "diamante";
                default -> "esmeralda";
            };
            iaId = String.format("thunder_ranks:medal_%s_%02d", tierName, sub);
        }
        triggerTotemPopById(plugin, player, iaId);
    }

    private static void triggerTotemPopById(ThunderJobsPlugin plugin, Player player, String iaId) {
        if (player == null || !player.isOnline()) return;
        try {
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object stack = customStackClass.getMethod("getInstance", String.class).invoke(null, iaId);
            if (stack == null) return;
            ItemStack item = (ItemStack) customStackClass.getMethod("getItemStack").invoke(stack);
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
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.updateInventory();
                }
            }, 2L);
        } catch (Throwable ignored) {
        }
    }

    private static void stopTotemSound(Player player) {
        player.stopSound(Sound.ITEM_TOTEM_USE);
        for (SoundCategory cat : SoundCategory.values()) {
            player.stopSound(Sound.ITEM_TOTEM_USE, cat);
        }
    }
}
