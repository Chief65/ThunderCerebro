package com.thunderstudios.bosses.manager;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.PlayerMailboxItem;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

public class MailboxManager {

    private final ThunderBossesPlugin plugin;

    public MailboxManager(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void depositReward(UUID playerUuid, String title, List<String> commands) {
        if (playerUuid == null || commands == null || commands.isEmpty()) return;
        plugin.getDatabaseManager().addMailboxItem(playerUuid, title, commands);

        Player online = Bukkit.getPlayer(playerUuid);
        if (online != null && online.isOnline()) {
            online.sendMessage(LegacyComponentSerializer.legacySection().deserialize(
                    "§6[Buzón] §a¡Has recibido una recompensa de combate! §eUsa §b/boss §epara reclamarla en tu buzón."
            ));
            online.playSound(online.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.5f);
        }
    }

    public boolean claimItem(Player player, PlayerMailboxItem item) {
        if (player == null || item == null || item.isClaimed()) return false;

        // Ejecutar comandos en la consola del servidor
        for (String cmd : item.getCommands()) {
            String parsed = cmd.replace("%player%", player.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
        }

        plugin.getDatabaseManager().markMailboxItemClaimed(item.getId());
        item.setClaimed(true);

        player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(
                "§6[Buzón] §aRecompensa reclamada: " + item.getTitle()
        ));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1.0f, 1.2f);
        return true;
    }

    public int claimAll(Player player) {
        if (player == null) return 0;
        List<PlayerMailboxItem> unclaimed = plugin.getDatabaseManager().getUnclaimedMailboxItems(player.getUniqueId());
        if (unclaimed.isEmpty()) return 0;

        int count = 0;
        for (PlayerMailboxItem item : unclaimed) {
            if (claimItem(player, item)) {
                count++;
            }
        }
        return count;
    }

    public int getUnclaimedCount(UUID playerUuid) {
        return plugin.getDatabaseManager().getUnclaimedMailboxItems(playerUuid).size();
    }
}
