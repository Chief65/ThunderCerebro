package com.thundermc.levels.util;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

public final class TotemEffectUtil {

    private static final int PLAYER_OFFHAND_SLOT = 45;
    private static final int TOTEM_ENTITY_STATUS = 35;

    private TotemEffectUtil() {}

    public static void playLevelUpCelebration(Plugin plugin, Player player, String tierId, int stage) {
        if (player == null || !player.isOnline()) return;

        // 1. Toast Challenge Complete + voz grave "Subida de nivel" (tras el estruendo inicial del tótem)
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 0.8f, 1.0f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.playSound(player.getLocation(), "thundermc_sb:level_up_voice", SoundCategory.MASTER, 1.0f, 1.0f);
            }
        }, 12L);

        // 2. Animación estilo Tótem por paquetes usando la medalla del rango (cero riesgo de dupe)
        if (!Bukkit.getPluginManager().isPluginEnabled("packetevents")) return;

        ItemStack medalItem = createMedalTotemItem(tierId, stage);
        ItemStack realOffHand = player.getInventory().getItemInOffHand();

        try {
            var peMedal = SpigotConversionUtil.fromBukkitItemStack(medalItem);
            var peReal = SpigotConversionUtil.fromBukkitItemStack(realOffHand);
            var playerManager = PacketEvents.getAPI().getPlayerManager();

            playerManager.sendPacket(player, new WrapperPlayServerSetSlot(0, 0, PLAYER_OFFHAND_SLOT, peMedal));
            playerManager.sendPacket(player, new WrapperPlayServerEntityStatus(player.getEntityId(), TOTEM_ENTITY_STATUS));

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                var currentReal = SpigotConversionUtil.fromBukkitItemStack(player.getInventory().getItemInOffHand());
                playerManager.sendPacket(player, new WrapperPlayServerSetSlot(0, 0, PLAYER_OFFHAND_SLOT,
                        currentReal != null ? currentReal : peReal));
            }, 1L);
        } catch (Throwable ignored) {
        }
    }

    private static ItemStack createMedalTotemItem(String tierId, int stage) {
        if (tierId != null && !"maestro".equalsIgnoreCase(tierId)) {
            int clampedStage = Math.max(1, Math.min(10, stage));
            String medalId = String.format("thunder_ranks:medal_%s_%02d", tierId.toLowerCase(), clampedStage + 1);
            try {
                Class<?> csClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
                Object customStack = csClass.getMethod("getInstance", String.class).invoke(null, medalId);
                if (customStack != null) {
                    Object stack = csClass.getMethod("getItemStack").invoke(customStack);
                    if (stack instanceof ItemStack is) {
                        return is;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return new ItemStack(Material.TOTEM_OF_UNDYING);
    }
}
