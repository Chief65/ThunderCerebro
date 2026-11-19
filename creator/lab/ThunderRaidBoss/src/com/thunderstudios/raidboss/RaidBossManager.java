package com.thunderstudios.raidboss;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.lumine.mythic.api.skills.Skill;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.skills.SkillTriggers;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RaidBossManager {

    private static final String DEFAULT_JINETE_SKULL_B64 =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMzk1YWZkMDE5OGJjM2ExODNlYzlkYjZmOGRjODY1Y2RkNDExMDQ5MmM3NGY4OWU1OWQ1MGIxMTA4YzhmYTBlYSJ9fX0=";

    private static final Pattern HEX_PATTERN = Pattern.compile("(?:&#|<#)([A-Fa-f0-9]{6})>?");

    private final ThunderRaidBossPlugin plugin;
    private final Random random = new Random();

    private final NamespacedKey bossKey;
    private final NamespacedKey minionKey;
    private final NamespacedKey weakPointKey;
    private final NamespacedKey wandKey;
    private final NamespacedKey zoneWandKey;
    private final NamespacedKey managedKey;
    private final NamespacedKey hologramKey;

    private Location pos1;
    private Location pos2;
    private Location bossSpawn;
    private World eventZoneWorld;
    private Location eventZonePos1;
    private Location eventZonePos2;
    private final List<Location> customCrystalSpawns = new ArrayList<>();

    private boolean active = false;
    private World arenaWorld;
    private int minX, maxX, minY, maxY, minZ, maxZ;
    private int medianFloorY = 75;

    private final List<Location> allArenaSurfaces = new ArrayList<>();
    private final List<Location> walkableLocations = new ArrayList<>();

    private LivingEntity bossEntity;
    private Entity bossMountOrSeat;
    private TextDisplay overheadHologram;
    private final List<BlockDisplay> orbitalDisplays = new ArrayList<>();
    private final List<BlockDisplay> idlePumpkinPile = new ArrayList<>();
    private BlockDisplay heroPumpkinDisplay;
    private final Set<UUID> activeMinions = new HashSet<>();
    private final Set<UUID> activeWeakPoints = new HashSet<>();
    private final Map<UUID, Entity> weakPointPumpkinDisplays = new HashMap<>();
    private final Set<UUID> spawnedLerfingBullets = new HashSet<>();
    private final Map<UUID, Long> fallImmunityUntil = new HashMap<>();
    private final Set<Integer> triggeredHealthThresholds = new HashSet<>();

    private final Map<BlockCoord, BlockData> modifiedArenaBlocks = new LinkedHashMap<>();
    private final Set<Long> safetyPillarColumns = new HashSet<>();
    private boolean lavaActive = false;

    private double maxHealth = 3000.0;
    private double currentHealth = 3000.0;
    private int currentPhase = 1; // 1 (Sentado tranquilo), 2 (Sentado furioso), 3 (JineteCalabaza cazando)
    private boolean shieldActive = false;
    private long vulnerableUntilMillis = 0L;

    private int sequenceIndex = 0;

    private BossBar bukkitBossBar;
    private BossBar eventBossBar;
    private BossBar objectiveBossBar;
    private int initialWeakPointCount = 0;
    private int initialMinionCount = 0;
    private String activeEventBarFormat = "";
    private long activeEventBarStartMillis = 0L;
    private long activeEventBarEndMillis = 0L;

    private BukkitTask mainTickTask;
    private BukkitTask eventSubTask;
    private BukkitTask introCinematicTask;
    private BukkitTask phaseCinematicTask;
    private BukkitTask deathCinematicTask;
    private BukkitTask actionBarDialogTask;
    private boolean introCinematicRunning = false;
    private double bossBarOverrideProgress = -1.0;
    private ArmorStand cinematicCameraStand;
    private final Map<UUID, CinematicSnapshot> cinematicSnapshots = new LinkedHashMap<>();
    private long actionBarDialogUntilMillis = 0L;
    private int ticksSinceLastEvent = 0;
    private int healTickCounter = 0;
    private int actionBarTickCounter = 0;
    private int musicCheckCounter = 0;
    private int lastMusicPhase = 0;
    private long lastMusicLoopStartMillis = 0L;
    private final Set<UUID> playersHearingMusic = new HashSet<>();

    public record BlockCoord(int x, int y, int z) {}
    public record CinematicSnapshot(GameMode prevMode, Location prevLoc) {}

    public RaidBossManager(ThunderRaidBossPlugin plugin) {
        this.plugin = plugin;
        this.bossKey = new NamespacedKey(plugin, "raid_boss_entity");
        this.minionKey = new NamespacedKey(plugin, "raid_boss_minion");
        this.weakPointKey = new NamespacedKey(plugin, "raid_boss_weakpoint");
        this.wandKey = new NamespacedKey(plugin, "raid_boss_wand");
        this.zoneWandKey = new NamespacedKey(plugin, "raid_boss_zone_wand");
        this.managedKey = new NamespacedKey(plugin, "raid_boss_managed");
        this.hologramKey = new NamespacedKey(plugin, "raid_boss_hologram");
        loadFromConfig();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!active) {
                purgeAllArenaOrphans();
                ensureIdlePumpkinPile();
            }
        }, 20L);
    }

    public static String color(String input) {
        if (input == null || input.isEmpty()) return "";
        Matcher matcher = HEX_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(rep.toString()));
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    private static double validMaxHealth(double value) {
        return Double.isFinite(value) && value > 0.0 ? value : 3000.0;
    }

    private static long packXZ(int x, int z) {
        return (((long) x) << 32) | (z & 0xffffffffL);
    }

    public void reloadConfiguration() {
        plugin.reloadConfig();
        loadFromConfig();
        if (active) {
            updateBossBar();
            spawnOrUpdateOverheadHologram();
        } else {
            purgeAllArenaOrphans();
            ensureIdlePumpkinPile();
        }
    }

    private void loadFromConfig() {
        FileConfiguration cfg = plugin.getConfig();
        this.maxHealth = validMaxHealth(cfg.getDouble("boss.max-health", 3000.0));

        if (cfg.contains("arena.world")) {
            World w = Bukkit.getWorld(cfg.getString("arena.world", ""));
            if (w != null) {
                this.arenaWorld = w;
                if (cfg.contains("arena.pos1")) {
                    pos1 = new Location(w, cfg.getInt("arena.pos1.x"), cfg.getInt("arena.pos1.y"), cfg.getInt("arena.pos1.z"));
                }
                if (cfg.contains("arena.pos2")) {
                    pos2 = new Location(w, cfg.getInt("arena.pos2.x"), cfg.getInt("arena.pos2.y"), cfg.getInt("arena.pos2.z"));
                }
                if (pos1 != null && pos2 != null) {
                    this.minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
                    this.maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
                    this.minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
                    this.maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
                    this.minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
                    this.maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());
                }
                if (cfg.contains("arena.spawn")) {
                    bossSpawn = new Location(w,
                            cfg.getDouble("arena.spawn.x"),
                            cfg.getDouble("arena.spawn.y"),
                            cfg.getDouble("arena.spawn.z"),
                            (float) cfg.getDouble("arena.spawn.yaw"),
                            (float) cfg.getDouble("arena.spawn.pitch"));
                }
                customCrystalSpawns.clear();
                for (Map<?, ?> rawMap : cfg.getMapList("arena.crystal-spawns")) {
                    Object ox = rawMap.get("x");
                    Object oy = rawMap.get("y");
                    Object oz = rawMap.get("z");
                    if (ox instanceof Number nx && oy instanceof Number ny && oz instanceof Number nz) {
                        customCrystalSpawns.add(new Location(w, nx.doubleValue(), ny.doubleValue(), nz.doubleValue()));
                    }
                }
            }
        }

        if (cfg.contains("event-zone.world")) {
            World zw = Bukkit.getWorld(cfg.getString("event-zone.world", ""));
            if (zw != null) {
                this.eventZoneWorld = zw;
                if (cfg.contains("event-zone.pos1")) {
                    eventZonePos1 = new Location(zw, cfg.getInt("event-zone.pos1.x"), cfg.getInt("event-zone.pos1.y"), cfg.getInt("event-zone.pos1.z"));
                }
                if (cfg.contains("event-zone.pos2")) {
                    eventZonePos2 = new Location(zw, cfg.getInt("event-zone.pos2.x"), cfg.getInt("event-zone.pos2.y"), cfg.getInt("event-zone.pos2.z"));
                }
            }
        }
    }

    private void saveToConfig() {
        FileConfiguration cfg = plugin.getConfig();
        World w = pos1 != null ? pos1.getWorld() : (bossSpawn != null ? bossSpawn.getWorld() : null);
        if (w != null) {
            cfg.set("arena.world", w.getName());
            if (pos1 != null) {
                cfg.set("arena.pos1.x", pos1.getBlockX());
                cfg.set("arena.pos1.y", pos1.getBlockY());
                cfg.set("arena.pos1.z", pos1.getBlockZ());
            }
            if (pos2 != null) {
                cfg.set("arena.pos2.x", pos2.getBlockX());
                cfg.set("arena.pos2.y", pos2.getBlockY());
                cfg.set("arena.pos2.z", pos2.getBlockZ());
            }
            if (bossSpawn != null) {
                cfg.set("arena.spawn.x", bossSpawn.getX());
                cfg.set("arena.spawn.y", bossSpawn.getY());
                cfg.set("arena.spawn.z", bossSpawn.getZ());
                cfg.set("arena.spawn.yaw", bossSpawn.getYaw());
                cfg.set("arena.spawn.pitch", bossSpawn.getPitch());
            }
            List<Map<String, Object>> crystalList = new ArrayList<>();
            for (Location loc : customCrystalSpawns) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("x", loc.getX());
                m.put("y", loc.getY());
                m.put("z", loc.getZ());
                crystalList.add(m);
            }
            cfg.set("arena.crystal-spawns", crystalList);
        }
        World zw = eventZonePos1 != null ? eventZonePos1.getWorld() : (eventZonePos2 != null ? eventZonePos2.getWorld() : eventZoneWorld);
        if (zw != null) {
            cfg.set("event-zone.world", zw.getName());
            if (eventZonePos1 != null) {
                cfg.set("event-zone.pos1.x", eventZonePos1.getBlockX());
                cfg.set("event-zone.pos1.y", eventZonePos1.getBlockY());
                cfg.set("event-zone.pos1.z", eventZonePos1.getBlockZ());
            }
            if (eventZonePos2 != null) {
                cfg.set("event-zone.pos2.x", eventZonePos2.getBlockX());
                cfg.set("event-zone.pos2.y", eventZonePos2.getBlockY());
                cfg.set("event-zone.pos2.z", eventZonePos2.getBlockZ());
            }
        }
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

    public void setPos1(Player player, Location customLoc) {
        this.pos1 = customLoc != null ? customLoc.getBlock().getLocation() : resolveFloorLocation(player);
        saveToConfig();
        player.sendMessage(getPrefix() + "§aEsquina 1 de la arena fijada en §e("
                + pos1.getBlockX() + ", " + pos1.getBlockY() + ", " + pos1.getBlockZ() + ")");
    }

    public void setPos2(Player player, Location customLoc) {
        this.pos2 = customLoc != null ? customLoc.getBlock().getLocation() : resolveFloorLocation(player);
        saveToConfig();
        player.sendMessage(getPrefix() + "§aEsquina 2 de la arena fijada en §e("
                + pos2.getBlockX() + ", " + pos2.getBlockY() + ", " + pos2.getBlockZ() + ")");
    }

    public void setBossSpawn(Player player) {
        this.bossSpawn = player.getLocation().clone();
        this.bossSpawn.setPitch(0.0f);
        saveToConfig();
        player.sendMessage(getPrefix() + "§aTrono del Jefe fijado en §e("
                + String.format(Locale.US, "%.1f, %.1f, %.1f", bossSpawn.getX(), bossSpawn.getY(), bossSpawn.getZ()) + ")§a.");

        if (active && bossEntity != null && bossEntity.isValid()) {
            this.arenaWorld = bossSpawn.getWorld();
            spawnOrMorphBossForPhase(currentPhase);
            scanArenaSurfaces();
            player.sendMessage(getPrefix() + "§eEl Jefe activo ha sido trasladado a tu posición actual.");
        } else if (!active) {
            purgeAllArenaOrphans();
            ensureIdlePumpkinPile();
        }
    }

    public String getPrefix() {
        return color(plugin.getConfig().getString("messages.prefix", "§8[§6🎃§8] "));
    }

    public void giveSelectionWand(Player player) {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("🎃 Cetro del RaidBoss 🎃", NamedTextColor.GOLD, TextDecoration.BOLD));
            meta.lore(Arrays.asList(
                    Component.text("Clic Izquierdo en bloque: ", NamedTextColor.GRAY).append(Component.text("Fijar Posición 1", NamedTextColor.YELLOW)),
                    Component.text("Clic Derecho en bloque: ", NamedTextColor.GRAY).append(Component.text("Fijar Posición 2", NamedTextColor.YELLOW)),
                    Component.text("Shift + Clic al aire (o /setboss): ", NamedTextColor.GRAY).append(Component.text("Situar Trono del Jefe", NamedTextColor.GREEN))
            ));
            meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
            wand.setItemMeta(meta);
        }
        player.getInventory().addItem(wand);
        player.sendMessage(getPrefix() + "§aHas recibido el §eCetro del RaidBoss§a. También puedes usar §e/setboss§a.");
    }

    public boolean isSelectionWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public void giveEventZoneWand(Player player) {
        ItemStack wand = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("🎃 Selector de Zona del Evento 🎃", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD));
            meta.lore(Arrays.asList(
                    Component.text("Clic Izquierdo en bloque: ", NamedTextColor.GRAY).append(Component.text("Fijar Zona Pos1", NamedTextColor.YELLOW)),
                    Component.text("Clic Derecho en bloque: ", NamedTextColor.GRAY).append(Component.text("Fijar Zona Pos2", NamedTextColor.YELLOW)),
                    Component.text("Define quién escucha la música y ve las cinemáticas", NamedTextColor.DARK_GRAY)
            ));
            meta.getPersistentDataContainer().set(zoneWandKey, PersistentDataType.BYTE, (byte) 1);
            wand.setItemMeta(meta);
        }
        player.getInventory().addItem(wand);
        player.sendMessage(getPrefix() + "§dHas recibido el §eSelector de Zona del Evento§d. Marca Pos1 (Izq) y Pos2 (Der).");
    }

    public boolean isEventZoneWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(zoneWandKey, PersistentDataType.BYTE);
    }

    public void setEventZonePos1(Player player, Location customLoc) {
        this.eventZonePos1 = customLoc != null ? customLoc.getBlock().getLocation() : resolveFloorLocation(player);
        this.eventZoneWorld = this.eventZonePos1.getWorld();
        saveToConfig();
        player.sendMessage(getPrefix() + "§dZona del Evento Pos1 fijada en §e("
                + eventZonePos1.getBlockX() + ", " + eventZonePos1.getBlockY() + ", " + eventZonePos1.getBlockZ() + ")");
    }

    public void setEventZonePos2(Player player, Location customLoc) {
        this.eventZonePos2 = customLoc != null ? customLoc.getBlock().getLocation() : resolveFloorLocation(player);
        this.eventZoneWorld = this.eventZonePos2.getWorld();
        saveToConfig();
        player.sendMessage(getPrefix() + "§dZona del Evento Pos2 fijada en §e("
                + eventZonePos2.getBlockX() + ", " + eventZonePos2.getBlockY() + ", " + eventZonePos2.getBlockZ() + ")");
    }

    public void addCrystalSpawn(Player player) {
        Location loc = resolveFloorLocation(player).add(0.5, 0.0, 0.5);
        customCrystalSpawns.add(loc);
        saveToConfig();
        player.getWorld().spawnParticle(Particle.FLAME, loc.clone().add(0, 1.2, 0), 25, 0.25, 0.4, 0.25, 0.02);
        player.sendMessage(getPrefix() + "§aPunto de Cristal Calabaza #" + customCrystalSpawns.size()
                + " añadido en §e(" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")§a.");
    }

    public void clearCrystalSpawns(Player player) {
        int prev = customCrystalSpawns.size();
        customCrystalSpawns.clear();
        saveToConfig();
        player.sendMessage(getPrefix() + "§eEliminados §f" + prev + " §epuntos personalizados de Cristales Calabaza.");
    }

    public void listCrystalSpawns(org.bukkit.command.CommandSender sender) {
        if (customCrystalSpawns.isEmpty()) {
            sender.sendMessage(getPrefix() + "§7No hay puntos personalizados (se usan superficies aleatorias). Usa §e/raidboss addcrystal§7.");
            return;
        }
        sender.sendMessage(getPrefix() + "§6Puntos de Cristales Calabaza (" + customCrystalSpawns.size() + "):");
        for (int i = 0; i < customCrystalSpawns.size(); i++) {
            Location l = customCrystalSpawns.get(i);
            sender.sendMessage(" §e#" + (i + 1) + " §8— §f(" + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ() + ")");
        }
    }

    private boolean isBossSpawnInsideRegion() {
        if (bossSpawn == null || pos1 == null || pos2 == null) return true;
        if (!Objects.equals(bossSpawn.getWorld(), pos1.getWorld())) return false;
        int bx = bossSpawn.getBlockX();
        int by = bossSpawn.getBlockY();
        int bz = bossSpawn.getBlockZ();
        return bx >= minX && bx <= maxX && by >= minY && by <= maxY && bz >= minZ && bz <= maxZ;
    }

    private int[] getEffectiveBounds() {
        if (pos1 != null && pos2 != null && isBossSpawnInsideRegion()) {
            return new int[]{minX, maxX, minY, maxY, minZ, maxZ};
        }
        if (bossSpawn != null) {
            int r = plugin.getConfig().getInt("arena.fallback-radius", 32);
            int down = plugin.getConfig().getInt("arena.fallback-down", 20);
            int up = plugin.getConfig().getInt("arena.fallback-up", 25);
            return new int[]{
                    bossSpawn.getBlockX() - r, bossSpawn.getBlockX() + r,
                    bossSpawn.getBlockY() - down, bossSpawn.getBlockY() + up,
                    bossSpawn.getBlockZ() - r, bossSpawn.getBlockZ() + r
            };
        }
        return new int[]{minX, maxX, minY, maxY, minZ, maxZ};
    }

    public void scanArenaSurfaces() {
        allArenaSurfaces.clear();
        walkableLocations.clear();
        if (arenaWorld == null) return;

        int[] bounds = getEffectiveBounds();
        int eMinX = bounds[0], eMaxX = bounds[1], eMinY = bounds[2], eMaxY = bounds[3], eMinZ = bounds[4], eMaxZ = bounds[5];

        int bossY = (bossSpawn != null) ? bossSpawn.getBlockY() : ((eMinY + eMaxY) / 2);
        int highestCombatY = bossY;
        int lowestCombatY = bossY;

        for (Player p : arenaWorld.getPlayers()) {
            Location pl = p.getLocation();
            if (pl.getBlockX() >= eMinX && pl.getBlockX() <= eMaxX && pl.getBlockZ() >= eMinZ && pl.getBlockZ() <= eMaxZ) {
                highestCombatY = Math.max(highestCombatY, pl.getBlockY());
                lowestCombatY = Math.min(lowestCombatY, pl.getBlockY());
            }
        }

        int scanTop = Math.min(eMaxY - 1, highestCombatY + 8);
        int scanBottom = Math.max(eMinY, Math.min(lowestCombatY - 18, bossY - 22));

        for (int x = eMinX + 1; x <= eMaxX - 1; x++) {
            for (int z = eMinZ + 1; z <= eMaxZ - 1; z++) {
                for (int y = scanTop; y >= scanBottom; y--) {
                    Block floor = arenaWorld.getBlockAt(x, y, z);
                    Material m = floor.getType();

                    if (m.isAir() || m == Material.LAVA || m == Material.WATER || m == Material.BARRIER || floor.isPassable()) {
                        continue;
                    }

                    Block above1 = arenaWorld.getBlockAt(x, y + 1, z);
                    Block above2 = arenaWorld.getBlockAt(x, y + 2, z);
                    if ((above1.getType().isAir() || above1.isPassable()) && (above2.getType().isAir() || above2.isPassable())) {
                        Location surfLoc = new Location(arenaWorld, x, y, z);
                        allArenaSurfaces.add(surfLoc);

                        if (Math.abs(y - bossY) <= 10 || (y >= lowestCombatY - 5 && y <= highestCombatY + 5)) {
                            walkableLocations.add(surfLoc);
                        }
                        y -= 3;
                    }
                }
            }
        }

        if (walkableLocations.isEmpty() && !allArenaSurfaces.isEmpty()) {
            walkableLocations.addAll(allArenaSurfaces);
        }
        this.medianFloorY = bossY;
    }

    /**
     * Purga de forma exhaustiva cualquier holograma duplicado, cristal, orbe, minion o entidad huérfana
     * que haya quedado en la arena por reinicios, descargas de chunks o encuentros previos.
     */
    public void purgeAllArenaOrphans() {
        World w = arenaWorld != null ? arenaWorld : (pos1 != null ? pos1.getWorld() : (bossSpawn != null ? bossSpawn.getWorld() : null));
        if (w == null) return;

        int bx1 = Math.min(minX, maxX) - 30;
        int bx2 = Math.max(minX, maxX) + 30;
        int by1 = Math.min(minY, maxY) - 20;
        int by2 = Math.max(minY, maxY) + 35;
        int bz1 = Math.min(minZ, maxZ) - 30;
        int bz2 = Math.max(minZ, maxZ) + 30;

        for (Entity e : new ArrayList<>(w.getEntities())) {
            if (e instanceof Player) continue;
            Location l = e.getLocation();
            boolean insideBounds = (l.getBlockX() >= bx1 && l.getBlockX() <= bx2
                    && l.getBlockY() >= by1 && l.getBlockY() <= by2
                    && l.getBlockZ() >= bz1 && l.getBlockZ() <= bz2)
                    || (bossSpawn != null && l.getWorld() == bossSpawn.getWorld() && l.distanceSquared(bossSpawn) <= 1600.0);

            if (!insideBounds) continue;

            var pdc = e.getPersistentDataContainer();
            if (pdc.has(managedKey, PersistentDataType.BYTE)
                    || pdc.has(hologramKey, PersistentDataType.BYTE)
                    || pdc.has(bossKey, PersistentDataType.BYTE)
                    || pdc.has(minionKey, PersistentDataType.BYTE)
                    || pdc.has(weakPointKey, PersistentDataType.BYTE)) {
                if (e.getVehicle() != null && !(e.getVehicle() instanceof Player)) {
                    e.getVehicle().remove();
                }
                e.remove();
                continue;
            }

            // Limpiar TextDisplays huérfanos de sesiones anteriores (ej. hologramas pegados en Fase 3)
            if (e instanceof TextDisplay td) {
                String plain = LegacyComponentSerializer.legacySection().serialize(td.text());
                if (plain.contains("JINETE") || plain.contains("Fase ") || plain.contains("ESCUDO")
                        || plain.contains("VULNERABLE") || plain.contains("Agresividad") || plain.contains("❤")) {
                    td.remove();
                    continue;
                }
            }

            // Limpiar BlockDisplays huérfanos de orbes o coberturas de calabaza
            if (e instanceof BlockDisplay bd) {
                Material bm = bd.getBlock().getMaterial();
                if (bm == Material.CARVED_PUMPKIN || bm == Material.JACK_O_LANTERN || bm == Material.SOUL_LANTERN) {
                    bd.remove();
                    continue;
                }
            }

            // Limpiar EnderCrystals de puntos débiles huérfanos en la arena
            if (e instanceof EnderCrystal ec) {
                ec.remove();
                continue;
            }

            // Limpiar posibles mobs/bullets de MythicMobs rezagados en la arena
            String mmType = getMythicMobTypeName(e);
            if (mmType != null) {
                String lower = mmType.toLowerCase(Locale.ROOT);
                if (lower.contains("jinete") || lower.contains("calabaza") || lower.contains("murcielago")
                        || lower.contains("bullet") || lower.contains("wave") || lower.contains("hurricane")
                        || lower.contains("tornado") || lower.contains("totem") || lower.equals("ghost_mist")
                        || lower.equals("ice_rain")) {
                    if (e.getVehicle() != null && !(e.getVehicle() instanceof Player)) {
                        e.getVehicle().remove();
                    }
                    e.remove();
                }
            }
        }
    }

    public boolean startEncounter(CommandSender starter) {
        if (active) {
            starter.sendMessage(getPrefix() + "§cYa hay un encuentro en curso. Usa §e/raidboss stop §cpara detenerlo.");
            return false;
        }
        if (pos1 == null || pos2 == null || !Objects.equals(pos1.getWorld(), pos2.getWorld())) {
            starter.sendMessage(getPrefix() + "§cPrimero selecciona la región del mapa con §e//pos 1 §cy §e//pos2 §c(o §e/raidboss wand§c).");
            return false;
        }

        this.arenaWorld = pos1.getWorld();
        this.minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        this.maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        this.minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        this.maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        this.minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        this.maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        if (bossSpawn == null || !Objects.equals(bossSpawn.getWorld(), arenaWorld)) {
            if (starter instanceof Player p) {
                this.bossSpawn = p.getLocation().clone();
            } else {
                this.bossSpawn = new Location(arenaWorld, (minX + maxX) / 2.0 + 0.5, minY + 2.0, (minZ + maxZ) / 2.0 + 0.5);
            }
            this.bossSpawn.setPitch(0.0f);
            saveToConfig();
        }

        if (bossSpawn != null && bossSpawn.getWorld() != null) {
            bossSpawn.getChunk().load(true);
        }

        // Limpiar cualquier entidad huérfana previa antes de iniciar
        purgeAllArenaOrphans();
        scanArenaSurfaces();

        this.maxHealth = validMaxHealth(plugin.getConfig().getDouble("boss.max-health", 3000.0));
        this.currentHealth = this.maxHealth;
        this.currentPhase = 1;
        this.shieldActive = false;
        this.vulnerableUntilMillis = 0L;
        this.ticksSinceLastEvent = 0;
        this.sequenceIndex = 0;
        this.actionBarTickCounter = 0;
        this.musicCheckCounter = 0;
        this.lastMusicLoopStartMillis = 0L;
        this.playersHearingMusic.clear();
        this.triggeredHealthThresholds.clear();
        this.active = true;

        clearEventBossBar();

        if (plugin.getConfig().getBoolean("cinematics.spawn.enabled", true)) {
            startSpawnCinematic();
        } else {
            this.introCinematicRunning = false;
            spawnOrMorphBossForPhase(1);
            setupBossBar();
            startMainLoop();
            updateArenaMusic();

            sendConfigBanner("messages.start-banner", null);
            showConfigTitle("titles.start", null);

            playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.5f);
            playSoundToArena(Sound.ENTITY_WARDEN_HEARTBEAT, 1.0f, 0.8f);
            playBossLaugh(null);
        }

        return true;
    }

    /**
     * En Fase 1 y 2: El Jefe está SENTADO y tranquilo en su punto (montado en un asiento invisible).
     * En Fase 3: Se levanta y spawnea al verdadero JineteCalabaza de MythicMobs sobre su Corcel Esquelético para cazar jugadores.
     */
    private void spawnOrMorphBossForPhase(int phase) {
        if (bossSpawn != null && bossSpawn.getWorld() != null) {
            bossSpawn.getChunk().load(true);
        }
        cleanupBossEntitiesOnly();
        clearOrbitalDisplays();

        FileConfiguration cfg = plugin.getConfig();
        String casterName = color(cfg.getString("boss.caster-name", "&6🎃 &c&lJinete Calabaza&r"));

        if (phase == 1 || phase == 2) {
            String phaseMythic = cfg.getString("boss.mythic-mobs.phase-" + phase, "").trim();
            double seatOffset = cfg.getDouble("boss.seat-y-offset", 1.08);
            Location seatLoc = bossSpawn.clone().add(0, seatOffset, 0);
            ArmorStand seat = arenaWorld.spawn(seatLoc, ArmorStand.class, as -> {
                as.setVisible(false);
                as.setGravity(false);
                as.setSmall(true);
                as.setMarker(true);
                as.setSilent(true);
                as.setInvulnerable(true);
                as.setPersistent(false);
                as.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
                as.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            });
            this.bossMountOrSeat = seat;

            LivingEntity seatedBoss = null;
            if (!phaseMythic.isEmpty()) {
                Entity mSpawn = spawnMythicEntity(phaseMythic, bossSpawn);
                if (mSpawn instanceof LivingEntity le) {
                    seatedBoss = le;
                    unloadMythicBossBar(seatedBoss);
                }
            }

            if (seatedBoss == null) {
                seatedBoss = arenaWorld.spawn(bossSpawn, Zombie.class, z -> {
                    z.setAdult();
                    z.setAI(false);
                    z.setGravity(false);
                    z.setSilent(true);
                    z.setRemoveWhenFarAway(false);
                    z.setPersistent(false);
                    z.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 0, false, false, false));
                });
                equipSeatedJineteCalabaza(seatedBoss, phase);
                applyOrangeGlow(seatedBoss);
            } else {
                seatedBoss.setAI(false);
                seatedBoss.setGravity(false);
                seatedBoss.setSilent(true);
            }

            seatedBoss.setPersistent(false);
            seatedBoss.setRemoveWhenFarAway(false);
            seatedBoss.customName(LegacyComponentSerializer.legacySection().deserialize(casterName));
            seatedBoss.setCustomNameVisible(false);
            seatedBoss.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
            seatedBoss.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);

            lockEntityMaxHealth(seatedBoss);
            seat.addPassenger(seatedBoss);
            this.bossEntity = seatedBoss;
        } else {
            // FASE 3: Sale él mismo a cazar jugadores -> Invocar JineteCalabaza de MythicMobs
            String phase3Mythic = cfg.getString("boss.mythic-mobs.phase-3", "JineteCalabaza").trim();
            Entity spawned = spawnMythicEntity(phase3Mythic, bossSpawn);

            LivingEntity huntingBoss;
            if (spawned instanceof LivingEntity le) {
                huntingBoss = le;
                unloadMythicBossBar(huntingBoss);
            } else {
                SkeletonHorse horse = spawnPhase3SkeletonHorse(bossSpawn);
                this.bossMountOrSeat = horse;

                Zombie rider = arenaWorld.spawn(bossSpawn, Zombie.class, z -> {
                    z.setAdult();
                    z.setSilent(true);
                    z.setPersistent(false);
                    z.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 0, false, false, false));
                });
                equipSeatedJineteCalabaza(rider, 3);
                horse.addPassenger(rider);
                huntingBoss = rider;
            }

            this.bossEntity = huntingBoss;
            this.bossEntity.setPersistent(false);
            this.bossEntity.setRemoveWhenFarAway(false);
            applyOrangeGlow(this.bossEntity);
            this.bossEntity.customName(LegacyComponentSerializer.legacySection().deserialize(casterName));
            this.bossEntity.setCustomNameVisible(false);
            this.bossEntity.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
            this.bossEntity.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);

            lockEntityMaxHealth(this.bossEntity);

            // Etiquetar y asegurar que el Jefe vaya montado en su Corcel Esquelético en Fase 3
            for (long delay : new long[]{2L, 6L, 15L}) {
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        if (!active || bossEntity == null || !bossEntity.isValid()) return;
                        unloadMythicBossBar(bossEntity);
                        lockEntityMaxHealth(bossEntity);
                        Entity vehicle = bossEntity.getVehicle();
                        if (vehicle == null || !vehicle.isValid()) {
                            SkeletonHorse mount = (bossMountOrSeat instanceof SkeletonHorse existing && existing.isValid())
                                    ? existing
                                    : spawnPhase3SkeletonHorse(bossEntity.getLocation());
                            bossMountOrSeat = mount;
                            if (!mount.getPassengers().contains(bossEntity)) {
                                mount.addPassenger(bossEntity);
                            }
                            vehicle = mount;
                        }
                        bossMountOrSeat = vehicle;
                        vehicle.setPersistent(false);
                        vehicle.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
                        vehicle.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
                        if (vehicle instanceof LivingEntity lv) {
                            lv.setRemoveWhenFarAway(false);
                            lockEntityMaxHealth(lv);
                        }
                    }
                }.runTaskLater(plugin, delay);
            }
        }

        clearOrbitalDisplays();
        spawnOrUpdateOverheadHologram();
    }

    private SkeletonHorse spawnPhase3SkeletonHorse(Location loc) {
        SkeletonHorse horse = arenaWorld.spawn(loc, SkeletonHorse.class, h -> {
            h.setTamed(true);
            h.setPersistent(false);
            h.setRemoveWhenFarAway(false);
            h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            AttributeInstance sc = h.getAttribute(Attribute.GENERIC_SCALE);
            if (sc != null) sc.setBaseValue(1.5);
            AttributeInstance spd = h.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
            if (spd != null) spd.setBaseValue(0.36);
            h.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
            h.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
        });
        lockEntityMaxHealth(horse);
        return horse;
    }

    public void lockEntityMaxHealth(LivingEntity entity) {
        if (entity == null || !entity.isValid()) return;
        AttributeInstance maxHpAttr = entity.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (maxHpAttr != null) {
            maxHpAttr.setBaseValue(2048.0);
        }
        entity.setHealth(entity.getMaxHealth());
        AttributeInstance kbAttr = entity.getAttribute(Attribute.GENERIC_KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            kbAttr.setBaseValue(1.0);
        }
    }

    private void equipSeatedJineteCalabaza(LivingEntity entity, int phase) {
        FileConfiguration cfg = plugin.getConfig();
        double scale = cfg.getDouble("boss.appearance.phase-" + phase + "-scale",
                phase == 1 ? 1.25 : (phase == 2 ? 1.40 : 1.15));
        AttributeInstance scaleAttr = entity.getAttribute(Attribute.GENERIC_SCALE);
        if (scaleAttr != null) {
            scaleAttr.setBaseValue(scale);
        }

        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return;

        String b64 = cfg.getString("boss.appearance.skull-texture", DEFAULT_JINETE_SKULL_B64);
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skullMeta = (SkullMeta) head.getItemMeta();
        if (skullMeta != null) {
            PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), "JineteCalabaza");
            profile.setProperty(new ProfileProperty("textures", b64));
            skullMeta.setPlayerProfile(profile);
            head.setItemMeta(skullMeta);
        }

        eq.setHelmet(head);
        eq.setChestplate(createDyedLeatherArmor(Material.LEATHER_CHESTPLATE, Color.fromRGB(28, 25, 23)));
        eq.setLeggings(createDyedLeatherArmor(Material.LEATHER_LEGGINGS, Color.fromRGB(32, 28, 25)));
        eq.setBoots(createDyedLeatherArmor(Material.LEATHER_BOOTS, Color.fromRGB(20, 18, 16)));

        Material mainMat = Material.matchMaterial(cfg.getString("boss.appearance.main-hand", "NETHERITE_AXE"));
        if (mainMat == null) mainMat = Material.NETHERITE_AXE;
        ItemStack axe = new ItemStack(mainMat);
        ItemMeta axeMeta = axe.getItemMeta();
        if (axeMeta != null) {
            axeMeta.addEnchant(Enchantment.SHARPNESS, 4, true);
            axeMeta.setUnbreakable(true);
            axe.setItemMeta(axeMeta);
        }
        eq.setItemInMainHand(axe);

        if (phase == 2) {
            Material offMat = Material.matchMaterial(cfg.getString("boss.appearance.phase-2-offhand", "SOUL_LANTERN"));
            if (offMat != null) {
                eq.setItemInOffHand(new ItemStack(offMat));
            }
        }
    }

    private ItemStack createDyedLeatherArmor(Material mat, Color color) {
        ItemStack item = new ItemStack(mat);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(color);
            meta.setUnbreakable(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Desactiva la BossBar propia de MythicMobs en Fase 3 para evitar doble BossBar en pantalla.
     */
    private void unloadMythicBossBar(Entity entity) {
        if (entity == null || !Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return;
        try {
            ActiveMob am = MythicBukkit.inst().getMobManager().getMythicMobInstance(entity);
            if (am != null) {
                am.unloadBossBars();
                am.setDespawnedSync(); // evita que se guarde pero sigue activo
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Obtiene el nombre interno del MythicMob si la entidad pertenece a MythicMobs.
     */
    public String getMythicMobTypeName(Entity entity) {
        if (entity == null || !Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return null;
        try {
            ActiveMob am = MythicBukkit.inst().getMobManager().getMythicMobInstance(entity);
            if (am != null) {
                return am.getMobType();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Invoca cualquier Mob o Bullet de MythicMobs (Lerfing_Skills_ES, Bullets.yml, JineteCalabaza, MinionCalabaza, etc.).
     */
    public Entity spawnMythicEntity(String mythicName, Location loc) {
        if (mythicName == null || mythicName.isEmpty() || loc == null || loc.getWorld() == null) return null;
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return null;
        try {
            Entity e = MythicBukkit.inst().getAPIHelper().spawnMythicMob(mythicName, loc);
            if (e != null) {
                e.setPersistent(false);
                e.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            }
            return e;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Ejecuta de forma 100% fiel cualquier skill configurada en boss_skills.yml o Lerfing_Skills_ES.yml
     * ignorando bloqueos por healthpercent (<50% / <90%), Cooldown: 9999 o stance cuando es invocada por el RaidBoss.
     */
    public boolean castMythicSkill(String skillName) {
        if (skillName == null || skillName.isBlank() || !active || bossEntity == null || !bossEntity.isValid()) {
            return false;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) {
            return false;
        }

        try {
            Optional<Skill> optSkill = MythicBukkit.inst().getSkillManager().getSkill(skillName.trim());
            if (optSkill.isEmpty()) {
                plugin.getLogger().warning("No se encontró la skill de MythicMobs: " + skillName);
                return false;
            }
            Skill skill = optSkill.get();

            String casterName = color(plugin.getConfig().getString("boss.caster-name", "&6🎃 &c&lJinete Calabaza&r"));
            bossEntity.customName(LegacyComponentSerializer.legacySection().deserialize(casterName));

            List<Player> arenaPlayers = getPlayersInArena();
            Player nearest = findNearestPlayerInArena();
            Entity trigger = nearest != null ? nearest : (arenaPlayers.isEmpty() ? bossEntity : arenaPlayers.get(0));
            Location origin = getBossCurrentLocation();

            Collection<Entity> eTargets = new ArrayList<>();
            Collection<Location> lTargets = new ArrayList<>();
            if (nearest != null) {
                eTargets.add(nearest);
                lTargets.add(nearest.getLocation());
            }
            for (Player p : arenaPlayers) {
                if (p.getGameMode() != GameMode.SPECTATOR && !eTargets.contains(p)) {
                    eTargets.add(p);
                    lTargets.add(p.getLocation());
                }
            }

            // Si el boss es ActiveMob, poner stance neutral y limpiar cooldowns
            ActiveMob am = MythicBukkit.inst().getMobManager().getMythicMobInstance(bossEntity);
            if (am != null) {
                am.setStance("neutral");
                MythicBukkit.inst().getSkillManager().clearSkillCooldowns(am);
            }

            Consumer<SkillMetadata> bypassConditions = meta -> {
                SkillCaster sc = meta.getCaster();
                if (sc != null) {
                    MythicBukkit.inst().getSkillManager().clearSkillCooldowns(sc);
                }
                if (!skill.isUsable(meta, SkillTriggers.API)) {
                    skill.execute(meta);
                }
            };

            return MythicBukkit.inst().getAPIHelper().castSkill(
                    bossEntity,
                    skillName.trim(),
                    trigger,
                    origin,
                    eTargets,
                    lTargets,
                    1.0f,
                    bypassConditions
            );
        } catch (Throwable t) {
            plugin.getLogger().warning("Error ejecutando skill de MythicMobs '" + skillName + "': " + t.getMessage());
            return false;
        }
    }

    private void spawnOrbitalDisplaysForPhase(int phase) {
        clearOrbitalDisplays();
        int count = phase + 2;
        Material mat = switch (phase) {
            case 1 -> Material.CARVED_PUMPKIN;
            case 2 -> Material.JACK_O_LANTERN;
            default -> Material.SOUL_LANTERN;
        };
        Color glow = switch (phase) {
            case 1 -> Color.fromRGB(230, 126, 34);
            case 2 -> Color.fromRGB(255, 60, 0);
            default -> Color.fromRGB(52, 176, 243);
        };

        Location baseLoc = getClampedArenaLocation(getBossCurrentLocation());
        for (int i = 0; i < count; i++) {
            BlockDisplay bd = arenaWorld.spawn(baseLoc.clone().add(0, 1.8, 0), BlockDisplay.class, d -> {
                d.setPersistent(false);
                d.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
                d.setBlock(Bukkit.createBlockData(mat));
                d.setGlowing(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(
                        new Vector3f(-0.25f, -0.25f, -0.25f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(0.5f, 0.5f, 0.5f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                ));
            });
            orbitalDisplays.add(bd);
        }
    }

    private void clearOrbitalDisplays() {
        for (BlockDisplay bd : orbitalDisplays) {
            if (bd != null && bd.isValid()) bd.remove();
        }
        orbitalDisplays.clear();
    }

    public Location getBossCurrentLocation() {
        if (bossEntity != null && bossEntity.isValid()) {
            return bossEntity.getLocation();
        }
        return bossSpawn != null ? bossSpawn.clone() : new Location(arenaWorld, (minX + maxX) / 2.0, medianFloorY, (minZ + maxZ) / 2.0);
    }

    private Location getClampedArenaLocation(Location raw) {
        if (raw == null || arenaWorld == null) return bossSpawn;
        int[] b = getEffectiveBounds();
        double cx = Math.max(b[0] + 1.5, Math.min(b[1] - 1.5, raw.getX()));
        double cy = Math.max(b[2] + 1.0, Math.min(b[3] - 2.0, raw.getY()));
        double cz = Math.max(b[4] + 1.5, Math.min(b[5] - 1.5, raw.getZ()));
        return new Location(arenaWorld, cx, cy, cz, raw.getYaw(), raw.getPitch());
    }

    private void removeOverheadHologram() {
        if (overheadHologram != null) {
            if (overheadHologram.isValid()) {
                overheadHologram.remove();
            }
            overheadHologram = null;
        }
        if (arenaWorld != null) {
            for (TextDisplay td : arenaWorld.getEntitiesByClass(TextDisplay.class)) {
                if (td.getPersistentDataContainer().has(hologramKey, PersistentDataType.BYTE)) {
                    td.remove();
                }
            }
        }
    }

    private void spawnOrUpdateOverheadHologram() {
        FileConfiguration cfg = plugin.getConfig();
        if (!active || arenaWorld == null || !cfg.getBoolean("hologram.enabled", true)) {
            removeOverheadHologram();
            return;
        }

        Location base = getClampedArenaLocation(getBossCurrentLocation());
        double yOffset = (currentPhase == 3)
                ? cfg.getDouble("hologram.y-offset-mounted", 3.5)
                : cfg.getDouble("hologram.y-offset-seated", 3.2);
        Location holoLoc = base.clone().add(0, yOffset, 0);

        int bars = Math.max(5, cfg.getInt("hologram.health-bar-segments", 20));
        int filled = (int) Math.ceil((currentHealth / maxHealth) * bars);
        filled = Math.max(0, Math.min(bars, filled));
        StringBuilder barStr = new StringBuilder("§8[");
        for (int i = 0; i < bars; i++) {
            barStr.append(i < filled ? (currentPhase == 1 ? "§6|" : (currentPhase == 2 ? "§c|" : "§5|")) : "§7·");
        }
        barStr.append("§8]");

        String postureLine = color(switch (currentPhase) {
            case 1 -> cfg.getString("hologram.phase-1-line", "&e🪑 Fase I: Sentado en su Trono (Tranquilo)");
            case 2 -> cfg.getString("hologram.phase-2-line", "&6🔥 Fase II: Sentado en su Trono (Canalizando)");
            default -> cfg.getString("hologram.phase-3-line", "&4🐎 Fase III: ¡Desatado en su Corcel Cazando!");
        });

        String aggrStr = String.format(Locale.US, "%.1f", getAggressivenessMultiplier());
        String statusLine;
        if (isVulnerableWindow()) {
            statusLine = color(cfg.getString("hologram.status-vulnerable", "&a&l⚡ VULNERABLE (DAÑO x2.0) ⚡"));
        } else if (shieldActive) {
            statusLine = color(cfg.getString("hologram.status-shielded", "&d&l🛡 ESCUDO MALDITO (Rompe Calabazas / Mata Mobs)"));
        } else {
            statusLine = color(cfg.getString("hologram.status-normal", "&6🎃 Agresividad x{aggr}").replace("{aggr}", aggrStr));
        }

        String displayName = color(cfg.getString("boss.display-name", "&6🎃 &c&lEL JINETE CALABAZA &6🎃"));
        List<String> rawLines = cfg.getStringList("hologram.lines");
        if (rawLines.isEmpty()) {
            rawLines = Collections.singletonList("{display_name} &8┃ &c❤ {hp}/{max_hp}");
        }

        StringBuilder fullText = new StringBuilder();
        for (int i = 0; i < rawLines.size(); i++) {
            if (i > 0) fullText.append("\n");
            String line = rawLines.get(i)
                    .replace("{display_name}", displayName)
                    .replace("{phase_line}", postureLine)
                    .replace("{hp}", String.valueOf((int) Math.ceil(currentHealth)))
                    .replace("{max_hp}", String.valueOf((int) maxHealth))
                    .replace("{health_bar}", barStr.toString())
                    .replace("{status_line}", statusLine)
                    .replace("{aggr}", aggrStr)
                    .replace("{weakpoints}", String.valueOf(activeWeakPoints.size()))
                    .replace("{minions}", String.valueOf(activeMinions.size()));
            fullText.append(color(line));
        }

        float scale = (float) cfg.getDouble("hologram.scale", 1.30);

        if (overheadHologram == null || !overheadHologram.isValid()) {
            // Eliminar cualquier TextDisplay previo con nuestra clave antes de crear uno nuevo (evita duplicados)
            removeOverheadHologram();
            overheadHologram = arenaWorld.spawn(holoLoc, TextDisplay.class, td -> {
                td.setPersistent(false);
                td.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
                td.getPersistentDataContainer().set(hologramKey, PersistentDataType.BYTE, (byte) 1);
                td.setBillboard(Display.Billboard.CENTER);
                td.setSeeThrough(true);
                td.setShadowed(true);
                td.setDefaultBackground(false);
                td.setBackgroundColor(Color.fromARGB(115, 18, 10, 5));
                td.setBrightness(new Display.Brightness(15, 15));
                td.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(scale, scale, scale),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                ));
                td.text(Component.text(fullText.toString()));
            });
        } else {
            overheadHologram.teleport(holoLoc);
            overheadHologram.text(Component.text(fullText.toString()));
        }
    }

    private void setupBossBar() {
        removeBossBar();
        FileConfiguration cfg = plugin.getConfig();
        BarStyle style;
        try {
            style = BarStyle.valueOf(cfg.getString("bossbar.style", "SEGMENTED_12").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            style = BarStyle.SEGMENTED_12;
        }
        boolean fog = cfg.getBoolean("bossbar.create-fog", true);
        this.bukkitBossBar = fog
                ? Bukkit.createBossBar("RaidBoss", BarColor.YELLOW, style, BarFlag.CREATE_FOG)
                : Bukkit.createBossBar("RaidBoss", BarColor.YELLOW, style);
        this.bukkitBossBar.setVisible(true);
        updateBossBar();
    }

    private void updateBossBar() {
        if (!active) {
            removeBossBar();
            removeOverheadHologram();
            return;
        }
        if (bukkitBossBar == null) return;

        FileConfiguration cfg = plugin.getConfig();
        double progress;
        if (bossBarOverrideProgress >= 0.0) {
            progress = Math.max(0.0, Math.min(1.0, bossBarOverrideProgress));
        } else {
            double p2Hp = maxHealth * cfg.getDouble("boss.phase-2-threshold", 0.666);
            double p3Hp = maxHealth * cfg.getDouble("boss.phase-3-threshold", 0.333);
            if (currentPhase == 1) {
                progress = (currentHealth - p2Hp) / Math.max(1.0, maxHealth - p2Hp);
            } else if (currentPhase == 2) {
                progress = (currentHealth - p3Hp) / Math.max(1.0, p2Hp - p3Hp);
            } else {
                progress = currentHealth / Math.max(1.0, p3Hp);
            }
            progress = Math.max(0.0, Math.min(1.0, progress));
        }
        bukkitBossBar.setProgress(progress);

        String defaultColor = switch (currentPhase) {
            case 1, 2 -> "YELLOW";
            default -> "RED";
        };
        String colorName = cfg.getString("bossbar.phase-" + currentPhase + "-color",
                cfg.getString("bossbar.color", defaultColor));
        try {
            bukkitBossBar.setColor(BarColor.valueOf(colorName.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            bukkitBossBar.setColor(BarColor.YELLOW);
        }

        String phaseTag = color(cfg.getString("bossbar.phase-" + currentPhase + "-tag",
                currentPhase == 1 ? "&e&lMonarca" : (currentPhase == 2 ? "&#FF7A00&lCólera" : "&4&lCataclismo")));

        String aggrStr = String.format(Locale.US, "%.1f", getAggressivenessMultiplier());
        String stateTag;
        if (isVulnerableWindow()) {
            stateTag = color(cfg.getString("bossbar.state-vulnerable", "&a&l⚡ VULNERABLE (x2) ⚡"));
        } else if (shieldActive) {
            if (!activeWeakPoints.isEmpty()) {
                stateTag = color(cfg.getString("bossbar.state-shield-weakpoints", "&d&l🛡 ESCUDO ({weakpoints} CALABAZAS)")
                        .replace("{weakpoints}", String.valueOf(activeWeakPoints.size())));
            } else {
                stateTag = color(cfg.getString("bossbar.state-shield-minions", "&c&l🛡 ESCUDO ({minions} ESBIRROS)")
                        .replace("{minions}", String.valueOf(activeMinions.size())));
            }
        } else {
            stateTag = color(cfg.getString("bossbar.state-normal", "&6🎃 FURIA x{aggr}").replace("{aggr}", aggrStr));
        }

        String displayName = color(cfg.getString("bossbar.phase-" + currentPhase + "-name",
                cfg.getString("boss.display-name", "&6🎃 &c&lEL JINETE CALABAZA &6🎃")));
        String format = cfg.getString("bossbar.title-format",
                "{display_name} &8┃ {phase_tag}");

        String title = color(format
                .replace("{phase_tag}", phaseTag)
                .replace("{display_name}", displayName)
                .replace("{hp}", String.valueOf((int) Math.ceil(currentHealth)))
                .replace("{max_hp}", String.valueOf((int) maxHealth))
                .replace("{state_tag}", stateTag)
                .replace("{aggr}", aggrStr)
                .replace("{weakpoints}", String.valueOf(activeWeakPoints.size()))
                .replace("{minions}", String.valueOf(activeMinions.size())));

        bukkitBossBar.setTitle(title);

        // getPlayers() puede copiar toda la lista; evitar hacerlo N veces por tick.
        Set<UUID> alreadyShown = new HashSet<>();
        for (Player shown : bukkitBossBar.getPlayers()) alreadyShown.add(shown.getUniqueId());
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!alreadyShown.contains(p.getUniqueId())) {
                bukkitBossBar.addPlayer(p);
            }
        }

        spawnOrUpdateOverheadHologram();
    }

    private void removeBossBar() {
        if (bukkitBossBar != null) {
            bukkitBossBar.removeAll();
            bukkitBossBar.setVisible(false);
            bukkitBossBar = null;
        }
    }

    public double getAggressivenessMultiplier() {
        double maxBonus = plugin.getConfig().getDouble("boss.aggressiveness-max-bonus", 1.5);
        double missingRatio = 1.0 - Math.max(0.0, Math.min(1.0, currentHealth / maxHealth));
        return 1.0 + (missingRatio * maxBonus);
    }

    public boolean isVulnerableWindow() {
        return System.currentTimeMillis() < vulnerableUntilMillis;
    }

    private void startMainLoop() {
        if (mainTickTask != null) mainTickTask.cancel();

        mainTickTask = new BukkitRunnable() {
            double orbitalAngle = 0;

            @Override
            public void run() {
                if (!active) {
                    cancel();
                    return;
                }

                maintainBossBehaviorByPhase();

                double aggr = getAggressivenessMultiplier();
                orbitalAngle += (currentPhase == 1 ? 0.04 : 0.09 * aggr);
                updateOrbitalPositions(orbitalAngle);

                cleanupAndRenderLinks();

                // Curación por segundo de las Calabazas de Ritual (weakpoints)
                healTickCounter += 2;
                if (healTickCounter >= 20) {
                    healTickCounter = 0;
                    if (!activeWeakPoints.isEmpty() && currentHealth < maxHealth) {
                        double healPerCrystal = plugin.getConfig().getDouble("events.weakpoints.heal-per-second-per-crystal", 15.0);
                        if (healPerCrystal > 0.0) {
                            double totalHeal = healPerCrystal * activeWeakPoints.size();
                            currentHealth = Math.min(maxHealth, currentHealth + totalHeal);
                            if (bossEntity != null && bossEntity.isValid()) {
                                arenaWorld.spawnParticle(Particle.HEART, getBossCurrentLocation().add(0, 2.1, 0),
                                        Math.min(8, activeWeakPoints.size() * 2), 0.45, 0.35, 0.45, 0.02);
                            }
                            updateBossBar();
                        }
                    }
                }

                if (lavaActive) {
                    applyLavaHazardTick();
                }

                updateEventBossBar();

                actionBarTickCounter += 2;
                if (actionBarTickCounter >= 6) {
                    actionBarTickCounter = 0;
                    updateObjectiveBossBar();
                }

                musicCheckCounter += 2;
                if (musicCheckCounter >= 10) {
                    musicCheckCounter = 0;
                    updateArenaMusic();
                }

                if (ticksSinceLastEvent % 4 == 0) {
                    updateBossBar();
                }

                if (ticksSinceLastEvent % 6 == 0 && bossEntity != null && bossEntity.isValid()) {
                    Location bLoc = getBossCurrentLocation().add(0, 1.0, 0);
                    arenaWorld.spawnParticle(Particle.DUST, bLoc, 4, 0.35, 0.4, 0.35,
                            new Particle.DustOptions(Color.fromRGB(255, 102, 0), 1.3f));
                    if (currentPhase >= 2) {
                        arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, bLoc, 2, 0.3, 0.3, 0.3, 0.02);
                    }
                }

                ticksSinceLastEvent += 2;
                int baseInterval = plugin.getConfig().getInt("event-schedule.base-interval-ticks", 220);
                int minInterval = plugin.getConfig().getInt("event-schedule.min-interval-ticks", 90);
                int eventCooldownTicks = (int) Math.max(minInterval, Math.round(baseInterval / aggr));
                if (currentPhase == 3) {
                    eventCooldownTicks = Math.max(55, (int) Math.round(eventCooldownTicks * 0.70));
                }
                if (ticksSinceLastEvent >= eventCooldownTicks) {
                    ticksSinceLastEvent = 0;
                    triggerNextArenaEvent();
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    /**
     * En Fase 1 y 2: Mantiene al Jefe sentado tranquilamente en su trono mirando al jugador más cercano sin moverse.
     * En Fase 3: Vigila que el JineteCalabaza no sea lanzado fuera de la arena por leap{velocity=-150} y lo respawnea si se descargase.
     */
    private void maintainBossBehaviorByPhase() {
        if (!active) return;

        // Si por cualquier razón externa la entidad desapareció mientras currentHealth > 0, regenerarla al instante
        if (bossEntity == null || !bossEntity.isValid() || bossEntity.isDead()) {
            if (currentHealth > 0) {
                spawnOrMorphBossForPhase(currentPhase);
            }
            return;
        }
        // En Fase 3, garantizar que el Jinete nunca quede desmontado a pie
        if (currentPhase == 3 && bossEntity.getVehicle() == null) {
            SkeletonHorse mount = (bossMountOrSeat instanceof SkeletonHorse existing && existing.isValid() && !existing.isDead())
                    ? existing
                    : spawnPhase3SkeletonHorse(bossEntity.getLocation());
            bossMountOrSeat = mount;
            mount.addPassenger(bossEntity);
        }

        lockEntityMaxHealth(bossEntity);
        if (bossMountOrSeat instanceof LivingEntity lv && lv.isValid()) {
            lockEntityMaxHealth(lv);
        }

        if (currentPhase == 1 || currentPhase == 2) {
            bossEntity.setVelocity(new Vector(0, 0, 0));
            if (bossMountOrSeat != null && bossMountOrSeat.isValid()) {
                if (!bossMountOrSeat.getPassengers().contains(bossEntity)) {
                    bossMountOrSeat.addPassenger(bossEntity);
                }
            } else if (bossSpawn != null && bossEntity.getLocation().distanceSquared(bossSpawn) > 1.5) {
                bossEntity.teleport(bossSpawn);
            }

            Player nearest = findNearestPlayerInArena();
            if (nearest != null) {
                Vector dir = nearest.getEyeLocation().toVector().subtract(bossEntity.getEyeLocation().toVector());
                if (dir.lengthSquared() > 0.01) {
                    Location temp = bossEntity.getLocation().clone();
                    temp.setDirection(dir);
                    bossEntity.setRotation(temp.getYaw(), temp.getPitch());
                    if (bossMountOrSeat != null && bossMountOrSeat.isValid()) {
                        bossMountOrSeat.setRotation(temp.getYaw(), 0f);
                    }
                }
            }
        } else {
            // Fase 3: Cazador activo en movimiento.
            // 1. Mantener montado en su corcel si existe
            if (bossMountOrSeat != null && bossMountOrSeat.isValid() && !bossMountOrSeat.isDead()) {
                if (!bossMountOrSeat.getPassengers().contains(bossEntity)) {
                    bossMountOrSeat.addPassenger(bossEntity);
                }
            }

            // 2. Amortiguar velocidades extremas (ej. leap{velocity=-150} de lluviaespadasJinete) para que no salga disparado del chunk
            clampEntityVelocity(bossEntity, 1.25);
            if (bossMountOrSeat != null && bossMountOrSeat.isValid()) {
                clampEntityVelocity(bossMountOrSeat, 1.25);
            }

            // 3. Contención estricta dentro de los límites de la región efectiva
            int[] eb = getEffectiveBounds();
            Entity mover = (bossEntity.getVehicle() != null) ? bossEntity.getVehicle() : bossEntity;
            Location loc = mover.getLocation();
            if (loc.getBlockX() < eb[0] + 2 || loc.getBlockX() > eb[1] - 2
                    || loc.getBlockZ() < eb[4] + 2 || loc.getBlockZ() > eb[5] - 2
                    || loc.getBlockY() < eb[2] - 1 || loc.getBlockY() > eb[3] - 1) {
                Location returnSpot = (bossSpawn != null) ? bossSpawn.clone() : getRandomWalkableSurfaceLocation().add(0.5, 1.2, 0.5);
                mover.setVelocity(new Vector(0, 0, 0));
                mover.teleport(returnSpot);
                if (mover != bossEntity) {
                    mover.addPassenger(bossEntity);
                }
            }
        }
    }

    private void clampEntityVelocity(Entity entity, double maxSpeed) {
        Vector v = entity.getVelocity();
        double horizSq = v.getX() * v.getX() + v.getZ() * v.getZ();
        if (horizSq > maxSpeed * maxSpeed) {
            double scale = maxSpeed / Math.sqrt(horizSq);
            v.setX(v.getX() * scale);
            v.setZ(v.getZ() * scale);
        }
        if (v.getY() > 1.0) v.setY(1.0);
        if (v.getY() < -1.5) v.setY(-1.5);
        entity.setVelocity(v);
    }

    private void updateOrbitalPositions(double baseAngle) {
        if (orbitalDisplays.isEmpty()) return;
        Location center = getClampedArenaLocation(getBossCurrentLocation());
        double radius = shieldActive ? 2.4 : 1.7;
        double yOffset = 1.4 + Math.sin(baseAngle * 0.7) * 0.30;

        for (int i = 0; i < orbitalDisplays.size(); i++) {
            BlockDisplay bd = orbitalDisplays.get(i);
            if (bd == null || !bd.isValid()) continue;
            double angle = baseAngle + (i * (2 * Math.PI / orbitalDisplays.size()));
            double ox = center.getX() + Math.cos(angle) * radius;
            double oz = center.getZ() + Math.sin(angle) * radius;
            bd.teleport(new Location(arenaWorld, ox, center.getY() + yOffset, oz));
        }
    }

    private void cleanupAndRenderLinks() {
        activeMinions.removeIf(uuid -> {
            Entity e = Bukkit.getEntity(uuid);
            return e == null || !e.isValid() || e.isDead();
        });

        activeWeakPoints.removeIf(uuid -> {
            Entity e = Bukkit.getEntity(uuid);
            if (e == null || !e.isValid() || e.isDead()) {
                Entity disp = weakPointPumpkinDisplays.remove(uuid);
                if (disp != null && disp.isValid()) disp.remove();
                return true;
            }
            return false;
        });

        if (shieldActive && activeWeakPoints.isEmpty() && activeMinions.isEmpty()) {
            shieldActive = false;
            updateBossBar();
        }

        if (bossEntity != null && bossEntity.isValid() && !activeWeakPoints.isEmpty()) {
            Location bossCore = getClampedArenaLocation(getBossCurrentLocation()).add(0, 1.3, 0);
            for (UUID wpId : activeWeakPoints) {
                Entity wp = Bukkit.getEntity(wpId);
                if (wp != null && wp.isValid()) {
                    drawParticleBeam(wp.getLocation().add(0, 1.0, 0), bossCore, Particle.SOUL_FIRE_FLAME, 1.1);
                }
            }
        }
    }

    /**
     * Selecciona el siguiente evento siguiendo la secuencia configurada (SEQUENCE) o al azar (RANDOM).
     */
    private void triggerNextArenaEvent() {
        if (!active || bossEntity == null) return;

        bossEntity.swingMainHand();

        FileConfiguration cfg = plugin.getConfig();
        String mode = cfg.getString("event-schedule.mode", "SEQUENCE").toUpperCase(Locale.ROOT);
        List<String> seq = cfg.getStringList("event-schedule.phase-" + currentPhase + "-sequence");
        if (seq.isEmpty()) {
            seq = switch (currentPhase) {
                case 1 -> Arrays.asList("minions", "taunt", "shockwave", "weakpoints", "taunt");
                case 2 -> Arrays.asList("lava", "swords", "weakpoints", "swords", "lava", "weakpoints");
                default -> Arrays.asList("shockwave", "swords", "minions", "bats", "tornado", "shockwave");
            };
        }

        List<String> validPool = new ArrayList<>();
        for (String ev : seq) {
            String key = ev.toLowerCase(Locale.ROOT).trim();
            if (!key.equals("taunt") && !key.equals("dialog") && !cfg.getBoolean("events." + key + ".enabled", true)) continue;
            if (currentPhase == 1 && (key.equals("lava") || key.equals("swords") || key.equals("storm") || key.equals("tornado"))) continue;
            if (currentPhase == 3 && (key.equals("lava") || key.equals("weakpoints") || key.equals("crystals") || key.equals("calabazas"))) continue;
            if (key.equals("weakpoints") && (!activeWeakPoints.isEmpty() || isVulnerableWindow())) continue;
            if (key.equals("lava") && lavaActive) continue;
            validPool.add(key);
        }

        if (validPool.isEmpty()) {
            validPool.add(currentPhase == 1 ? "minions" : "swords");
        }

        String chosen;
        if (mode.equals("RANDOM")) {
            chosen = validPool.get(random.nextInt(validPool.size()));
        } else {
            if (sequenceIndex >= validPool.size()) {
                sequenceIndex = 0;
            }
            chosen = validPool.get(sequenceIndex);
            sequenceIndex = (sequenceIndex + 1) % validPool.size();
        }

        triggerNamedEvent(chosen);
    }

    public boolean triggerNamedEvent(String eventKey) {
        if (!active) return false;
        String key = eventKey.toLowerCase(Locale.ROOT).trim();
        switch (key) {
            case "swords", "lluviaespadas", "lluviaespadasjinete" -> triggerLerfingSwordRainEvent();
            case "storm", "lightning", "lluviatruenos", "lluviatruenosjinete" -> triggerLerfingStormEvent();
            case "tornado", "wind" -> triggerLerfingTornadoEvent();
            case "minions", "mobs", "invocarjinete" -> triggerHunterSwarmEvent();
            case "bats", "murcielagos", "invocarmurcielagos" -> triggerBatsSwarmEvent();
            case "weakpoints", "crystals", "calabazas" -> triggerWeakPointsEvent();
            case "lava" -> triggerRisingLavaEvent();
            case "shockwave", "fly" -> triggerShockwaveLaunchEvent();
            case "taunt", "dialog" -> triggerBossTauntDialog();
            default -> {
                // Si existe en events.<key>.mythic-skill, ejecutar esa skill directamente
                String customSkill = resolveConfiguredSkill(key, "");
                if (!customSkill.isEmpty()) {
                    castMythicSkill(customSkill);
                    return true;
                }
                // O si pusieron directamente el nombre de una skill de MythicMobs
                return castMythicSkill(eventKey);
            }
        }
        return true;
    }

    private String resolveConfiguredSkill(String eventKey, String defaultSkill) {
        FileConfiguration cfg = plugin.getConfig();
        String phaseSkill = cfg.getString("events." + eventKey + ".mythic-skill-phase-" + currentPhase, "").trim();
        if (!phaseSkill.isEmpty()) return phaseSkill;
        return cfg.getString("events." + eventKey + ".mythic-skill", defaultSkill).trim();
    }

    /**
     * EVENTO ESPADAS: Ejecuta fielmente la skill configurada (por defecto 'lluviaespadasJinete' de boss_skills.yml)
     * y opcionalmente proyecta espadas sobre la ubicación de los jugadores en la arena.
     */
    public void triggerLerfingSwordRainEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();
        String skillName = resolveConfiguredSkill("swords", "lluviaespadasJinete");

        sendConfigMessage("messages.event-swords", Map.of("{skill}", skillName));
        boolean castOk = castMythicSkill(skillName);
        if (!castOk) {
            playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 1.3f);
            playSoundToArena(Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.0f, 1.5f);
        }

        if (cfg.getBoolean("events.swords.also-target-players", true)) {
            int maxWaves = Math.max(1, cfg.getInt("events.swords.waves", 3));
            long interval = Math.max(5L, cfg.getLong("events.swords.wave-interval-ticks", 15L));
            int perPlayer = Math.max(1, cfg.getInt("events.swords.bullets-per-player", 2));
            if (currentPhase == 3) {
                maxWaves = Math.max(1, Math.min(maxWaves, cfg.getInt("events.swords.phase-3-waves", 2)));
                perPlayer = Math.max(1, Math.min(perPlayer, cfg.getInt("events.swords.phase-3-bullets-per-player", 1)));
            }
            final int finalMaxWaves = maxWaves;
            final int finalPerPlayer = perPlayer;
            long barDurationMs = Math.max(3000L, (finalMaxWaves * interval) * 50L + 1500L);
            startEventBossBar("swords", "&c🗡 Lluvia de Espadas &8┃ &f{seconds}s", BarColor.RED, barDurationMs);
            String primaryBullet = cfg.getString("events.swords.primary-bullet", "sword_bullet");
            String phase2Bullet = cfg.getString("events.swords.phase-2-bullet", "demon_sword_bullet");
            boolean spawnGiant = currentPhase == 2 && cfg.getBoolean("events.swords.spawn-giant-sword-in-phase-2", true);
            String giantBullet = cfg.getString("events.swords.giant-sword-bullet", "giant_sword_bullet");

            new BukkitRunnable() {
                int wave = 0;

                @Override
                public void run() {
                    if (!active || wave >= finalMaxWaves) {
                        cancel();
                        return;
                    }
                    wave++;

                    for (Player p : getPlayersInArena()) {
                        if (p.getGameMode() == GameMode.SPECTATOR) continue;
                        for (int i = 0; i < finalPerPlayer; i++) {
                            Location dropLoc = p.getLocation().clone().add(
                                    (random.nextDouble() - 0.5) * 5.0,
                                    3.5 + random.nextDouble() * 2.0,
                                    (random.nextDouble() - 0.5) * 5.0
                            );
                            String bulletType = (currentPhase >= 2 && i == 0) ? phase2Bullet : primaryBullet;
                            Entity bullet = spawnMythicEntity(bulletType, dropLoc);
                            if (bullet != null) {
                                spawnedLerfingBullets.add(bullet.getUniqueId());
                            }
                        }
                    }

                    if (wave == 2 && currentPhase >= 2 && spawnGiant) {
                        Location giantLoc = getRandomWalkableSurfaceLocation().add(0.5, 4.0, 0.5);
                        Entity giantSword = spawnMythicEntity(giantBullet, giantLoc);
                        if (giantSword != null) spawnedLerfingBullets.add(giantSword.getUniqueId());
                    }
                }
            }.runTaskTimer(plugin, 0L, interval);
        }
    }

    /**
     * EVENTO TORMENTA: Ejecuta fielmente la skill configurada (por defecto 'lluviatruenosJinete' de boss_skills.yml)
     * y proyecta rayos en superficies transitables y sobre los jugadores.
     */
    public void triggerLerfingStormEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();
        String skillName = resolveConfiguredSkill("storm", "lluviatruenosJinete");

        sendConfigMessage("messages.event-storm", Map.of("{skill}", skillName));
        long stormBarMs = Math.max(2000L, (long) (cfg.getDouble("event-bossbar.storm-seconds", 5.0) * 1000.0));
        startEventBossBar("storm", "&b⚡ Tormenta Eléctrica &8┃ &f{seconds}s", BarColor.BLUE, stormBarMs);
        boolean castOk = castMythicSkill(skillName);
        if (!castOk) {
            playSoundToArena(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, 0.8f);
            playSoundToArena(Sound.ENTITY_CREEPER_PRIMED, 1.2f, 0.6f);
        }

        if (cfg.getBoolean("events.storm.also-target-players", true)) {
            int count = cfg.getInt("events.storm.random-surface-strikes", 4) + currentPhase;
            String primaryBullet = cfg.getString("events.storm.primary-bullet", "lightning_bullet");
            String secondaryBullet = cfg.getString("events.storm.secondary-bullet", "blue_fire_bullet");
            String cloudBullet = cfg.getString("events.storm.phase-2-cloud-bullet", "dark_cloud_bullet");

            for (int i = 0; i < count; i++) {
                Location surf = getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5);
                Entity lb = spawnMythicEntity(primaryBullet, surf);
                if (lb != null) spawnedLerfingBullets.add(lb.getUniqueId());

                if (i % 2 == 0 && !secondaryBullet.isEmpty()) {
                    Entity bf = spawnMythicEntity(secondaryBullet, surf.clone().add(1.0, 0.2, 0));
                    if (bf != null) spawnedLerfingBullets.add(bf.getUniqueId());
                }
                if (currentPhase >= 2 && i % 3 == 0 && !cloudBullet.isEmpty()) {
                    Entity dc = spawnMythicEntity(cloudBullet, surf.clone().add(0, 2.5, 0));
                    if (dc != null) spawnedLerfingBullets.add(dc.getUniqueId());
                }
            }

            for (Player p : getPlayersInArena()) {
                if (p.getGameMode() == GameMode.SPECTATOR) continue;
                Entity targetedLb = spawnMythicEntity(primaryBullet, p.getLocation());
                if (targetedLb != null) spawnedLerfingBullets.add(targetedLb.getUniqueId());
            }
        }
    }

    /**
     * EVENTO TORNADO: Ejecuta la skill de viento de Lerfing configurada (ej. 'skyking_tornado_bullets', 'tornado_bullets', 'hurricane_wave').
     */
    public void triggerLerfingTornadoEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();
        String skillName = resolveConfiguredSkill("tornado", "skyking_tornado_bullets");

        sendConfigMessage("messages.event-tornado", Map.of("{skill}", skillName));
        long tornadoBarMs = Math.max(2000L, (long) (cfg.getDouble("event-bossbar.tornado-seconds", 6.0) * 1000.0));
        startEventBossBar("tornado", "&6🌪 Tornados y Vórtices &8┃ &f{seconds}s", BarColor.YELLOW, tornadoBarMs);
        boolean castOk = castMythicSkill(skillName);
        if (!castOk) {
            playSoundToArena(Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.7f);
        }

        if (cfg.getBoolean("events.tornado.also-target-players", true)) {
            int count = cfg.getInt("events.tornado.surface-spawns", 3);
            String primaryBullet = cfg.getString("events.tornado.primary-bullet", "tornado_bullet");
            String secondaryBullet = cfg.getString("events.tornado.secondary-bullet", "fire_dirt_wave");
            String mistBullet = cfg.getString("events.tornado.mist-bullet", "ghost_mist");

            for (int i = 0; i < count; i++) {
                Location surf = getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5);
                if (!primaryBullet.isEmpty()) {
                    Entity tornado = spawnMythicEntity(primaryBullet, surf);
                    if (tornado != null) spawnedLerfingBullets.add(tornado.getUniqueId());
                }
                if (!secondaryBullet.isEmpty()) {
                    Entity wave = spawnMythicEntity(secondaryBullet, surf);
                    if (wave != null) spawnedLerfingBullets.add(wave.getUniqueId());
                }
                if (!mistBullet.isEmpty() && i == 0) {
                    Entity mist = spawnMythicEntity(mistBullet, surf);
                    if (mist != null) spawnedLerfingBullets.add(mist.getUniqueId());
                }
            }
        }
    }

    /**
     * EVENTO ESBIRROS: Ejecuta directamente la skill configurada de boss_skills.yml (ej. Invocar90Jinete..Invocar50Jinete)
     * y registra automáticamente todos los MinionCalabaza invocados en activeMinions.
     */
    public void triggerHunterSwarmEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();
        String skillName = resolveConfiguredSkill("minions", "Invocar90Jinete");

        if (cfg.getBoolean("events.minions.purge-previous-minions", true)) {
            purgeTrackedMinionsByType("MinionCalabaza");
        }
        // Los minions simplemente spawnean para presionar al jugador; no bloquean el daño al boss.

        int beforeCount = activeMinions.size();
        sendConfigMessage("messages.event-minions", Map.of("{skill}", skillName));
        boolean castOk = castMythicSkill(skillName);

        // Verificar 2 ticks después si la skill de MythicMobs spawneó minions; si no, usar el spawn directo en superficies
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!active) return;
                if (!castOk || activeMinions.size() <= beforeCount) {
                    int count = cfg.getInt("events.minions.fallback-base-count", 4) + currentPhase;
                    String primaryMinionId = cfg.getString("boss.mythic-mobs.minion-primary", "MinionCalabaza").trim();
                    for (int i = 0; i < count; i++) {
                        Location surfaceLoc = getRandomWalkableSurfaceLocation().add(0.5, 1.1, 0.5);
                        Entity spawned = spawnMythicEntity(primaryMinionId, surfaceLoc);
                        if (spawned instanceof LivingEntity le) {
                            registerSpawnedMinion(le);
                        }
                    }
                }
                updateBossBar();
            }
        }.runTaskLater(plugin, 2L);
    }

    /**
     * EVENTO MURCIÉLAGOS: Ejecuta directamente InvocarMurcielagos de boss_skills.yml.
     */
    public void triggerBatsSwarmEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();
        String skillName = resolveConfiguredSkill("bats", "InvocarMurcielagos");

        if (cfg.getBoolean("events.bats.purge-previous-bats", true)) {
            purgeTrackedMinionsByType("MurcielagoExplosivo");
        }
        if (cfg.getBoolean("events.bats.activate-shield", false)) {
            shieldActive = true;
        }

        int beforeCount = activeMinions.size();
        sendConfigMessage("messages.event-bats", Map.of("{skill}", skillName));
        boolean castOk = castMythicSkill(skillName);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!active) return;
                if (!castOk || activeMinions.size() <= beforeCount) {
                    int count = cfg.getInt("events.bats.fallback-count", 8);
                    String batId = cfg.getString("boss.mythic-mobs.minion-secondary", "MurcielagoExplosivo").trim();
                    for (int i = 0; i < count; i++) {
                        Location surfaceLoc = getRandomWalkableSurfaceLocation().add(0.5, 1.5, 0.5);
                        Entity spawned = spawnMythicEntity(batId, surfaceLoc);
                        if (spawned instanceof LivingEntity le) {
                            registerSpawnedMinion(le);
                        }
                    }
                }
                updateBossBar();
            }
        }.runTaskLater(plugin, 2L);
    }

    /**
     * Llamado automáticamente cuando un MinionCalabaza o MurcielagoExplosivo es spawneado por una skill de MythicMobs
     * (como Invocar90Jinete..Invocar50Jinete o InvocarMurcielagos) dentro de la arena.
     */
    public void registerSpawnedMinion(LivingEntity minion) {
        if (minion == null || !active) return;

        FileConfiguration cfg = plugin.getConfig();
        minion.setPersistent(false);
        minion.getPersistentDataContainer().set(minionKey, PersistentDataType.BYTE, (byte) 1);
        minion.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);

        int dmgToBoss = (int) cfg.getDouble("boss.damage.damage-per-minion-kill", 45.0);
        String nameFormat = cfg.getString("events.minions.custom-name-format", "&6&l🎃 Minion Calabaza &c[-{damage} ❤ al Jinete]");
        String mmType = getMythicMobTypeName(minion);
        if (mmType == null || !mmType.equalsIgnoreCase("MurcielagoExplosivo")) {
            minion.customName(LegacyComponentSerializer.legacySection().deserialize(
                    color(nameFormat.replace("{damage}", String.valueOf(dmgToBoss)))
            ));
            minion.setCustomNameVisible(true);
        }
        minion.setGlowing(false);

        Player targetPlayer = findNearestPlayerInArena();
        if (minion instanceof Mob mob && targetPlayer != null) {
            mob.setTarget(targetPlayer);
        }

        activeMinions.add(minion.getUniqueId());

        // Si la skill de MythicMobs (@self radius=15) lo spawneó sobre el abismo o dentro de un muro, recolocarlo en suelo válido
        if (cfg.getBoolean("events.minions.snap-to-walkable-surfaces", true)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!active || !minion.isValid()) return;
                Entity vehicle = minion.getVehicle();
                if (vehicle != null) {
                    vehicle.setPersistent(false);
                    vehicle.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
                }
                Location mLoc = minion.getLocation();
                Block below = mLoc.clone().subtract(0, 1, 0).getBlock();
                Block below2 = mLoc.clone().subtract(0, 2, 0).getBlock();
                boolean overVoidOrWall = !mLoc.getBlock().isPassable()
                        || (below.isPassable() && below2.isPassable())
                        || mLoc.getBlockX() <= minX + 1 || mLoc.getBlockX() >= maxX - 1
                        || mLoc.getBlockZ() <= minZ + 1 || mLoc.getBlockZ() >= maxZ - 1;
                if (overVoidOrWall && !walkableLocations.isEmpty()) {
                    Location safe = getRandomWalkableSurfaceLocation().add(0.5, 1.2, 0.5);
                    if (vehicle != null) {
                        vehicle.teleport(safe);
                        vehicle.addPassenger(minion);
                    } else {
                        minion.teleport(safe);
                    }
                }
            }, 2L);
        }
    }

    public void registerSpawnedBullet(Entity bullet, String mmType) {
        if (bullet == null || !active) return;
        bullet.setPersistent(false);
        bullet.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
        spawnedLerfingBullets.add(bullet.getUniqueId());

        // Si es un proyectil de suelo (lightning_bullet, tornado_bullet, blue_fire_bullet) que cayó en el vacío alrededor del trono, moverlo a suelo válido
        if (mmType != null) {
            String lower = mmType.toLowerCase(Locale.ROOT);
            if (lower.equals("lightning_bullet") || lower.equals("tornado_bullet")
                    || lower.equals("tornado_slow_bullet") || lower.equals("blue_fire_bullet")) {
                Location bLoc = bullet.getLocation();
                Block below = bLoc.clone().subtract(0, 1, 0).getBlock();
                Block below2 = bLoc.clone().subtract(0, 2, 0).getBlock();
                if (below.isPassable() && below2.isPassable() && !walkableLocations.isEmpty()) {
                    Location surf = getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5);
                    bullet.teleport(surf);
                }
            }
        }
    }

    private void purgeTrackedMinionsByType(String mythicTypeSubstr) {
        String match = mythicTypeSubstr.toLowerCase(Locale.ROOT);
        Iterator<UUID> it = activeMinions.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Entity e = Bukkit.getEntity(id);
            if (e == null || !e.isValid()) {
                it.remove();
                continue;
            }
            String mm = getMythicMobTypeName(e);
            if (mm == null || mm.toLowerCase(Locale.ROOT).contains(match)) {
                if (e.getVehicle() != null && !(e.getVehicle() instanceof Player)) {
                    e.getVehicle().remove();
                }
                e.remove();
                it.remove();
            }
        }
    }

    /**
     * EVENTO PUNTOS DÉBILES: Calabazas de Ritual Maldito (Cristal recubierto de Calabaza Iluminada).
     */
    public void triggerWeakPointsEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();
        String skillName = resolveConfiguredSkill("weakpoints", "");
        if (!skillName.isEmpty()) {
            castMythicSkill(skillName);
        }

        int count = cfg.getInt("events.weakpoints.base-count", 2) + currentPhase;
        if (cfg.getBoolean("events.weakpoints.activate-shield", true)) {
            shieldActive = true;
        }

        Location bossCore = getClampedArenaLocation(getBossCurrentLocation()).add(0, 1.3, 0);
        Material coverMat = Material.matchMaterial(cfg.getString("events.weakpoints.block-material", "JACK_O_LANTERN"));
        if (coverMat == null || !coverMat.isBlock()) coverMat = Material.JACK_O_LANTERN;
        final Material finalCoverMat = coverMat;
        String crystalName = color(cfg.getString("events.weakpoints.crystal-name",
                "&6&l🎃 CALABAZA DE RITUAL 🎃 &e[¡Rómpeme!]"));

        List<Location> chosenSpawns = new ArrayList<>();
        if (!customCrystalSpawns.isEmpty()) {
            List<Location> pool = new ArrayList<>(customCrystalSpawns);
            Collections.shuffle(pool, random);
            int limit = Math.min(count, pool.size());
            for (int i = 0; i < limit; i++) {
                chosenSpawns.add(pool.get(i).clone().add(0, 1.0, 0));
            }
        } else {
            for (int i = 0; i < count; i++) {
                chosenSpawns.add(getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5));
            }
        }

        for (Location surfaceLoc : chosenSpawns) {
            EnderCrystal crystal = arenaWorld.spawn(surfaceLoc, EnderCrystal.class, c -> {
                c.setPersistent(false);
                c.setShowingBottom(false);
                c.setBeamTarget(bossCore);
                c.setCustomNameVisible(true);
                c.customName(LegacyComponentSerializer.legacySection().deserialize(crystalName));
                c.setGlowing(false);
                c.getPersistentDataContainer().set(weakPointKey, PersistentDataType.BYTE, (byte) 1);
                c.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            });

            BlockDisplay pumpkinCover = arenaWorld.spawn(surfaceLoc.clone().add(-0.6, 0.2, -0.6), BlockDisplay.class, bd -> {
                bd.setPersistent(false);
                bd.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
                bd.setBlock(Bukkit.createBlockData(finalCoverMat));
                bd.setGlowing(false);
                bd.setBrightness(new Display.Brightness(15, 15));
                bd.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(1.2f, 1.2f, 1.2f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                ));
            });

            activeWeakPoints.add(crystal.getUniqueId());
            weakPointPumpkinDisplays.put(crystal.getUniqueId(), pumpkinCover);
            arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, surfaceLoc, 25, 0.4, 0.4, 0.4, 0.08);
        }

        this.initialWeakPointCount = Math.max(1, activeWeakPoints.size());
        playSoundToArena(Sound.BLOCK_PUMPKIN_CARVE, 1.2f, 0.7f);
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.0f, 0.8f);
        updateBossBar();
        updateObjectiveBossBar();
    }

    /**
     * EVENTO LAVA: El suelo arde en Magma y Calabazas Iluminadas antes de inundarse de Lava, con Altares de Salvación.
     */
    public void triggerRisingLavaEvent() {
        if (!active) return;
        FileConfiguration cfg = plugin.getConfig();

        String skillName = resolveConfiguredSkill("lava", "");
        if (!skillName.isEmpty()) {
            castMythicSkill(skillName);
        }

        if (lavaActive) {
            if (eventSubTask != null) {
                eventSubTask.cancel();
                eventSubTask = null;
            }
            restoreTemporaryArenaBlocks();
            safetyPillarColumns.clear();
            lavaActive = false;
        }

        scanArenaSurfaces();

        if (walkableLocations.isEmpty() && allArenaSurfaces.isEmpty()) {
            broadcastToArena(getPrefix() + "§cNo se detectaron superficies transitables en la arena para el evento de lava. Revisa §e/raidboss pos1 §cy §e/raidboss pos2§c.");
            return;
        }

        lavaActive = true;
        safetyPillarColumns.clear();

        boolean spawnPillars = cfg.getBoolean("events.lava.spawn-safety-pillars",
                cfg.getBoolean("boss.lava-event.spawn-safety-pillars", true));
        int lavaLayers = Math.max(1, cfg.getInt("events.lava.lava-layers",
                cfg.getInt("boss.lava-event.lava-layers", 2)));
        int warningTicks = Math.max(20, cfg.getInt("events.lava.warning-ticks", 60));
        int activeTicks = Math.max(40, cfg.getInt("events.lava.active-ticks", 120));

        Material topCenterMat = Material.matchMaterial(cfg.getString("events.lava.pillar-top-center-material", "JACK_O_LANTERN"));
        if (topCenterMat == null) topCenterMat = Material.JACK_O_LANTERN;
        Material topBorderMat = Material.matchMaterial(cfg.getString("events.lava.pillar-top-border-material", "CRYING_OBSIDIAN"));
        if (topBorderMat == null) topBorderMat = Material.CRYING_OBSIDIAN;
        Material bodyMat = Material.matchMaterial(cfg.getString("events.lava.pillar-body-material", "OBSIDIAN"));
        if (bodyMat == null) bodyMat = Material.OBSIDIAN;

        if (spawnPillars) {
            int pillarCount = Math.min(7, Math.max(3, walkableLocations.size() / 65));
            for (int i = 0; i < pillarCount; i++) {
                Location centerSurf = getRandomWalkableSurfaceLocation();
                int px = centerSurf.getBlockX();
                int pz = centerSurf.getBlockZ();
                int py = centerSurf.getBlockY();

                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        safetyPillarColumns.add(packXZ(px + dx, pz + dz));
                        for (int dy = 1; dy <= lavaLayers + 1; dy++) {
                            Material mat;
                            if (dy == lavaLayers + 1) {
                                mat = (dx == 0 && dz == 0) ? topCenterMat : topBorderMat;
                            } else {
                                mat = bodyMat;
                            }
                            setTemporaryArenaBlock(px + dx, py + dy, pz + dz, Bukkit.createBlockData(mat));
                        }
                    }
                }
            }
        }

        BlockData magmaData = Bukkit.createBlockData(Material.MAGMA_BLOCK);
        BlockData pumpkinData = Bukkit.createBlockData(Material.JACK_O_LANTERN);
        for (Location surf : walkableLocations) {
            int r = random.nextInt(5);
            if (r == 0 || r == 1) {
                int x = surf.getBlockX();
                int y = surf.getBlockY();
                int z = surf.getBlockZ();
                if (!safetyPillarColumns.contains(packXZ(x, z))) {
                    setTemporaryArenaBlock(x, y, z, r == 0 ? pumpkinData : magmaData);
                }
            }
        }

        String secStr = String.format(Locale.US, "%.1f", warningTicks / 20.0);
        sendConfigMessage("messages.event-lava-start", Map.of("{seconds}", secStr));
        showConfigTitle("titles.lava", Map.of("{seconds}", secStr));
        startEventBossBar("lava", "&6🌋 El Suelo Hierve (Lava) &8┃ &f{seconds}s", BarColor.RED, (warningTicks + activeTicks) * 50L);
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.6f);
        playSoundToArena(Sound.BLOCK_LAVA_AMBIENT, 1.0f, 0.7f);

        final int warningSteps = Math.max(2, warningTicks / 10);
        final int totalSteps = warningSteps + Math.max(4, activeTicks / 10);

        eventSubTask = new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!active) {
                    cancel();
                    return;
                }
                step++;

                if (step <= warningSteps) {
                    int sampleCount = Math.min(60, walkableLocations.size());
                    for (int i = 0; i < sampleCount; i++) {
                        Location surf = walkableLocations.get(random.nextInt(walkableLocations.size()));
                        arenaWorld.spawnParticle(Particle.LAVA, surf.getBlockX() + 0.5, surf.getBlockY() + 1.15, surf.getBlockZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.0);
                    }
                    playSoundToArena(Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0f, 0.8f + (step * 0.10f));
                } else if (step == warningSteps + 1) {
                    floodDetectedSurfacesLayer(1);
                    playSoundToArena(Sound.ITEM_BUCKET_EMPTY_LAVA, 1.0f, 0.6f);
                    playSoundToArena(Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.7f);
                } else if (step == warningSteps + 3 && lavaLayers >= 2) {
                    floodDetectedSurfacesLayer(2);
                    playSoundToArena(Sound.ITEM_BUCKET_EMPTY_LAVA, 1.0f, 0.8f);
                } else if (step >= totalSteps) {
                    restoreTemporaryArenaBlocks();
                    safetyPillarColumns.clear();
                    lavaActive = false;
                    clearEventBossBar();
                    sendConfigMessage("messages.event-lava-end", null);
                    playSoundToArena(Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 0.9f);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    private void floodDetectedSurfacesLayer(int layerOffset) {
        BlockData lavaData = Bukkit.createBlockData(Material.LAVA);
        List<Location> targetSurfaces = !allArenaSurfaces.isEmpty() ? allArenaSurfaces : walkableLocations;
        Location bossLoc = getBossCurrentLocation();
        for (Location surf : targetSurfaces) {
            int x = surf.getBlockX();
            int y = surf.getBlockY() + layerOffset;
            int z = surf.getBlockZ();

            if (safetyPillarColumns.contains(packXZ(x, z))) continue;
            if (Math.abs(x - bossLoc.getBlockX()) <= 2 && Math.abs(z - bossLoc.getBlockZ()) <= 2 && Math.abs(y - bossLoc.getBlockY()) <= 3) {
                continue;
            }

            Block target = arenaWorld.getBlockAt(x, y, z);
            if (target.getType().isAir() || target.isPassable()) {
                setTemporaryArenaBlock(x, y, z, lavaData);
            }
        }
    }

    private void applyLavaHazardTick() {
        double baseDmg = plugin.getConfig().getDouble("events.lava.damage-per-tick", 2.5);
        for (Player p : getPlayersInArena()) {
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
            Material feetMat = p.getLocation().getBlock().getType();
            if (feetMat == Material.LAVA) {
                p.damage(baseDmg * getAggressivenessMultiplier());
                p.setFireTicks(40);
            }
        }
    }

    /**
     * EVENTO ONDA EXPANSIVA: Relincho Espectral y Estallido de Calabazas que manda a volar a los jugadores.
     */
    public void triggerShockwaveLaunchEvent() {
        if (!active || bossEntity == null) return;
        FileConfiguration cfg = plugin.getConfig();

        String skillName = resolveConfiguredSkill("shockwave", "");
        if (!skillName.isEmpty()) {
            castMythicSkill(skillName);
        }

        Location origin = getBossCurrentLocation();
        sendConfigMessage("messages.event-shockwave", null);
        playSoundToArena(Sound.ENTITY_SKELETON_HORSE_DEATH, 1.2f, 0.8f);
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.6f);
        arenaWorld.spawnParticle(Particle.SOUL, origin.clone().add(0, 1.5, 0), 40, 0.8, 0.8, 0.8, 0.1);

        long chargeTicks = Math.max(5L, cfg.getLong("events.shockwave.charge-ticks", 30L));
        startEventBossBar("shockwave", "&e🎃 Relincho Espectral &8┃ &f{seconds}s", BarColor.YELLOW, chargeTicks * 50L);
        double horizPower = cfg.getDouble("events.shockwave.horizontal-power", 1.35);
        double vertPower = cfg.getDouble("events.shockwave.vertical-power", 1.05);
        double sneakMult = cfg.getDouble("events.shockwave.sneak-multiplier", 0.55);
        long fallImmunityMs = cfg.getLong("events.shockwave.fall-immunity-ms", 6000L);
        String subMsg = color(cfg.getString("titles.shockwave-subtitle", "&6🎃 ¡Explosión de Calabazas Malditas!"));

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!active || bossEntity == null) return;

                Location blastCenter = getBossCurrentLocation();
                double aggr = getAggressivenessMultiplier();
                arenaWorld.spawnParticle(Particle.EXPLOSION_EMITTER, blastCenter.clone().add(0, 1.0, 0), 2, 1.0, 0.5, 1.0, 0.0);
                arenaWorld.spawnParticle(Particle.BLOCK, blastCenter.clone().add(0, 1.5, 0), 80, 1.5, 1.0, 1.5, 0.2,
                        Bukkit.createBlockData(Material.JACK_O_LANTERN));
                playSoundToArena(Sound.ITEM_MACE_SMASH_AIR, 1.2f, 0.8f);

                for (Player p : getPlayersInArena()) {
                    if (p.getGameMode() == GameMode.SPECTATOR) continue;
                    Vector away = p.getLocation().toVector().subtract(blastCenter.toVector());
                    away.setY(0);
                    if (away.lengthSquared() < 0.01) {
                        away = new Vector(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
                    }
                    away.normalize();

                    double factor = p.isSneaking() ? sneakMult : 1.0;
                    Vector launch = away.multiply(horizPower * aggr * factor).setY(vertPower * Math.min(1.5, aggr) * factor);
                    p.setVelocity(launch);
                    fallImmunityUntil.put(p.getUniqueId(), System.currentTimeMillis() + fallImmunityMs);
                    if (!subMsg.isEmpty()) {
                        p.sendTitlePart(net.kyori.adventure.title.TitlePart.SUBTITLE,
                                LegacyComponentSerializer.legacySection().deserialize(subMsg));
                    }
                }
            }
        }.runTaskLater(plugin, chargeTicks);
    }

    public void handleDirectHitOnBoss(Player attacker, double rawDamage) {
        if (!active || bossEntity == null || introCinematicRunning) return;

        lockEntityMaxHealth(bossEntity);
        if (bossMountOrSeat instanceof LivingEntity lv && lv.isValid()) {
            lockEntityMaxHealth(lv);
        }

        FileConfiguration cfg = plugin.getConfig();
        double multiplier = 1.0;
        if (isVulnerableWindow()) {
            multiplier = cfg.getDouble("boss.damage.vulnerable-direct-multiplier", 2.0);
            arenaWorld.spawnParticle(Particle.CRIT, getBossCurrentLocation().add(0, 1.5, 0), 15, 0.4, 0.5, 0.4, 0.2);
        } else if (shieldActive) {
            multiplier = cfg.getDouble("boss.damage.shielded-direct-multiplier", 0.15);
            attacker.playSound(getBossCurrentLocation(), Sound.ITEM_SHIELD_BLOCK, 0.8f, 0.8f);
        }

        applyDamageToBoss(rawDamage * multiplier, attacker);
    }

    public void handleWeakPointHit(Player attacker, Entity crystal) {
        if (!active) return;

        Location cLoc = crystal.getLocation().clone().add(0, 0.8, 0);
        activeWeakPoints.remove(crystal.getUniqueId());
        Entity cover = weakPointPumpkinDisplays.remove(crystal.getUniqueId());
        if (cover != null && cover.isValid()) cover.remove();
        crystal.remove();

        arenaWorld.spawnParticle(Particle.BLOCK, cLoc, 45, 0.4, 0.4, 0.4, 0.15, Bukkit.createBlockData(Material.JACK_O_LANTERN));
        arenaWorld.playSound(cLoc, Sound.BLOCK_PUMPKIN_CARVE, 1.2f, 0.8f);
        arenaWorld.playSound(cLoc, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 1.3f);

        if (bossEntity != null && bossEntity.isValid()) {
            drawParticleBeam(cLoc, getBossCurrentLocation().add(0, 1.4, 0), Particle.SOUL_FIRE_FLAME, 0.5);
        }

        FileConfiguration cfg = plugin.getConfig();
        double wpDamage = cfg.getDouble("boss.damage.damage-per-weak-point", 90.0);
        sendConfigMessage("messages.weakpoint-destroyed", Map.of(
                "{player}", attacker.getName(),
                "{damage}", String.valueOf((int) wpDamage)
        ));

        if (activeWeakPoints.isEmpty()) {
            shieldActive = false;
            int vulnSec = Math.max(1, cfg.getInt("boss.vulnerable-duration-seconds", 8));
            vulnerableUntilMillis = System.currentTimeMillis() + (vulnSec * 1000L);
            startEventBossBar("vulnerable", "&a⚡ Jinete Vulnerable (Daño x2) &8┃ &f{seconds}s", BarColor.GREEN, vulnSec * 1000L);
            sendConfigMessage("messages.shield-broken", Map.of("{seconds}", String.valueOf(vulnSec)));
            showConfigTitle("titles.shield-broken", Map.of("{seconds}", String.valueOf(vulnSec)));
            playSoundToArena(Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1.0f, 0.8f);
        }

        applyDamageToBoss(wpDamage, attacker);
    }

    public void handleMinionDeath(LivingEntity minion, Player killer) {
        if (!active) return;
        if (!activeMinions.remove(minion.getUniqueId())) return;

        Location mLoc = minion.getLocation().clone().add(0, 1.0, 0);
        if (bossEntity != null && bossEntity.isValid()) {
            drawParticleBeam(mLoc, getBossCurrentLocation().add(0, 1.4, 0), Particle.SOUL_FIRE_FLAME, 0.5);
        }

        double minionDmg = plugin.getConfig().getDouble("boss.damage.damage-per-minion-kill", 45.0);
        String killerName = killer != null ? killer.getName() : "La Arena";
        sendConfigMessage("messages.minion-killed", Map.of(
                "{player}", killerName,
                "{damage}", String.valueOf((int) minionDmg)
        ));
        playSoundToArena(Sound.PARTICLE_SOUL_ESCAPE, 1.0f, 0.7f);

        applyDamageToBoss(minionDmg, killer);
    }

    private void applyDamageToBoss(double amount, Player source) {
        if (!active || amount <= 0) return;

        if (source != null) {
            notifyHalloweenCoreDamage(source, amount);
        }

        this.currentHealth = Math.max(0.0, this.currentHealth - amount);
        double hpRatio = this.currentHealth / this.maxHealth;

        // Si la vida llega a 0 (incluso con calabazas de escudo aún vivas en Fase 3), terminar encuentro y limpiar todo
        if (this.currentHealth <= 0.0) {
            handleBossDefeated(source);
            return;
        }

        // Comprobar disparadores configurados por porcentaje de vida (ej. Invocar90Jinete..Invocar50Jinete)
        checkHealthPercentageTriggers(hpRatio * 100.0);

        double phase2Thresh = plugin.getConfig().getDouble("boss.phase-2-threshold", 0.666);
        double phase3Thresh = plugin.getConfig().getDouble("boss.phase-3-threshold", 0.333);

        if (currentPhase == 1 && hpRatio <= phase2Thresh) {
            transitionToPhase(2);
        } else if (currentPhase == 2 && hpRatio <= phase3Thresh) {
            transitionToPhase(3);
        }

        if (active) {
            updateBossBar();
        }
    }

    /**
     * Dispara automáticamente las skills configuradas en health-triggers (90%, 80%, 70%, 60%, 50%, etc.)
     */
    private void checkHealthPercentageTriggers(double currentPercent) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("health-triggers.enabled", true)) return;
        ConfigurationSection sec = cfg.getConfigurationSection("health-triggers.thresholds");
        if (sec == null) return;

        List<Integer> keys = new ArrayList<>();
        for (String k : sec.getKeys(false)) {
            try {
                keys.add(Integer.parseInt(k));
            } catch (NumberFormatException ignored) {}
        }
        keys.sort(Collections.reverseOrder());

        for (int threshold : keys) {
            if (currentPercent <= threshold && !triggeredHealthThresholds.contains(threshold)) {
                triggeredHealthThresholds.add(threshold);
                String path = "health-triggers.thresholds." + threshold;

                String msg = cfg.getString(path + ".message", "");
                if (msg != null && !msg.isEmpty()) {
                    broadcastToArena(color(msg));
                }

                if (cfg.getBoolean("health-triggers.purge-previous-minions", true)) {
                    purgeTrackedMinionsByType("MinionCalabaza");
                }

                if (cfg.getBoolean(path + ".activate-shield", false)) {
                    shieldActive = true;
                }

                String skill = cfg.getString(path + ".mythic-skill", "").trim();
                if (!skill.isEmpty()) {
                    castMythicSkill(skill);
                }

                String ev = cfg.getString(path + ".event", "").trim();
                if (!ev.isEmpty()) {
                    triggerNamedEvent(ev);
                }
                break; // Ejecutar un umbral por golpe para no solapar 2 oleadas el mismo tick
            }
        }
    }

    public void forcePhase(int targetPhase) {
        if (!active) return;
        targetPhase = Math.max(1, Math.min(3, targetPhase));
        double p2 = plugin.getConfig().getDouble("boss.phase-2-threshold", 0.666);
        double p3 = plugin.getConfig().getDouble("boss.phase-3-threshold", 0.333);

        if (targetPhase == 1) {
            this.currentHealth = this.maxHealth;
            this.triggeredHealthThresholds.clear();
        } else if (targetPhase == 2) {
            this.currentHealth = this.maxHealth * Math.max(0.35, p2 - 0.01);
            this.triggeredHealthThresholds.addAll(Arrays.asList(90, 80, 70));
        } else {
            this.currentHealth = this.maxHealth * Math.max(0.10, p3 - 0.01);
            this.triggeredHealthThresholds.addAll(Arrays.asList(90, 80, 70, 60, 50));
        }
        transitionToPhase(targetPhase);
        if (active) {
            updateBossBar();
        }
    }

    private void transitionToPhase(int newPhase) {
        this.currentPhase = newPhase;
        this.vulnerableUntilMillis = 0L;
        this.sequenceIndex = 0;

        // Limpiar automáticamente todos los residuos de la ronda/fase anterior
        cleanupRoundResiduals();

        Location loc = getClampedArenaLocation(getBossCurrentLocation());
        arenaWorld.strikeLightningEffect(loc);
        arenaWorld.spawnParticle(Particle.EXPLOSION_EMITTER, loc.clone().add(0, 1.5, 0), 3, 0.5, 0.5, 0.5, 0.0);
        spawnOrMorphBossForPhase(newPhase);

        if (newPhase == 2 || newPhase == 3) {
            startPhaseTransitionCinematic(newPhase);
        }
    }

    private void playPhaseRoar(int phase) {
        List<Player> targets = getPlayersInEventZone();
        for (Player p : targets) {
            Location l = p.getLocation();
            p.playSound(l, Sound.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 3.2f, 0.55f);
            p.playSound(l, Sound.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 3.2f, 0.50f);
            p.playSound(l, Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, phase == 3 ? 3.2f : 2.2f, 0.52f);
            p.playSound(l, Sound.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, phase == 3 ? 1.8f : 1.4f, 0.60f);
            if (phase == 3) {
                p.playSound(l, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 2.4f, 0.52f);
                p.playSound(l, Sound.ENTITY_SKELETON_HORSE_DEATH, SoundCategory.HOSTILE, 2.6f, 0.55f);
            }
        }
    }

    private void startPhaseTransitionCinematic(int newPhase) {
        if (phaseCinematicTask != null) {
            phaseCinematicTask.cancel();
            phaseCinematicTask = null;
        }
        this.introCinematicRunning = true;
        this.bossBarOverrideProgress = 0.0;
        updateBossBar();

        FileConfiguration cfg = plugin.getConfig();
        Location focusLoc = getClampedArenaLocation(getBossCurrentLocation());
        Vector forward = focusLoc.getDirection().setY(0);
        if (forward.lengthSquared() < 0.01) forward = new Vector(0, 0, 1);
        forward.normalize();
        Location camLoc = focusLoc.clone().add(forward.multiply(5.0)).add(0, 2.0, 0);
        Vector lookDir = focusLoc.clone().add(0, 1.5, 0).toVector().subtract(camLoc.toVector());
        if (lookDir.lengthSquared() > 0.01) camLoc.setDirection(lookDir);

        restoreCinematicPlayers();
        cinematicCameraStand = arenaWorld.spawn(camLoc, ArmorStand.class, as -> {
            as.setInvisible(true);
            as.setGravity(false);
            as.setMarker(true);
            as.setSilent(true);
            as.setPersistent(false);
            as.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
        });

        for (Player p : getPlayersInEventZone()) {
            cinematicSnapshots.put(p.getUniqueId(), new CinematicSnapshot(p.getGameMode(), p.getLocation().clone()));
            p.setGameMode(GameMode.SPECTATOR);
            p.teleport(camLoc);
            p.setSpectatorTarget(cinematicCameraStand);
        }

        playPhaseRoar(newPhase);
        String msg = newPhase == 2
                ? cfg.getString("cinematics.phase-2-dialog", "¡Me habeis hecho enfadar... ahora conocereis mi COLERA!")
                : cfg.getString("cinematics.phase-3-dialog", "¡BASTA DE JUEGOS! ¡DESATARE EL CATACLISMO!");
        playActionBarDialog(msg, 2400L, Sound.ENTITY_RAVAGER_ROAR, 0.52f);

        phaseCinematicTask = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!active) {
                    bossBarOverrideProgress = -1.0;
                    restoreCinematicPlayers();
                    cancel();
                    return;
                }

                if (cinematicCameraStand != null && cinematicCameraStand.isValid()) {
                    for (UUID uid : cinematicSnapshots.keySet()) {
                        Player p = Bukkit.getPlayer(uid);
                        if (p != null && p.isOnline() && p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != cinematicCameraStand) {
                            p.setSpectatorTarget(cinematicCameraStand);
                        }
                    }
                }

                // Rellenar progresivamente la nueva BossBar (0.0 -> 1.0) durante 54 ticks
                bossBarOverrideProgress = Math.min(1.0, tick / 54.0);
                updateBossBar();

                Location bLoc = getBossCurrentLocation().add(0, 1.2, 0);
                arenaWorld.spawnParticle(newPhase == 3 ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, bLoc, 16, 0.6, 0.8, 0.6, 0.06);
                if (tick == 18 && newPhase == 3) {
                    playPhaseRoar(3);
                }

                if (tick >= 56) {
                    bossBarOverrideProgress = -1.0;
                    introCinematicRunning = false;
                    restoreCinematicPlayers();
                    updateBossBar();
                    lastMusicLoopStartMillis = 0L;
                    updateArenaMusic();
                    if (newPhase == 2) {
                        showConfigTitle("titles.phase-2", null);
                        triggerWeakPointsEvent();
                        triggerRisingLavaEvent();
                    } else {
                        showConfigTitle("titles.phase-3", null);
                        triggerLerfingSwordRainEvent();
                        triggerHunterSwarmEvent();
                    }
                    cancel();
                    return;
                }
                tick += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    public void handleBossDefeated(Player finalBlow) {
        if (!active) return;

        Location deathLoc = getClampedArenaLocation(getBossCurrentLocation());
        arenaWorld.strikeLightningEffect(deathLoc);
        arenaWorld.spawnParticle(Particle.TOTEM_OF_UNDYING, deathLoc.clone().add(0, 1.5, 0), 120, 1.2, 1.5, 1.2, 0.3);
        arenaWorld.spawnParticle(Particle.BLOCK, deathLoc.clone().add(0, 1.5, 0), 100, 1.5, 1.5, 1.5, 0.2,
                Bukkit.createBlockData(Material.JACK_O_LANTERN));
        playSoundToArena(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        playSoundToArena(Sound.ENTITY_WITHER_DEATH, 0.9f, 0.9f);

        String hero = finalBlow != null ? finalBlow.getName() : "Los Héroes de la Arena";
        Map<String, String> placeholders = Map.of("{killer}", hero);
        sendConfigBanner("messages.victory-banner", placeholders);
        showConfigTitle("titles.victory", placeholders);

        notifyHalloweenCoreVictory(finalBlow);

        stopEncounter(null);
        if (plugin.getConfig().getBoolean("cinematics.death.enabled", true)) {
            playDeathCinematic(deathLoc);
        }
    }

    private void notifyHalloweenCoreDamage(Player attacker, double damage) {
        try {
            org.bukkit.plugin.Plugin hc = Bukkit.getPluginManager().getPlugin("ThunderHalloweenCore");
            if (hc == null || !hc.isEnabled()) return;
            Object gm = hc.getClass().getMethod("getGameplayManager").invoke(hc);
            if (gm != null) {
                gm.getClass().getMethod("recordBossDamage", Player.class, double.class).invoke(gm, attacker, damage);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo registrar daño en ThunderHalloweenCore: " + t.getMessage());
        }
    }

    private void notifyHalloweenCoreVictory(Player finalBlow) {
        try {
            org.bukkit.plugin.Plugin hc = Bukkit.getPluginManager().getPlugin("ThunderHalloweenCore");
            if (hc == null || !hc.isEnabled()) return;
            Object gm = hc.getClass().getMethod("getGameplayManager").invoke(hc);
            if (gm != null) {
                gm.getClass().getMethod("handleBossVictory", Player.class).invoke(gm, finalBlow);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo notificar victoria a ThunderHalloweenCore: " + t.getMessage());
        }
    }

    private void cleanupRoundResiduals() {
        if (eventSubTask != null) {
            eventSubTask.cancel();
            eventSubTask = null;
        }
        ticksSinceLastEvent = 0;
        bossBarOverrideProgress = -1.0;
        shieldActive = false;

        clearOrbitalDisplays();

        for (UUID id : new ArrayList<>(activeMinions)) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                if (e.getVehicle() != null && !(e.getVehicle() instanceof Player)) e.getVehicle().remove();
                e.remove();
            }
        }
        activeMinions.clear();

        for (UUID id : new ArrayList<>(activeWeakPoints)) {
            Entity wp = Bukkit.getEntity(id);
            if (wp != null && wp.isValid()) wp.remove();
            Entity disp = weakPointPumpkinDisplays.remove(id);
            if (disp != null && disp.isValid()) disp.remove();
        }
        activeWeakPoints.clear();
        for (Entity cover : weakPointPumpkinDisplays.values()) {
            if (cover != null && cover.isValid()) cover.remove();
        }
        weakPointPumpkinDisplays.clear();

        for (UUID id : new ArrayList<>(spawnedLerfingBullets)) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) e.remove();
        }
        spawnedLerfingBullets.clear();

        if (lavaActive || !modifiedArenaBlocks.isEmpty()) {
            restoreTemporaryArenaBlocks();
            safetyPillarColumns.clear();
            lavaActive = false;
        }

        if (arenaWorld != null) {
            for (Entity e : arenaWorld.getEntities()) {
                if (e instanceof Player) continue;
                var pdc = e.getPersistentDataContainer();
                if (pdc.has(minionKey, PersistentDataType.BYTE) || pdc.has(weakPointKey, PersistentDataType.BYTE)) {
                    Location el = e.getLocation();
                    if (el.getX() >= minX - 12 && el.getX() <= maxX + 12 && el.getZ() >= minZ - 12 && el.getZ() <= maxZ + 12) {
                        if (e.getVehicle() != null && !(e.getVehicle() instanceof Player)) e.getVehicle().remove();
                        e.remove();
                    }
                }
            }
        }
    }

    private void cleanupBossEntitiesOnly() {
        if (bossEntity != null) {
            Entity v = bossEntity.getVehicle();
            if (v != null && v.isValid() && !(v instanceof Player)) v.remove();
            if (bossEntity.isValid()) bossEntity.remove();
            bossEntity = null;
        }
        if (bossMountOrSeat != null) {
            if (bossMountOrSeat.isValid() && !(bossMountOrSeat instanceof Player)) bossMountOrSeat.remove();
            bossMountOrSeat = null;
        }
    }

    public void stopEncounter(String reason) {
        this.active = false;
        this.introCinematicRunning = false;
        this.shieldActive = false;
        this.vulnerableUntilMillis = 0L;

        if (introCinematicTask != null) {
            introCinematicTask.cancel();
            introCinematicTask = null;
        }
        if (phaseCinematicTask != null) {
            phaseCinematicTask.cancel();
            phaseCinematicTask = null;
        }
        bossBarOverrideProgress = -1.0;
        if (actionBarDialogTask != null) {
            actionBarDialogTask.cancel();
            actionBarDialogTask = null;
        }
        actionBarDialogUntilMillis = 0L;
        restoreCinematicPlayers();
        if (mainTickTask != null) {
            mainTickTask.cancel();
            mainTickTask = null;
        }
        if (eventSubTask != null) {
            eventSubTask.cancel();
            eventSubTask = null;
        }

        cleanupBossEntitiesOnly();
        removeOverheadHologram();
        clearOrbitalDisplays();

        for (UUID id : activeMinions) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                if (e.getVehicle() != null && !(e.getVehicle() instanceof Player)) e.getVehicle().remove();
                e.remove();
            }
        }
        activeMinions.clear();

        for (UUID id : activeWeakPoints) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) e.remove();
        }
        activeWeakPoints.clear();

        for (Entity cover : weakPointPumpkinDisplays.values()) {
            if (cover != null && cover.isValid()) cover.remove();
        }
        weakPointPumpkinDisplays.clear();

        for (UUID id : spawnedLerfingBullets) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) e.remove();
        }
        spawnedLerfingBullets.clear();

        restoreTemporaryArenaBlocks();
        safetyPillarColumns.clear();
        lavaActive = false;
        stopAllArenaMusic();
        clearEventBossBar();
        clearObjectiveBossBar();
        clearOrangeGlowTeam();
        removeBossBar();
        fallImmunityUntil.clear();
        triggeredHealthThresholds.clear();

        // Barrido completo de la arena para garantizar que no quede ningún holograma, cristal ni calabaza huérfana
        clearIdlePumpkinPile();
        purgeAllArenaOrphans();
        ensureIdlePumpkinPile();

        if (reason != null) {
            sendConfigMessage("messages.stop", Map.of("{reason}", reason));
        }
    }

    private void setTemporaryArenaBlock(int x, int y, int z, BlockData newData) {
        if (arenaWorld == null) return;
        BlockCoord coord = new BlockCoord(x, y, z);
        Block b = arenaWorld.getBlockAt(x, y, z);
        modifiedArenaBlocks.putIfAbsent(coord, b.getBlockData().clone());
        b.setBlockData(newData, false);
    }

    private void restoreTemporaryArenaBlocks() {
        if (arenaWorld == null || modifiedArenaBlocks.isEmpty()) return;
        for (Map.Entry<BlockCoord, BlockData> entry : modifiedArenaBlocks.entrySet()) {
            BlockCoord c = entry.getKey();
            arenaWorld.getBlockAt(c.x(), c.y(), c.z()).setBlockData(entry.getValue(), false);
        }
        modifiedArenaBlocks.clear();
    }

    private void drawParticleBeam(Location from, Location to, Particle particle, double step) {
        if (from.getWorld() == null || !Objects.equals(from.getWorld(), to.getWorld())) return;
        Vector diff = to.toVector().subtract(from.toVector());
        double length = diff.length();
        if (length < 0.2) return;
        Vector dir = diff.normalize().multiply(step);
        Location cur = from.clone();
        for (double d = 0; d < length; d += step) {
            from.getWorld().spawnParticle(particle, cur, 1, 0, 0, 0, 0);
            cur.add(dir);
        }
    }

    public Location getRandomWalkableSurfaceLocation() {
        if (!walkableLocations.isEmpty()) {
            for (int attempt = 0; attempt < 15; attempt++) {
                Location candidate = walkableLocations.get(random.nextInt(walkableLocations.size())).clone();
                if (bossSpawn == null || candidate.distanceSquared(bossSpawn) > 9.0) {
                    return candidate;
                }
            }
            return walkableLocations.get(random.nextInt(walkableLocations.size())).clone();
        }
        return bossSpawn != null ? bossSpawn.clone() : new Location(arenaWorld, (minX + maxX) / 2.0, medianFloorY, (minZ + maxZ) / 2.0);
    }

    public boolean isInsideArena(Location l) {
        if (l == null || arenaWorld == null || !Objects.equals(l.getWorld(), arenaWorld)) return false;
        int[] b = getEffectiveBounds();
        return l.getBlockX() >= b[0] - 15 && l.getBlockX() <= b[1] + 15
                && l.getBlockZ() >= b[4] - 15 && l.getBlockZ() <= b[5] + 15
                && l.getBlockY() >= b[2] - 10 && l.getBlockY() <= b[3] + 25;
    }

    public boolean isInsideEventZone(Location l) {
        if (eventZoneWorld != null && eventZonePos1 != null && eventZonePos2 != null) {
            if (l == null || !Objects.equals(l.getWorld(), eventZoneWorld)) return false;
            int minZX = Math.min(eventZonePos1.getBlockX(), eventZonePos2.getBlockX());
            int maxZX = Math.max(eventZonePos1.getBlockX(), eventZonePos2.getBlockX());
            int minZY = Math.min(eventZonePos1.getBlockY(), eventZonePos2.getBlockY());
            int maxZY = Math.max(eventZonePos1.getBlockY(), eventZonePos2.getBlockY());
            int minZZ = Math.min(eventZonePos1.getBlockZ(), eventZonePos2.getBlockZ());
            int maxZZ = Math.max(eventZonePos1.getBlockZ(), eventZonePos2.getBlockZ());
            return l.getBlockX() >= minZX && l.getBlockX() <= maxZX
                    && l.getBlockY() >= minZY && l.getBlockY() <= maxZY
                    && l.getBlockZ() >= minZZ && l.getBlockZ() <= maxZZ;
        }
        return isInsideArena(l);
    }

    private List<Player> getPlayersInEventZone() {
        World w = eventZoneWorld != null ? eventZoneWorld : arenaWorld;
        if (w == null) return Collections.emptyList();
        List<Player> list = new ArrayList<>();
        for (Player p : w.getPlayers()) {
            if (isInsideEventZone(p.getLocation())) {
                list.add(p);
            }
        }
        return list;
    }

    private List<Player> getPlayersInArena() {
        if (arenaWorld == null) return Collections.emptyList();
        List<Player> list = new ArrayList<>();
        for (Player p : arenaWorld.getPlayers()) {
            if (isInsideArena(p.getLocation())) {
                list.add(p);
            }
        }
        return list;
    }

    private Player findNearestPlayerInArena() {
        Player best = null;
        double bestDist = Double.MAX_VALUE;
        Location ref = getBossCurrentLocation();
        for (Player p : getPlayersInArena()) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            double d = p.getLocation().distanceSquared(ref);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    private void updateArenaMusic() {
        if (!active || arenaWorld == null) return;
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("music.enabled", true)) {
            if (!playersHearingMusic.isEmpty()) {
                stopAllArenaMusic();
            }
            return;
        }

        String defaultSound = switch (currentPhase) {
            case 2 -> "minecraft:music_disc.ward";
            case 3 -> "minecraft:music_disc.precipice";
            default -> "minecraft:music_disc.pigstep";
        };
        long defaultLoop = switch (currentPhase) {
            case 2 -> 251L;
            case 3 -> 299L;
            default -> 148L;
        };
        String soundName = cfg.getString("music.phase-" + currentPhase + ".sound",
                cfg.getString("music.sound", defaultSound));
        if (soundName == null || soundName.isEmpty()) return;
        float volume = (float) cfg.getDouble("music.volume", 10.0);
        float pitch = (float) cfg.getDouble("music.pitch", 1.0);
        long loopSeconds = Math.max(10L, cfg.getLong("music.phase-" + currentPhase + ".loop-seconds",
                cfg.getLong("music.loop-seconds", defaultLoop)));
        double extraRadius = Math.max(0.0, cfg.getDouble("music.extra-radius", 64.0));
        double extraRadiusSq = extraRadius * extraRadius;
        Location bossRef = getBossCurrentLocation();

        long now = System.currentTimeMillis();
        boolean phaseChanged = (lastMusicPhase != currentPhase);
        boolean loopExpired = phaseChanged || (lastMusicLoopStartMillis == 0L) || (now - lastMusicLoopStartMillis >= loopSeconds * 1000L);
        lastMusicPhase = currentPhase;

        Set<UUID> currentInside = new HashSet<>();
        for (Player p : getPlayersInEventZone()) {
            currentInside.add(p.getUniqueId());
            if (loopExpired || !playersHearingMusic.contains(p.getUniqueId())) {
                p.stopSound(SoundCategory.MUSIC);
                p.stopSound(SoundCategory.RECORDS);
                p.playSound(p.getLocation(), soundName, SoundCategory.RECORDS, volume, pitch);
            }
        }

        for (UUID uuid : playersHearingMusic) {
            if (!currentInside.contains(uuid)) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && p.isOnline()) {
                    p.stopSound(SoundCategory.RECORDS);
                }
            }
        }

        playersHearingMusic.clear();
        playersHearingMusic.addAll(currentInside);
        if (loopExpired) {
            lastMusicLoopStartMillis = now;
        }
    }

    private void stopAllArenaMusic() {
        for (UUID uuid : playersHearingMusic) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                p.stopSound(SoundCategory.RECORDS);
            }
        }
        if (arenaWorld != null) {
            for (Player p : getPlayersInArena()) {
                p.stopSound(SoundCategory.RECORDS);
            }
        }
        playersHearingMusic.clear();
        lastMusicLoopStartMillis = 0L;
    }

    private void applyOrangeGlow(Entity entity) {
        if (entity == null || !entity.isValid()) return;
        entity.setGlowing(true);
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = sb.getTeam("raidboss_orange_glow");
        if (team == null) {
            team = sb.registerNewTeam("raidboss_orange_glow");
        }
        team.color(NamedTextColor.GOLD);
        String entry = entity.getUniqueId().toString();
        if (!team.hasEntry(entry)) {
            team.addEntry(entry);
        }
    }

    private void clearOrangeGlowTeam() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = sb.getTeam("raidboss_orange_glow");
        if (team != null) {
            for (String entry : new HashSet<>(team.getEntries())) {
                team.removeEntry(entry);
            }
        }
    }

    private void startEventBossBar(String eventKey, String defaultTitle, BarColor defaultColor, long durationMillis) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("event-bossbar.enabled", true)) return;
        if (durationMillis <= 0L) return;

        String titleFormat = cfg.getString("event-bossbar." + eventKey + "-title", defaultTitle);
        if (titleFormat == null || titleFormat.isEmpty()) return;

        BarColor color = defaultColor;
        String colorCfg = cfg.getString("event-bossbar." + eventKey + "-color", "");
        if (colorCfg != null && !colorCfg.isEmpty()) {
            try {
                color = BarColor.valueOf(colorCfg.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {}
        }

        BarStyle style = BarStyle.SOLID;
        try {
            style = BarStyle.valueOf(cfg.getString("event-bossbar.style", "SOLID").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {}

        if (eventBossBar == null) {
            eventBossBar = Bukkit.createBossBar("Evento", color, style);
        } else {
            eventBossBar.setColor(color);
            eventBossBar.setStyle(style);
        }

        this.activeEventBarFormat = titleFormat;
        this.activeEventBarStartMillis = System.currentTimeMillis();
        this.activeEventBarEndMillis = this.activeEventBarStartMillis + durationMillis;
        eventBossBar.setProgress(1.0);
        eventBossBar.setVisible(true);
        updateEventBossBar();
    }

    private void updateEventBossBar() {
        if (eventBossBar == null || activeEventBarEndMillis <= 0L) return;
        long now = System.currentTimeMillis();
        if (!active || now >= activeEventBarEndMillis) {
            clearEventBossBar();
            return;
        }
        long total = Math.max(1L, activeEventBarEndMillis - activeEventBarStartMillis);
        long remaining = Math.max(0L, activeEventBarEndMillis - now);
        double progress = Math.max(0.0, Math.min(1.0, (double) remaining / (double) total));
        String secStr = String.format(Locale.US, "%.1f", remaining / 1000.0);

        eventBossBar.setProgress(progress);
        eventBossBar.setTitle(color(activeEventBarFormat.replace("{seconds}", secStr)));

        Set<Player> inArena = new HashSet<>(getPlayersInArena());
        for (Player p : new ArrayList<>(eventBossBar.getPlayers())) {
            if (!inArena.contains(p)) {
                eventBossBar.removePlayer(p);
            }
        }
        for (Player p : inArena) {
            if (!eventBossBar.getPlayers().contains(p)) {
                eventBossBar.addPlayer(p);
            }
        }
    }

    private void clearEventBossBar() {
        if (eventBossBar != null) {
            eventBossBar.removeAll();
            eventBossBar.setVisible(false);
            eventBossBar = null;
        }
        activeEventBarFormat = "";
        activeEventBarStartMillis = 0L;
        activeEventBarEndMillis = 0L;
    }

    private BarStyle chooseSegmentedStyle(int count) {
        if (count <= 6) return BarStyle.SEGMENTED_6;
        if (count <= 10) return BarStyle.SEGMENTED_10;
        if (count <= 12) return BarStyle.SEGMENTED_12;
        return BarStyle.SEGMENTED_20;
    }

    private void updateObjectiveBossBar() {
        if (!active || arenaWorld == null) {
            clearObjectiveBossBar();
            return;
        }
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("objective-bossbar.enabled", true)) {
            clearObjectiveBossBar();
            return;
        }

        double maxBonus = Math.max(0.01, cfg.getDouble("boss.aggressiveness-max-bonus", 1.5));
        double aggr = getAggressivenessMultiplier();
        int furyPct = (int) Math.round(Math.max(0.0, Math.min(100.0, ((aggr - 1.0) / maxBonus) * 100.0)));
        String aggrStr = String.format(Locale.US, "%.1f", aggr);

        String titleRaw;
        BarColor barColor;
        BarStyle barStyle;
        double progress;

        if (currentPhase != 3 && !activeWeakPoints.isEmpty()) {
            int rem = activeWeakPoints.size();
            if (rem > initialWeakPointCount) initialWeakPointCount = rem;
            int total = Math.max(1, initialWeakPointCount);
            progress = Math.max(0.0, Math.min(1.0, (double) rem / (double) total));
            barColor = BarColor.PURPLE;
            barStyle = chooseSegmentedStyle(total);
            titleRaw = cfg.getString("objective-bossbar.weakpoints",
                    "&d🛡 Rompe los Cristales Calabaza ({weakpoints}/{total})")
                    .replace("{weakpoints}", String.valueOf(rem))
                    .replace("{total}", String.valueOf(total));
        } else if (isVulnerableWindow()) {
            long totalMs = Math.max(1000L, cfg.getInt("boss.vulnerable-duration-seconds", 8) * 1000L);
            long remMs = Math.max(0L, vulnerableUntilMillis - System.currentTimeMillis());
            progress = Math.max(0.0, Math.min(1.0, (double) remMs / (double) totalMs));
            barColor = BarColor.GREEN;
            barStyle = BarStyle.SOLID;
            titleRaw = cfg.getString("objective-bossbar.vulnerable",
                    "&a⚡ ¡ESCUDO ROTO! Ataca al Jinete ahora (Daño x2)");
        } else if (lavaActive) {
            progress = 1.0;
            barColor = BarColor.RED;
            barStyle = BarStyle.SOLID;
            titleRaw = cfg.getString("objective-bossbar.lava",
                    "&6🌋 ¡EL SUELO HIERVE! Sube a los pilares de obsidiana");
        } else {
            progress = Math.max(0.0, Math.min(1.0, furyPct / 100.0));
            barColor = (currentPhase == 3) ? BarColor.PURPLE : BarColor.YELLOW;
            barStyle = BarStyle.SOLID;
            String defaultTask = switch (currentPhase) {
                case 1 -> "&e⚔ Fase 1: Ataca al Jinete en su trono &8┃ &6🔥 Furia: &e{fury_pct}%";
                case 2 -> "&6🔥 Fase 2: ¡La ira despierta! Ataca al Jinete &8┃ &6🔥 Furia: &e{fury_pct}%";
                default -> "&4🐎 Fase 3: ¡Cacería! Persigue y acaba con el Jinete &8┃ &6🔥 Furia: &e{fury_pct}%";
            };
            titleRaw = cfg.getString("objective-bossbar.phase-" + currentPhase, defaultTask)
                    .replace("{fury_pct}", String.valueOf(furyPct))
                    .replace("{aggr}", aggrStr);
        }

        if (objectiveBossBar == null) {
            objectiveBossBar = Bukkit.createBossBar("Objetivo", barColor, barStyle);
        } else {
            objectiveBossBar.setColor(barColor);
            objectiveBossBar.setStyle(barStyle);
        }
        objectiveBossBar.setProgress(progress);
        objectiveBossBar.setTitle(color(titleRaw));
        objectiveBossBar.setVisible(true);

        Set<Player> inZone = new HashSet<>(getPlayersInEventZone());
        for (Player p : new ArrayList<>(objectiveBossBar.getPlayers())) {
            if (!inZone.contains(p)) {
                objectiveBossBar.removePlayer(p);
            }
        }
        for (Player p : inZone) {
            if (!objectiveBossBar.getPlayers().contains(p)) {
                objectiveBossBar.addPlayer(p);
            }
        }
    }

    private void clearObjectiveBossBar() {
        if (objectiveBossBar != null) {
            objectiveBossBar.removeAll();
            objectiveBossBar.setVisible(false);
            objectiveBossBar = null;
        }
        initialWeakPointCount = 0;
        initialMinionCount = 0;
    }

    public void playBossLaugh(Player testTarget) {
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (testTarget == null && !active) {
                    cancel();
                    return;
                }

                // RISA 1 (ticks 0, 3, 6): rápida y marcada
                if (tick == 0) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 2.8f, 0.56f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.4f, 0.56f);
                } else if (tick == 3) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 2.8f, 0.54f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.4f, 0.54f);
                } else if (tick == 6) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 2.8f, 0.52f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.4f, 0.52f);
                }
                // RISA 2 (ticks 11, 14, 17): ligeramente más grave
                else if (tick == 11) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 2.9f, 0.54f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.5f, 0.54f);
                } else if (tick == 14) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 2.9f, 0.52f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.5f, 0.52f);
                } else if (tick == 17) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 3.0f, 0.50f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.6f, 0.50f);
                }
                // RISA 3 (ticks 22, 25, 28, 32): remate grave y contundente
                else if (tick == 22) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 3.0f, 0.53f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.6f, 0.53f);
                } else if (tick == 25) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 3.0f, 0.51f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.7f, 0.51f);
                } else if (tick == 28) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_CELEBRATE, 3.2f, 0.50f);
                    emitLaughLayer(testTarget, Sound.ENTITY_EVOKER_CELEBRATE, 2.8f, 0.50f);
                } else if (tick == 32) {
                    emitLaughLayer(testTarget, Sound.ENTITY_RAVAGER_ROAR, 2.6f, 0.50f);
                    emitLaughLayer(testTarget, Sound.ENTITY_WARDEN_ROAR, 1.8f, 0.50f);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void emitLaughLayer(Player testTarget, Sound sound, float volume, float pitch) {
        if (testTarget != null) {
            if (testTarget.isOnline()) {
                testTarget.playSound(testTarget.getLocation(), sound, SoundCategory.HOSTILE, volume, pitch);
            }
            return;
        }
        if (arenaWorld == null) return;
        double extraRadius = Math.max(32.0, plugin.getConfig().getDouble("music.extra-radius", 64.0));
        double extraSq = extraRadius * extraRadius;
        Location bossRef = getBossCurrentLocation();
        for (Player p : getPlayersInEventZone()) {
            p.playSound(p.getLocation(), sound, SoundCategory.HOSTILE, volume, pitch);
        }
    }

    private Component resolveBossHeadPrefix() {
        String texVal = plugin.getConfig().getString("boss.appearance.skull-texture", DEFAULT_JINETE_SKULL_B64);
        if (texVal == null || texVal.isBlank()) texVal = DEFAULT_JINETE_SKULL_B64;
        try {
            Class<?> objContentsCls = Class.forName("net.kyori.adventure.text.object.ObjectContents");
            Class<?> headCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents");
            Class<?> propCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$ProfileProperty");
            Object prop = headCls.getMethod("property", String.class, String.class).invoke(null, "textures", texVal);
            Object builder = objContentsCls.getMethod("playerHead").invoke(null);
            Class<?> builderCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$Builder");
            builderCls.getMethod("profileProperty", propCls).invoke(builder, prop);
            builderCls.getMethod("hat", boolean.class).invoke(builder, true);
            Object builtHead = builderCls.getMethod("build").invoke(builder);
            Component headComp = (Component) Component.class.getMethod("object", objContentsCls).invoke(null, builtHead);
            return headComp.append(Component.text(" "));
        } catch (Throwable t) {
            return Component.empty();
        }
    }

    private static List<String> splitDialogParts(String text, int maxLen) {
        List<String> parts = new ArrayList<>();
        if (text == null || text.isBlank()) {
            parts.add("");
            return parts;
        }
        String remaining = text.trim();
        while (remaining.length() > maxLen) {
            int splitAt = remaining.lastIndexOf(' ', maxLen);
            if (splitAt <= 12) splitAt = maxLen;
            parts.add(remaining.substring(0, splitAt).trim());
            remaining = remaining.substring(splitAt).trim();
        }
        if (!remaining.isEmpty()) parts.add(remaining);
        return parts;
    }

    private static int countVisibleChars(String legacy) {
        int count = 0;
        for (int i = 0; i < legacy.length(); i++) {
            if (legacy.charAt(i) == '§' && i + 1 < legacy.length()) {
                i++;
                continue;
            }
            count++;
        }
        return count;
    }

    private static String typewriterSlice(String legacy, int visibleChars) {
        if (visibleChars <= 0) return "";
        StringBuilder out = new StringBuilder(legacy.length());
        int seen = 0;
        for (int i = 0; i < legacy.length(); i++) {
            char c = legacy.charAt(i);
            if (c == '§' && i + 1 < legacy.length()) {
                out.append(c).append(legacy.charAt(i + 1));
                i++;
                continue;
            }
            if (seen >= visibleChars) break;
            out.append(c);
            seen++;
        }
        return out.toString();
    }

    private void playActionBarDialog(String text, long holdMillis, Sound voiceSound, float pitch) {
        playActionBarDialogParts(splitDialogParts(text, 56), holdMillis, voiceSound, pitch);
    }

    private void playActionBarDialogParts(List<String> rawParts, long holdMillis, Sound voiceSound, float pitch) {
        if (actionBarDialogTask != null) {
            actionBarDialogTask.cancel();
            actionBarDialogTask = null;
        }
        List<String> parts = new ArrayList<>();
        if (rawParts != null) {
            for (String line : rawParts) {
                if (line != null && !line.isBlank()) {
                    parts.addAll(splitDialogParts(line, 56));
                }
            }
        }
        if (parts.isEmpty()) return;

        String speakerRaw = plugin.getConfig().getString("cinematics.speaker-prefix", "&#FEEB00&lJack Calabaza &8» &f");
        // Forzar estándar #FEEB00 sin font custom
        if (speakerRaw.contains("&c&lᴊᴀᴄᴋ") || speakerRaw.contains("ᴊᴀᴄᴋ") || speakerRaw.contains("🎃")) {
            speakerRaw = "&#FEEB00&lJack Calabaza &8» &f";
        }
        final String speakerColored = color(speakerRaw);
        final Component headPrefix = resolveBossHeadPrefix();
        final int holdTicks = (int) Math.max(20L, Math.min(80L, holdMillis / 50L));

        int totalTypingTicks = 0;
        for (String p : parts) {
            totalTypingTicks += Math.max(1, countVisibleChars(color(p))) + holdTicks;
        }
        this.actionBarDialogUntilMillis = System.currentTimeMillis() + (totalTypingTicks * 50L);

        actionBarDialogTask = new BukkitRunnable() {
            int partIndex = 0;
            int tickInPart = 0;

            @Override
            public void run() {
                if (partIndex >= parts.size()) {
                    actionBarDialogUntilMillis = 0L;
                    cancel();
                    actionBarDialogTask = null;
                    return;
                }

                String partColored = color(parts.get(partIndex));
                int partVisible = countVisibleChars(partColored);
                int totalPartTicks = partVisible + holdTicks;

                if (tickInPart == 0 && voiceSound != null) {
                    for (Player p : getPlayersInEventZone()) {
                        p.playSound(p.getLocation(), voiceSound, SoundCategory.HOSTILE, 0.95f, pitch);
                    }
                }

                int revealed = Math.min(partVisible, tickInPart + 1);
                boolean stillTyping = revealed < partVisible;
                String sliced = typewriterSlice(partColored, revealed);
                String cursor = stillTyping ? color("&7▌") : "";
                Component lineComp = headPrefix.append(
                        LegacyComponentSerializer.legacySection().deserialize(speakerColored + sliced + cursor)
                );

                for (Player p : getPlayersInEventZone()) {
                    p.sendActionBar(lineComp);
                    if (stillTyping && (tickInPart % 2 == 0)) {
                        float jitter = (random.nextFloat() - 0.5f) * 0.14f;
                        p.playSound(p.getLocation(), Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, SoundCategory.PLAYERS, 0.45f, 1.75f + jitter);
                        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.25f, 1.90f + jitter);
                    }
                }

                tickInPart++;
                if (tickInPart >= totalPartTicks) {
                    partIndex++;
                    tickInPart = 0;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public void triggerBossTauntDialog() {
        if (!active) return;
        List<String> taunts = plugin.getConfig().getStringList("cinematics.phase-1-taunts");
        if (taunts.isEmpty()) {
            taunts = Arrays.asList(
                    "¿Creeis que podeis bajarme de mi trono, pequenos mortales?",
                    "¡Ja, ja, ja! Mis calabazas se alimentaran de vuestros huesos...",
                    "Soy Jack Calabaza, el Rey de la Cosecha... ¡Y os voy a aplastar!",
                    "Corred si quereis, cabezas de carne... ¡De aqui no sale nadie entero!",
                    "¿Eso es todo lo que teneis? ¡Mi corcel tiene mas fuerza en una pezuna!"
            );
        }
        String chosen = taunts.get(random.nextInt(taunts.size()));
        playActionBarDialog(chosen, 2600L, Sound.ENTITY_RAVAGER_AMBIENT, 0.55f);
    }

    private void restoreCinematicPlayers() {
        for (Map.Entry<UUID, CinematicSnapshot> entry : cinematicSnapshots.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) {
                if (p.getGameMode() == GameMode.SPECTATOR) {
                    p.setSpectatorTarget(null);
                }
                p.teleport(entry.getValue().prevLoc());
                p.setGameMode(entry.getValue().prevMode());
            }
        }
        cinematicSnapshots.clear();
        if (cinematicCameraStand != null) {
            if (cinematicCameraStand.isValid()) {
                cinematicCameraStand.remove();
            }
            cinematicCameraStand = null;
        }
    }

    private void clearIdlePumpkinPile() {
        for (BlockDisplay bd : idlePumpkinPile) {
            if (bd != null && bd.isValid()) {
                bd.remove();
            }
        }
        idlePumpkinPile.clear();
        heroPumpkinDisplay = null;
    }

    private void ensureIdlePumpkinPile() {
        if (!plugin.isEnabled() || bossSpawn == null || bossSpawn.getWorld() == null) return;
        if (active && !introCinematicRunning) return;
        if (!idlePumpkinPile.isEmpty() && heroPumpkinDisplay != null && heroPumpkinDisplay.isValid()) return;

        clearIdlePumpkinPile();
        World w = bossSpawn.getWorld();

        // Pila de calabazas en el punto de spawn (1 bloque más arriba): 4 de base/apiladas + 1 principal centrada encima
        record PumpkinSpec(Material mat, float ox, float oy, float oz, float scale, float yawDeg) {}
        List<PumpkinSpec> specs = Arrays.asList(
                new PumpkinSpec(Material.CARVED_PUMPKIN, -0.45f, 1.0f, -0.35f, 0.78f, 18.0f),
                new PumpkinSpec(Material.CARVED_PUMPKIN,  0.48f, 1.0f, -0.30f, 0.74f, -28.0f),
                new PumpkinSpec(Material.JACK_O_LANTERN, -0.32f, 1.0f,  0.46f, 0.80f, 42.0f),
                new PumpkinSpec(Material.CARVED_PUMPKIN,  0.42f, 1.0f,  0.42f, 0.72f, -15.0f),
                new PumpkinSpec(Material.JACK_O_LANTERN,  0.0f,  1.58f, 0.0f,  0.88f, 0.0f)
        );

        for (int i = 0; i < specs.size(); i++) {
            PumpkinSpec sp = specs.get(i);
            Location loc = bossSpawn.clone();
            loc.setYaw(0.0f);
            loc.setPitch(0.0f);
            BlockDisplay bd = w.spawn(loc, BlockDisplay.class, d -> {
                d.setBlock(Bukkit.createBlockData(sp.mat()));
                d.setPersistent(false);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setBrightness(new Display.Brightness(15, 15));
                float half = sp.scale() * 0.5f;
                float rad = (float) Math.toRadians(sp.yawDeg());
                d.setTransformation(new Transformation(
                        new Vector3f(sp.ox() - half, sp.oy(), sp.oz() - half),
                        new AxisAngle4f(rad, 0.0f, 1.0f, 0.0f),
                        new Vector3f(sp.scale(), sp.scale(), sp.scale()),
                        new AxisAngle4f(0.0f, 0.0f, 1.0f, 0.0f)
                ));
                d.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            });
            idlePumpkinPile.add(bd);
            if (i == specs.size() - 1) {
                heroPumpkinDisplay = bd;
            }
        }
    }

    private void startSpawnCinematic() {
        this.introCinematicRunning = true;
        cleanupBossEntitiesOnly();
        clearOrbitalDisplays();
        ensureIdlePumpkinPile();

        FileConfiguration cfg = plugin.getConfig();

        if (introCinematicTask != null) {
            introCinematicTask.cancel();
        }
        restoreCinematicPlayers();

        // Cámara GM3 enfocando al punto de spawn (pila de calabazas)
        double camDist = cfg.getDouble("cinematics.spawn.camera-distance", 6.0);
        double camHeight = cfg.getDouble("cinematics.spawn.camera-height-offset", 2.2);
        Vector forward = bossSpawn.getDirection().setY(0);
        if (forward.lengthSquared() < 0.01) {
            forward = new Vector(0, 0, 1);
        }
        forward.normalize();
        Location camLoc = bossSpawn.clone().add(forward.multiply(camDist)).add(0, camHeight, 0);
        Location lookAt = bossSpawn.clone().add(0, 2.0, 0);
        Vector lookDir = lookAt.toVector().subtract(camLoc.toVector());
        if (lookDir.lengthSquared() > 0.01) {
            camLoc.setDirection(lookDir);
        }

        cinematicCameraStand = arenaWorld.spawn(camLoc, ArmorStand.class, as -> {
            as.setInvisible(true);
            as.setGravity(false);
            as.setMarker(true);
            as.setSilent(true);
            as.setPersistent(false);
            as.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
        });

        for (Player p : getPlayersInEventZone()) {
            cinematicSnapshots.put(p.getUniqueId(), new CinematicSnapshot(p.getGameMode(), p.getLocation().clone()));
            p.setGameMode(GameMode.SPECTATOR);
            p.teleport(camLoc);
            p.setSpectatorTarget(cinematicCameraStand);
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 45, 0, false, false, false));
        }

        introCinematicTask = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!active) {
                    restoreCinematicPlayers();
                    cancel();
                    return;
                }

                // Mantener la cámara GM3 bloqueada enfocando al centro durante la cinemática
                if (cinematicCameraStand != null && cinematicCameraStand.isValid()) {
                    for (UUID uid : cinematicSnapshots.keySet()) {
                        Player p = Bukkit.getPlayer(uid);
                        if (p != null && p.isOnline() && p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != cinematicCameraStand) {
                            p.setSpectatorTarget(cinematicCameraStand);
                        }
                    }
                }

                // 1) Cae un rayo sobre la pila de calabazas
                if (tick == 6) {
                    Location strikeLoc = bossSpawn.clone().add(0, 1.0, 0);
                    arenaWorld.strikeLightningEffect(strikeLoc);
                    arenaWorld.playSound(strikeLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.2f, 0.75f);
                    arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, strikeLoc.clone().add(0, 0.8, 0), 35, 0.8, 0.6, 0.8, 0.06);
                    arenaWorld.spawnParticle(Particle.FLAME, strikeLoc.clone().add(0, 0.6, 0), 25, 0.6, 0.5, 0.6, 0.05);
                }

                // 2) La calabaza central empieza a agitarse y a hacerse grande (ticks 12..74)
                if (tick >= 12 && tick <= 74 && heroPumpkinDisplay != null && heroPumpkinDisplay.isValid()) {
                    double progress = (tick - 12) / 62.0;
                    float scale = (float) (0.88 + 1.82 * progress); // 0.88 -> 2.70
                    float shakeAmp = (float) (0.06 + 0.16 * progress);
                    float shakeX = (float) (Math.sin(tick * 1.45) * shakeAmp);
                    float shakeZ = (float) (Math.cos(tick * 1.75) * shakeAmp);
                    float rotZ = (float) (Math.sin(tick * 1.6) * (0.12 + 0.25 * progress));
                    float rotY = (float) (Math.sin(tick * 0.8) * 0.35);
                    float half = scale * 0.5f;
                    float yPos = (float) (1.58 - 0.18 * progress);

                    heroPumpkinDisplay.setInterpolationDelay(0);
                    heroPumpkinDisplay.setInterpolationDuration(2);
                    heroPumpkinDisplay.setTransformation(new Transformation(
                            new Vector3f(shakeX - half, yPos, shakeZ - half),
                            new AxisAngle4f(rotY, 0.0f, 1.0f, 0.0f),
                            new Vector3f(scale, scale, scale),
                            new AxisAngle4f(rotZ, 0.0f, 0.0f, 1.0f)
                    ));

                    arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, bossSpawn.clone().add(0, 1.9 + progress, 0),
                            8 + (int) (10 * progress), 0.7, 0.6, 0.7, 0.03);
                    arenaWorld.spawnParticle(Particle.LARGE_SMOKE, bossSpawn.clone().add(0, 1.7 + progress, 0),
                            4, 0.5, 0.4, 0.5, 0.02);

                    if (tick % 8 == 0) {
                        arenaWorld.playSound(bossSpawn, Sound.BLOCK_PUMPKIN_CARVE, 1.5f, (float) (0.65 + 0.6 * progress));
                        arenaWorld.playSound(bossSpawn, Sound.ENTITY_WARDEN_HEARTBEAT, 1.4f, (float) (0.75 + 0.5 * progress));
                    }
                }

                // 3) Al ser suficientemente grande explota y sale Jack Calabaza sentado en el trono
                if (tick == 76) {
                    clearIdlePumpkinPile();
                    Location boomLoc = bossSpawn.clone().add(0, 1.9, 0);
                    arenaWorld.spawnParticle(Particle.EXPLOSION_EMITTER, boomLoc, 3, 0.4, 0.4, 0.4, 0.0);
                    arenaWorld.spawnParticle(Particle.FLAME, boomLoc, 70, 1.2, 1.0, 1.2, 0.14);
                    arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, boomLoc, 50, 1.1, 0.9, 1.1, 0.10);
                    arenaWorld.spawnParticle(Particle.LAVA, boomLoc, 30, 0.9, 0.7, 0.9, 0.05);
                    arenaWorld.playSound(boomLoc, Sound.ENTITY_GENERIC_EXPLODE, 2.2f, 0.72f);
                    playBossLaugh(null);

                    spawnOrMorphBossForPhase(1);
                }

                // 4) Fin de la cinemática: ya está sentado y empieza el combate con diálogo oficial de entrada
                if (tick >= 96) {
                    introCinematicRunning = false;
                    restoreCinematicPlayers();
                    setupBossBar();
                    startMainLoop();
                    updateArenaMusic();
                    showConfigTitle("titles.start", null);
                    playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.5f);
                    List<String> introLines = Arrays.asList(
                            cfg.getString("cinematics.spawn.dialog-1", "¿Osais enfrentaros a vuestro nuevo rey?"),
                            cfg.getString("cinematics.spawn.dialog-2", "No sabeis lo que haceis..."),
                            cfg.getString("cinematics.spawn.dialog-3", "Si he podido con Dragonmil65, podre con cualquier aventurero..."),
                            cfg.getString("cinematics.spawn.dialog-4", "¡Ahora vereis...!")
                    );
                    playActionBarDialogParts(introLines, 1600L, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.65f);
                    cancel();
                    return;
                }

                tick += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void playDeathCinematic(Location deathLoc) {
        if (arenaWorld == null || deathLoc == null) return;
        FileConfiguration cfg = plugin.getConfig();
        String line = cfg.getString("cinematics.death.dialog",
                "Esta vez habeis tenido suerte... Pero ire a recuperar fuerzas y volvere, cabezas de carne.");

        if (deathCinematicTask != null) {
            deathCinematicTask.cancel();
        }

        ArmorStand ghost = arenaWorld.spawn(deathLoc.clone(), ArmorStand.class, as -> {
            as.setInvisible(true);
            as.setGravity(false);
            as.setMarker(true);
            as.setPersistent(false);
            as.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            equipSeatedJineteCalabaza(as, 3);
        });
        applyOrangeGlow(ghost);

        deathCinematicTask = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!ghost.isValid()) {
                    cancel();
                    return;
                }
                if (tick == 4) {
                    playActionBarDialog(line, 3500L, Sound.ENTITY_WITHER_AMBIENT, 0.55f);
                }
                if (tick < 70) {
                    Location next = ghost.getLocation().add(0, 0.045, 0);
                    next.setYaw(next.getYaw() + 12f);
                    ghost.teleport(next);
                    arenaWorld.spawnParticle(Particle.SOUL, next.clone().add(0, 1.2, 0), 6, 0.4, 0.4, 0.4, 0.02);
                    arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, next.clone().add(0, 1.0, 0), 4, 0.3, 0.3, 0.3, 0.02);
                } else {
                    Location endLoc = ghost.getLocation().add(0, 1.2, 0);
                    arenaWorld.spawnParticle(Particle.SOUL, endLoc, 50, 0.8, 0.8, 0.8, 0.1);
                    arenaWorld.spawnParticle(Particle.POOF, endLoc, 35, 0.6, 0.6, 0.6, 0.08);
                    arenaWorld.playSound(endLoc, Sound.ENTITY_WITHER_DEATH, 1.2f, 0.7f);
                    ghost.remove();
                    clearOrangeGlowTeam();
                    cancel();
                    return;
                }
                tick += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void sendConfigMessage(String path, Map<String, String> placeholders) {
        // Desactivado: los anuncios y diálogos del boss ya no se envían al chat.
    }

    private void sendConfigBanner(String path, Map<String, String> placeholders) {
        // Desactivado: los banners del boss ya no se envían al chat.
    }

    private void showConfigTitle(String basePath, Map<String, String> placeholders) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean(basePath + ".enabled", true)) return;
        String tStr = color(applyPlaceholders(cfg.getString(basePath + ".title", ""), placeholders));
        String sStr = color(applyPlaceholders(cfg.getString(basePath + ".subtitle", ""), placeholders));
        int fadeIn = cfg.getInt(basePath + ".fade-in", 5);
        int stay = cfg.getInt(basePath + ".stay", 45);
        int fadeOut = cfg.getInt(basePath + ".fade-out", 10);

        showTitleToArena(
                LegacyComponentSerializer.legacySection().deserialize(tStr),
                LegacyComponentSerializer.legacySection().deserialize(sStr),
                fadeIn, stay, fadeOut
        );
    }

    private String applyPlaceholders(String input, Map<String, String> extra) {
        if (input == null) return "";
        String res = input
                .replace("{display_name}", plugin.getConfig().getString("boss.display-name", ""))
                .replace("{hp}", String.valueOf((int) Math.ceil(currentHealth)))
                .replace("{max_hp}", String.valueOf((int) maxHealth))
                .replace("{phase}", String.valueOf(currentPhase));
        if (extra != null) {
            for (Map.Entry<String, String> e : extra.entrySet()) {
                res = res.replace(e.getKey(), e.getValue());
            }
        }
        return res;
    }

    private void broadcastToArena(String msg) {
        if (arenaWorld == null) return;
        for (Player p : arenaWorld.getPlayers()) {
            p.sendMessage(msg);
        }
    }

    private void showTitleToArena(Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        if (arenaWorld == null) return;
        Title t = Title.title(title, subtitle, Title.Times.times(
                Duration.ofMillis(fadeIn * 50L),
                Duration.ofMillis(stay * 50L),
                Duration.ofMillis(fadeOut * 50L)
        ));
        for (Player p : arenaWorld.getPlayers()) {
            p.showTitle(t);
        }
    }

    private void playSoundToArena(Sound sound, float vol, float pitch) {
        if (arenaWorld == null) return;
        for (Player p : arenaWorld.getPlayers()) {
            p.playSound(p.getLocation(), sound, vol, pitch);
        }
    }

    public boolean isBossEntity(Entity e) {
        if (e == null) return false;
        if (e.equals(bossEntity) || e.equals(bossMountOrSeat)) return true;
        if (e.getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE)) return true;
        if (!e.getPassengers().isEmpty()) {
            for (Entity pass : e.getPassengers()) {
                if (pass.equals(bossEntity) || pass.getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE)) {
                    return true;
                }
            }
        }
        if (e.getVehicle() != null && (e.getVehicle().equals(bossMountOrSeat)
                || e.getVehicle().getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE))) {
            return true;
        }
        return false;
    }

    public boolean isMinionEntity(Entity e) {
        return e != null && (activeMinions.contains(e.getUniqueId())
                || e.getPersistentDataContainer().has(minionKey, PersistentDataType.BYTE));
    }

    public boolean isWeakPointEntity(Entity e) {
        return e != null && (activeWeakPoints.contains(e.getUniqueId())
                || e.getPersistentDataContainer().has(weakPointKey, PersistentDataType.BYTE));
    }

    public boolean hasFallImmunity(UUID playerUuid) {
        return System.currentTimeMillis() < fallImmunityUntil.getOrDefault(playerUuid, 0L);
    }

    public boolean isActive() {
        return active;
    }

    public String getStatusMessage() {
        String p1Str = pos1 != null ? (pos1.getBlockX() + "," + pos1.getBlockY() + "," + pos1.getBlockZ()) : "No definida";
        String p2Str = pos2 != null ? (pos2.getBlockX() + "," + pos2.getBlockY() + "," + pos2.getBlockZ()) : "No definida";
        String spStr = bossSpawn != null ? String.format(Locale.US, "%.1f, %.1f, %.1f", bossSpawn.getX(), bossSpawn.getY(), bossSpawn.getZ()) : "No definido";
        return "§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n"
                + "§6§l🎃 ESTADO DE THUNDER RAID BOSS\n"
                + " §7Encuentro Activo: " + (active ? "§aSí (Fase " + currentPhase + "/3)" : "§cNo") + "\n"
                + " §7Salud: §c" + (int) Math.ceil(currentHealth) + " / " + (int) maxHealth + " ❤\n"
                + " §7Escudo Activo: " + (shieldActive ? "§dSí (Calabazas: " + activeWeakPoints.size() + ", Esbirros: " + activeMinions.size() + ")" : "§7No") + "\n"
                + " §7Esquina 1: §e" + p1Str + " §8| §7Esquina 2: §e" + p2Str + "\n"
                + " §7Trono del Jefe: §a" + spStr + "\n"
                + " §7Superficies Transitables: §b" + walkableLocations.size() + "\n"
                + "§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━";
    }
}
