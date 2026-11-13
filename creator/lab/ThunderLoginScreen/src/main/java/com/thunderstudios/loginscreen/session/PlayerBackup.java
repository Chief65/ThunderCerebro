package com.thunderstudios.loginscreen.session;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;

public class PlayerBackup {

    private final Location originalLocation;
    private final GameMode gameMode;
    private final boolean allowFlight;
    private final boolean flying;
    private final boolean gravity;
    private final boolean invulnerable;
    private final float walkSpeed;
    private final float flySpeed;
    private final int heldSlot;
    private final ItemStack mainHandItem;
    private final ItemStack offHandItem;
    private final boolean hadInvisibility;

    public PlayerBackup(Player player) {
        this.originalLocation = player.getLocation().clone();
        this.gameMode = player.getGameMode();
        this.allowFlight = player.getAllowFlight();
        this.flying = player.isFlying();
        this.gravity = player.hasGravity();
        this.invulnerable = player.isInvulnerable();
        this.walkSpeed = player.getWalkSpeed();
        this.flySpeed = player.getFlySpeed();
        this.heldSlot = player.getInventory().getHeldItemSlot();
        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        this.mainHandItem = main != null ? main.clone() : null;
        this.offHandItem = off != null ? off.clone() : null;
        this.hadInvisibility = player.hasPotionEffect(PotionEffectType.INVISIBILITY);
    }

    public void restore(JavaPlugin plugin, Player player, Location customDestination) {
        if (player == null) return;

        try {
            if (!hadInvisibility) {
                player.removePotionEffect(PotionEffectType.INVISIBILITY);
            }
            player.removePotionEffect(PotionEffectType.BLINDNESS);

            player.setGameMode(gameMode);
            player.setGravity(gravity);
            player.setAllowFlight(allowFlight);
            if (allowFlight) {
                player.setFlying(flying);
            }
            player.setInvulnerable(invulnerable);
            player.setWalkSpeed(walkSpeed);
            player.setFlySpeed(flySpeed);

            player.getInventory().setHeldItemSlot(heldSlot);
            player.getInventory().setItemInMainHand(mainHandItem);
            player.getInventory().setItemInOffHand(offHandItem);

            // Mostrar nuevamente a todos los jugadores online
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(player)) {
                    player.showPlayer(plugin, other);
                    other.showPlayer(plugin, player);
                }
            }

            Location target = customDestination != null ? customDestination : originalLocation;
            if (target != null && target.getWorld() != null) {
                player.teleport(target);
            }
        } catch (Throwable ignored) {
        }
    }

    public Location getOriginalLocation() {
        return originalLocation.clone();
    }

    public ItemStack getMainHandItem() {
        return mainHandItem != null ? mainHandItem.clone() : null;
    }

    public ItemStack getOffHandItem() {
        return offHandItem != null ? offHandItem.clone() : null;
    }
}
