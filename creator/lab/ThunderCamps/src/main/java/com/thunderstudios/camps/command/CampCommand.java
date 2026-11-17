package com.thunderstudios.camps.command;

import com.thunderstudios.camps.ThunderCampsPlugin;
import com.thunderstudios.camps.config.CampConfig;
import com.thunderstudios.camps.manager.CampManager;
import com.thunderstudios.camps.model.CampModels.CampData;
import com.thunderstudios.camps.model.CampModels.RewardEntry;
import com.thunderstudios.camps.util.TextUtil;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class CampCommand implements CommandExecutor, TabCompleter {

    private final ThunderCampsPlugin plugin;
    private final CampConfig config;
    private final CampManager manager;

    public CampCommand(ThunderCampsPlugin plugin, CampConfig config, CampManager manager) {
        this.plugin = plugin;
        this.config = config;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thundercamps.admin")) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>No tienes permiso para usar este comando."));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "create" -> handleCreate(sender, args);
            case "setspawn" -> handleSetSpawn(sender, args);
            case "setchest" -> handleSetChest(sender, args);
            case "setinterval" -> handleSetInterval(sender, args);
            case "delete" -> handleDelete(sender, args);
            case "list" -> handleList(sender);
            case "start" -> handleStart(sender, args);
            case "stop" -> handleStop(sender, args);
            case "tp" -> handleTp(sender, args);
            case "addreward" -> handleAddReward(sender, args);
            case "additemedit" -> handleAddItemEdit(sender, args);
            case "reload" -> {
                manager.cleanupAllActive();
                config.loadAll();
                manager.resetAutoTimer();
                sender.sendMessage(TextUtil.parse(config.prefix + "<green>Configuración y campamentos recargados."));
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void handleCreate(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden ejecutar esto.");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp create <id>"));
            return;
        }
        String id = args[1];
        if (manager.getCamp(id) != null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Ya existe un campamento con ID <white>" + id + "</white>."));
            return;
        }
        CampData data = new CampData(id);
        data.spawnLocation = player.getLocation().clone();
        config.camps.put(id.toLowerCase(), data);
        config.saveCamps();

        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Campamento <gold>" + id + "</gold> creado con spawn en tu ubicación."));
        sender.sendMessage(TextUtil.parse(config.prefix + "<yellow>Ahora mira el bloque donde irá el cofre (o párate sobre él) y usa <aqua>/camp setchest " + id + "</aqua>."));
    }

    private void handleSetSpawn(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp setspawn <id>"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        data.spawnLocation = player.getLocation().clone();
        config.saveCamps();
        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Punto de aparición actualizado para <gold>" + data.id + "</gold>."));
    }

    private void handleSetChest(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp setchest <id>"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }

        Block target = player.getTargetBlockExact(5);
        Location chestLoc;
        if (target != null && !target.getType().isAir()) {
            // Si apunta a un cofre ya puesto, usar ese bloque; si apunta al suelo, usar el bloque encima
            if (target.getType() == Material.CHEST || target.getType() == Material.BARREL) {
                chestLoc = target.getLocation();
            } else {
                chestLoc = target.getLocation().add(0, 1, 0);
            }
        } else {
            chestLoc = player.getLocation().getBlock().getLocation();
        }

        data.chestLocation = chestLoc;
        config.saveCamps();
        if (data.nextSpawnMillis <= 0L) {
            manager.scheduleNextSpawn(data, System.currentTimeMillis());
        }
        manager.createOrUpdateHologram(data);
        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Cofre de <gold>" + data.id + "</gold> fijado en <aqua>"
                + chestLoc.getBlockX() + ", " + chestLoc.getBlockY() + ", " + chestLoc.getBlockZ() + "</aqua>."));
    }

    private void handleSetInterval(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp setinterval <id> <minutos> (0 = usar global)"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        int minutes = parseInt(args[2], -999);
        if (minutes == -999 || minutes < 0) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Introduce un número de minutos válido (>= 0)."));
            return;
        }
        data.intervalMinutes = (minutes == 0) ? -1 : minutes;
        config.saveCamps();
        manager.scheduleNextSpawn(data, System.currentTimeMillis());
        if (data.state == com.thunderstudios.camps.model.CampModels.CampState.IDLE && data.isReady()) {
            manager.createOrUpdateHologram(data);
        }

        if (minutes == 0) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<green>Campamento <gold>" + data.id + "</gold> ahora usa el intervalo global (<white>" + config.intervalMinutes + " min</white>)."));
        } else {
            sender.sendMessage(TextUtil.parse(config.prefix + "<green>Intervalo de <gold>" + data.id + "</gold> fijado en <white>" + minutes + " minutos</white>. Cuenta atrás reiniciada."));
        }
    }

    private void handleDelete(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp delete <id>"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        manager.stopCamp(data, false, false);
        config.camps.remove(data.id.toLowerCase());
        config.saveCamps();
        sender.sendMessage(TextUtil.parse(config.prefix + "<yellow>Campamento <gold>" + data.id + "</gold> eliminado."));
    }

    private void handleList(CommandSender sender) {
        if (config.camps.isEmpty()) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<gray>No hay campamentos registrados aún."));
            return;
        }
        sender.sendMessage(TextUtil.parse("<gold><bold>=== Campamentos Registrados ===</bold></gold>"));
        for (CampData data : config.camps.values()) {
            String ready = data.isReady() ? "<green>LISTO" : "<red>FALTA COFRE/SPAWN";
            String state = data.state.isActive() ? "<aqua>" + data.state.getLabel() : "<gray>Inactivo (<yellow>" + manager.getFormattedCountdown(data) + "<gray>)";
            int mins = manager.getEffectiveIntervalMinutes(data);
            sender.sendMessage(TextUtil.parse(" <yellow>• <white>" + data.id + "</white> | " + ready + " <gray>| Cada <white>" + mins + "m</white> | " + state));
        }
    }

    private void handleStart(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp start <id>"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        if (!data.isReady()) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Ese campamento no tiene spawn y cofre configurados."));
            return;
        }
        if (data.state.isActive()) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Ese campamento ya está activo."));
            return;
        }
        manager.startCamp(data, true);
        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Campamento <gold>" + data.id + "</gold> iniciado."));
    }

    private void handleStop(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp stop <id>"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        manager.stopCamp(data, false);
        sender.sendMessage(TextUtil.parse(config.prefix + "<yellow>Campamento <gold>" + data.id + "</gold> detenido y limpiado."));
    }

    private void handleTp(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp tp <id>"));
            return;
        }
        CampData data = manager.getCamp(args[1]);
        if (data == null || data.spawnLocation == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento o spawn no encontrado."));
            return;
        }
        player.teleport(data.spawnLocation);
        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Teletransportado al campamento <gold>" + data.id + "</gold>."));
    }

    private void handleAddReward(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        if (args.length < 2) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp addreward <id|default> [probabilidad 0.0-1.0] [min] [max]"));
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Debes tener un ítem en la mano principal."));
            return;
        }

        double chance = (args.length >= 3) ? parseDouble(args[2], 1.0) : 1.0;
        int min = (args.length >= 4) ? parseInt(args[3], hand.getAmount()) : hand.getAmount();
        int max = (args.length >= 5) ? parseInt(args[4], min) : min;

        String target = args[1];
        if (target.equalsIgnoreCase("default")) {
            config.addDefaultCustomReward(hand, chance, min, max);
            sender.sendMessage(TextUtil.parse(config.prefix + "<green>Ítem añadido a las recompensas globales (default)."));
            return;
        }

        CampData data = manager.getCamp(target);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        ItemStack clone = hand.clone();
        clone.setAmount(1);
        data.customRewards.add(new RewardEntry(clone, min, max, chance));
        config.saveCamps();
        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Ítem añadido a las recompensas de <gold>" + data.id + "</gold>."));
    }

    private void handleAddItemEdit(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Uso: /camp additemedit <id|default> <id_itemedit> [prob 0.0-1.0] [min] [max]"));
            return;
        }
        String target = args[1];
        String ieId = args[2];

        config.loadItemEditDb();
        ItemStack resolved = config.getItemEditStack(ieId);
        if (resolved == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>No se encontró el ítem <white>" + ieId + "</white> en ItemEdit (server-database.yml)."));
            return;
        }

        double chance = (args.length >= 4) ? parseDouble(args[3], 1.0) : 1.0;
        int min = (args.length >= 5) ? parseInt(args[4], 1) : 1;
        int max = (args.length >= 6) ? parseInt(args[5], min) : min;

        if (target.equalsIgnoreCase("default")) {
            config.addDefaultItemEditReward(ieId, resolved, chance, min, max);
            sender.sendMessage(TextUtil.parse(config.prefix + "<green>Ítem de ItemEdit <gold>" + ieId + "</gold> añadido a las recompensas globales."));
            return;
        }

        CampData data = manager.getCamp(target);
        if (data == null) {
            sender.sendMessage(TextUtil.parse(config.prefix + "<red>Campamento no encontrado."));
            return;
        }
        data.customRewards.add(new RewardEntry(resolved, min, max, chance, ieId, null));
        config.saveCamps();
        sender.sendMessage(TextUtil.parse(config.prefix + "<green>Ítem de ItemEdit <gold>" + ieId + "</gold> añadido a <gold>" + data.id + "</gold>."));
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(TextUtil.parse("<gold><bold>=== ThunderCamps - Ayuda ===</bold></gold>"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp create <id> <gray>- Crea un campamento y fija su spawn aquí"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp setspawn <id> <gray>- Cambia el punto de aparición de las hordas"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp setchest <id> <gray>- Fija el cofre en el bloque que miras"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp setinterval <id> <min> <gray>- Fija cada cuántos minutos sale ese campamento"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp start <id> <gray>- Inicia manualmente un campamento"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp stop <id> <gray>- Detiene y limpia un campamento activo"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp addreward <id|default> [prob] [min] [max] <gray>- Añade el ítem en mano al botín"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp additemedit <id|default> <id_ie> [prob] [min] [max] <gray>- Vincula un ítem de ItemEdit"));
        sender.sendMessage(TextUtil.parse(" <aqua>/camp list <gray>| <aqua>/camp tp <id> <gray>| <aqua>/camp delete <id> <gray>| <aqua>/camp reload"));
    }

    private double parseDouble(String s, double def) {
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return def; }
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return def; }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("thundercamps.admin")) return List.of();
        if (args.length == 1) {
            return filterPrefix(Arrays.asList("create", "setspawn", "setchest", "setinterval", "delete", "list", "start", "stop", "tp", "addreward", "additemedit", "reload"), args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (List.of("setspawn", "setchest", "setinterval", "delete", "start", "stop", "tp", "addreward", "additemedit").contains(sub)) {
                List<String> ids = new ArrayList<>();
                if (sub.equals("addreward") || sub.equals("additemedit")) ids.add("default");
                for (CampData c : config.camps.values()) ids.add(c.id);
                return filterPrefix(ids, args[1]);
            }
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> options, String prefix) {
        String p = prefix.toLowerCase();
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase().startsWith(p)) out.add(o);
        }
        return out;
    }
}
