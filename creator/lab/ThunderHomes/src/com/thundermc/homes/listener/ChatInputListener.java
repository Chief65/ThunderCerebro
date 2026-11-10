package com.thundermc.homes.listener;

import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class ChatInputListener implements Listener {

    private static final Pattern VALID_NAME = Pattern.compile("^[a-zA-Z0-9_]{1,16}$");
    private final ThunderHomes plugin;
    private final Map<UUID, Long> pendingInputs = new ConcurrentHashMap<>();

    public ChatInputListener(ThunderHomes plugin) {
        this.plugin = plugin;
    }

    public void startWaitingInput(Player player) {
        pendingInputs.put(player.getUniqueId(), System.currentTimeMillis());
        String prefix = plugin.getConfig().getString("messages.prefix", "&#FFF000&lTHUNDERMC &8▶ ");
        String prompt = plugin.getConfig().getString("messages.chat-prompt", "&e⚡ Escribe en el chat el nombre de tu nuevo hogar &7(o escribe '&ccancelar&7'):");
        player.sendMessage(ColorUtil.color(prefix + prompt));
    }

    public boolean isWaitingInput(UUID uuid) {
        Long time = pendingInputs.get(uuid);
        if (time == null) return false;
        long timeoutMs = plugin.getConfig().getInt("creation.timeout-seconds", 30) * 1000L;
        if (System.currentTimeMillis() - time > timeoutMs) {
            pendingInputs.remove(uuid);
            return false;
        }
        return true;
    }

    public void cancelInput(UUID uuid) {
        pendingInputs.remove(uuid);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!isWaitingInput(player.getUniqueId())) return;

        event.setCancelled(true);
        String msg = event.getMessage().trim();
        String prefix = plugin.getConfig().getString("messages.prefix", "&#FFF000&lTHUNDERMC &8▶ ");

        if (msg.equalsIgnoreCase("cancelar") || msg.equalsIgnoreCase("cancel")) {
            pendingInputs.remove(player.getUniqueId());
            String cancelMsg = plugin.getConfig().getString("messages.chat-cancelled", "&c✘ Creación de hogar cancelada.");
            player.sendMessage(ColorUtil.color(prefix + cancelMsg));

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getAnimationManager().openAnimated(player);
                }
            });
            return;
        }

        if (!VALID_NAME.matcher(msg).matches()) {
            String invalidMsg = plugin.getConfig().getString("messages.invalid-name", "&c✘ El nombre solo puede contener letras y números (1-16 caracteres).");
            player.sendMessage(ColorUtil.color(prefix + invalidMsg));
            return;
        }

        if (plugin.getHomeManager().hasHome(player, msg)) {
            String existsMsg = plugin.getConfig().getString("messages.already-exists", "&c✘ Ya tienes un hogar con ese nombre.");
            player.sendMessage(ColorUtil.color(prefix + existsMsg));
            return;
        }

        pendingInputs.remove(player.getUniqueId());

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;

            plugin.getHomeManager().setPlayerHome(player, msg);
            String successMsg = plugin.getConfig().getString("messages.created", "&a✔ Hogar &f{home} &aestablecido con éxito.")
                    .replace("{home}", msg);
            player.sendMessage(ColorUtil.color(prefix + successMsg));

            plugin.getAnimationManager().openAnimated(player);
        });
    }
}
