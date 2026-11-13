package com.thunderstudios.blockparty;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

public class BlockPartyManager {

    private final ThunderBlockPartyPlugin plugin;
    private final Random random = new Random();

    private Location pos1;
    private Location pos2;

    private boolean running = false;
    private GamePhase phase = GamePhase.IDLE;

    private World arenaWorld;
    private int minX, maxX, minZ, maxZ, floorY;
    private int activeMinX, activeMaxX, activeMinZ, activeMaxZ;

    private int currentRound = 0;
    private int currentCall = 0;
    private int initialPlayerCount = 0;
    private final int maxRounds = 5;
    private final int maxCallsPerRound = 6;

    private PartyColor targetColor;
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Set<UUID> alivePlayers = new LinkedHashSet<>();
    private final Set<UUID> fallenInCurrentCall = new LinkedHashSet<>();
    private final Map<UUID, Location> lastSafeLocations = new HashMap<>();
    private final Map<UUID, PlayerBackup> playerBackups = new HashMap<>();

    // Bloques originales antes de iniciar el evento
    private final Map<BlockCoord, BlockData> originalBlocks = new HashMap<>();
    // Bloques generados en la llamada actual (para saber cuales son trampa)
    private final Map<BlockCoord, PartyColor> currentFloorColors = new HashMap<>();
    private final Set<BlockCoord> trapBlocks = new HashSet<>();

    private BlockDisplay indicatorDisplay;
    private BukkitTask activeTask;
    private BukkitTask fallCheckTask;

    public enum GamePhase {
        IDLE,
        STARTING,
        ROUND_INTRO,
        SEARCHING_COLOR,
        FLOOR_COLLAPSED,
        ENDING
    }

    private record BlockCoord(int x, int y, int z) {}

    private record PlayerBackup(
            ItemStack[] contents,
            ItemStack[] armor,
            GameMode gameMode,
            boolean allowFlight,
            boolean flying,
            Location startLocation
    ) {}

    public BlockPartyManager(ThunderBlockPartyPlugin plugin) {
        this.plugin = plugin;
        loadPositionsFromConfig();
    }

    private void loadPositionsFromConfig() {
        FileConfiguration cfg = plugin.getConfig();
        if (cfg.contains("arena.world") && cfg.contains("arena.pos1") && cfg.contains("arena.pos2")) {
            World w = Bukkit.getWorld(cfg.getString("arena.world", ""));
            if (w != null) {
                pos1 = new Location(w,
                        cfg.getInt("arena.pos1.x"),
                        cfg.getInt("arena.pos1.y"),
                        cfg.getInt("arena.pos1.z"));
                pos2 = new Location(w,
                        cfg.getInt("arena.pos2.x"),
                        cfg.getInt("arena.pos2.y"),
                        cfg.getInt("arena.pos2.z"));
            }
        }
    }

    private void savePositionsToConfig() {
        if (pos1 == null || pos2 == null || pos1.getWorld() == null) return;
        FileConfiguration cfg = plugin.getConfig();
        cfg.set("arena.world", pos1.getWorld().getName());
        cfg.set("arena.pos1.x", pos1.getBlockX());
        cfg.set("arena.pos1.y", pos1.getBlockY());
        cfg.set("arena.pos1.z", pos1.getBlockZ());
        cfg.set("arena.pos2.x", pos2.getBlockX());
        cfg.set("arena.pos2.y", pos2.getBlockY());
        cfg.set("arena.pos2.z", pos2.getBlockZ());
        plugin.saveConfig();
    }

    private Location resolveFloorLocation(Player player) {
        Block feet = player.getLocation().getBlock();
        Block below = feet.getRelative(BlockFace.DOWN);
        if (feet.getType().isAir() && !below.getType().isAir()) {
            return below.getLocation();
        }
        return feet.getLocation();
    }

    public void setPos1(Player player) {
        Location loc = resolveFloorLocation(player);
        this.pos1 = loc;
        if (this.pos2 != null && ! Objects.equals(this.pos1.getWorld(), this.pos2.getWorld())) {
            this.pos2 = null;
        }
        savePositionsToConfig();
        player.sendMessage("§8[§6§lBlockParty§8] §aPosición 1 establecida en §e("
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ") §7[" + loc.getWorld().getName() + "]");
        sendRegionSummaryIfReady(player);
    }

    public void setPos2(Player player) {
        Location loc = resolveFloorLocation(player);
        this.pos2 = loc;
        if (this.pos1 != null && !Objects.equals(this.pos1.getWorld(), this.pos2.getWorld())) {
            this.pos1 = null;
        }
        savePositionsToConfig();
        player.sendMessage("§8[§6§lBlockParty§8] §aPosición 2 establecida en §e("
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ") §7[" + loc.getWorld().getName() + "]");
        sendRegionSummaryIfReady(player);
    }

    private void sendRegionSummaryIfReady(Player player) {
        if (pos1 != null && pos2 != null && Objects.equals(pos1.getWorld(), pos2.getWorld())) {
            int width = Math.abs(pos1.getBlockX() - pos2.getBlockX()) + 1;
            int length = Math.abs(pos1.getBlockZ() - pos2.getBlockZ()) + 1;
            int y = pos1.getBlockY();
            player.sendMessage("§8[§6§lBlockParty§8] §fRegión lista: §b" + width + "x" + length
                    + " §7(Altura suelo Y=" + y + "). Usa §e/touchminigame §7para iniciar.");
        }
    }

    public boolean startMinigame(Player starter, int startAtRound) {
        if (running) {
            starter.sendMessage("§8[§6§lBlockParty§8] §cYa hay una partida en curso. Usa §e/touchminigame stop §cpara detenerla.");
            return false;
        }
        if (pos1 == null || pos2 == null || pos1.getWorld() == null || !Objects.equals(pos1.getWorld(), pos2.getWorld())) {
            starter.sendMessage("§8[§6§lBlockParty§8] §cPrimero debes seleccionar la región de la arena con §e//pos 1 §cy §e//pos2§c.");
            return false;
        }

        this.arenaWorld = pos1.getWorld();
        this.minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        this.maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        this.minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        this.maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());
        this.floorY = pos1.getBlockY();

        if ((maxX - minX + 1) < 4 || (maxZ - minZ + 1) < 4) {
            starter.sendMessage("§8[§6§lBlockParty§8] §cLa región seleccionada es demasiado pequeña ("
                    + (maxX - minX + 1) + "x" + (maxZ - minZ + 1) + "). Mínimo 4x4 bloques.");
            return false;
        }

        this.activeMinX = minX;
        this.activeMaxX = maxX;
        this.activeMinZ = minZ;
        this.activeMaxZ = maxZ;

        // Guardar bloques originales de la región
        originalBlocks.clear();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                Block b = arenaWorld.getBlockAt(x, floorY, z);
                originalBlocks.put(new BlockCoord(x, floorY, z), b.getBlockData().clone());
            }
        }

        // Detectar jugadores dentro o cerca de la arena
        participants.clear();
        alivePlayers.clear();
        fallenInCurrentCall.clear();
        playerBackups.clear();
        lastSafeLocations.clear();

        for (Player p : arenaWorld.getPlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            Location l = p.getLocation();
            if (l.getBlockX() >= minX - 3 && l.getBlockX() <= maxX + 3
                    && l.getBlockZ() >= minZ - 3 && l.getBlockZ() <= maxZ + 3
                    && l.getBlockY() >= floorY - 4 && l.getBlockY() <= floorY + 20) {
                registerParticipant(p);
            }
        }

        // Si el administrador ejecutó /touchminigame desde fuera de la arena y no había nadie dentro, lo metemos a él
        if (participants.isEmpty()) {
            registerParticipant(starter);
        }

        this.initialPlayerCount = alivePlayers.size();
        this.running = true;
        this.currentRound = Math.max(1, Math.min(maxRounds, startAtRound)) - 1;
        this.currentCall = 0;
        this.phase = GamePhase.STARTING;

        // Generar el suelo inicial antes de teletransportar por si estaba vacío
        generateArenaFloor(1, null, false);

        // Asegurar que todos los participantes estén sobre la arena
        Location centerSpawn = getArenaCenterLocation().add(0, 1.2, 0);
        for (UUID uuid : alivePlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                Location pl = p.getLocation();
                if (pl.getBlockX() < minX || pl.getBlockX() > maxX
                        || pl.getBlockZ() < minZ || pl.getBlockZ() > maxZ
                        || pl.getY() < floorY + 0.5 || pl.getY() > floorY + 5) {
                    p.teleport(centerSpawn);
                }
                lastSafeLocations.put(uuid, p.getLocation());
            }
        }

        spawnOrUpdateIndicator(Material.WHITE_CONCRETE, Color.WHITE);
        startFallMonitor();

        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        broadcastToArena("§6§l⚡ BLOCK PARTY §8— §e¡EL CONCURSO VA A COMENZAR!");
        broadcastToArena("§7Jugadores participantes: §a" + initialPlayerCount + " §8| §7Máximo de rondas: §e" + maxRounds);
        if (initialPlayerCount == 1) {
            broadcastToArena("§b[Modo 1 Jugador] §7Avanzarás por las 5 rondas mientras sobrevivas (2 llamadas por ronda).");
        } else {
            broadcastToArena("§7La ronda avanza al caer al menos 1 jugador (mínimo 1 superviviente para pasar).");
        }
        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        // Cuenta atrás inicial de 4 segundos
        activeTask = new BukkitRunnable() {
            int count = 4;

            @Override
            public void run() {
                if (!running) {
                    cancel();
                    return;
                }
                if (count > 0) {
                    showTitleToArena(
                            Component.text("BLOCK PARTY", NamedTextColor.GOLD, TextDecoration.BOLD),
                            Component.text("Comenzando en " + count + "s...", NamedTextColor.YELLOW),
                            0, 25, 5
                    );
                    playSoundToArena(Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, count == 1 ? 1.5f : 1.0f);
                    count--;
                } else {
                    cancel();
                    nextRound();
                }
            }
        }.runTaskTimer(plugin, 0L, 20L);

        return true;
    }

    private void registerParticipant(Player p) {
        UUID uuid = p.getUniqueId();
        participants.add(uuid);
        alivePlayers.add(uuid);
        playerBackups.put(uuid, new PlayerBackup(
                p.getInventory().getContents().clone(),
                p.getInventory().getArmorContents().clone(),
                p.getGameMode(),
                p.getAllowFlight(),
                p.isFlying(),
                p.getLocation().clone()
        ));
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setGameMode(GameMode.ADVENTURE);
        p.getInventory().clear();
        p.setHealth(20.0);
        p.setFoodLevel(20);
    }

    private void startFallMonitor() {
        if (fallCheckTask != null) fallCheckTask.cancel();
        fallCheckTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!running) {
                    cancel();
                    return;
                }
                double fallThreshold = floorY - 1.65;
                for (UUID uuid : new ArrayList<>(alivePlayers)) {
                    if (fallenInCurrentCall.contains(uuid)) continue;
                    Player p = Bukkit.getPlayer(uuid);
                    if (p == null || !p.isOnline()) {
                        handleDisconnect(uuid);
                        continue;
                    }
                    Location loc = p.getLocation();
                    if (loc.getY() >= floorY + 0.5 && isInsideActiveArena(loc.getBlockX(), loc.getBlockZ())) {
                        lastSafeLocations.put(uuid, loc.clone());
                    }
                    if (loc.getY() < fallThreshold && (phase == GamePhase.SEARCHING_COLOR || phase == GamePhase.FLOOR_COLLAPSED)) {
                        markPlayerFallenInCall(p);
                    }
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    private boolean isInsideActiveArena(int x, int z) {
        return x >= activeMinX && x <= activeMaxX && z >= activeMinZ && z <= activeMaxZ;
    }

    private void handleDisconnect(UUID uuid) {
        alivePlayers.remove(uuid);
        fallenInCurrentCall.remove(uuid);
        broadcastToArena("§8[§6§lBlockParty§8] §cUn participante se ha desconectado y queda eliminado.");
        if (alivePlayers.isEmpty()) {
            stopMinigame("Todos los jugadores se desconectaron.");
        }
    }

    private void markPlayerFallenInCall(Player p) {
        UUID uuid = p.getUniqueId();
        if (!fallenInCurrentCall.add(uuid)) return;

        // Efecto visual de caída para dron y cámara
        Location dropLoc = p.getLocation().clone();
        dropLoc.setY(floorY + 0.5);
        arenaWorld.spawnParticle(Particle.EXPLOSION, dropLoc, 3, 0.3, 0.3, 0.3, 0.05);
        arenaWorld.playSound(dropLoc, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.2f);

        // Teletransportar provisionalmente a modo espera aérea por si hay empate global y debe repetirse la llamada
        p.setAllowFlight(true);
        p.setFlying(true);
        p.teleport(getArenaCenterLocation().add(0, 6.0, 0));
        p.sendActionBar(Component.text("¡Has caído! Esperando resolución de la llamada...", NamedTextColor.RED));
    }

    private void nextRound() {
        if (!running) return;

        currentRound++;
        currentCall = 0;

        if (currentRound > maxRounds) {
            declareWinners();
            return;
        }

        phase = GamePhase.ROUND_INTRO;

        // Calcular reducción de bordes según la ronda (Ronda 4 y Ronda 5 reducen la arena)
        updateArenaBoundsForRound(currentRound);

        // Teleportar a jugadores vivos que hayan quedado en un borde que acaba de desaparecer
        ensurePlayersInsideActiveBounds();

        // Generar un suelo limpio para el inicio de la ronda
        generateArenaFloor(currentRound, null, false);
        spawnOrUpdateIndicator(Material.WHITE_CONCRETE, Color.WHITE);

        double baseTime = getBaseTimeForRound(currentRound);
        String roundDesc = getRoundInternalDescription(currentRound);

        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        broadcastToArena("§6§lRONDA " + currentRound + " DE " + maxRounds + " §8— §fTiempo inicial: §e" + String.format(Locale.US, "%.1fs", baseTime));
        broadcastToArena("§7Jugadores en pie: §a" + alivePlayers.size() + " §8| §7Estado: §f" + roundDesc);
        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        showTitleToArena(
                Component.text("RONDA " + currentRound, NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("Tiempo inicial: " + String.format(Locale.US, "%.1fs", baseTime), NamedTextColor.YELLOW),
                5, 35, 10
        );
        playSoundToArena(Sound.EVENT_RAID_HORN, 0.8f, 1.2f);

        activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!running) return;
                startNextCall();
            }
        }.runTaskLater(plugin, 50L);
    }

    private double getBaseTimeForRound(int round) {
        return switch (round) {
            case 1 -> 5.0;
            case 2 -> 4.5;
            case 3 -> 4.0;
            case 4 -> 3.5;
            default -> 3.0; // Ronda 5 (Final)
        };
    }

    private String getRoundInternalDescription(int round) {
        return switch (round) {
            case 1 -> "Suelo completo (Parches 3x3 · 6 colores)";
            case 2 -> "Velocidad aumentada (Menos tiempo por llamada)";
            case 3 -> "¡Cuidado! Bloques trampa activos en la pista";
            case 4 -> "Arena reducida (Se retiran los bordes exteriores)";
            default -> "¡GRAN FINAL! Plataforma mínima y solo 3 colores";
        };
    }

    private void updateArenaBoundsForRound(int round) {
        int totalW = maxX - minX + 1;
        int totalL = maxZ - minZ + 1;

        double shrinkRatio = 0.0;
        if (round == 4) {
            shrinkRatio = 0.18; // Quita 18% por lado (~36% total)
        } else if (round >= 5) {
            shrinkRatio = 0.30; // Quita 30% por lado (~60% total)
        }

        int marginX = Math.max(0, (int) Math.floor(totalW * shrinkRatio));
        int marginZ = Math.max(0, (int) Math.floor(totalL * shrinkRatio));

        // Garantizar al menos 4x4 en el centro
        if (totalW - (marginX * 2) < 4) marginX = Math.max(0, (totalW - 4) / 2);
        if (totalL - (marginZ * 2) < 4) marginZ = Math.max(0, (totalL - 4) / 2);

        activeMinX = minX + marginX;
        activeMaxX = maxX - marginX;
        activeMinZ = minZ + marginZ;
        activeMaxZ = maxZ - marginZ;

        // Limpiar con AIRE los bordes retirados
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!isInsideActiveArena(x, z)) {
                    Block b = arenaWorld.getBlockAt(x, floorY, z);
                    if (!b.getType().isAir()) {
                        b.setType(Material.AIR, false);
                        arenaWorld.spawnParticle(Particle.CLOUD, x + 0.5, floorY + 0.5, z + 0.5, 1, 0.1, 0.1, 0.1, 0.01);
                    }
                }
            }
        }
    }

    private void ensurePlayersInsideActiveBounds() {
        Location safeCenter = getArenaCenterLocation().add(0, 1.1, 0);
        for (UUID uuid : alivePlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                Location l = p.getLocation();
                if (!isInsideActiveArena(l.getBlockX(), l.getBlockZ()) || l.getY() < floorY + 0.5) {
                    p.teleport(safeCenter);
                }
            }
        }
    }

    private void startNextCall() {
        if (!running) return;

        currentCall++;
        fallenInCurrentCall.clear();

        boolean forcedCall = (currentCall >= maxCallsPerRound);
        double baseTime = getBaseTimeForRound(currentRound);
        double callDurationSeconds = forcedCall
                ? 2.0
                : Math.max(2.0, baseTime - ((currentCall - 1) * 0.5));

        List<PartyColor> availableColors = getAvailableColorsForRound(currentRound);
        targetColor = availableColors.get(random.nextInt(availableColors.size()));

        // Generar el suelo con parches 2x2 o 3x3 garantizando que el color objetivo exista
        generateArenaFloor(currentRound, targetColor, forcedCall);

        // Actualizar indicador gigante sobre la arena y entregar el bloque en la hotbar
        spawnOrUpdateIndicator(targetColor.getMaterial(), targetColor.getBukkitColor());
        giveColorBlockToPlayers(targetColor);

        phase = GamePhase.SEARCHING_COLOR;

        if (forcedCall) {
            broadcastToArena("§c§l⚠ ¡LLAMADA FORZADA! §7Tiempo mínimo (§e2.0s§7) y solo §c2 parches §7disponibles.");
            playSoundToArena(Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.5f);
        }

        broadcastToArena("§8[§6R" + currentRound + "·L" + currentCall + "§8] §f¡Corre al color "
                + targetColor.getLegacyFormatted() + " §fen §e" + String.format(Locale.US, "%.1fs", callDurationSeconds) + "§f!");

        showTitleToArena(
                Component.text("¡" + targetColor.getDisplayName() + "!", targetColor.getTextColor(), TextDecoration.BOLD),
                Component.text(
                        (forcedCall ? "¡LLAMADA FORZADA! " : "") + String.format(Locale.US, "%.1f segundos", callDurationSeconds),
                        forcedCall ? NamedTextColor.RED : NamedTextColor.WHITE
                ),
                0, 25, 5
        );
        playSoundToArena(Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.8f);

        int totalTicks = Math.max(20, (int) Math.round(callDurationSeconds * 20.0));

        activeTask = new BukkitRunnable() {
            int ticksLeft = totalTicks;

            @Override
            public void run() {
                if (!running) {
                    cancel();
                    return;
                }

                if (ticksLeft <= 0) {
                    cancel();
                    collapseFloor();
                    return;
                }

                // En Ronda 3+, a falta de 0.6s los bloques trampa revelan su naturaleza (cambian a cristal negro/carbón)
                if (currentRound >= 3 && ticksLeft == 12 && !trapBlocks.isEmpty()) {
                    revealTrapBlocks();
                } else if (currentRound >= 3 && ticksLeft % 4 == 0 && !trapBlocks.isEmpty()) {
                    spawnTrapHintParticles();
                }

                double secondsLeft = ticksLeft / 20.0;
                sendCountdownActionBar(secondsLeft, callDurationSeconds, targetColor);

                if (ticksLeft % 10 == 0 || (ticksLeft <= 20 && ticksLeft % 5 == 0)) {
                    float pitch = 1.0f + (float) ((totalTicks - ticksLeft) / (double) totalTicks);
                    playSoundToArena(Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, Math.min(2.0f, pitch));
                }

                ticksLeft -= 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private List<PartyColor> getAvailableColorsForRound(int round) {
        PartyColor[] all = PartyColor.values();
        if (round >= 5) {
            // En la ronda final solo 3 colores bien diferenciados
            return Arrays.asList(PartyColor.ROJO, PartyColor.AZUL, PartyColor.AMARILLO);
        }
        return Arrays.asList(all);
    }

    private void generateArenaFloor(int round, PartyColor ensuredColor, boolean forcedCall) {
        currentFloorColors.clear();
        trapBlocks.clear();

        List<PartyColor> palette = getAvailableColorsForRound(round);
        int patchSize = (round >= 5 || forcedCall) ? 2 : 3;

        List<int[]> patchOrigins = new ArrayList<>();
        for (int x = activeMinX; x <= activeMaxX; x += patchSize) {
            for (int z = activeMinZ; z <= activeMaxZ; z += patchSize) {
                patchOrigins.add(new int[]{x, z});
            }
        }
        Collections.shuffle(patchOrigins, random);

        // Si es llamada forzada, solo 1 o 2 parches tendrán el color objetivo y el resto serán de otros colores
        int targetPatchesCount;
        if (ensuredColor == null) {
            targetPatchesCount = 0;
        } else if (forcedCall) {
            targetPatchesCount = Math.min(2, Math.max(1, patchOrigins.size() / 8));
        } else {
            targetPatchesCount = Math.max(2, patchOrigins.size() / palette.size());
        }

        List<PartyColor> otherColors = new ArrayList<>(palette);
        if (ensuredColor != null) {
            otherColors.remove(ensuredColor);
        }

        for (int idx = 0; idx < patchOrigins.size(); idx++) {
            int[] origin = patchOrigins.get(idx);
            PartyColor chosenColor;
            boolean isTrapPatch = false;

            if (ensuredColor != null && idx < targetPatchesCount) {
                chosenColor = ensuredColor;
            } else if (forcedCall && ensuredColor != null) {
                chosenColor = otherColors.get(random.nextInt(otherColors.size()));
            } else {
                chosenColor = palette.get(random.nextInt(palette.size()));
                // En llamada normal no permitir que por azar haya más parches si es forzada
                if (ensuredColor != null && chosenColor == ensuredColor && idx >= targetPatchesCount * 2) {
                    chosenColor = otherColors.get(random.nextInt(otherColors.size()));
                }
            }

            // En Ronda 3, algunos parches que simulan el color objetivo (después de los parches reales asegurados) son TRAMPA
            if (round == 3 && ensuredColor != null && !forcedCall && idx >= targetPatchesCount && idx < targetPatchesCount + 3) {
                chosenColor = ensuredColor;
                isTrapPatch = true;
            }

            for (int dx = 0; dx < patchSize; dx++) {
                for (int dz = 0; dz < patchSize; dz++) {
                    int bx = origin[0] + dx;
                    int bz = origin[1] + dz;
                    if (bx > activeMaxX || bz > activeMaxZ) continue;

                    BlockCoord coord = new BlockCoord(bx, floorY, bz);
                    Block b = arenaWorld.getBlockAt(bx, floorY, bz);
                    b.setType(chosenColor.getMaterial(), false);
                    currentFloorColors.put(coord, chosenColor);
                    if (isTrapPatch) {
                        trapBlocks.add(coord);
                    }
                }
            }
        }
    }

    private void spawnTrapHintParticles() {
        for (BlockCoord coord : trapBlocks) {
            if (random.nextInt(3) == 0) {
                arenaWorld.spawnParticle(Particle.SMOKE, coord.x() + 0.5, floorY + 1.05, coord.z() + 0.5, 2, 0.2, 0.05, 0.2, 0.01);
            }
        }
    }

    private void revealTrapBlocks() {
        for (BlockCoord coord : trapBlocks) {
            Block b = arenaWorld.getBlockAt(coord.x(), coord.y(), coord.z());
            b.setType(Material.COAL_BLOCK, false);
            arenaWorld.spawnParticle(Particle.ANGRY_VILLAGER, coord.x() + 0.5, floorY + 1.1, coord.z() + 0.5, 1, 0.1, 0.1, 0.1, 0.0);
        }
        playSoundToArena(Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1.4f);
    }

    private void collapseFloor() {
        if (!running) return;
        phase = GamePhase.FLOOR_COLLAPSED;

        for (Map.Entry<BlockCoord, PartyColor> entry : currentFloorColors.entrySet()) {
            BlockCoord c = entry.getKey();
            PartyColor col = entry.getValue();
            // Desaparecen todos los bloques de otro color y también los bloques trampa
            if (col != targetColor || trapBlocks.contains(c)) {
                Block b = arenaWorld.getBlockAt(c.x(), c.y(), c.z());
                b.setType(Material.AIR, false);
            }
        }

        playSoundToArena(Sound.BLOCK_GLASS_BREAK, 1.0f, 0.8f);
        showTitleToArena(
                Component.text("¡STOP!", NamedTextColor.RED, TextDecoration.BOLD),
                Component.text("El suelo ha desaparecido", NamedTextColor.GRAY),
                0, 25, 5
        );

        // Mantener el suelo abierto 3.0 segundos para que caigan quienes no llegaron
        activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!running) return;
                evaluateCallOutcome();
            }
        }.runTaskLater(plugin, 60L);
    }

    private void evaluateCallOutcome() {
        if (!running) return;

        // Comprobar si algún jugador más está por debajo del suelo justo al cerrar la ventana
        double fallThreshold = floorY - 1.2;
        for (UUID uuid : new ArrayList<>(alivePlayers)) {
            if (fallenInCurrentCall.contains(uuid)) continue;
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.getLocation().getY() < fallThreshold) {
                markPlayerFallenInCall(p);
            }
        }

        int fallenCount = fallenInCurrentCall.size();
        int survivorsCount = alivePlayers.size() - fallenCount;

        // MODO 1 JUGADOR (Para que el Sr Ramos pueda probar las 5 rondas solo)
        if (initialPlayerCount == 1) {
            if (fallenCount > 0) {
                UUID fallenUuid = fallenInCurrentCall.iterator().next();
                Player p = Bukkit.getPlayer(fallenUuid);
                String name = p != null ? p.getName() : "Jugador";
                broadcastToArena("§8[§6§lBlockParty§8] §c¡" + name + " ha caído en la Ronda " + currentRound + " (Llamada " + currentCall + ")!");
                stopMinigame("Prueba individual finalizada en Ronda " + currentRound + ".");
                return;
            }
            // Si sobrevivió en modo 1 jugador: hace 2 llamadas por ronda y pasa a la siguiente ronda
            if (currentCall >= 2) {
                if (currentRound >= maxRounds) {
                    declareWinners();
                } else {
                    broadcastToArena("§8[§6§lBlockParty§8] §a¡Ronda " + currentRound + " superada! §7Pasando a la §eRonda " + (currentRound + 1) + "§7...");
                    nextRound();
                }
            } else {
                generateArenaFloor(currentRound, null, false);
                activeTask = new BukkitRunnable() {
                    @Override
                    public void run() {
                        if (running) startNextCall();
                    }
                }.runTaskLater(plugin, 30L);
            }
            return;
        }

        // MODO MULTIJUGADOR (>= 2 jugadores iniciales)
        // Regla del documento: "Si caen todos los jugadores que quedaban a la vez, se repite la llamada"
        // Garantiza que el mínimo para pasar de ronda sea siempre 1 persona viva.
        if (survivorsCount < 1) {
            broadcastToArena("§8[§6§lBlockParty§8] §e§l¡EMPATE! §7Han caído todos los jugadores a la vez. §f¡Se repite la llamada!");
            showTitleToArena(
                    Component.text("¡EMPATE!", NamedTextColor.YELLOW, TextDecoration.BOLD),
                    Component.text("Todos cayeron · Se repite la llamada", NamedTextColor.WHITE),
                    5, 35, 10
            );
            playSoundToArena(Sound.ITEM_TOTEM_USE, 0.8f, 1.2f);

            // Regenerar el suelo y devolver a los jugadores caídos en esta llamada a la pista
            generateArenaFloor(currentRound, null, false);
            Location center = getArenaCenterLocation().add(0, 1.2, 0);
            for (UUID uuid : fallenInCurrentCall) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && p.isOnline()) {
                    p.setFlying(false);
                    p.setAllowFlight(false);
                    p.setGameMode(GameMode.ADVENTURE);
                    Location safe = lastSafeLocations.getOrDefault(uuid, center);
                    if (!isInsideActiveArena(safe.getBlockX(), safe.getBlockZ())) {
                        safe = center;
                    }
                    p.teleport(safe.clone().add(0, 0.5, 0));
                }
            }
            fallenInCurrentCall.clear();

            // Repetir la misma llamada
            currentCall--;
            activeTask = new BukkitRunnable() {
                @Override
                public void run() {
                    if (running) startNextCall();
                }
            }.runTaskLater(plugin, 45L);
            return;
        }

        // Si cayó al menos 1 persona y sobrevive al menos 1 persona
        if (fallenCount > 0) {
            for (UUID fallenUuid : fallenInCurrentCall) {
                alivePlayers.remove(fallenUuid);
                Player p = Bukkit.getPlayer(fallenUuid);
                if (p != null) {
                    eliminatePlayerOfficially(p);
                }
            }
            fallenInCurrentCall.clear();

            // Si solo queda 1 jugador vivo o terminamos la Ronda 5 con supervivientes -> Fin / Ganador
            if (alivePlayers.size() == 1 || currentRound >= maxRounds) {
                declareWinners();
            } else {
                broadcastToArena("§8[§6§lBlockParty§8] §a¡Fin de la Ronda " + currentRound + "! §7Pasan a la siguiente ronda §e" + alivePlayers.size() + " jugadores§7.");
                nextRound();
            }
        } else {
            // Nadie cayó en esta llamada -> Siguiente llamada de la misma ronda (bajando 0.5s)
            generateArenaFloor(currentRound, null, false);
            activeTask = new BukkitRunnable() {
                @Override
                public void run() {
                    if (running) startNextCall();
                }
            }.runTaskLater(plugin, 30L);
        }
    }

    private void eliminatePlayerOfficially(Player p) {
        broadcastToArena("§8[§6§lBlockParty§8] §c☠ §l" + p.getName() + " §7ha caído y queda eliminado. §8(§e" + alivePlayers.size() + " vivos§8)");
        p.getInventory().clear();
        p.setAllowFlight(true);
        p.setFlying(true);
        p.sendTitlePart(net.kyori.adventure.title.TitlePart.TITLE,
                Component.text("¡ELIMINADO!", NamedTextColor.RED, TextDecoration.BOLD));
        p.sendTitlePart(net.kyori.adventure.title.TitlePart.SUBTITLE,
                Component.text("Has caído en la Ronda " + currentRound, NamedTextColor.GRAY));
        p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7f, 1.2f);
    }

    private void declareWinners() {
        if (!running) return;
        phase = GamePhase.ENDING;

        List<String> winnerNames = new ArrayList<>();
        for (UUID uuid : alivePlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                winnerNames.add(p.getName());
                spawnVictoryFirework(p.getLocation());
            }
        }

        String winnerText = winnerNames.isEmpty() ? "Nadie" : String.join(", ", winnerNames);

        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        broadcastToArena("§6§l🏆 ¡FIN DE BLOCK PARTY! 🏆");
        broadcastToArena("§fGanador(es): §a§l" + winnerText + " §7(Ronda alcanzada: §e" + Math.min(currentRound, maxRounds) + "/" + maxRounds + "§7)");
        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        showTitleToArena(
                Component.text("🏆 ¡GANADOR! 🏆", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text(winnerText, NamedTextColor.GREEN),
                5, 70, 20
        );
        playSoundToArena(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);

        activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                stopMinigame(null);
            }
        }.runTaskLater(plugin, 80L);
    }

    public void stopMinigame(String reason) {
        if (!running) return;
        running = false;
        phase = GamePhase.IDLE;

        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
        if (fallCheckTask != null) {
            fallCheckTask.cancel();
            fallCheckTask = null;
        }
        if (indicatorDisplay != null) {
            indicatorDisplay.remove();
            indicatorDisplay = null;
        }

        // Restaurar suelo de la arena
        restoreArenaFloor();

        // Restaurar jugadores participantes
        Location safeSpawn = getArenaCenterLocation().add(0, 1.2, 0);
        for (UUID uuid : participants) {
            Player p = Bukkit.getPlayer(uuid);
            PlayerBackup backup = playerBackups.get(uuid);
            if (p != null && p.isOnline() && backup != null) {
                p.getInventory().setContents(backup.contents());
                p.getInventory().setArmorContents(backup.armor());
                p.setGameMode(backup.gameMode());
                p.setAllowFlight(backup.allowFlight());
                p.setFlying(backup.flying());
                if (p.getLocation().getY() < floorY + 0.5) {
                    p.teleport(safeSpawn);
                }
            }
        }

        if (reason != null) {
            broadcastToArena("§8[§6§lBlockParty§8] §ePartida finalizada: §f" + reason);
        }

        participants.clear();
        alivePlayers.clear();
        fallenInCurrentCall.clear();
        playerBackups.clear();
        lastSafeLocations.clear();
    }

    private void restoreArenaFloor() {
        if (arenaWorld == null) return;

        // Comprobar si los bloques originales eran mayoritariamente aire; si eran sólidos los restauramos,
        // y si eran aire dejamos un suelo limpio de colores para que nadie caiga al vacío tras la partida.
        int solidCount = 0;
        for (BlockData data : originalBlocks.values()) {
            if (!data.getMaterial().isAir()) solidCount++;
        }

        if (solidCount > originalBlocks.size() / 2) {
            for (Map.Entry<BlockCoord, BlockData> entry : originalBlocks.entrySet()) {
                BlockCoord c = entry.getKey();
                arenaWorld.getBlockAt(c.x(), c.y(), c.z()).setBlockData(entry.getValue(), false);
            }
        } else {
            this.activeMinX = minX;
            this.activeMaxX = maxX;
            this.activeMinZ = minZ;
            this.activeMaxZ = maxZ;
            generateArenaFloor(1, null, false);
        }
        originalBlocks.clear();
    }

    private void spawnOrUpdateIndicator(Material mat, Color glowColor) {
        if (arenaWorld == null) return;
        Location center = getArenaCenterLocation().add(-1.25, 8.0, -1.25);

        if (indicatorDisplay == null || !indicatorDisplay.isValid()) {
            indicatorDisplay = arenaWorld.spawn(center, BlockDisplay.class, display -> {
                display.setBlock(Bukkit.createBlockData(mat));
                display.setGlowing(true);
                display.setGlowColorOverride(glowColor);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(2.5f, 2.5f, 2.5f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                ));
            });
        } else {
            indicatorDisplay.teleport(center);
            indicatorDisplay.setBlock(Bukkit.createBlockData(mat));
            indicatorDisplay.setGlowColorOverride(glowColor);
        }
    }

    private void giveColorBlockToPlayers(PartyColor color) {
        ItemStack stack = new ItemStack(color.getMaterial(), 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("¡Corre al " + color.getDisplayName() + "!", color.getTextColor(), TextDecoration.BOLD));
            stack.setItemMeta(meta);
        }
        for (UUID uuid : alivePlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                for (int i = 0; i < 9; i++) {
                    p.getInventory().setItem(i, stack);
                }
                p.getInventory().setHeldItemSlot(4);
            }
        }
    }

    private void sendCountdownActionBar(double secondsLeft, double totalSeconds, PartyColor color) {
        int totalBars = 12;
        int filled = (int) Math.ceil((secondsLeft / totalSeconds) * totalBars);
        filled = Math.max(0, Math.min(totalBars, filled));

        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < totalBars; i++) {
            bar.append(i < filled ? "■" : "□");
        }

        Component msg = Component.text("Ronda " + currentRound + "/5 ", NamedTextColor.GRAY)
                .append(Component.text("┃ ", NamedTextColor.DARK_GRAY))
                .append(Component.text(color.getDisplayName() + " ", color.getTextColor(), TextDecoration.BOLD))
                .append(Component.text(bar.toString() + " ", secondsLeft <= 1.5 ? NamedTextColor.RED : NamedTextColor.YELLOW))
                .append(Component.text(String.format(Locale.US, "%.1fs", secondsLeft), NamedTextColor.WHITE, TextDecoration.BOLD));

        for (UUID uuid : participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                p.sendActionBar(msg);
            }
        }
    }

    private void spawnVictoryFirework(Location loc) {
        if (loc.getWorld() == null) return;
        Firework fw = loc.getWorld().spawn(loc.clone().add(0, 1.5, 0), Firework.class);
        FireworkMeta meta = fw.getFireworkMeta();
        meta.addEffect(FireworkEffect.builder()
                .with(FireworkEffect.Type.BALL_LARGE)
                .withColor(Color.YELLOW, Color.ORANGE, Color.LIME)
                .withFade(Color.WHITE)
                .flicker(true)
                .trail(true)
                .build());
        meta.setPower(0);
        fw.setFireworkMeta(meta);
    }

    public Location getArenaCenterLocation() {
        double cx = (activeMinX + activeMaxX) / 2.0 + 0.5;
        double cz = (activeMinZ + activeMaxZ) / 2.0 + 0.5;
        return new Location(arenaWorld, cx, floorY, cz);
    }

    private void broadcastToArena(String message) {
        if (arenaWorld == null) return;
        for (Player p : arenaWorld.getPlayers()) {
            p.sendMessage(message);
        }
    }

    private void showTitleToArena(Component title, Component subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
        if (arenaWorld == null) return;
        Title t = Title.title(
                title,
                subtitle,
                Title.Times.times(
                        Duration.ofMillis(fadeInTicks * 50L),
                        Duration.ofMillis(stayTicks * 50L),
                        Duration.ofMillis(fadeOutTicks * 50L)
                )
        );
        for (Player p : arenaWorld.getPlayers()) {
            p.showTitle(t);
        }
    }

    private void playSoundToArena(Sound sound, float volume, float pitch) {
        if (arenaWorld == null) return;
        for (Player p : arenaWorld.getPlayers()) {
            p.playSound(p.getLocation(), sound, volume, pitch);
        }
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isParticipant(UUID uuid) {
        return running && participants.contains(uuid);
    }

    public String getStatusSummary() {
        String regionStr = (pos1 != null && pos2 != null)
                ? "(" + pos1.getBlockX() + "," + pos1.getBlockY() + "," + pos1.getBlockZ() + ") a ("
                + pos2.getBlockX() + "," + pos2.getBlockY() + "," + pos2.getBlockZ() + ")"
                : "No configurada";
        return "§8[§6§lBlockParty§8] §7Estado: " + (running ? "§aEN CURSO (Ronda " + currentRound + "/5, Llamada " + currentCall + ")" : "§eEN ESPERA")
                + " §8| §7Región: §f" + regionStr
                + (running ? " §8| §7Vivos: §a" + alivePlayers.size() + "/" + initialPlayerCount : "");
    }
}
