package com.thundermc.crateeffects;

import com.thundermc.crateeffects.opening.FloatingHeadOpening;
import com.thundermc.crateeffects.opening.ShulkerOpening;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.crate.cost.Cost;
import su.nightexpress.excellentcrates.crate.impl.Crate;
import su.nightexpress.excellentcrates.crate.impl.CrateSource;

import java.util.ArrayList;
import java.util.List;

public class CrateEffectsCommand implements CommandExecutor, TabCompleter {

    private final CrateEffects plugin;

    public CrateEffectsCommand(CrateEffects plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("crateeffects.admin")) {
            sender.sendMessage(Component.text("No tienes permiso para ejecutar este comando.", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(Component.text("--- CrateEffects Addon v1.2.0 ---", NamedTextColor.GOLD));
            sender.sendMessage(Component.text("/" + label + " reload - Recarga configuracion, hologramas y cajas flotantes", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/" + label + " test [rareza] - Prueba los fuegos artificiales suaves en tu posicion", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/" + label + " testshulker [crate_id] - Prueba la animacion de Shulker CS:GO", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/" + label + " testfloating [crate_id] - Prueba la animacion de Caja Flotante", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/" + label + " setfloating <crate_id> <head|itemsadder|material> <valor> [escala]", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/" + label + " setyaw <crate_id|all> <grados> - Fija orientacion sin rotacion", NamedTextColor.YELLOW));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            plugin.getEffectConfig().load();
            plugin.registerOpeningProviders();
            if (plugin.getHologramManager() != null) {
                plugin.getHologramManager().load();
            }
            if (plugin.getFloatingCrateManager() != null) {
                plugin.getFloatingCrateManager().load();
            }
            sender.sendMessage(Component.text("[CrateEffects] Configuracion, providers, hologramas y cajas flotantes recargados.", NamedTextColor.GREEN));
            return true;
        }

        if (args[0].equalsIgnoreCase("test")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Este comando solo puede ser ejecutado por un jugador.", NamedTextColor.RED));
                return true;
            }

            String rarity = args.length > 1 ? args[1].toLowerCase() : "default";
            Location loc = player.getLocation().add(0, 0.5, 0);

            sender.sendMessage(Component.text("[CrateEffects] Probando fuegos artificiales sutiles con paleta: " + rarity, NamedTextColor.AQUA));
            AnimationRunner.playRewardAnimation(plugin, loc, player, rarity);
            return true;
        }

        if (args[0].equalsIgnoreCase("testshulker")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Este comando solo puede ser ejecutado por un jugador.", NamedTextColor.RED));
                return true;
            }

            String crateId = args.length > 1 ? args[1].toLowerCase() : "mitica";
            Crate crate = CratesAPI.getCrateManager().getCrateById(crateId);
            if (crate == null) {
                sender.sendMessage(Component.text("[CrateEffects] Crate '" + crateId + "' no encontrada. Crates disponibles: " +
                        CratesAPI.getCrateManager().getCrateIds(), NamedTextColor.RED));
                return true;
            }

            org.bukkit.block.Block targetBlock = player.getTargetBlockExact(6);
            org.bukkit.block.Block crateBlock = null;
            if (targetBlock != null && !targetBlock.isEmpty()) {
                crateBlock = targetBlock;
            } else if (crate.getBlockPositions() != null) {
                for (su.nightexpress.excellentcrates.util.pos.WorldPos wp : crate.getBlockPositions()) {
                    Location loc = wp.toLocation();
                    if (loc != null && loc.getWorld() != null && loc.getWorld().equals(player.getWorld())) {
                        if (loc.distanceSquared(player.getLocation()) < 400.0) {
                            crateBlock = loc.getBlock();
                            break;
                        }
                    }
                }
            }

            CrateSource source = (crateBlock != null)
                    ? new CrateSource(crate, null, crateBlock)
                    : new CrateSource(crate);
            Cost cost = crate.getFirstCost().orElse(null);
            ShulkerOpening opening = new ShulkerOpening(plugin, CratesAPI.getPlugin(), player, source, cost);
            // CRÍTICO: pasar false para ejecutar la animación normal sin insta-roll!
            CratesAPI.getPlugin().getOpeningManager().startOpening(player, opening, false);

            sender.sendMessage(Component.text("[CrateEffects] Iniciando animacion de prueba Shulker CS:GO para la crate: " + crateId, NamedTextColor.GREEN));
            return true;
        }

        if (args[0].equalsIgnoreCase("testfloating")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Este comando solo puede ser ejecutado por un jugador.", NamedTextColor.RED));
                return true;
            }

            String crateId = args.length > 1 ? args[1].toLowerCase() : "rara";
            Crate crate = CratesAPI.getCrateManager().getCrateById(crateId);
            if (crate == null) {
                sender.sendMessage(Component.text("[CrateEffects] Crate '" + crateId + "' no encontrada. Crates disponibles: " +
                        CratesAPI.getCrateManager().getCrateIds(), NamedTextColor.RED));
                return true;
            }

            org.bukkit.block.Block crateBlock = null;
            if (crate.getBlockPositions() != null) {
                for (su.nightexpress.excellentcrates.util.pos.WorldPos wp : crate.getBlockPositions()) {
                    Location loc = wp.toLocation();
                    if (loc != null && loc.getWorld() != null && loc.getWorld().equals(player.getWorld())) {
                        if (loc.distanceSquared(player.getLocation()) < 400.0) {
                            crateBlock = loc.getBlock();
                            break;
                        }
                    }
                }
            }

            CrateSource source = (crateBlock != null)
                    ? new CrateSource(crate, null, crateBlock)
                    : new CrateSource(crate);
            Cost cost = crate.getFirstCost().orElse(null);
            FloatingHeadOpening opening = new FloatingHeadOpening(plugin, CratesAPI.getPlugin(), player, source, cost);
            CratesAPI.getPlugin().getOpeningManager().startOpening(player, opening, false);

            sender.sendMessage(Component.text("[CrateEffects] Iniciando animacion de prueba Floating Head para la crate: " + crateId, NamedTextColor.GREEN));
            return true;
        }

        if (args[0].equalsIgnoreCase("setfloating")) {
            if (args.length < 4) {
                sender.sendMessage(Component.text("Uso: /" + label + " setfloating <crate_id> <head|itemsadder|material> <valor> [escala]", NamedTextColor.YELLOW));
                return true;
            }
            String crateId = args[1].toLowerCase();
            String type = args[2].toLowerCase();
            String value = args[3];
            double scale = 2.0;
            if (args.length >= 5) {
                try {
                    scale = Double.parseDouble(args[4]);
                } catch (NumberFormatException ignored) {}
            }
            if (plugin.getFloatingCrateManager() != null) {
                plugin.getFloatingCrateManager().updateSpecInConfig(crateId, type, value, scale);
                sender.sendMessage(Component.text("[CrateEffects] Caja flotante '" + crateId + "' actualizada (" + type + ", scale=" + scale + ").", NamedTextColor.GREEN));
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("setyaw")) {
            if (args.length < 3) {
                sender.sendMessage(Component.text("Uso: /" + label + " setyaw <crate_id|all> <grados>", NamedTextColor.YELLOW));
                return true;
            }
            String target = args[1].toLowerCase();
            double yaw;
            try {
                yaw = Double.parseDouble(args[2]);
            } catch (NumberFormatException ex) {
                sender.sendMessage(Component.text("Grados invalidos: " + args[2], NamedTextColor.RED));
                return true;
            }
            var sec = plugin.getConfig().getConfigurationSection("floating_crates.crates");
            if (sec != null) {
                int updated = 0;
                for (String key : sec.getKeys(false)) {
                    if (target.equals("all") || target.equals(key.toLowerCase())) {
                        plugin.getConfig().set("floating_crates.crates." + key + ".spin_speed", 0.0);
                        plugin.getConfig().set("floating_crates.crates." + key + ".fixed_yaw", yaw);
                        updated++;
                    }
                }
                plugin.saveConfig();
                if (plugin.getFloatingCrateManager() != null) {
                    plugin.getFloatingCrateManager().load();
                }
                sender.sendMessage(Component.text("[CrateEffects] Orientacion fija (" + yaw + "°) aplicada a " + updated + " cajas.", NamedTextColor.GREEN));
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("scan")) {
            String worldName = args.length > 1 ? args[1] : "SpawnBrutal";
            int cx = args.length > 2 ? Integer.parseInt(args[2]) : 25;
            int cy = args.length > 3 ? Integer.parseInt(args[3]) : 86;
            int cz = args.length > 4 ? Integer.parseInt(args[4]) : 2;
            int radius = args.length > 5 ? Integer.parseInt(args[5]) : 22;
            org.bukkit.World w = org.bukkit.Bukkit.getWorld(worldName);
            if (w == null) {
                sender.sendMessage(Component.text("Mundo no encontrado: " + worldName, NamedTextColor.RED));
                return true;
            }
            int found = 0;
            for (int x = cx - radius; x <= cx + radius; x++) {
                for (int y = Math.max(w.getMinHeight(), cy - 6); y <= Math.min(w.getMaxHeight() - 1, cy + 6); y++) {
                    for (int z = cz - radius; z <= cz + radius; z++) {
                        org.bukkit.Material m = w.getBlockAt(x, y, z).getType();
                        String n = m.name();
                        if (n.endsWith("SHULKER_BOX") || n.equals("ENDER_CHEST") || n.equals("CHEST") || n.equals("TRAPPED_CHEST") || n.equals("PLAYER_HEAD") || n.equals("BEACON")) {
                            String msg = "[SCAN] " + n + " en " + x + "," + y + "," + z + "," + worldName;
                            plugin.getLogger().info(msg);
                            sender.sendMessage(Component.text(msg, NamedTextColor.AQUA));
                            found++;
                        }
                    }
                }
            }
            plugin.getLogger().info("[SCAN] Total bloques candidatos encontrados: " + found);
            sender.sendMessage(Component.text("[SCAN] Total encontrados: " + found, NamedTextColor.GREEN));
            return true;
        }

        sender.sendMessage(Component.text("Subcomando desconocido. Usa /" + label + " para ver la ayuda.", NamedTextColor.RED));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("crateeffects.admin")) {
            return List.of();
        }

        if (args.length == 1) {
            List<String> list = new ArrayList<>(List.of("reload", "test", "testshulker", "testfloating", "setfloating", "setyaw", "scan"));
            list.removeIf(s -> !s.startsWith(args[0].toLowerCase()));
            return list;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("test")) {
            List<String> rarities = new ArrayList<>(List.of("mitica", "epica", "rara", "comun", "default"));
            rarities.removeIf(s -> !s.startsWith(args[1].toLowerCase()));
            return rarities;
        }

        if (args.length == 2 && (args[0].equalsIgnoreCase("testshulker")
                || args[0].equalsIgnoreCase("testfloating")
                || args[0].equalsIgnoreCase("setfloating"))) {
            List<String> crateIds = new ArrayList<>(CratesAPI.getCrateManager().getCrateIds());
            crateIds.removeIf(s -> !s.startsWith(args[1].toLowerCase()));
            return crateIds;
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("setfloating")) {
            List<String> types = new ArrayList<>(List.of("head", "itemsadder", "material"));
            types.removeIf(s -> !s.startsWith(args[2].toLowerCase()));
            return types;
        }

        return List.of();
    }
}
