package com.thunderstudios.cosmetics.listener;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class ChatListener implements Listener {

    private final ThunderCosmeticsPlugin plugin;
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    public ChatListener(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String activeColor = plugin.getChatColorManager().getActiveColorRaw(player.getUniqueId());

        if (activeColor == null || activeColor.isEmpty()) {
            return;
        }

        String serialized = LEGACY.serialize(event.message());
        String rawText = ChatColor.stripColor(serialized);
        Component coloredMessage = plugin.getChatColorManager().formatMessage(player, rawText);
        event.message(coloredMessage);
    }
}
