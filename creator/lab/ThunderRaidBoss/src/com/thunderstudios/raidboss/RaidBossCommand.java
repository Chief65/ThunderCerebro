package com.thunderstudios.raidboss;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class RaidBossCommand implements CommandExecutor, TabCompleter {

    private final ThunderRaidBossPlugin plugin;
    private final RaidBossManager manager;

    public RaidBossCommand(ThunderRaidBossPlugin plugin, RaidBossManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("setboss")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Solo jugadores pueden ejecutar /setboss.");
                return true;
            }
            manager.setBossSpawn(player);
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            manager.reloadConfiguration();
            sender.sendMessage(manager.getPrefix() + "§aConfiguración de §eThunderRaidBoss §arecargada correctamente.");
            return true;
        }

        if (sub.equals("stop") || sub.equals("clean") || sub.equals("cleanup")) {
            if (manager.isActive()) {
                manager.stopEncounter("Detenido manualmente por " + sender.getName());
            } else {
                manager.purgeAllArenaOrphans();
                sender.sendMessage(manager.getPrefix() + "§aArena limpiada (hologramas, cristales y entidades huérfanas eliminadas).");
            }
            return true;
        }

        if (sub.equals("status")) {
            sender.sendMessage(manager.getStatusMessage());
            return true;
        }

        if (sub.equals("start") || sub.equals("spawn")) {
            manager.startEncounter(sender);
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden ejecutar este subcomando.");
            return true;
        }

        switch (sub) {
            case "wand" -> manager.giveSelectionWand(player);
            case "zonewand" -> manager.giveEventZoneWand(player);
            case "zonepos1" -> manager.setEventZonePos1(player, null);
            case "zonepos2" -> manager.setEventZonePos2(player, null);
            case "addcrystal" -> manager.addCrystalSpawn(player);
            case "clearcrystals" -> manager.clearCrystalSpawns(player);
            case "listcrystals" -> manager.listCrystalSpawns(player);
            case "pos1" -> manager.setPos1(player, null);
            case "pos2" -> manager.setPos2(player, null);
            case "setboss", "setspawn", "setcenter", "here" -> manager.setBossSpawn(player);
            case "start", "spawn" -> manager.startEncounter(player);
            case "laugh", "risa" -> {
                manager.playBossLaugh(player);
                player.sendMessage(manager.getPrefix() + "§6🎃 Reproduciendo risa grave del Jinete Calabaza...");
            }
            case "phase" -> {
                if (!manager.isActive()) {
                    if (!manager.startEncounter(player)) return true;
                }
                int targetPhase = 3;
                if (args.length >= 2) {
                    try {
                        targetPhase = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }
                manager.forcePhase(targetPhase);
            }
            case "skill" -> {
                if (!manager.isActive()) {
                    if (!manager.startEncounter(player)) return true;
                }
                if (args.length < 2) {
                    player.sendMessage(manager.getPrefix() + "§eUsa: §f/raidboss skill <nombreSkillMythicMobs>");
                    return true;
                }
                String skillName = args[1];
                if (manager.castMythicSkill(skillName)) {
                    player.sendMessage(manager.getPrefix() + "§aSkill §e" + skillName + " §aejecutada sobre el Jefe.");
                } else {
                    player.sendMessage(manager.getPrefix() + "§cNo se pudo ejecutar la skill §e" + skillName + "§c. Verifica que exista en boss_skills.yml o Lerfing_Skills_ES.yml.");
                }
            }
            case "event" -> {
                if (!manager.isActive()) {
                    if (!manager.startEncounter(player)) {
                        return true;
                    }
                }
                if (args.length < 2) {
                    player.sendMessage(manager.getPrefix() + "§eUsa: §f/raidboss event <swords|storm|tornado|minions|bats|weakpoints|lava|shockwave|skillName>");
                    return true;
                }
                String evKey = args[1];
                if (!manager.triggerNamedEvent(evKey)) {
                    player.sendMessage(manager.getPrefix() + "§cEvento o skill desconocido: §e" + evKey);
                }
            }
            default -> sendHelp(player);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        sender.sendMessage("§6§l🎃 THUNDER RAID BOSS (3 FASES + LERFING & BOSS_SKILLS) 🎃");
        sender.sendMessage(" §e/setboss §8— §fSituar el Trono del Jefe en tu posición");
        sender.sendMessage(" §e/raidboss wand §8— §fRecibir Cetro selector de región y trono");
        sender.sendMessage(" §e/raidboss zonewand §8— §fRecibir selector de Zona del Evento (música/cinemáticas)");
        sender.sendMessage(" §e/raidboss addcrystal | clearcrystals | listcrystals §8— §fPuntos de Cristales Calabaza");
        sender.sendMessage(" §e/raidboss start §8— §fIniciar el encuentro (Fase 1 sentado)");
        sender.sendMessage(" §e/raidboss phase <1|2|3> §8— §fSaltar de fase (Fase 3 = Sale a cazar)");
        sender.sendMessage(" §e/raidboss event <swords|storm|tornado|minions|bats|weakpoints|lava|shockwave>");
        sender.sendMessage(" §e/raidboss skill <skillMythicMobs> §8— §fLanzar cualquier skill de boss_skills / Lerfing");
        sender.sendMessage(" §e/raidboss reload §8— §fRecargar config.yml en caliente");
        sender.sendMessage(" §e/raidboss stop §8— §fDetener el encuentro y limpiar hologramas/mapa");
        sender.sendMessage("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("setboss")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return Arrays.asList("setboss", "wand", "zonewand", "zonepos1", "zonepos2", "addcrystal", "clearcrystals", "listcrystals", "pos1", "pos2", "start", "phase", "event", "skill", "laugh", "reload", "stop", "status");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("phase")) {
            return Arrays.asList("1", "2", "3");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("event")) {
            Set<String> opts = new LinkedHashSet<>(Arrays.asList(
                    "swords", "storm", "tornado", "minions", "bats", "weakpoints", "lava", "shockwave"
            ));
            ConfigurationSection sec = plugin.getConfig().getConfigurationSection("events");
            if (sec != null) {
                opts.addAll(sec.getKeys(false));
            }
            return new ArrayList<>(opts);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("skill")) {
            return Arrays.asList(
                    "lluviaespadasJinete", "lluviatruenosJinete",
                    "Invocar90Jinete", "Invocar80Jinete", "Invocar70Jinete", "Invocar60Jinete", "Invocar50Jinete",
                    "InvocarMurcielagos", "holy_sword_rain", "defensive_sword_rain",
                    "demon_sword_encirclement_nokb", "lightning_storm_mob", "skyking_tornado_bullets",
                    "tornado_circle", "hurricane_wave", "fire_ground_slam", "dripstone_smasher"
            );
        }
        return Collections.emptyList();
    }
}
