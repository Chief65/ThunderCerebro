package com.thunderstudios.bosses.command;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.BossDefinition;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class BossManagerCommand implements CommandExecutor, TabCompleter {

    private final ThunderBossesPlugin plugin;

    public BossManagerCommand(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thunderbosses.admin")) {
            sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§cNo tienes permisos para ejecutar este comando."));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("spawn")) {
            if (args.length < 2) {
                sender.sendMessage("§cUso: /bossmanager spawn <id_jefe>");
                return true;
            }

            String bossId = args[1].toLowerCase();
            BossDefinition boss = plugin.getConfigManager().getBoss(bossId);
            if (boss == null) {
                sender.sendMessage("§cEl jefe '" + bossId + "' no existe en la configuración.");
                return true;
            }

            sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize(
                    "§6[BossManager] §aIniciando secuencia de aparición y cinemática para: " + boss.getDisplayName()
            ));

            plugin.getBossSpawnManager().startSpawnSequence(boss);
            return true;
        }

        if (sub.equals("setspawn")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cEste comando solo puede ser ejecutado por un jugador.");
                return true;
            }

            if (args.length < 2) {
                sender.sendMessage("§cUso: /bossmanager setspawn <id_jefe>");
                return true;
            }

            String bossId = args[1].toLowerCase();
            BossDefinition boss = plugin.getConfigManager().getBoss(bossId);
            if (boss == null) {
                sender.sendMessage("§cEl jefe '" + bossId + "' no existe en la configuración.");
                return true;
            }

            Location loc = player.getLocation();
            boss.setSpawnLocation(loc);

            String path = "bosses." + bossId + ".spawn_location";
            plugin.getConfig().set(path + ".world", loc.getWorld().getName());
            plugin.getConfig().set(path + ".x", Math.round(loc.getX() * 100.0) / 100.0);
            plugin.getConfig().set(path + ".y", Math.round(loc.getY() * 100.0) / 100.0);
            plugin.getConfig().set(path + ".z", Math.round(loc.getZ() * 100.0) / 100.0);
            plugin.getConfig().set(path + ".yaw", Math.round(loc.getYaw() * 10.0f) / 10.0f);
            plugin.getConfig().set(path + ".pitch", Math.round(loc.getPitch() * 10.0f) / 10.0f);
            plugin.saveConfig();

            player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(
                    "§6[BossManager] §aPunto de aparición actualizado para §e" + boss.getDisplayName() +
                    " §aen: §f" + loc.getWorld().getName() + " (" +
                    String.format(java.util.Locale.US, "%.1f, %.1f, %.1f", loc.getX(), loc.getY(), loc.getZ()) +
                    ") [Yaw: " + String.format(java.util.Locale.US, "%.1f", loc.getYaw()) + "]"
            ));
            return true;
        }

        if (sub.equals("settops")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cEste comando solo puede ser ejecutado por un jugador.");
                return true;
            }

            if (args.length < 2) {
                sender.sendMessage("§cUso: /bossmanager settops <id_jefe>");
                return true;
            }

            String bossId = args[1].toLowerCase();
            BossDefinition boss = plugin.getConfigManager().getBoss(bossId);
            if (boss == null) {
                sender.sendMessage("§cEl jefe '" + bossId + "' no existe en la configuración.");
                return true;
            }

            Location playerLoc = player.getLocation().getBlock().getLocation();
            plugin.getLeaderboardHologramManager().setTopHologramLocation(bossId, playerLoc);

            player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(
                    "§6[BossManager] §aHolograma de Tops y Temporada semanal fijado para §e" + boss.getDisplayName() +
                            " §aen: §f" + playerLoc.getWorld().getName() + " (" + playerLoc.getBlockX() + ", " + playerLoc.getBlockY() + ", " + playerLoc.getBlockZ() + ")"
            ));
            return true;
        }

        if (sub.equals("resetseason")) {
            sender.sendMessage("§6[BossManager] §eForzando cierre de temporada y reparto de recompensas...");
            plugin.getSeasonManager().distributeWeeklyRewards(plugin.getSeasonManager().getCurrentSeasonId());
            plugin.getSeasonManager().checkSeasonCycle();
            sender.sendMessage("§aTemporada reiniciada y premios depositados en los buzones con éxito.");
            return true;
        }

        if (sub.equals("reload")) {
            plugin.getConfigManager().load();
            sender.sendMessage("§aConfiguración de ThunderBosses recargada.");
            return true;
        }

        sendHelp(sender);
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§6§l=== ThunderBosses Admin Manager ==="));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/bossmanager spawn <bossId> §7- Inicia la cinemática e invoca al jefe inmediatamente"));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/bossmanager setspawn <bossId> §7- Establece tu ubicación como punto de spawn del jefe"));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/bossmanager settops <bossId> §7- Coloca el holograma rotativo de Tops en tu posición"));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/bossmanager resetseason §7- Fuerza el cierre de temporada y reparto semanal al buzón"));
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§e/bossmanager reload §7- Recarga config.yml"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("spawn", "setspawn", "settops", "resetseason", "reload", "help");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("spawn") || args[0].equalsIgnoreCase("setspawn") || args[0].equalsIgnoreCase("settops"))) {
            List<String> list = new ArrayList<>();
            for (BossDefinition b : plugin.getConfigManager().getAllBosses()) {
                list.add(b.getId());
            }
            return list;
        }
        return Collections.emptyList();
    }
}
