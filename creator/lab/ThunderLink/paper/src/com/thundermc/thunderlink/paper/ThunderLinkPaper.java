package com.thundermc.thunderlink.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.FloodgateApi;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Plugin principal ThunderLink para Paper 1.21.11 (Sandbox / Survival).
 */
public final class ThunderLinkPaper extends JavaPlugin {

    private DatabaseManager database;
    private boolean databaseReady;
    private boolean floodgatePresent;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.floodgatePresent = getServer().getPluginManager().isPluginEnabled("floodgate");
        this.database = new DatabaseManager(this);
        this.databaseReady = database.initialize();

        registerCommand("discordlink", DiscordLinkCommand.Mode.LINK);
        registerCommand("desvincular", DiscordLinkCommand.Mode.UNLINK);
        registerCommand("cuenta", DiscordLinkCommand.Mode.ACCOUNT);

        if (databaseReady) {
            startLinkNotificationTask();
        }

        getLogger().info("ThunderLink Paper v1.0.0 habilitado (DB=" + databaseReady + ", Floodgate=" + floodgatePresent + ").");
    }

    private void startLinkNotificationTask() {
        TextColor thunderYellow = TextColor.color(0xFEEB00);
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (getServer().getOnlinePlayers().isEmpty()) return;
            Set<UUID> online = new HashSet<>();
            for (Player p : getServer().getOnlinePlayers()) {
                online.add(p.getUniqueId());
            }
            database.fetchAndMarkNotifications(online).thenAccept(list -> {
                if (list.isEmpty()) return;
                getServer().getScheduler().runTask(this, () -> {
                    for (DatabaseManager.LinkNotification n : list) {
                        Player player = getServer().getPlayer(n.mcUuid());
                        if (player == null || !player.isOnline()) continue;

                        player.sendMessage(Component.empty());
                        player.sendMessage(Component.text()
                                .append(Component.text("⚡ ", thunderYellow, TextDecoration.BOLD))
                                .append(Component.text("¡Tu cuenta ha sido vinculada correctamente con Discord!", NamedTextColor.GREEN, TextDecoration.BOLD))
                                .build());
                        player.sendMessage(Component.text("  Usa /cuenta en cualquier momento para ver tu estado.", NamedTextColor.GRAY));
                        player.sendMessage(Component.empty());

                        Title title = Title.title(
                                Component.text("⚡ CUENTA VINCULADA", thunderYellow, TextDecoration.BOLD),
                                Component.text("Enlazada correctamente con Discord", NamedTextColor.GREEN),
                                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))
                        );
                        player.showTitle(title);
                        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.05f);
                        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
                    }
                });
            });
        }, 60L, 60L);
    }

    @Override
    public void onDisable() {
        if (database != null) {
            database.shutdown();
        }
    }

    private void registerCommand(String name, DiscordLinkCommand.Mode mode) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(new DiscordLinkCommand(this, mode));
        }
    }

    public boolean isBedrockPlayer(UUID uuid) {
        if (!floodgatePresent) return false;
        try {
            return FloodgateApi.getInstance().isFloodgatePlayer(uuid);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public DatabaseManager getDatabase() {
        return database;
    }

    public boolean isDatabaseReady() {
        return databaseReady;
    }
}
