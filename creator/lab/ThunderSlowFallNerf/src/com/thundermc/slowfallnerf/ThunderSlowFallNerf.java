package com.thundermc.slowfallnerf;

import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;

public final class ThunderSlowFallNerf extends JavaPlugin implements TabExecutor {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private SlowFallListener listener;
    private boolean pvpManagerEnabled;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        pvpManagerEnabled = getServer().getPluginManager().isPluginEnabled("PvPManager");
        listener = new SlowFallListener(this);
        getServer().getPluginManager().registerEvents(listener, this);
        getServer().getScheduler().runTaskTimer(this, listener::cleanup, 6000L, 6000L);

        var cmd = Objects.requireNonNull(getCommand("slowfallnerf"));
        cmd.setExecutor(this);
        cmd.setTabCompleter(this);

        getLogger().info("ThunderSlowFallNerf habilitado (PvPManager=" + pvpManagerEnabled
            + ", cooldown=" + getConfig().getInt("cooldown-seconds", 120) + "s).");
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
    }

    boolean isPvpManagerEnabled() {
        return pvpManagerEnabled;
    }

    static Component color(String text) {
        return LEGACY.deserialize(text == null ? "" : text);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thunderslowfallnerf.admin")) {
            sender.sendMessage(color("&cNo tienes permiso."));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            listener.reloadSettings();
            sender.sendMessage(color("&aThunderSlowFallNerf recargado (cooldown="
                + getConfig().getInt("cooldown-seconds", 120) + "s)."));
            return true;
        }
        sender.sendMessage(color("&eUso: /slowfallnerf reload"));
        return true;
    }

    @Override
    public java.util.List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("thunderslowfallnerf.admin") && "reload".startsWith(args[0].toLowerCase())) {
            return java.util.List.of("reload");
        }
        return java.util.List.of();
    }
}
