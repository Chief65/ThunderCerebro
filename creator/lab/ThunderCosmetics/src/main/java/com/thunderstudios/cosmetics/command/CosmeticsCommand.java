package com.thunderstudios.cosmetics.command;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.modules.tag.Tag;
import com.thunderstudios.cosmetics.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class CosmeticsCommand implements CommandExecutor, TabCompleter {

    private final ThunderCosmeticsPlugin plugin;

    public CosmeticsCommand(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        String base = label.toLowerCase();

        // 1. Comando directo /chatcolor
        if (base.equals("chatcolor")) {
            return handleChatColorCommand(sender, args);
        }

        // 2. Comando directo /glow
        if (base.equals("glow")) {
            return handleGlowCommand(sender, args);
        }

        // 3. Comando directo /tags o /alonsotags
        if (base.equals("tags") || base.equals("tag") || base.equals("alonsotags")) {
            return handleTagsCommand(sender, args);
        }

        // 4. Comando directo /pets o /pet
        if (base.equals("pets") || base.equals("pet")) {
            return handlePetsCommand(sender, args);
        }

        // 5. Comando maestro /cosmetics o /tc
        if (args.length == 0) {
            if (sender instanceof Player p) {
                p.performCommand("dm open cosmeticos_principal");
                return true;
            }
            sender.sendMessage(ColorUtil.colorize("&8[&#008DFFThunderCosmetics&8] &7Usa &f/cosmetics <tag|chatcolor|glow|pet|reload>"));
            return true;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            if (!sender.hasPermission("thundercosmetics.admin")) {
                sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
                return true;
            }
            plugin.reloadAll();
            sender.sendMessage(ColorUtil.colorize("&a[ThunderCosmetics] Configuración recargada con éxito."));
            return true;
        }

        if (sub.equals("tag") || sub.equals("tags")) {
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return handleTagsCommand(sender, subArgs);
        }

        if (sub.equals("chatcolor") || sub.equals("color")) {
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return handleChatColorCommand(sender, subArgs);
        }

        if (sub.equals("glow")) {
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return handleGlowCommand(sender, subArgs);
        }

        if (sub.equals("pet") || sub.equals("pets")) {
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            return handlePetsCommand(sender, subArgs);
        }

        sender.sendMessage(ColorUtil.colorize("&cSubcomando no reconocido. Usa &f/cosmetics <tag|chatcolor|glow|pet|reload>"));
        return true;
    }

    private boolean handleTagsCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                // Abrir menú DeluxeMenus si existe comando
                p.performCommand("dm open cosmeticos_tags");
            } else {
                sender.sendMessage("Uso: /tags <select|set|clear>");
            }
            return true;
        }

        String action = args[0].toLowerCase();

        // /tags select <tagId>
        if (action.equals("select") && sender instanceof Player player) {
            if (args.length < 2) {
                player.sendMessage(ColorUtil.colorize("&cUso: /tags select <id>"));
                return true;
            }
            String tagId = args[1];
            boolean success = plugin.getTagManager().equipTag(player, tagId);
            if (success) {
                player.sendMessage(ColorUtil.colorize("&aHas equipado el tag: " + plugin.getTagManager().getFormattedTag(player.getUniqueId())));
            } else {
                player.sendMessage(ColorUtil.colorize("&cNo tienes permiso o el tag '" + tagId + "' no existe."));
            }
            return true;
        }

        // /alonsotags set <player> <tagId> (Sintaxis compatible con AlonsoTags)
        if (action.equals("set") && args.length >= 3) {
            if (!sender.hasPermission("thundercosmetics.admin")) {
                sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage(ColorUtil.colorize("&cJugador no encontrado."));
                return true;
            }
            String tagId = args[2];
            if (tagId.equalsIgnoreCase("null") || tagId.equalsIgnoreCase("none")) {
                plugin.getTagManager().clearTag(target);
                sender.sendMessage(ColorUtil.colorize("&aTag removido a " + target.getName()));
                return true;
            }
            plugin.getTagManager().equipTag(target, tagId);
            sender.sendMessage(ColorUtil.colorize("&aTag '" + tagId + "' asignado a " + target.getName()));
            return true;
        }

        // /tags clear [player]
        if (action.equals("clear") || action.equals("off")) {
            Player target = (sender instanceof Player p) ? p : null;
            if (args.length >= 2) {
                if (!sender.hasPermission("thundercosmetics.admin")) {
                    sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
                    return true;
                }
                target = Bukkit.getPlayer(args[1]);
            }
            if (target != null) {
                plugin.getTagManager().clearTag(target);
                target.sendMessage(ColorUtil.colorize("&eHas desequipado tu tag."));
                if (!target.equals(sender)) {
                    sender.sendMessage(ColorUtil.colorize("&aTag desequipado a " + target.getName()));
                }
            }
            return true;
        }

        return true;
    }

    private boolean handleChatColorCommand(CommandSender sender, String[] args) {
        // Compatibilidad con ExecutableItems: 'chatcolor %player% <color>'
        if (args.length >= 2 && !args[0].equalsIgnoreCase("select") && !args[0].equalsIgnoreCase("set")) {
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null && sender.hasPermission("thundercosmetics.admin")) {
                String colorKey = args[1];
                plugin.getChatColorManager().equipColor(target, colorKey);
                sender.sendMessage(ColorUtil.colorize("&aColor de chat '" + colorKey + "' asignado a " + target.getName()));
                return true;
            }
        }

        if (args.length == 0) {
            if (sender instanceof Player p) {
                p.performCommand("dm open cosmeticos_chatcolor");
            } else {
                sender.sendMessage("Uso: /chatcolor <color> o /chatcolor <player> <color>");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("clear") || args[0].equalsIgnoreCase("off")) {
            if (sender instanceof Player p) {
                plugin.getChatColorManager().clearColor(p);
                p.sendMessage(ColorUtil.colorize("&eColor de chat restablecido al por defecto."));
            }
            return true;
        }

        // /chatcolor <color>
        if (sender instanceof Player player) {
            String color = args[0];
            boolean success = plugin.getChatColorManager().equipColor(player, color);
            if (success) {
                player.sendMessage(ColorUtil.colorize("&aColor de chat seleccionado correctamente."));
            } else {
                player.sendMessage(ColorUtil.colorize("&cNo tienes permiso para usar este color de chat."));
            }
            return true;
        }

        return true;
    }

    private boolean handleGlowCommand(CommandSender sender, String[] args) {
        // Compatibilidad con ExecutableItems: 'glow set %player% <color>'
        if (args.length >= 3 && args[0].equalsIgnoreCase("set")) {
            if (!sender.hasPermission("thundercosmetics.admin")) {
                sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage(ColorUtil.colorize("&cJugador no encontrado."));
                return true;
            }
            String color = args[2];
            plugin.getGlowManager().applyGlow(target, color);
            sender.sendMessage(ColorUtil.colorize("&aGlow '" + color + "' aplicado a " + target.getName()));
            return true;
        }

        // /glow disable [player] o /glow off
        if (args.length >= 1 && (args[0].equalsIgnoreCase("disable") || args[0].equalsIgnoreCase("off"))) {
            Player target = (sender instanceof Player p) ? p : null;
            if (args.length >= 2) {
                if (!sender.hasPermission("thundercosmetics.admin")) {
                    sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
                    return true;
                }
                target = Bukkit.getPlayer(args[1]);
            }
            if (target != null) {
                plugin.getGlowManager().removeGlow(target);
                target.sendMessage(ColorUtil.colorize("&eGlow desactivado."));
            }
            return true;
        }

        // /glow <color>
        if (sender instanceof Player player) {
            if (args.length == 0) {
                player.performCommand("dm open cosmeticos_glow");
                return true;
            }
            String color = args[0];
            boolean success = plugin.getGlowManager().applyGlow(player, color);
            if (success) {
                player.sendMessage(ColorUtil.colorize("&aGlow '" + color + "' activado correctamente."));
            } else {
                player.sendMessage(ColorUtil.colorize("&cNo tienes permiso o el color de glow no es válido."));
            }
            return true;
        }

        return true;
    }

    private boolean handlePetsCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                p.performCommand("dm open cosmeticos_mascotas");
            } else {
                sender.sendMessage("Uso: /pets <summon|despawn> [id]");
            }
            return true;
        }

        String action = args[0].toLowerCase();
        if ((action.equals("despawn") || action.equals("clear") || action.equals("off")) && sender instanceof Player player) {
            plugin.getPetManager().despawnAndClear(player);
            player.sendMessage(ColorUtil.colorize("&eHas guardado a tu mascota."));
            return true;
        }

        if ((action.equals("summon") || action.equals("equip") || action.equals("select")) && sender instanceof Player player) {
            if (args.length < 2) {
                player.sendMessage(ColorUtil.colorize("&cUso: /pets summon <id>"));
                return true;
            }
            String petId = args[1];
            boolean ok = plugin.getPetManager().summonPet(player, petId);
            if (ok) {
                player.sendMessage(ColorUtil.colorize("&aHas invocado a tu compañero " + plugin.getPetManager().getActivePetName(player.getUniqueId())));
            } else {
                player.sendMessage(ColorUtil.colorize("&cNo tienes permiso o la mascota '" + petId + "' no existe."));
            }
            return true;
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        String base = label.toLowerCase();

        if (base.equals("cosmetics") || base.equals("tc")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("tag", "chatcolor", "glow", "pet", "reload"));
            }
        } else if (base.equals("tags") || base.equals("tag")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("select", "clear"));
            }
        } else if (base.equals("glow")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("white", "yellow", "gold", "red", "blue", "green", "aqua", "light_purple", "dark_purple", "off"));
            }
        } else if (base.equals("pets") || base.equals("pet")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("summon", "despawn"));
            }
        }

        return completions;
    }
}
