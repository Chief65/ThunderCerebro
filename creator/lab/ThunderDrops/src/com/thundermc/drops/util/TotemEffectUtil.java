package com.thundermc.drops.util;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.SoundStop;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

/**
 * Dispara la animación nativa de Tótem (EntityStatus 35) con un sprite custom de ItemsAdder
 * de forma 100% client-side vía PacketEvents, sin tocar jamás el inventario real del servidor.
 * Evita cualquier riesgo de dupe o pérdida de escudo/tótem en offhand o mainhand.
 */
public final class TotemEffectUtil {

    private static final int ENTITY_STATUS_TOTEM = 35;
    private static final SoundStop STOP_VANILLA_TOTEM = SoundStop.named(Key.key("minecraft:item.totem.use"));

    private TotemEffectUtil() {}

    /**
     * Reproduce la animación de Tótem usando el ítem ItemsAdder indicado (material TOTEM_OF_UNDYING).
     * Omite silenciosamente en jugadores Bedrock (donde Geyser mostraría un tótem vanilla).
     *
     * @return true si el paquete de Tótem fue enviado al cliente Java.
     */
    public static boolean playCustomTotem(Plugin plugin, Player player, String iaItemId) {
        if (plugin == null || player == null || !player.isOnline()) return false;
        if (iaItemId == null || iaItemId.isBlank()) return false;
        if (TextUtil.isBedrockPlayer(player)) return false;
        if (!Bukkit.getPluginManager().isPluginEnabled("packetevents")) return false;

        ItemStack customTotem = TextUtil.resolveIaItem(iaItemId);
        if (customTotem == null || customTotem.getType() != Material.TOTEM_OF_UNDYING) {
            return false;
        }

        try {
            PlayerInventory inv = player.getInventory();
            ItemStack mainHand = inv.getItemInMainHand();
            boolean mainIsTotem = mainHand != null && mainHand.getType() == Material.TOTEM_OF_UNDYING;

            // El cliente comprueba MAIN_HAND antes que OFF_HAND al procesar EntityStatus(35).
            // Si el jugador lleva un tótem real en mano principal, inyectamos el paquete en ese slot;
            // de lo contrario usamos la offhand (slot 45 en windowId 0).
            int slot = mainIsTotem ? (36 + inv.getHeldItemSlot()) : 45;
            ItemStack original = mainIsTotem ? mainHand.clone() : inv.getItemInOffHand().clone();

            com.github.retrooper.packetevents.protocol.item.ItemStack peFake =
                    SpigotConversionUtil.fromBukkitItemStack(customTotem);
            com.github.retrooper.packetevents.protocol.item.ItemStack peReal =
                    SpigotConversionUtil.fromBukkitItemStack(original);

            var pm = PacketEvents.getAPI().getPlayerManager();
            pm.sendPacket(player, new WrapperPlayServerSetSlot(0, 0, slot, peFake));
            pm.sendPacket(player, new WrapperPlayServerEntityStatus(player.getEntityId(), ENTITY_STATUS_TOTEM));
            pm.sendPacket(player, new WrapperPlayServerSetSlot(0, 0, slot, peReal));

            // Silenciar el sonido metálico vanilla del tótem para que destaque el sonido custom de Lootbox
            player.stopSound(STOP_VANILLA_TOTEM);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.stopSound(STOP_VANILLA_TOTEM);
                }
            }, 1L);
            return true;
        } catch (Throwable ex) {
            plugin.getLogger().warning("[Lootbox] Fallo enviando paquete de Tótem custom: " + ex.getMessage());
            return false;
        }
    }
}
