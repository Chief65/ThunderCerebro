package com.thundermc.homes.manager;

import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.gui.HomesGui;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class GuiAnimationManager {

    private static final int[] ANIMATION_SEQUENCE = {
            // Fila 1: Progresión (Slots 10 al 16)
            10, 11, 12, 13, 14, 15, 16,
            // Fila 2: VIP (Slots 19 al 25)
            19, 20, 21, 22, 23, 24, 25,
            // Fila 3: VIP+ (Slots 28 al 34)
            28, 29, 30, 31, 32, 33, 34,
            // Fila 4: MVP (Slots 37 al 43)
            37, 38, 39, 40, 41, 42, 43
    };

    private final ThunderHomes plugin;
    private final Set<UUID> animatingPlayers = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<UUID, BukkitTask> activeTasks = new ConcurrentHashMap<>();

    public GuiAnimationManager(ThunderHomes plugin) {
        this.plugin = plugin;
    }

    public void openAnimated(Player player) {
        cancelAnimation(player.getUniqueId());

        boolean enabled = plugin.getConfig().getBoolean("animation.enabled", true);
        HomesGui gui = new HomesGui(plugin, player);

        if (!enabled) {
            gui.applyAllHomesToInventory();
            player.openInventory(gui.getInventory());
            return;
        }

        // Abre el inventario con los márgenes, bordes e indicadores ya colocados
        Inventory inv = gui.getInventory();
        player.openInventory(inv);
        animatingPlayers.add(player.getUniqueId());

        Map<Integer, ItemStack> homeItems = gui.getComputedHomeItems();
        boolean playSounds = plugin.getConfig().getBoolean("animation.sound-effects", true);
        int tickDelay = Math.max(1, plugin.getConfig().getInt("animation.tick-delay", 1));

        BukkitTask task = new BukkitRunnable() {
            int index = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.getOpenInventory().getTopInventory() != inv) {
                    cancelAnimation(player.getUniqueId());
                    cancel();
                    return;
                }

                if (index < ANIMATION_SEQUENCE.length) {
                    int slot = ANIMATION_SEQUENCE[index];
                    ItemStack item = homeItems.get(slot);
                    if (item != null && slot < inv.getSize()) {
                        inv.setItem(slot, item);
                    }

                    if (playSounds) {
                        float pitch = 0.8f + (1.2f * ((float) index / ANIMATION_SEQUENCE.length));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.45f, pitch);
                    }

                    index++;
                } else {
                    // Animación completada
                    if (playSounds) {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.8f);
                    }
                    animatingPlayers.remove(player.getUniqueId());
                    activeTasks.remove(player.getUniqueId());
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, tickDelay);

        activeTasks.put(player.getUniqueId(), task);
    }

    public boolean isAnimating(UUID uuid) {
        return animatingPlayers.contains(uuid);
    }

    public void cancelAnimation(UUID uuid) {
        animatingPlayers.remove(uuid);
        BukkitTask task = activeTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }
}
