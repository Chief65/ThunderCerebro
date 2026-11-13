package com.thunderstudios.loginscreen.listener;

import com.thunderstudios.loginscreen.ThunderLoginScreenPlugin;
import com.thunderstudios.loginscreen.session.LoginScreenSession;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LoginScreenListener implements Listener {

    private final ThunderLoginScreenPlugin plugin;
    private final Map<UUID, Long> clickCooldown = new ConcurrentHashMap<>();

    public LoginScreenListener(ThunderLoginScreenPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        LoginScreenSession session = plugin.getSessionManager().getSession(player);
        if (session == null) return;

        // Interceptar contraseña para que nunca se publique en el chat global
        event.setCancelled(true);
        String msg = event.getMessage();

        Bukkit.getScheduler().runTask(plugin, () -> {
            LoginScreenSession current = plugin.getSessionManager().getSession(player);
            if (current != null) {
                current.handlePasswordInput(msg);
            }
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        LoginScreenSession session = plugin.getSessionManager().getSession(player);
        if (session == null) return;

        String raw = event.getMessage().trim();
        String lower = raw.toLowerCase();

        if (lower.startsWith("/login") || lower.startsWith("/l ") || lower.equals("/l")) {
            event.setCancelled(true);
            session.setMode(LoginScreenSession.ScreenMode.LOGIN);
            String args = raw.contains(" ") ? raw.substring(raw.indexOf(' ') + 1).trim() : "123456";
            session.handlePasswordInput(args.isEmpty() ? "123456" : args);
            return;
        }

        if (lower.startsWith("/register") || lower.startsWith("/reg ") || lower.equals("/reg")) {
            event.setCancelled(true);
            session.setMode(LoginScreenSession.ScreenMode.REGISTER);
            String args = raw.contains(" ") ? raw.substring(raw.indexOf(' ') + 1).trim() : "123456 123456";
            session.handlePasswordInput(args.isEmpty() ? "123456 123456" : args);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        LoginScreenSession session = plugin.getSessionManager().getSession(player);
        if (session == null) return;

        event.setCancelled(true);
        tryClick(player, session);
    }

    @EventHandler
    public void onArmSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player player = event.getPlayer();
        LoginScreenSession session = plugin.getSessionManager().getSession(player);
        if (session == null) return;

        tryClick(player, session);
    }

    private void tryClick(Player player, LoginScreenSession session) {
        long now = System.currentTimeMillis();
        Long last = clickCooldown.get(player.getUniqueId());
        if (last != null && (now - last) < 220L) {
            return;
        }
        clickCooldown.put(player.getUniqueId(), now);
        session.handleScreenClick();
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player player = event.getPlayer();
        LoginScreenSession session = plugin.getSessionManager().getSession(player);
        if (session == null) return;

        plugin.getSessionManager().stopSession(player, false);
        player.sendMessage(LoginScreenSession.colorize("&eHas salido de la maqueta de inicio de sesión."));
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (plugin.getSessionManager().hasSession(player)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clickCooldown.remove(event.getPlayer().getUniqueId());
        plugin.getSessionManager().stopSession(event.getPlayer(), true);
    }

    @EventHandler
    public void onKick(PlayerKickEvent event) {
        clickCooldown.remove(event.getPlayer().getUniqueId());
        plugin.getSessionManager().stopSession(event.getPlayer(), true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        plugin.getSessionManager().stopSession(event.getEntity(), true);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        plugin.getSessionManager().stopSession(event.getPlayer(), true);
    }
}
