package com.thunderstudios.cosmetics.command;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.gui.MenuCategory;
import com.thunderstudios.cosmetics.modules.aura.AuraParticleModel;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorExporter;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorFormat;
import com.thunderstudios.cosmetics.modules.glow.AuraModel;
import com.thunderstudios.cosmetics.modules.joinmessage.JoinMessageModel;
import com.thunderstudios.cosmetics.modules.pet.PetModel;
import com.thunderstudios.cosmetics.modules.tag.Tag;
import com.thunderstudios.cosmetics.modules.trail.TrailModel;
import com.thunderstudios.cosmetics.util.ColorUtil;
import com.thunderstudios.cosmetics.util.FeedbackUtil;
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

        if (base.equals("nickcolor") || base.equals("nc") || base.equals("nickcolors") || base.equals("colornick")) {
            return handleNickColorCommand(sender, args);
        }
        if (base.equals("chatcolor") || base.equals("cc")) {
            return handleChatColorCommand(sender, args);
        }
        if (base.equals("glow") || base.equals("glows")) {
            return handleGlowsCommand(sender, args);
        }
        if (base.equals("auras") || base.equals("aura")) {
            return handleAurasCommand(sender, args);
        }
        if (base.equals("etiquetas") || base.equals("etiqueta") || base.equals("tags") || base.equals("tag") || base.equals("alonsotags")) {
            return handleTagsCommand(sender, args);
        }
        if (base.equals("miniaturas") || base.equals("miniatura") || base.equals("pets") || base.equals("pet") || base.equals("mascotas")) {
            return handleMiniaturesCommand(sender, args);
        }
        if (base.equals("trails") || base.equals("trail") || base.equals("estelas") || base.equals("estela")) {
            return handleTrailsCommand(sender, args);
        }
        if (base.equals("mensajes") || base.equals("joinmessages") || base.equals("joinmessage") || base.equals("entrada")) {
            return handleJoinMessagesCommand(sender, args);
        }

        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.TAGS);
                return true;
            }
            sender.sendMessage(ColorUtil.colorize("&8[&#FEEB00ThunderCosmetics&8] &7Usa &f/cosmeticos <etiquetas|auras|miniaturas|chatcolor|reload>"));
            return true;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            if (!sender.hasPermission("thundercosmetics.admin")) {
                sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
                return true;
            }
            plugin.reloadAll();
            sender.sendMessage(ColorUtil.colorize("&a[ThunderCosmetics] Configuracion recargada con exito."));
            return true;
        }
        if (sub.equals("fps") || sub.equals("toggle") || sub.equals("ocultar")) {
            if (sender instanceof Player p) {
                boolean hidden = plugin.toggleHideOtherParticles(p.getUniqueId());
                if (hidden) {
                    p.sendMessage(ColorUtil.colorize("&8[&#FEEB00ThunderCosmetics&8] &aModo FPS activado: &7partículas de otros jugadores ocultas."));
                } else {
                    p.sendMessage(ColorUtil.colorize("&8[&#FEEB00ThunderCosmetics&8] &eModo FPS desactivado: &7partículas de todos los jugadores visibles."));
                }
            }
            return true;
        }
        if (sub.equals("exportchatcolors")) {
            return handleExportChatColors(sender);
        }

        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        return switch (sub) {
            case "tag", "tags", "etiqueta", "etiquetas" -> handleTagsCommand(sender, subArgs);
            case "nickcolor", "nc", "nickcolors", "colornick" -> handleNickColorCommand(sender, subArgs);
            case "chatcolor", "color", "cc" -> handleChatColorCommand(sender, subArgs);
            case "glow", "glows" -> handleGlowsCommand(sender, subArgs);
            case "aura", "auras" -> handleAurasCommand(sender, subArgs);
            case "miniatura", "miniaturas", "pet", "pets", "mascotas" -> handleMiniaturesCommand(sender, subArgs);
            case "trail", "trails", "estela", "estelas" -> handleTrailsCommand(sender, subArgs);
            case "mensajes", "joinmessages", "entrada" -> handleJoinMessagesCommand(sender, subArgs);
            default -> {
                sender.sendMessage(ColorUtil.colorize("&cSubcomando no reconocido. Usa &f/cosmeticos <etiquetas|auras|miniaturas|chatcolor|reload>"));
                yield true;
            }
        };
    }

    private boolean handleTagsCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.TAGS);
            } else {
                sender.sendMessage("Uso: /etiquetas <select|set|clear>");
            }
            return true;
        }

        String action = args[0].toLowerCase();
        if (action.equals("select") && sender instanceof Player player) {
            if (args.length < 2) {
                player.sendMessage(ColorUtil.colorize("&cUso: /etiquetas select <id>"));
                return true;
            }
            Tag tag = plugin.getTagManager().getTag(args[1]);
            if (tag != null && plugin.getTagManager().equipTag(player, args[1])) {
                FeedbackUtil.sendEquip(player, "Etiqueta", tag.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, args[1]);
            }
            return true;
        }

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
                sender.sendMessage(ColorUtil.colorize("&aEtiqueta removida a " + target.getName()));
                return true;
            }
            if (plugin.getTagManager().equipTag(target, tagId, true)) {
                sender.sendMessage(ColorUtil.colorize("&aEtiqueta '" + tagId + "' asignada a " + target.getName()));
            } else {
                sender.sendMessage(ColorUtil.colorize("&cEtiqueta '" + tagId + "' no existe."));
            }
            return true;
        }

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
                FeedbackUtil.sendUnequip(target, "Etiquetas");
                if (!target.equals(sender)) {
                    sender.sendMessage(ColorUtil.colorize("&aEtiqueta desequipado a " + target.getName()));
                }
            }
            return true;
        }

        return true;
    }

    private boolean handleNickColorCommand(CommandSender sender, String[] args) {
        if (args.length >= 2 && !args[0].equalsIgnoreCase("select") && !args[0].equalsIgnoreCase("set")) {
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null && sender.hasPermission("thundercosmetics.admin")) {
                if (plugin.getNickColorManager().equipColor(target, args[1], true)) {
                    sender.sendMessage(ColorUtil.colorize("&aColor de nick '" + args[1] + "' asignado a " + target.getName()));
                } else {
                    sender.sendMessage(ColorUtil.colorize("&cColor de nick '" + args[1] + "' no existe."));
                }
                return true;
            }
        }

        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.NICKCOLOR);
            } else {
                sender.sendMessage("Uso: /nickcolor <color|clear> o /nickcolor <player> <color>");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("clear") || args[0].equalsIgnoreCase("off")) {
            if (sender instanceof Player p) {
                plugin.getNickColorManager().clearColor(p);
                FeedbackUtil.sendUnequip(p, "Colores de Nick");
            }
            return true;
        }

        if (sender instanceof Player player) {
            ChatColorFormat fmt = plugin.getNickColorManager().getFormat(args[0]);
            if (fmt != null && plugin.getNickColorManager().equipColor(player, args[0])) {
                FeedbackUtil.sendEquip(player, "Color de Nick", fmt.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, args[0]);
            }
            return true;
        }

        return true;
    }

    private boolean handleChatColorCommand(CommandSender sender, String[] args) {
        if (args.length >= 2 && !args[0].equalsIgnoreCase("select") && !args[0].equalsIgnoreCase("set")) {
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null && sender.hasPermission("thundercosmetics.admin")) {
                if (plugin.getChatColorManager().equipColor(target, args[1], true)) {
                    sender.sendMessage(ColorUtil.colorize("&aColor de chat '" + args[1] + "' asignado a " + target.getName()));
                } else {
                    sender.sendMessage(ColorUtil.colorize("&cColor de chat '" + args[1] + "' no existe."));
                }
                return true;
            }
        }

        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.CHATCOLOR);
            } else {
                sender.sendMessage("Uso: /chatcolor <color> o /chatcolor <player> <color>");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("export")) {
            return handleExportChatColors(sender);
        }

        if (args[0].equalsIgnoreCase("clear") || args[0].equalsIgnoreCase("off")) {
            if (sender instanceof Player p) {
                plugin.getChatColorManager().clearColor(p);
                FeedbackUtil.sendUnequip(p, "Colores de Chat");
            }
            return true;
        }

        if (sender instanceof Player player) {
            ChatColorFormat fmt = plugin.getChatColorManager().getFormat(args[0]);
            if (fmt != null && plugin.getChatColorManager().equipColor(player, args[0])) {
                FeedbackUtil.sendEquip(player, "Color de Chat", fmt.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, args[0]);
            }
            return true;
        }

        return true;
    }

    private boolean handleExportChatColors(CommandSender sender) {
        if (!sender.hasPermission("thundercosmetics.admin")) {
            sender.sendMessage(ColorUtil.colorize("&cNo tienes permiso."));
            return true;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                var targetPath = plugin.getDataFolder().toPath().resolve("chatcolors-preview.json");
                ChatColorExporter.exportFromPlugin(plugin, targetPath);
                int count = plugin.getChatColorManager().getAllColors().size();
                sender.sendMessage(ColorUtil.colorize("&a[ThunderCosmetics] Exportados &f" + count + " &achatcolors a &e" + targetPath.toAbsolutePath()));
            } catch (Exception e) {
                sender.sendMessage(ColorUtil.colorize("&c[ThunderCosmetics] Error exportando chatcolors: " + e.getMessage()));
                plugin.getLogger().warning("Error exportando chatcolors-preview.json: " + e.getMessage());
            }
        });
        return true;
    }

    private boolean handleGlowsCommand(CommandSender sender, String[] args) {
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
            if (plugin.getGlowManager().applyGlow(target, args[2], true)) {
                sender.sendMessage(ColorUtil.colorize("&aGlow '" + args[2] + "' aplicado a " + target.getName()));
            } else {
                sender.sendMessage(ColorUtil.colorize("&cGlow '" + args[2] + "' inválido o mundo bloqueado."));
            }
            return true;
        }

        if (args.length >= 1 && (args[0].equalsIgnoreCase("disable") || args[0].equalsIgnoreCase("off") || args[0].equalsIgnoreCase("clear"))) {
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
                FeedbackUtil.sendUnequip(target, "Glows");
            }
            return true;
        }

        if (sender instanceof Player player) {
            if (args.length == 0) {
                plugin.getMenuManager().openMenu(player, MenuCategory.GLOWS);
                return true;
            }
            AuraModel glow = plugin.getGlowManager().getAura(args[0]);
            if (glow != null && plugin.getGlowManager().applyGlow(player, args[0])) {
                FeedbackUtil.sendEquip(player, "Glow", glow.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, args[0]);
            }
            return true;
        }

        return true;
    }

    private boolean handleAurasCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.AURAS);
            } else {
                sender.sendMessage("Uso: /auras <id|off>");
            }
            return true;
        }

        String arg = args[0].toLowerCase();
        if ((arg.equals("off") || arg.equals("clear")) && sender instanceof Player player) {
            plugin.getAuraParticleManager().clearAura(player);
            FeedbackUtil.sendUnequip(player, "Auras");
            return true;
        }

        if (sender instanceof Player player) {
            AuraParticleModel aura = plugin.getAuraParticleManager().getAura(arg);
            if (aura != null && plugin.getAuraParticleManager().equipAura(player, arg)) {
                FeedbackUtil.sendEquip(player, "Aura", aura.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, arg);
            }
        }
        return true;
    }

    private boolean handleMiniaturesCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.MINIATURES);
            } else {
                sender.sendMessage("Uso: /miniaturas <summon|despawn> [id]");
            }
            return true;
        }

        String action = args[0].toLowerCase();
        if ((action.equals("despawn") || action.equals("clear") || action.equals("off")) && sender instanceof Player player) {
            plugin.getPetManager().despawnAndClear(player);
            FeedbackUtil.sendUnequip(player, "Miniaturas");
            return true;
        }

        if ((action.equals("summon") || action.equals("equip") || action.equals("select")) && sender instanceof Player player) {
            if (args.length < 2) {
                player.sendMessage(ColorUtil.colorize("&cUso: /miniaturas summon <id>"));
                return true;
            }
            PetModel pet = plugin.getPetManager().getPet(args[1]);
            if (pet != null && plugin.getPetManager().summonPet(player, args[1])) {
                FeedbackUtil.sendEquip(player, "Miniatura", pet.getName());
            } else {
                FeedbackUtil.sendLocked(player, args[1]);
            }
            return true;
        }

        return true;
    }

    private boolean handleTrailsCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.TRAILS);
            } else {
                sender.sendMessage("Uso: /trails <id|off>");
            }
            return true;
        }

        String arg = args[0].toLowerCase();
        if ((arg.equals("off") || arg.equals("clear")) && sender instanceof Player player) {
            plugin.getTrailManager().clearTrail(player);
            FeedbackUtil.sendUnequip(player, "Trails");
            return true;
        }

        if (sender instanceof Player player) {
            TrailModel trail = plugin.getTrailManager().getTrail(arg);
            if (trail != null && plugin.getTrailManager().equipTrail(player, arg)) {
                FeedbackUtil.sendEquip(player, "Trail", trail.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, arg);
            }
        }
        return true;
    }

    private boolean handleJoinMessagesCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                plugin.getMenuManager().openMenu(p, MenuCategory.JOIN_MESSAGES);
            } else {
                sender.sendMessage("Uso: /mensajes <id|off>");
            }
            return true;
        }

        String arg = args[0].toLowerCase();
        if ((arg.equals("off") || arg.equals("clear")) && sender instanceof Player player) {
            plugin.getJoinMessageManager().clearMessage(player);
            FeedbackUtil.sendUnequip(player, "Bienvenidas");
            return true;
        }

        if (sender instanceof Player player) {
            JoinMessageModel msg = plugin.getJoinMessageManager().getMessage(arg);
            if (msg != null && plugin.getJoinMessageManager().equipMessage(player, arg)) {
                FeedbackUtil.sendEquip(player, "Mensaje de Entrada", msg.getDisplayName());
            } else {
                FeedbackUtil.sendLocked(player, arg);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        String base = label.toLowerCase();

        if (base.equals("cosmeticos") || base.equals("cosmetics") || base.equals("tc") || base.equals("armario")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("etiquetas", "glow", "auras", "miniaturas", "nickcolor", "chatcolor", "trails", "mensajes", "fps"));
                if (sender.hasPermission("thundercosmetics.admin")) {
                    completions.add("reload");
                    completions.add("exportchatcolors");
                }
            }
        } else if (base.equals("nickcolor") || base.equals("nc") || base.equals("nickcolors") || base.equals("colornick")) {
            if (args.length == 1) {
                for (ChatColorFormat fmt : plugin.getNickColorManager().getAllColors()) completions.add(fmt.getId());
                completions.add("clear");
            }
        } else if (base.equals("chatcolor") || base.equals("cc")) {
            if (args.length == 1) {
                for (ChatColorFormat fmt : plugin.getChatColorManager().getAllColors()) completions.add(fmt.getId());
                completions.add("clear");
                if (sender.hasPermission("thundercosmetics.admin")) completions.add("export");
            }
        } else if (base.equals("etiquetas") || base.equals("tags") || base.equals("tag")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("select", "clear"));
                if (sender.hasPermission("thundercosmetics.admin")) completions.add("set");
            } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
                for (Tag t : plugin.getTagManager().getAllTags()) completions.add(t.getId());
            }
        } else if (base.equals("glow") || base.equals("glows")) {
            if (args.length == 1) {
                for (AuraModel a : plugin.getGlowManager().getAllAuras()) completions.add(a.getId());
                completions.add("off");
            }
        } else if (base.equals("auras") || base.equals("aura")) {
            if (args.length == 1) {
                for (AuraParticleModel a : plugin.getAuraParticleManager().getAllAuras()) completions.add(a.getId());
                completions.add("off");
            }
        } else if (base.equals("miniaturas") || base.equals("pets") || base.equals("pet")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("summon", "despawn"));
            } else if (args.length == 2 && args[0].equalsIgnoreCase("summon")) {
                for (PetModel p : plugin.getPetManager().getAllPets()) completions.add(p.getId());
            }
        } else if (base.equals("trails") || base.equals("trail") || base.equals("estelas")) {
            if (args.length == 1) {
                for (TrailModel t : plugin.getTrailManager().getAllTrails()) completions.add(t.getId());
                completions.add("off");
            }
        } else if (base.equals("mensajes") || base.equals("joinmessages") || base.equals("entrada")) {
            if (args.length == 1) {
                for (JoinMessageModel m : plugin.getJoinMessageManager().getAllMessages()) completions.add(m.getId());
                completions.add("off");
            }
        }

        if (args.length == 0) return completions;
        String pref = args[args.length - 1].toLowerCase();
        List<String> filtered = new ArrayList<>();
        for (String s : completions) {
            if (s.toLowerCase().startsWith(pref)) filtered.add(s);
        }
        return filtered;
    }
}
