package com.thunderstudios.cosmetics.listener;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class PlayerConnectionListener implements Listener {

    private final ThunderCosmeticsPlugin plugin;
    private final Set<UUID> pendingJoins = ConcurrentHashMap.newKeySet();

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
            PlayerCosmetics cosmetics = plugin.getDatabaseManager().loadPlayerAsync(uuid).get(5, TimeUnit.SECONDS);
            plugin.getCosmeticsManager().registerProfile(cosmetics);

            plugin.getTagManager().setCachedTag(uuid, cosmetics.getActiveTag());
            plugin.getNickColorManager().setCachedColor(uuid, cosmetics.getActiveNickColor());
            plugin.getChatColorManager().setCachedColor(uuid, cosmetics.getActiveChatColor());
            plugin.getChatColorManager().setCachedShadow(uuid, cosmetics.getActiveChatShadow());
            plugin.getChatColorManager().setCachedFormats(uuid, cosmetics.getActiveChatFormats());
            plugin.getGlowManager().setCachedGlow(uuid, cosmetics.getActiveGlowColor());
            plugin.getAuraParticleManager().setCachedAura(uuid, cosmetics.getActiveAuraId());
            plugin.getTrailManager().setCachedTrail(uuid, cosmetics.getActiveTrailId());
            plugin.getJoinMessageManager().setCachedMessage(uuid, cosmetics.getActiveJoinMessageId());

            // Evita fugas si el cliente aborta la conexión antes de completar PlayerJoinEvent
            pendingJoins.add(uuid);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (pendingJoins.remove(uuid) && Bukkit.getPlayer(uuid) == null) {
                    cleanupCachedState(uuid);
                }
            }, 600L);
        } catch (Exception e) {
            plugin.getLogger().warning("Error cargando perfil de cosmeticos para " + uuid + ": " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        pendingJoins.remove(uuid);
        plugin.getGlowManager().registerOnlinePlayer(player);
        PlayerCosmetics profile = plugin.getCosmeticsManager().getOrCreateProfile(uuid);

        var customJoin = plugin.getJoinMessageManager().buildJoinBroadcast(player);
        if (customJoin != null) {
            event.joinMessage(customJoin);
        } else {
            event.joinMessage(null);
        }

        if (profile.getActiveGlowColor() != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getGlowManager().restorePlayerGlow(player);
                }
            }, 5L);
        }

        if (profile.getActivePetId() != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getPetManager().summonPet(player, profile.getActivePetId());
                }
            }, 10L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                plugin.getGlowManager().restorePlayerGlow(player);
                PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
                if (profile != null && profile.getActivePetId() != null
                        && plugin.getPetManager().getActivePetId(player.getUniqueId()) == null) {
                    plugin.getPetManager().summonPet(player, profile.getActivePetId());
                }
            }
        }, 3L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        plugin.getGlowManager().restorePlayerGlow(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        pendingJoins.remove(uuid);

        plugin.getPetManager().despawnPet(uuid);
        plugin.getGlowManager().cleanupOnQuit(player);

        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(uuid);
        if (profile != null) {
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        cleanupCachedState(uuid);
    }

    private void cleanupCachedState(UUID uuid) {
        plugin.getCosmeticsManager().removeProfile(uuid);
        plugin.getTagManager().removePlayer(uuid);
        plugin.getNickColorManager().removePlayer(uuid);
        plugin.getChatColorManager().removePlayer(uuid);
        plugin.getGlowManager().removePlayer(uuid);
        plugin.getAuraParticleManager().removePlayer(uuid);
        plugin.getTrailManager().removePlayer(uuid);
        plugin.getJoinMessageManager().removePlayer(uuid);
        plugin.getMenuManager().cleanupPlayer(uuid);
    }
}
