package com.thunderstudios.cinematics.engine;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;

public class PlayerStateBackup {

    private final GameMode originalGameMode;
    private final Location originalLocation;
    private final float originalWalkSpeed;
    private final float originalFlySpeed;
    private final boolean originalAllowFlight;
    private final boolean originalIsFlying;
    private final boolean originalInvulnerable;
    private final Collection<PotionEffect> activeEffects;

    public PlayerStateBackup(Player player) {
        this.originalGameMode = player.getGameMode();
        this.originalLocation = player.getLocation().clone();
        this.originalWalkSpeed = player.getWalkSpeed();
        this.originalFlySpeed = player.getFlySpeed();
        this.originalAllowFlight = player.getAllowFlight();
        this.originalIsFlying = player.isFlying();
        this.originalInvulnerable = player.isInvulnerable();
        this.activeEffects = new ArrayList<>(player.getActivePotionEffects());
    }

    public void restore(Player player) {
        if (player == null || !player.isOnline()) return;

        // 1. Restaurar modo de juego
        player.setGameMode(originalGameMode);

        // 2. Restaurar posicion exacta
        player.teleport(originalLocation);

        // 3. Restaurar atributos y vuelo
        player.setWalkSpeed(originalWalkSpeed);
        player.setFlySpeed(originalFlySpeed);
        player.setAllowFlight(originalAllowFlight);
        player.setFlying(originalIsFlying);
        player.setInvulnerable(originalInvulnerable);

        // 4. Limpiar efectos de cinematica (ceguera, etc.)
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        for (PotionEffect effect : activeEffects) {
            player.addPotionEffect(effect);
        }

        // 5. Cerrar inventarios y resincronizar cliente
        player.closeInventory();
        player.updateInventory();
    }

    public Location getOriginalLocation() {
        return originalLocation;
    }

    public GameMode getOriginalGameMode() {
        return originalGameMode;
    }
}
