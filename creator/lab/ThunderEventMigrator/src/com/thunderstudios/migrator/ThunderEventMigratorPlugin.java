package com.thunderstudios.migrator;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;

public class ThunderEventMigratorPlugin extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {

    private NamespacedKey wandKey;
    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();
    private EventPackageIO packageIO;

    @Override
    public void onEnable() {
        this.wandKey = new NamespacedKey(this, "emig_wand");
        this.packageIO = new EventPackageIO(this);

        File exportsDir = new File(getDataFolder(), "exports");
        if (!exportsDir.exists()) exportsDir.mkdirs();

        var cmd = getCommand("emig");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ThunderEventMigrator v1.0.0 habilitado.");
    }

    public File getExportsDir() {
        return new File(getDataFolder(), "exports");
    }

    private String msg(String s) {
        return ChatColor.translateAlternateColorCodes('&', "&8[&6EventMigrator&8] &r" + s);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thundereventmigrator.admin")) {
            sender.sendMessage(msg("&cNo tienes permiso."));
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "wand" -> {
                if (!(sender instanceof Player p)) return true;
                ItemStack wand = new ItemStack(Material.NETHERITE_HOE);
                ItemMeta meta = wand.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&6&lVarita EventMigrator"));
                    meta.setLore(List.of(
                            ChatColor.translateAlternateColorCodes('&', "&eClick Izquierdo: &fFijar Pos1"),
                            ChatColor.translateAlternateColorCodes('&', "&eClick Derecho: &fFijar Pos2")
                    ));
                    meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
                    wand.setItemMeta(meta);
                }
                p.getInventory().addItem(wand);
                p.sendMessage(msg("&aVarita entregada."));
            }
            case "pos1" -> {
                if (!(sender instanceof Player p)) return true;
                Location loc = p.getLocation().getBlock().getLocation();
                pos1Map.put(p.getUniqueId(), loc);
                p.sendMessage(msg("&aPos1 fijado en &f" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
            }
            case "pos2" -> {
                if (!(sender instanceof Player p)) return true;
                Location loc = p.getLocation().getBlock().getLocation();
                pos2Map.put(p.getUniqueId(), loc);
                p.sendMessage(msg("&aPos2 fijado en &f" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
            }
            case "export" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    p.sendMessage(msg("&cUso: /emig export <nombre>"));
                    return true;
                }
                Location p1 = pos1Map.get(p.getUniqueId());
                Location p2 = pos2Map.get(p.getUniqueId());
                if (p1 == null || p2 == null || !Objects.equals(p1.getWorld(), p2.getWorld())) {
                    p.sendMessage(msg("&cDebes seleccionar Pos1 y Pos2 en el mismo mundo."));
                    return true;
                }
                String name = args[1].replaceAll("[^a-zA-Z0-9_-]", "");
                if (name.isEmpty()) {
                    p.sendMessage(msg("&cNombre inválido."));
                    return true;
                }
                packageIO.exportRegion(p, p1, p2, name);
            }
            case "import" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    p.sendMessage(msg("&cUso: /emig import <nombre> [here|original]"));
                    return true;
                }
                String name = args[1].replaceAll("[^a-zA-Z0-9_-]", "");
                if (name.isEmpty()) {
                    p.sendMessage(msg("&cNombre inválido."));
                    return true;
                }
                boolean useOriginal = args.length >= 3 && args[2].equalsIgnoreCase("original");
                packageIO.importRegion(p, name, useOriginal);
            }
            case "undo" -> {
                packageIO.undoLastImport(sender);
            }
            case "clear" -> {
                if (args.length < 2) {
                    sender.sendMessage(msg("&cUso: /emig clear <nombre> <mundo> <x> <y> <z>"));
                    return true;
                }
                String name = args[1].replaceAll("[^a-zA-Z0-9_-]", "");
                if (name.isEmpty()) {
                    sender.sendMessage(msg("&cNombre inválido."));
                    return true;
                }
                if (args.length >= 6) {
                    try {
                        String worldName = args[2];
                        int x = Integer.parseInt(args[3]);
                        int y = Integer.parseInt(args[4]);
                        int z = Integer.parseInt(args[5]);
                        packageIO.clearImportedRegion(sender, name, worldName, x, y, z);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(msg("&cCoordenadas inválidas."));
                    }
                } else if (sender instanceof Player p) {
                    Location l = p.getLocation();
                    packageIO.clearImportedRegion(sender, name, l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
                } else {
                    sender.sendMessage(msg("&cUso desde consola: /emig clear <nombre> <mundo> <x> <y> <z>"));
                }
            }
            case "list" -> {
                File[] files = getExportsDir().listFiles((d, n) -> n.endsWith(".tevent"));
                if (files == null || files.length == 0) {
                    sender.sendMessage(msg("&7No hay paquetes exportados en &fexports/&7."));
                    return true;
                }
                sender.sendMessage(msg("&6Paquetes disponibles:"));
                for (File f : files) {
                    sender.sendMessage(ChatColor.translateAlternateColorCodes('&', " &8- &e" + f.getName().replace(".tevent", "") + " &7(" + (f.length() / 1024) + " KB)"));
                }
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(msg("&6Comandos:"));
        sender.sendMessage(ChatColor.GRAY + " /emig wand &8- &fVarita de seleccion Pos1/Pos2");
        sender.sendMessage(ChatColor.GRAY + " /emig pos1 | pos2 &8- &fFijar esquinas manualmente");
        sender.sendMessage(ChatColor.GRAY + " /emig export <nombre> &8- &fGuardar construccion, NPCs, hologramas, crates y evento");
        sender.sendMessage(ChatColor.GRAY + " /emig import <nombre> [here|original] &8- &fPegar todo en tu posicion u origen");
        sender.sendMessage(ChatColor.GRAY + " /emig undo &8- &fDeshacer la ultima importacion");
        sender.sendMessage(ChatColor.GRAY + " /emig clear <nombre> <mundo> <x> <y> <z> &8- &fLimpiar una importacion previa");
        sender.sendMessage(ChatColor.GRAY + " /emig list &8- &fListar paquetes .tevent");
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        ItemStack item = event.getItem();
        if (item == null || item.getType() != Material.NETHERITE_HOE) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE)) return;

        Player p = event.getPlayer();
        if (!p.hasPermission("thundereventmigrator.admin")) return;
        Block b = event.getClickedBlock();
        if (b == null) return;

        event.setCancelled(true);
        Location loc = b.getLocation();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1Map.put(p.getUniqueId(), loc);
            p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
            p.sendMessage(msg("&aPos1 fijado en &f" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            pos2Map.put(p.getUniqueId(), loc);
            p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.8f);
            p.sendMessage(msg("&aPos2 fijado en &f" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("thundereventmigrator.admin")) return List.of();
        if (args.length == 1) {
            return List.of("wand", "pos1", "pos2", "export", "import", "undo", "clear", "list");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("import") || args[0].equalsIgnoreCase("clear"))) {
            File[] files = getExportsDir().listFiles((d, n) -> n.endsWith(".tevent"));
            List<String> out = new ArrayList<>();
            if (files != null) {
                for (File f : files) out.add(f.getName().replace(".tevent", ""));
            }
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("import")) {
            return List.of("here", "original");
        }
        return List.of();
    }
}
