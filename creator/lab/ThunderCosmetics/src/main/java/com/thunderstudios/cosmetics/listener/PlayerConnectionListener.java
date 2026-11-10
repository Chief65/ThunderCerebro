package com.thunderstudios.cosmetics.listener;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class PlayerConnectionListener implements Listener {

    private final ThunderCosmeticsPlugin plugin;

    public PlayerConnectionListener(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        UUID uuid = event.getUniqueId();
        try {
            PlayerCosmetics cosmetics = plugin.getDatabaseManager().loadPlayerAsync(uuid).get();
            plugin.getCosmeticsManager().registerProfile(cosmetics);

            // Poblar cachés de módulos
            plugin.getTagManager().setCachedTag(uuid, cosmetics.getActiveTag());
            plugin.getChatColorManager().setCachedColor(uuid, cosmetics.getActiveChatColor());
            plugin.getGlowManager().setCachedGlow(uuid, cosmetics.getActiveGlowColor());
        } catch (Exception e) {
            plugin.getLogger().warning("Error cargando perfil de cosméticos para " + uuid + ": " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        PlayerCosmetics profile = plugin.getCosmeticsManager().getOrCreateProfile(uuid);

        // Restaurar Glow
        if (profile.getActiveGlowColor() != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getGlowManager().restorePlayerGlow(player);
                }
            }, 5L);
        }

        // Restaurar Mascota
        if (profile.getActivePetId() != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getPetManager().summonPet(player, profile.getActivePetId());
                }
            }, 10L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // Despawn de mascota
        plugin.getPetManager().despawnPet(uuid);

        // Limpiar glow
        plugin.getGlowManager().removeGlow(player);

        // Guardar perfil de forma asíncrona
        PlayerCosmetics profile = plugin.getCosmeticsManager().removeProfile(uuid);
        if (profile != null) {
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }

        // Limpiar cachés de módulos
        plugin.getTagManager().removePlayer(uuid);
        plugin.getChatColorManager().removePlayer(uuid);
        plugin.getGlowManager().removePlayer(uuid);
    }
}
