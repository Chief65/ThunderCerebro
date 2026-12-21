package com.thundermc.crateeffects.preview;

import com.thundermc.crateeffects.CrateEffects;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import su.nightexpress.excellentcrates.crate.menu.PreviewMenu;
import su.nightexpress.nightcore.ui.menu.Menu;
import su.nightexpress.nightcore.ui.menu.MenuRegistry;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PreviewAnimationManager {

    private static final Field REWARD_SLOTS_FIELD;
    private static final int[] FALLBACK_REWARD_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };

    static {
        Field f = null;
        try {
            f = PreviewMenu.class.getDeclaredField("rewardSlots");
            f.setAccessible(true);
        } catch (Throwable t) {
            // Ignorado, se usará el array de fallback
        }
        REWARD_SLOTS_FIELD = f;
    }

    private static class ActiveAnimation {
        final Inventory inventory;
        final Map<Integer, ItemStack> rewardItems;

        ActiveAnimation(Inventory inventory, Map<Integer, ItemStack> rewardItems) {
            this.inventory = inventory;
            this.rewardItems = rewardItems;
        }
    }

    private final CrateEffects plugin;
    private final Set<UUID> animatingPlayers = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<UUID, BukkitTask> activeTasks = new ConcurrentHashMap<>();
    private final Map<UUID, ActiveAnimation> activeAnimations = new ConcurrentHashMap<>();

    public PreviewAnimationManager(CrateEffects plugin) {
        this.plugin = plugin;
    }

    public void handleInventoryOpen(Player player) {
        if (player == null || !player.isOnline()) return;

        if (!plugin.getEffectConfig().isPreviewAnimationEnabled()) {
            return;
        }
        if (isBedrockPlayer(player)) {
            return;
        }

        InventoryView view = player.getOpenInventory();
        if (view == null) return;

        Inventory topInv = view.getTopInventory();
        if (topInv == null) return;

        // Comprobar si el menú activo en nightcore corresponde al PreviewMenu de ExcellentCrates
        Menu menu = MenuRegistry.getMenu(player);
        if (!(menu instanceof PreviewMenu previewMenu)) {
            return;
        }

        cancelAnimation(player.getUniqueId());

        int[] configuredSlots = getRewardSlots(previewMenu);
        if (configuredSlots == null || configuredSlots.length == 0) {
            configuredSlots = FALLBACK_REWARD_SLOTS;
        }

        List<Integer> slotsToAnimate = new ArrayList<>();
        Map<Integer, ItemStack> rewardItems = new LinkedHashMap<>();

        // Identificar y almacenar las recompensas colocadas en la vista actual
        for (int slot : configuredSlots) {
            if (slot >= 0 && slot < topInv.getSize()) {
                ItemStack item = topInv.getItem(slot);
                if (item != null && !item.getType().isAir()) {
                    slotsToAnimate.add(slot);
                    rewardItems.put(slot, item.clone());
                    // Vaciamos el slot temporalmente para la animación de revelación
                    topInv.setItem(slot, null);
                }
            }
        }

        if (slotsToAnimate.isEmpty()) {
            return;
        }

        UUID uuid = player.getUniqueId();
        animatingPlayers.add(uuid);
        activeAnimations.put(uuid, new ActiveAnimation(topInv, rewardItems));

        boolean playSounds = plugin.getEffectConfig().isPreviewAnimationSounds();
        float chimeVol = plugin.getEffectConfig().getPreviewAnimationChimeVolume();
        float bellVol = plugin.getEffectConfig().getPreviewAnimationBellVolume();
        int tickDelay = Math.max(1, plugin.getEffectConfig().getPreviewAnimationTickDelay());
        int totalItems = slotsToAnimate.size();

        BukkitTask task = new BukkitRunnable() {
            int index = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.getOpenInventory().getTopInventory() != topInv) {
                    cancelAnimation(uuid);
                    cancel();
                    return;
                }

                if (index < totalItems) {
                    int slot = slotsToAnimate.get(index);
                    ItemStack item = rewardItems.get(slot);
                    if (item != null && slot < topInv.getSize()) {
                        topInv.setItem(slot, item);
                    }

                    if (playSounds) {
                        float pitch = 0.8f + (1.2f * ((float) index / Math.max(1, totalItems)));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, chimeVol, pitch);
                    }

                    index++;
                } else {
                    // Animación completada satisfactoriamente
                    if (playSounds) {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, bellVol, 1.8f);
                    }
                    animatingPlayers.remove(uuid);
                    activeTasks.remove(uuid);
                    activeAnimations.remove(uuid);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, tickDelay);

        activeTasks.put(uuid, task);
    }

    private int[] getRewardSlots(PreviewMenu previewMenu) {
        if (REWARD_SLOTS_FIELD != null) {
            try {
                int[] slots = (int[]) REWARD_SLOTS_FIELD.get(previewMenu);
                if (slots != null && slots.length > 0) {
                    return slots;
                }
            } catch (Throwable ignored) {}
        }
        return FALLBACK_REWARD_SLOTS;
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

        ActiveAnimation anim = activeAnimations.remove(uuid);
        if (anim != null && anim.inventory != null) {
            try {
                for (Map.Entry<Integer, ItemStack> entry : anim.rewardItems.entrySet()) {
                    int slot = entry.getKey();
                    if (slot >= 0 && slot < anim.inventory.getSize()) {
                        ItemStack current = anim.inventory.getItem(slot);
                        if (current == null || current.getType().isAir()) {
                            anim.inventory.setItem(slot, entry.getValue());
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    public void cancelAll() {
        for (UUID uuid : new ArrayList<>(animatingPlayers)) {
            cancelAnimation(uuid);
        }
        animatingPlayers.clear();
        activeTasks.clear();
        activeAnimations.clear();
    }

    private boolean isBedrockPlayer(Player player) {
        if (player.getUniqueId().getMostSignificantBits() == 0L || player.getName().startsWith(".")) {
            return true;
        }
        try {
            String brand = player.getClientBrandName();
            if (brand != null && brand.toLowerCase(Locale.ROOT).contains("geyser")) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
}
