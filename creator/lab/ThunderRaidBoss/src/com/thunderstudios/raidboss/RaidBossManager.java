package com.thunderstudios.raidboss;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

public class RaidBossManager {

    private static final String JINETE_SKULL_B64 =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMzk1YWZkMDE5OGJjM2ExODNlYzlkYjZmOGRjODY1Y2RkNDExMDQ5MmM3NGY4OWU1OWQ1MGIxMTA4YzhmYTBlYSJ9fX0=";

    private final ThunderRaidBossPlugin plugin;
    private final Random random = new Random();
    private final NamespacedKey bossKey;
    private final NamespacedKey minionKey;
    private final NamespacedKey weakPointKey;
    private final NamespacedKey wandKey;

    private Location pos1;
    private Location pos2;
    private Location bossSpawn;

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
    private final Set<UUID> activeMinions = new HashSet<>();
    private final Set<UUID> activeWeakPoints = new HashSet<>();
    private final Map<UUID, Entity> weakPointPumpkinDisplays = new HashMap<>();
    private final Set<UUID> spawnedLerfingBullets = new HashSet<>();
    private final Map<UUID, Long> fallImmunityUntil = new HashMap<>();

    private final Map<BlockCoord, BlockData> modifiedArenaBlocks = new LinkedHashMap<>();
    private final Set<Long> safetyPillarColumns = new HashSet<>();
    private boolean lavaActive = false;

    private double maxHealth = 1500.0;
    private double currentHealth = 1500.0;
    private int currentPhase = 1; // 1 (Sentado tranquilo), 2 (Sentado furioso), 3 (JineteCalabaza cazando)
    private boolean shieldActive = false;
    private long vulnerableUntilMillis = 0L;

    private BossBar bukkitBossBar;

    private BukkitTask mainTickTask;
    private BukkitTask eventSubTask;
    private int ticksSinceLastEvent = 0;

    public record BlockCoord(int x, int y, int z) {}

    public RaidBossManager(ThunderRaidBossPlugin plugin) {
        this.plugin = plugin;
        this.bossKey = new NamespacedKey(plugin, "raid_boss_entity");
        this.minionKey = new NamespacedKey(plugin, "raid_boss_minion");
        this.weakPointKey = new NamespacedKey(plugin, "raid_boss_weakpoint");
        this.wandKey = new NamespacedKey(plugin, "raid_boss_wand");
        loadFromConfig();
    }

    private static long packXZ(int x, int z) {
        return (((long) x) << 32) | (z & 0xffffffffL);
    }

    private void loadFromConfig() {
        FileConfiguration cfg = plugin.getConfig();
        this.maxHealth = cfg.getDouble("boss.max-health", 1500.0);

        if (cfg.contains("arena.world")) {
            World w = Bukkit.getWorld(cfg.getString("arena.world", ""));
            if (w != null) {
                if (cfg.contains("arena.pos1")) {
                    pos1 = new Location(w, cfg.getInt("arena.pos1.x"), cfg.getInt("arena.pos1.y"), cfg.getInt("arena.pos1.z"));
                }
                if (cfg.contains("arena.pos2")) {
                    pos2 = new Location(w, cfg.getInt("arena.pos2.x"), cfg.getInt("arena.pos2.y"), cfg.getInt("arena.pos2.z"));
                }
                if (cfg.contains("arena.spawn")) {
                    bossSpawn = new Location(w,
                            cfg.getDouble("arena.spawn.x"),
                            cfg.getDouble("arena.spawn.y"),
                            cfg.getDouble("arena.spawn.z"),
                            (float) cfg.getDouble("arena.spawn.yaw"),
                            (float) cfg.getDouble("arena.spawn.pitch"));
                }
            }
        }
    }

    private void saveToConfig() {
        FileConfiguration cfg = plugin.getConfig();
        World w = pos1 != null ? pos1.getWorld() : (bossSpawn != null ? bossSpawn.getWorld() : null);
        if (w == null) return;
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
        player.sendMessage("§8[§6🎃§8] §aEsquina 1 de la arena fijada en §e("
                + pos1.getBlockX() + ", " + pos1.getBlockY() + ", " + pos1.getBlockZ() + ")");
    }

    public void setPos2(Player player, Location customLoc) {
        this.pos2 = customLoc != null ? customLoc.getBlock().getLocation() : resolveFloorLocation(player);
        saveToConfig();
        player.sendMessage("§8[§6🎃§8] §aEsquina 2 de la arena fijada en §e("
                + pos2.getBlockX() + ", " + pos2.getBlockY() + ", " + pos2.getBlockZ() + ")");
    }

    public void setBossSpawn(Player player) {
        this.bossSpawn = player.getLocation().clone();
        saveToConfig();
        player.sendMessage("§8[§6🎃§8] §aTrono del Jinete Calabaza fijado en §e("
                + String.format(Locale.US, "%.1f, %.1f, %.1f", bossSpawn.getX(), bossSpawn.getY(), bossSpawn.getZ()) + ")§a.");

        if (active && bossEntity != null && bossEntity.isValid()) {
            this.arenaWorld = bossSpawn.getWorld();
            spawnOrMorphBossForPhase(currentPhase);
            scanArenaSurfaces();
            player.sendMessage("§8[§6🎃§8] §eEl Jinete Calabaza activo ha sido trasladado a tu posición actual.");
        }
    }

    public void giveSelectionWand(Player player) {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("🎃 Cetro del Jinete Calabaza 🎃", NamedTextColor.GOLD, TextDecoration.BOLD));
            meta.lore(Arrays.asList(
                    Component.text("Clic Izquierdo en bloque: ", NamedTextColor.GRAY).append(Component.text("Fijar Posición 1", NamedTextColor.YELLOW)),
                    Component.text("Clic Derecho en bloque: ", NamedTextColor.GRAY).append(Component.text("Fijar Posición 2", NamedTextColor.YELLOW)),
                    Component.text("Shift + Clic al aire (o /setboss): ", NamedTextColor.GRAY).append(Component.text("Situar Trono del Jinete", NamedTextColor.GREEN))
            ));
            meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
            wand.setItemMeta(meta);
        }
        player.getInventory().addItem(wand);
        player.sendMessage("§8[§6🎃§8] §aHas recibido el §eCetro del Jinete Calabaza§a. También puedes usar §e/setboss§a.");
    }

    public boolean isSelectionWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public void scanArenaSurfaces() {
        allArenaSurfaces.clear();
        walkableLocations.clear();
        if (arenaWorld == null) return;

        int bossY = (bossSpawn != null) ? bossSpawn.getBlockY() : ((minY + maxY) / 2);
        int highestCombatY = bossY;
        int lowestCombatY = bossY;

        for (Player p : arenaWorld.getPlayers()) {
            Location pl = p.getLocation();
            if (pl.getBlockX() >= minX && pl.getBlockX() <= maxX && pl.getBlockZ() >= minZ && pl.getBlockZ() <= maxZ) {
                highestCombatY = Math.max(highestCombatY, pl.getBlockY());
                lowestCombatY = Math.min(lowestCombatY, pl.getBlockY());
            }
        }

        int scanTop = Math.min(maxY - 1, highestCombatY + 5);
        int scanBottom = Math.max(minY, Math.min(lowestCombatY - 15, bossY - 20));

        for (int x = minX + 1; x <= maxX - 1; x++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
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

                        if (Math.abs(y - bossY) <= 6 || (y >= lowestCombatY - 3 && y <= highestCombatY + 3)) {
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

    public boolean startEncounter(Player starter) {
        if (active) {
            starter.sendMessage("§8[§6🎃§8] §cYa hay un encuentro del Jinete Calabaza en curso. Usa §e/raidboss stop §cpara detenerlo.");
            return false;
        }
        if (pos1 == null || pos2 == null || !Objects.equals(pos1.getWorld(), pos2.getWorld())) {
            starter.sendMessage("§8[§6🎃§8] §cPrimero selecciona la región del mapa con §e//pos 1 §cy §e//pos2 §c(o §e/raidboss wand§c).");
            return false;
        }

        this.arenaWorld = pos1.getWorld();
        this.minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        this.maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        this.minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        this.maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        this.minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        this.maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        if (bossSpawn == null || !Objects.equals(bossSpawn.getWorld(), arenaWorld) || bossSpawn.getBlockY() <= minY + 1) {
            this.bossSpawn = starter.getLocation().clone();
            saveToConfig();
        }

        scanArenaSurfaces();

        this.maxHealth = plugin.getConfig().getDouble("boss.max-health", 1500.0);
        this.currentHealth = this.maxHealth;
        this.currentPhase = 1;
        this.shieldActive = false;
        this.vulnerableUntilMillis = 0L;
        this.ticksSinceLastEvent = 0;
        this.active = true;

        spawnOrMorphBossForPhase(1);
        setupBossBar();
        startMainLoop();

        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        broadcastToArena("§6§l🎃 ¡EL JINETE CALABAZA OBSERVA DESDE SU TRONO! 🎃");
        broadcastToArena("§7Fase Inicial: §eFase 1/3 (En reposo) §8| §7Vida Total: §c" + (int) maxHealth + " ❤");
        broadcastToArena("§7En las Fases 1 y 2 te pondrá a prueba desde su trono con §6hechizos de Lerfing §7y §ccalabazas malditas§7.");
        broadcastToArena("§7¡En la §4Fase 3 §7montará su §fCorcel Esquelético §7y saldrá a cazarte personalmente!");
        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        showTitleToArena(
                Component.text("🎃 EL JINETE CALABAZA 🎃", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("Fase I · El Señor de la Cosecha Observa en Calma", NamedTextColor.YELLOW),
                5, 45, 10
        );
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.5f);
        playSoundToArena(Sound.ENTITY_WARDEN_HEARTBEAT, 1.0f, 0.8f);

        return true;
    }

    /**
     * En Fase 1 y 2: El Jinete Calabaza está SENTADO y tranquilo en su punto (montado en un asiento invisible).
     * En Fase 3: Se levanta y spawnea al verdadero JineteCalabaza de MythicMobs sobre su Corcel Esquelético para cazar jugadores.
     */
    private void spawnOrMorphBossForPhase(int phase) {
        cleanupBossEntitiesOnly();
        clearOrbitalDisplays();

        if (phase == 1 || phase == 2) {
            // Crear el asiento invisible en bossSpawn para que el Jinete tenga postura física de estar SENTADO
            Location seatLoc = bossSpawn.clone().subtract(0, 0.45, 0);
            ArmorStand seat = arenaWorld.spawn(seatLoc, ArmorStand.class, as -> {
                as.setVisible(false);
                as.setGravity(false);
                as.setSmall(true);
                as.setMarker(true);
                as.setSilent(true);
                as.setInvulnerable(true);
                as.setPersistent(false);
                as.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
            });
            this.bossMountOrSeat = seat;

            // Crear al Jinete Calabaza con su aspecto exacto de JineteCalabaza.yml
            Zombie seatedJinete = arenaWorld.spawn(bossSpawn, Zombie.class, z -> {
                z.setAdult();
                z.setAI(false);
                z.setGravity(false);
                z.setSilent(true);
                z.setRemoveWhenFarAway(false);
                z.setPersistent(false);
                z.setGlowing(phase == 2);
                z.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 0, false, false, false));
                z.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
            });

            equipSeatedJineteCalabaza(seatedJinete, phase);

            AttributeInstance maxHpAttr = seatedJinete.getAttribute(Attribute.GENERIC_MAX_HEALTH);
            if (maxHpAttr != null) maxHpAttr.setBaseValue(500.0);
            seatedJinete.setHealth(seatedJinete.getMaxHealth());

            AttributeInstance kbAttr = seatedJinete.getAttribute(Attribute.GENERIC_KNOCKBACK_RESISTANCE);
            if (kbAttr != null) kbAttr.setBaseValue(1.0);

            seat.addPassenger(seatedJinete);
            this.bossEntity = seatedJinete;
        } else {
            // FASE 3: Sale él mismo a cazar jugadores -> Invocar JineteCalabaza de MythicMobs
            String phase3Mythic = plugin.getConfig().getString("boss.mythic-mobs.phase-3", "JineteCalabaza").trim();
            Entity spawned = spawnMythicEntity(phase3Mythic, bossSpawn);

            LivingEntity huntingBoss;
            if (spawned instanceof LivingEntity le) {
                huntingBoss = le;
            } else {
                // Fallback por si MythicMobs no devolviera entidad: Zombie Jinete sobre SkeletonHorse
                SkeletonHorse horse = arenaWorld.spawn(bossSpawn, SkeletonHorse.class, h -> {
                    h.setTamed(true);
                    h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
                    AttributeInstance sc = h.getAttribute(Attribute.GENERIC_SCALE);
                    if (sc != null) sc.setBaseValue(1.5);
                    AttributeInstance spd = h.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
                    if (spd != null) spd.setBaseValue(0.36);
                    h.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
                });
                this.bossMountOrSeat = horse;

                Zombie rider = arenaWorld.spawn(bossSpawn, Zombie.class, z -> {
                    z.setAdult();
                    z.setSilent(true);
                    z.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 0, false, false, false));
                });
                equipSeatedJineteCalabaza(rider, 3);
                horse.addPassenger(rider);
                huntingBoss = rider;
            }

            this.bossEntity = huntingBoss;
            this.bossEntity.setRemoveWhenFarAway(false);
            this.bossEntity.setGlowing(true);
            this.bossEntity.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);

            AttributeInstance maxHpAttr = this.bossEntity.getAttribute(Attribute.GENERIC_MAX_HEALTH);
            if (maxHpAttr != null) maxHpAttr.setBaseValue(500.0);
            this.bossEntity.setHealth(this.bossEntity.getMaxHealth());

            // Etiquetar también al Corcel Esquelético (vehículo) unos ticks después del ~onSpawn mount de MythicMobs
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!active || bossEntity == null || !bossEntity.isValid()) return;
                    Entity vehicle = bossEntity.getVehicle();
                    if (vehicle != null) {
                        bossMountOrSeat = vehicle;
                        vehicle.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
                        if (vehicle instanceof LivingEntity lv) {
                            AttributeInstance vHp = lv.getAttribute(Attribute.GENERIC_MAX_HEALTH);
                            if (vHp != null) vHp.setBaseValue(500.0);
                            lv.setHealth(lv.getMaxHealth());
                        }
                    }
                }
            }.runTaskLater(plugin, 5L);
        }

        spawnOrbitalDisplaysForPhase(phase);
        spawnOrUpdateOverheadHologram();
    }

    private void equipSeatedJineteCalabaza(LivingEntity entity, int phase) {
        AttributeInstance scaleAttr = entity.getAttribute(Attribute.GENERIC_SCALE);
        if (scaleAttr != null) {
            scaleAttr.setBaseValue(phase == 1 ? 1.25 : (phase == 2 ? 1.40 : 1.15));
        }

        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return;

        // Cabeza personalizada #40578 del Jinete Calabaza
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skullMeta = (SkullMeta) head.getItemMeta();
        if (skullMeta != null) {
            PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), "JineteCalabaza");
            profile.setProperty(new ProfileProperty("textures", JINETE_SKULL_B64));
            skullMeta.setPlayerProfile(profile);
            head.setItemMeta(skullMeta);
        }

        eq.setHelmet(head);
        eq.setChestplate(createDyedLeatherArmor(Material.LEATHER_CHESTPLATE, Color.fromRGB(28, 25, 23)));
        eq.setLeggings(createDyedLeatherArmor(Material.LEATHER_LEGGINGS, Color.fromRGB(32, 28, 25)));
        eq.setBoots(createDyedLeatherArmor(Material.LEATHER_BOOTS, Color.fromRGB(20, 18, 16)));

        ItemStack axe = new ItemStack(Material.NETHERITE_AXE);
        ItemMeta axeMeta = axe.getItemMeta();
        if (axeMeta != null) {
            axeMeta.addEnchant(Enchantment.SHARPNESS, 4, true);
            axeMeta.setUnbreakable(true);
            axe.setItemMeta(axeMeta);
        }
        eq.setItemInMainHand(axe);
        if (phase == 2) {
            eq.setItemInOffHand(new ItemStack(Material.SOUL_LANTERN));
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
     * Invoca cualquier Mob o Bullet de MythicMobs (Lerfing_Skills_ES, Bullets.yml, JineteCalabaza, MinionCalabaza, etc.).
     */
    public Entity spawnMythicEntity(String mythicName, Location loc) {
        if (mythicName == null || mythicName.isEmpty() || loc == null || loc.getWorld() == null) return null;
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return null;
        try {
            Class<?> mbClass = Class.forName("io.lumine.mythic.bukkit.MythicBukkit");
            Object mbInst = mbClass.getMethod("inst").invoke(null);
            Object apiHelper = mbClass.getMethod("getAPIHelper").invoke(mbInst);
            return (Entity) apiHelper.getClass()
                    .getMethod("spawnMythicMob", String.class, Location.class)
                    .invoke(apiHelper, mythicName, loc);
        } catch (Throwable t) {
            return null;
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

        Location baseLoc = getBossCurrentLocation();
        for (int i = 0; i < count; i++) {
            BlockDisplay bd = arenaWorld.spawn(baseLoc.clone().add(0, 1.8, 0), BlockDisplay.class, d -> {
                d.setBlock(Bukkit.createBlockData(mat));
                d.setGlowing(true);
                d.setGlowColorOverride(glow);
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

    private void spawnOrUpdateOverheadHologram() {
        if (arenaWorld == null) return;
        Location base = getBossCurrentLocation();
        double yOffset = (currentPhase == 3) ? 3.5 : 3.2;
        Location holoLoc = base.clone().add(0, yOffset, 0);

        int bars = 20;
        int filled = (int) Math.ceil((currentHealth / maxHealth) * bars);
        filled = Math.max(0, Math.min(bars, filled));
        StringBuilder barStr = new StringBuilder("§8[");
        for (int i = 0; i < bars; i++) {
            barStr.append(i < filled ? (currentPhase == 1 ? "§6|" : (currentPhase == 2 ? "§c|" : "§5|")) : "§7·");
        }
        barStr.append("§8]");

        String postureLine = switch (currentPhase) {
            case 1 -> "§e🪑 Fase I: Sentado en su Trono (Tranquilo)";
            case 2 -> "§6🔥 Fase II: Sentado en su Trono (Canalizando Lerfing)";
            default -> "§4🐎 Fase III: ¡Desatado en su Corcel Cazando Jugadores!";
        };

        String statusLine = isVulnerableWindow()
                ? "§a§l⚡ VULNERABLE (DAÑO x2.0) ⚡"
                : (shieldActive ? "§d§l🛡 ESCUDO MALDITO (Rompe Calabazas Ritual / Mata Mobs)" : String.format(Locale.US, "§6🎃 Agresividad x%.1f", getAggressivenessMultiplier()));

        String text = "§6🎃 §c§lEL JINETE CALABAZA §6🎃\n"
                + postureLine + " §8┃ §c❤ " + (int) Math.ceil(currentHealth) + " / " + (int) maxHealth + "\n"
                + barStr + "\n"
                + statusLine;

        if (overheadHologram == null || !overheadHologram.isValid()) {
            overheadHologram = arenaWorld.spawn(holoLoc, TextDisplay.class, td -> {
                td.setBillboard(Display.Billboard.CENTER);
                td.setSeeThrough(true);
                td.setShadowed(true);
                td.setDefaultBackground(false);
                td.setBackgroundColor(Color.fromARGB(115, 18, 10, 5));
                td.setBrightness(new Display.Brightness(15, 15));
                td.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(1.30f, 1.30f, 1.30f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                ));
                td.text(Component.text(text));
            });
        } else {
            overheadHologram.teleport(holoLoc);
            overheadHologram.text(Component.text(text));
        }
    }

    private void setupBossBar() {
        removeBossBar();
        this.bukkitBossBar = Bukkit.createBossBar(
                "§6🎃 §e§lFASE 1/3 §8┃ §c§lEL JINETE CALABAZA",
                BarColor.YELLOW,
                BarStyle.SEGMENTED_12,
                BarFlag.CREATE_FOG
        );
        this.bukkitBossBar.setVisible(true);
        updateBossBar();
    }

    private void updateBossBar() {
        if (bukkitBossBar == null) return;

        double progress = Math.max(0.0, Math.min(1.0, currentHealth / maxHealth));
        bukkitBossBar.setProgress(progress);

        BarColor barColor = switch (currentPhase) {
            case 1 -> BarColor.YELLOW;
            case 2 -> BarColor.RED;
            default -> BarColor.PURPLE;
        };
        bukkitBossBar.setColor(barColor);

        String phaseTag = switch (currentPhase) {
            case 1 -> "§e§lFASE 1/3 (EN TRONO)";
            case 2 -> "§6§lFASE 2/3 (IRA LERFING)";
            default -> "§5§lFASE 3/3 (CAZADOR)";
        };

        String stateTag;
        if (isVulnerableWindow()) {
            stateTag = "§a§l⚡ VULNERABLE (x2) ⚡";
        } else if (shieldActive) {
            stateTag = !activeWeakPoints.isEmpty()
                    ? "§d§l🛡 ESCUDO (" + activeWeakPoints.size() + " CALABAZAS)"
                    : "§c§l🛡 ESCUDO (" + activeMinions.size() + " ESBIRROS)";
        } else {
            stateTag = String.format(Locale.US, "§6🎃 FURIA x%.1f", getAggressivenessMultiplier());
        }

        String title = "§6🎃 " + phaseTag + " §8┃ §c§lJINETE CALABAZA §8┃ §c❤ "
                + (int) Math.ceil(currentHealth) + "/" + (int) maxHealth + " §8┃ " + stateTag;
        bukkitBossBar.setTitle(title);

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!bukkitBossBar.getPlayers().contains(p)) {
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
        double missingRatio = 1.0 - Math.max(0.0, Math.min(1.0, currentHealth / maxHealth));
        return 1.0 + (missingRatio * 1.5);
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

                if (lavaActive) {
                    applyLavaHazardTick();
                }

                if (ticksSinceLastEvent % 4 == 0) {
                    updateBossBar();
                }

                // Partículas ambientales de resina naranja y almas del Jinete Calabaza
                if (ticksSinceLastEvent % 6 == 0 && bossEntity != null && bossEntity.isValid()) {
                    Location bLoc = getBossCurrentLocation().add(0, 1.0, 0);
                    arenaWorld.spawnParticle(Particle.DUST, bLoc, 4, 0.35, 0.4, 0.35,
                            new Particle.DustOptions(Color.fromRGB(255, 102, 0), 1.3f));
                    if (currentPhase >= 2) {
                        arenaWorld.spawnParticle(Particle.SOUL_FIRE_FLAME, bLoc, 2, 0.3, 0.3, 0.3, 0.02);
                    }
                }

                ticksSinceLastEvent += 2;
                int eventCooldownTicks = (int) Math.max(80, Math.round(220.0 / aggr));
                if (ticksSinceLastEvent >= eventCooldownTicks) {
                    ticksSinceLastEvent = 0;
                    triggerNextArenaEvent();
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    /**
     * En Fase 1 y 2: Mantiene al Jinete sentado tranquilamente en su trono mirando al jugador más cercano sin desmontarlo.
     * En Fase 3: El JineteCalabaza de MythicMobs caza libremente por la arena (evitando que salga de la región).
     */
    private void maintainBossBehaviorByPhase() {
        if (bossEntity == null || !bossEntity.isValid()) return;

        if (currentPhase == 1 || currentPhase == 2) {
            if (bossMountOrSeat != null && bossMountOrSeat.isValid() && !bossMountOrSeat.getPassengers().contains(bossEntity)) {
                bossMountOrSeat.addPassenger(bossEntity);
            }
            Player nearest = findNearestPlayerInArena();
            if (nearest != null) {
                Vector dir = nearest.getEyeLocation().toVector().subtract(bossEntity.getEyeLocation().toVector());
                if (dir.lengthSquared() > 0.01) {
                    Location temp = bossEntity.getLocation().clone();
                    temp.setDirection(dir);
                    bossEntity.setRotation(temp.getYaw(), temp.getPitch());
                }
            }
        } else {
            // Fase 3: Cazador activo en movimiento. Vigilar que no se salga de los límites de la arena.
            Entity mover = (bossEntity.getVehicle() != null) ? bossEntity.getVehicle() : bossEntity;
            Location loc = mover.getLocation();
            if (loc.getBlockX() < minX + 1 || loc.getBlockX() > maxX - 1
                    || loc.getBlockZ() < minZ + 1 || loc.getBlockZ() > maxZ - 1
                    || loc.getBlockY() < minY - 2) {
                Location returnSpot = getRandomWalkableSurfaceLocation().add(0.5, 1.2, 0.5);
                mover.teleport(returnSpot);
                if (mover != bossEntity) {
                    mover.addPassenger(bossEntity);
                }
            }
        }
    }

    private void updateOrbitalPositions(double baseAngle) {
        if (orbitalDisplays.isEmpty()) return;
        Location center = getBossCurrentLocation();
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
            Location bossCore = getBossCurrentLocation().add(0, 1.3, 0);
            for (UUID wpId : activeWeakPoints) {
                Entity wp = Bukkit.getEntity(wpId);
                if (wp != null && wp.isValid()) {
                    drawParticleBeam(wp.getLocation().add(0, 1.0, 0), bossCore, Particle.SOUL_FIRE_FLAME, 1.1);
                }
            }
        }
    }

    private void triggerNextArenaEvent() {
        if (!active || bossEntity == null) return;

        bossEntity.swingMainHand();

        List<String> pool = new ArrayList<>();
        if (activeWeakPoints.isEmpty() && !isVulnerableWindow()) {
            pool.add("WEAK_POINTS");
        }
        if (activeMinions.size() < 5) {
            pool.add("HUNTER_SWARM");
        }
        if (!lavaActive) {
            pool.add("RISING_LAVA");
        }
        pool.add("SHOCKWAVE_LAUNCH");
        pool.add("LERFING_SWORDS");
        pool.add("LERFING_STORM");
        if (currentPhase >= 2) {
            pool.add("LERFING_TORNADO");
        }

        String chosen = pool.get(random.nextInt(pool.size()));
        switch (chosen) {
            case "WEAK_POINTS" -> triggerWeakPointsEvent();
            case "HUNTER_SWARM" -> triggerHunterSwarmEvent();
            case "RISING_LAVA" -> triggerRisingLavaEvent();
            case "LERFING_SWORDS" -> triggerLerfingSwordRainEvent();
            case "LERFING_STORM" -> triggerLerfingStormEvent();
            case "LERFING_TORNADO" -> triggerLerfingTornadoEvent();
            default -> triggerShockwaveLaunchEvent();
        }
    }

    /**
     * HABILIDAD LERFING 1: Lluvia de Espadas Flotantes y Demoníacas (sword_bullet, demon_sword_bullet, giant_sword_bullet).
     */
    public void triggerLerfingSwordRainEvent() {
        if (!active) return;

        broadcastToArena("§8[§6🎃§8] §c§l🗡 ¡El Jinete Calabaza convoca la Lluvia de Espadas Malditas de Lerfing!");
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 1.3f);
        playSoundToArena(Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.0f, 1.5f);

        new BukkitRunnable() {
            int wave = 0;

            @Override
            public void run() {
                if (!active || wave >= 4) {
                    cancel();
                    return;
                }
                wave++;

                List<Player> targets = getPlayersInArena();
                for (Player p : targets) {
                    if (p.getGameMode() == GameMode.SPECTATOR) continue;
                    for (int i = 0; i < 3; i++) {
                        Location dropLoc = p.getLocation().clone().add(
                                (random.nextDouble() - 0.5) * 6.0,
                                3.5 + random.nextDouble() * 2.0,
                                (random.nextDouble() - 0.5) * 6.0
                        );
                        String bulletType = (currentPhase >= 2 && i == 0) ? "demon_sword_bullet" : "sword_bullet";
                        Entity bullet = spawnMythicEntity(bulletType, dropLoc);
                        if (bullet != null) {
                            spawnedLerfingBullets.add(bullet.getUniqueId());
                        } else {
                            // Fallback visual si Bullets.yml no respondió
                            arenaWorld.spawnParticle(Particle.SWEEP_ATTACK, dropLoc, 3, 0.3, 0.3, 0.3, 0.0);
                        }
                    }
                }

                if (wave == 2 && currentPhase >= 2) {
                    Location giantLoc = getRandomWalkableSurfaceLocation().add(0.5, 4.0, 0.5);
                    Entity giantSword = spawnMythicEntity("giant_sword_bullet", giantLoc);
                    if (giantSword != null) spawnedLerfingBullets.add(giantSword.getUniqueId());
                }
            }
        }.runTaskTimer(plugin, 0L, 15L);
    }

    /**
     * HABILIDAD LERFING 2: Tormenta Eléctrica Telegrafiada, Fuego Azul y Nubes Oscuras (lightning_bullet, blue_fire_bullet, dark_cloud_bullet).
     */
    public void triggerLerfingStormEvent() {
        if (!active) return;

        broadcastToArena("§8[§6🎃§8] §b§l⚡ ¡El Jinete Calabaza desata la Tormenta Eléctrica y Fuego de Almas (Lerfing)!");
        playSoundToArena(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, 0.8f);
        playSoundToArena(Sound.ENTITY_CREEPER_PRIMED, 1.2f, 0.6f);

        int count = 4 + (currentPhase * 2);
        for (int i = 0; i < count; i++) {
            Location surf = getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5);
            Entity lb = spawnMythicEntity("lightning_bullet", surf);
            if (lb != null) spawnedLerfingBullets.add(lb.getUniqueId());

            if (i % 2 == 0) {
                Entity bf = spawnMythicEntity("blue_fire_bullet", surf.clone().add(1.0, 0.2, 0));
                if (bf != null) spawnedLerfingBullets.add(bf.getUniqueId());
            }
            if (currentPhase >= 2 && i % 3 == 0) {
                Entity dc = spawnMythicEntity("dark_cloud_bullet", surf.clone().add(0, 2.5, 0));
                if (dc != null) spawnedLerfingBullets.add(dc.getUniqueId());
            }
        }

        for (Player p : getPlayersInArena()) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            Entity targetedLb = spawnMythicEntity("lightning_bullet", p.getLocation());
            if (targetedLb != null) spawnedLerfingBullets.add(targetedLb.getUniqueId());
        }
    }

    /**
     * HABILIDAD LERFING 3: Tornados Perseguidores, Terremoto Ígneo y Niebla Espectral (tornado_bullet, fire_dirt_wave, ghost_mist).
     */
    public void triggerLerfingTornadoEvent() {
        if (!active) return;

        broadcastToArena("§8[§6🎃§8] §6§l🌪 ¡El Jinete Calabaza invoca Tornados de la Cosecha y Terremotos Ígneos (Lerfing)!");
        playSoundToArena(Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.7f);
        playSoundToArena(Sound.ENTITY_SKELETON_HORSE_AMBIENT, 1.0f, 0.8f);

        int count = 2 + currentPhase;
        for (int i = 0; i < count; i++) {
            Location surf = getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5);
            Entity tornado = spawnMythicEntity(i == 0 ? "hurricane_wave_bullet" : "tornado_bullet", surf);
            if (tornado != null) spawnedLerfingBullets.add(tornado.getUniqueId());

            Entity wave = spawnMythicEntity("fire_dirt_wave", surf);
            if (wave != null) spawnedLerfingBullets.add(wave.getUniqueId());

            Entity mist = spawnMythicEntity("ghost_mist", surf);
            if (mist != null) spawnedLerfingBullets.add(mist.getUniqueId());
        }
    }

    /**
     * EVENTO PUNTOS DÉBILES: Calabazas de Ritual Maldito (Cristal recubierto de Calabaza Iluminada).
     */
    public void triggerWeakPointsEvent() {
        if (!active) return;
        int count = 2 + currentPhase;
        shieldActive = true;

        Location bossCore = getBossCurrentLocation().add(0, 1.3, 0);

        for (int i = 0; i < count; i++) {
            Location surfaceLoc = getRandomWalkableSurfaceLocation().add(0.5, 1.0, 0.5);
            EnderCrystal crystal = arenaWorld.spawn(surfaceLoc, EnderCrystal.class, c -> {
                c.setShowingBottom(false);
                c.setBeamTarget(bossCore);
                c.setCustomNameVisible(true);
                c.customName(Component.text("🎃 CALABAZA DE RITUAL 🎃 ", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.text("[¡Rómpeme!]", NamedTextColor.YELLOW)));
                c.setGlowing(true);
                c.getPersistentDataContainer().set(weakPointKey, PersistentDataType.BYTE, (byte) 1);
            });

            // Recubrir el punto débil con una Calabaza Iluminada gigante brillante
            BlockDisplay pumpkinCover = arenaWorld.spawn(surfaceLoc.clone().add(-0.6, 0.2, -0.6), BlockDisplay.class, bd -> {
                bd.setBlock(Bukkit.createBlockData(Material.JACK_O_LANTERN));
                bd.setGlowing(true);
                bd.setGlowColorOverride(Color.fromRGB(255, 120, 0));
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

        broadcastToArena("§8[§6🎃§8] §6§l🎃 ¡EL JINETE HA INVOCADO " + count + " CALABAZAS DE RITUAL! §7Destrúyelas en la arena para drenar su alma y romper su escudo.");
        playSoundToArena(Sound.BLOCK_PUMPKIN_CARVE, 1.2f, 0.7f);
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.0f, 0.8f);
        updateBossBar();
    }

    /**
     * EVENTO ESBIRROS: Invoca MinionCalabaza (sobre Allay) y MurcielagoExplosivo de MythicMobs vinculados al Jinete.
     */
    public void triggerHunterSwarmEvent() {
        if (!active) return;
        int count = 3 + currentPhase;
        shieldActive = true;
        double aggr = getAggressivenessMultiplier();

        String primaryMinionId = plugin.getConfig().getString("boss.mythic-mobs.minion-primary", "MinionCalabaza").trim();
        String secondaryMinionId = plugin.getConfig().getString("boss.mythic-mobs.minion-secondary", "MurcielagoExplosivo").trim();

        Player targetPlayer = findNearestPlayerInArena();

        for (int i = 0; i < count; i++) {
            Location surfaceLoc = getRandomWalkableSurfaceLocation().add(0.5, 1.1, 0.5);
            String chosenMythic = (i % 3 == 2) ? secondaryMinionId : primaryMinionId;

            Entity spawned = spawnMythicEntity(chosenMythic, surfaceLoc);
            LivingEntity minion = (spawned instanceof LivingEntity le) ? le : null;

            if (minion == null) {
                minion = (LivingEntity) arenaWorld.spawnEntity(surfaceLoc, EntityType.ZOMBIE);
                if (minion instanceof Zombie z) z.setBaby();
                if (minion.getEquipment() != null) {
                    minion.getEquipment().setHelmet(new ItemStack(Material.JACK_O_LANTERN));
                }
                AttributeInstance spd = minion.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
                if (spd != null) spd.setBaseValue(0.30 * Math.min(1.5, aggr));
            }

            int dmgToBoss = (int) plugin.getConfig().getDouble("boss.damage.damage-per-minion-kill", 45.0);
            minion.customName(Component.text("🎃 Cosecha Vinculada ", NamedTextColor.GOLD, TextDecoration.BOLD)
                    .append(Component.text("[-" + dmgToBoss + " ❤ al Jinete]", NamedTextColor.RED)));
            minion.setCustomNameVisible(true);
            minion.setGlowing(true);
            minion.getPersistentDataContainer().set(minionKey, PersistentDataType.BYTE, (byte) 1);

            if (minion instanceof Mob mob && targetPlayer != null) {
                mob.setTarget(targetPlayer);
            }

            activeMinions.add(minion.getUniqueId());
            arenaWorld.spawnParticle(Particle.DUST, surfaceLoc, 20, 0.35, 0.35, 0.35,
                    new Particle.DustOptions(Color.fromRGB(255, 102, 0), 1.4f));
        }

        broadcastToArena("§8[§6🎃§8] §6§l🎃 ¡LA COSECHA VIVIENTE DESPIERTA! §7Abate a los §eMinionCalabaza §7y §cMurciélagos §7para quitarle vida al Jinete.");
        playSoundToArena(Sound.BLOCK_PUMPKIN_CARVE, 1.0f, 1.2f);
        playSoundToArena(Sound.ENTITY_BAT_TAKEOFF, 1.0f, 0.8f);
        updateBossBar();
    }

    /**
     * EVENTO LAVA: El suelo arde en Magma y Calabazas Iluminadas antes de inundarse de Lava, con Altares de Salvación.
     */
    public void triggerRisingLavaEvent() {
        if (!active) return;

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
            broadcastToArena("§8[§6🎃§8] §cNo se detectaron superficies abiertas en la región para subir la lava.");
            return;
        }

        lavaActive = true;
        safetyPillarColumns.clear();

        boolean spawnPillars = plugin.getConfig().getBoolean("boss.lava-event.spawn-safety-pillars", true);
        int lavaLayers = Math.max(1, plugin.getConfig().getInt("boss.lava-event.lava-layers", 2));

        // 1. Generar Altares de Salvación de Obsidiana Llorosa y Calabazas Iluminadas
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
                                mat = (dx == 0 && dz == 0) ? Material.JACK_O_LANTERN : Material.CRYING_OBSIDIAN;
                            } else {
                                mat = Material.OBSIDIAN;
                            }
                            setTemporaryArenaBlock(px + dx, py + dy, pz + dz, Bukkit.createBlockData(mat));
                        }
                    }
                }
            }
        }

        // Grietas de Magma y Calabazas Iluminadas en el suelo durante los 3s previos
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

        broadcastToArena("§8[§6🎃§8] §6§l🌋 ¡LA COSECHA INFERNAL HIERVE EL SUELO! §e¡Sube a los Altares de Calabaza y Obsidiana en 3.0s!");
        showTitleToArena(
                Component.text("🎃 ¡MAR DE LAVA MALDITA! 🎃", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("¡Sube a los Altares de Obsidiana y Calabaza!", NamedTextColor.YELLOW),
                5, 45, 10
        );
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.6f);
        playSoundToArena(Sound.BLOCK_LAVA_AMBIENT, 1.0f, 0.7f);

        eventSubTask = new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!active) {
                    cancel();
                    return;
                }
                step++;

                if (step <= 6) {
                    int sampleCount = Math.min(60, walkableLocations.size());
                    for (int i = 0; i < sampleCount; i++) {
                        Location surf = walkableLocations.get(random.nextInt(walkableLocations.size()));
                        arenaWorld.spawnParticle(Particle.LAVA, surf.getBlockX() + 0.5, surf.getBlockY() + 1.15, surf.getBlockZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.0);
                    }
                    playSoundToArena(Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0f, 0.8f + (step * 0.12f));
                } else if (step == 7) {
                    floodDetectedSurfacesLayer(1);
                    playSoundToArena(Sound.ITEM_BUCKET_EMPTY_LAVA, 1.0f, 0.6f);
                    playSoundToArena(Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.7f);
                } else if (step == 9 && lavaLayers >= 2) {
                    floodDetectedSurfacesLayer(2);
                    playSoundToArena(Sound.ITEM_BUCKET_EMPTY_LAVA, 1.0f, 0.8f);
                } else if (step >= 19) {
                    restoreTemporaryArenaBlocks();
                    safetyPillarColumns.clear();
                    lavaActive = false;
                    broadcastToArena("§8[§6🎃§8] §7El fuego de la cosecha se ha retirado de las superficies.");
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
            if (Math.abs(x - bossLoc.getBlockX()) <= 2 && Math.abs(z - bossLoc.getBlockZ()) <= 2) {
                continue;
            }

            Block target = arenaWorld.getBlockAt(x, y, z);
            if (target.getType().isAir() || target.isPassable()) {
                setTemporaryArenaBlock(x, y, z, lavaData);
            }
        }
    }

    private void applyLavaHazardTick() {
        for (Player p : getPlayersInArena()) {
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
            Material feetMat = p.getLocation().getBlock().getType();
            if (feetMat == Material.LAVA) {
                p.damage(2.5 * getAggressivenessMultiplier());
                p.setFireTicks(40);
            }
        }
    }

    /**
     * EVENTO ONDA EXPANSIVA: Relincho Espectral y Estallido de Calabazas que manda a volar a los jugadores.
     */
    public void triggerShockwaveLaunchEvent() {
        if (!active || bossEntity == null) return;

        Location origin = getBossCurrentLocation();
        broadcastToArena("§8[§6🎃§8] §6§l🎃 ¡RELINCHO ESPECTRAL DEL JINETE! §7(Agáchate con §fShift §7para resistir el empuje)");
        playSoundToArena(Sound.ENTITY_SKELETON_HORSE_DEATH, 1.2f, 0.8f);
        playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.6f);
        arenaWorld.spawnParticle(Particle.SOUL, origin.clone().add(0, 1.5, 0), 40, 0.8, 0.8, 0.8, 0.1);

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

                    double factor = p.isSneaking() ? 0.55 : 1.0;
                    Vector launch = away.multiply(1.35 * aggr * factor).setY(1.05 * Math.min(1.5, aggr) * factor);
                    p.setVelocity(launch);
                    fallImmunityUntil.put(p.getUniqueId(), System.currentTimeMillis() + 6000L);
                    p.sendTitlePart(net.kyori.adventure.title.TitlePart.SUBTITLE,
                            Component.text("🎃 ¡Explosión de Calabazas Malditas!", NamedTextColor.GOLD));
                }
            }
        }.runTaskLater(plugin, 30L);
    }

    public void handleDirectHitOnBoss(Player attacker, double rawDamage) {
        if (!active || bossEntity == null) return;

        bossEntity.setHealth(bossEntity.getMaxHealth());
        if (bossMountOrSeat instanceof LivingEntity lv && lv.isValid()) {
            lv.setHealth(lv.getMaxHealth());
        }

        double multiplier = 1.0;
        if (isVulnerableWindow()) {
            multiplier = plugin.getConfig().getDouble("boss.damage.vulnerable-direct-multiplier", 2.0);
            arenaWorld.spawnParticle(Particle.CRIT, getBossCurrentLocation().add(0, 1.5, 0), 15, 0.4, 0.5, 0.4, 0.2);
        } else if (shieldActive) {
            multiplier = plugin.getConfig().getDouble("boss.damage.shielded-direct-multiplier", 0.15);
            attacker.sendActionBar(Component.text("🛡 ¡Escudo Maldito Activo! Rompe las Calabazas de Ritual o mata esbirros (Daño reducido 85%)", NamedTextColor.GOLD));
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

        double wpDamage = plugin.getConfig().getDouble("boss.damage.damage-per-weak-point", 90.0);
        broadcastToArena("§8[§6🎃§8] §6💥 §f" + attacker.getName() + " §7ha destrozado una §6Calabaza de Ritual §8(§c-" + (int) wpDamage + " ❤ al Jinete§8)");

        if (activeWeakPoints.isEmpty()) {
            shieldActive = false;
            vulnerableUntilMillis = System.currentTimeMillis() + 8000L;
            broadcastToArena("§8[§6🎃§8] §a§l⚡ ¡MALDICIÓN ROTA! §fEl Jinete Calabaza queda §aVULNERABLE (Daño x2) §fdurante 8 segundos.");
            showTitleToArena(
                    Component.text("⚡ ¡ESCUDO ROTO! ⚡", NamedTextColor.GREEN, TextDecoration.BOLD),
                    Component.text("¡El Jinete Calabaza recibe el DOBLE de daño durante 8s!", NamedTextColor.YELLOW),
                    5, 35, 10
            );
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
        broadcastToArena("§8[§6🎃§8] §6👻 §f" + killerName + " §7abatió una Cosecha Vinculada §8(§c-" + (int) minionDmg + " ❤ al Jinete§8)");
        playSoundToArena(Sound.PARTICLE_SOUL_ESCAPE, 1.0f, 0.7f);

        applyDamageToBoss(minionDmg, killer);
    }

    private void applyDamageToBoss(double amount, Player source) {
        if (!active || amount <= 0) return;

        this.currentHealth = Math.max(0.0, this.currentHealth - amount);
        double hpRatio = this.currentHealth / this.maxHealth;

        if (this.currentHealth <= 0.0) {
            handleBossDefeated(source);
            return;
        }

        if (currentPhase == 1 && hpRatio <= 0.666) {
            transitionToPhase(2);
        } else if (currentPhase == 2 && hpRatio <= 0.333) {
            transitionToPhase(3);
        }

        updateBossBar();
    }

    public void forcePhase(int targetPhase) {
        if (!active) return;
        targetPhase = Math.max(1, Math.min(3, targetPhase));
        if (targetPhase == 1) {
            this.currentHealth = this.maxHealth;
        } else if (targetPhase == 2) {
            this.currentHealth = this.maxHealth * 0.65;
        } else {
            this.currentHealth = this.maxHealth * 0.32;
        }
        transitionToPhase(targetPhase);
        updateBossBar();
    }

    private void transitionToPhase(int newPhase) {
        this.currentPhase = newPhase;
        this.vulnerableUntilMillis = 0L;

        Location loc = getBossCurrentLocation();
        arenaWorld.strikeLightningEffect(loc);
        arenaWorld.spawnParticle(Particle.EXPLOSION_EMITTER, loc.clone().add(0, 1.5, 0), 3, 0.5, 0.5, 0.5, 0.0);
        spawnOrMorphBossForPhase(newPhase);

        if (newPhase == 2) {
            broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
            broadcastToArena("§6§l🎃 ¡FASE 2 DE 3: LA IRA DE LA COSECHA! 🎃");
            broadcastToArena("§7El Jinete sigue en su trono, pero desata el §eArsenal Completo de Lerfing§7.");
            broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

            showTitleToArena(
                    Component.text("🎃 FASE 2 / 3 🎃", NamedTextColor.RED, TextDecoration.BOLD),
                    Component.text("El Jinete canaliza los hechizos prohibidos de Lerfing", NamedTextColor.GOLD),
                    5, 50, 10
            );
            playSoundToArena(Sound.BLOCK_BELL_RESONATE, 1.2f, 0.5f);
            triggerWeakPointsEvent();
            triggerLerfingStormEvent();
        } else if (newPhase == 3) {
            broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
            broadcastToArena("§4§l🐎 ¡FASE FINAL (3 DE 3): EL JINETE CALABAZA SE LEVANTA A CAZAR! 🐎");
            broadcastToArena("§7¡Ha abandonado su trono y cabalga sobre su §fCorcel Esquelético §7para daros caza!");
            broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

            showTitleToArena(
                    Component.text("🐎 ¡FASE FINAL: A LA CAZA! 🐎", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD),
                    Component.text("¡El Jinete Calabaza ha abandonado su trono!", NamedTextColor.GOLD),
                    5, 55, 10
            );
            playSoundToArena(Sound.ENTITY_SKELETON_HORSE_DEATH, 1.2f, 0.9f);
            playSoundToArena(Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.1f);
            triggerLerfingSwordRainEvent();
            triggerHunterSwarmEvent();
        }
    }

    private void handleBossDefeated(Player finalBlow) {
        Location deathLoc = getBossCurrentLocation();
        arenaWorld.strikeLightningEffect(deathLoc);
        arenaWorld.spawnParticle(Particle.TOTEM_OF_UNDYING, deathLoc.clone().add(0, 1.5, 0), 120, 1.2, 1.5, 1.2, 0.3);
        arenaWorld.spawnParticle(Particle.BLOCK, deathLoc.clone().add(0, 1.5, 0), 100, 1.5, 1.5, 1.5, 0.2,
                Bukkit.createBlockData(Material.JACK_O_LANTERN));
        playSoundToArena(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        playSoundToArena(Sound.ENTITY_WITHER_DEATH, 0.9f, 0.9f);

        String hero = finalBlow != null ? finalBlow.getName() : "Los Héroes de la Arena";
        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        broadcastToArena("§6§l🏆 ¡EL JINETE CALABAZA HA SIDO DERROTADO! 🏆");
        broadcastToArena("§7Golpe de gracia ejecutado por: §a§l" + hero);
        broadcastToArena("§8§m━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

        showTitleToArena(
                Component.text("🏆 ¡VICTORIA! 🏆", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("El Jinete Calabaza ha vuelto a las sombras", NamedTextColor.GREEN),
                5, 70, 20
        );

        stopEncounter(null);
    }

    private void cleanupBossEntitiesOnly() {
        if (bossEntity != null) {
            Entity v = bossEntity.getVehicle();
            if (v != null && v.isValid()) v.remove();
            if (bossEntity.isValid()) bossEntity.remove();
            bossEntity = null;
        }
        if (bossMountOrSeat != null) {
            if (bossMountOrSeat.isValid()) bossMountOrSeat.remove();
            bossMountOrSeat = null;
        }
    }

    public void stopEncounter(String reason) {
        if (!active) return;
        active = false;

        if (mainTickTask != null) {
            mainTickTask.cancel();
            mainTickTask = null;
        }
        if (eventSubTask != null) {
            eventSubTask.cancel();
            eventSubTask = null;
        }

        cleanupBossEntitiesOnly();

        if (overheadHologram != null && overheadHologram.isValid()) {
            overheadHologram.remove();
            overheadHologram = null;
        }

        clearOrbitalDisplays();

        for (UUID id : activeMinions) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                if (e.getVehicle() != null) e.getVehicle().remove();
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
        removeBossBar();
        fallImmunityUntil.clear();

        if (reason != null) {
            broadcastToArena("§8[§6🎃§8] §eEncuentro finalizado: §f" + reason);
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

    private Location getRandomWalkableSurfaceLocation() {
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

    private List<Player> getPlayersInArena() {
        if (arenaWorld == null) return Collections.emptyList();
        List<Player> list = new ArrayList<>();
        for (Player p : arenaWorld.getPlayers()) {
            Location l = p.getLocation();
            if (l.getBlockX() >= minX - 5 && l.getBlockX() <= maxX + 5
                    && l.getBlockZ() >= minZ - 5 && l.getBlockZ() <= maxZ + 5
                    && l.getBlockY() >= minY - 5 && l.getBlockY() <= maxY + 15) {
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
        if (e.getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE)) return true;
        if (!e.getPassengers().isEmpty()) {
            for (Entity pass : e.getPassengers()) {
                if (pass.getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE)) return true;
            }
        }
        return false;
    }

    public boolean isMinionEntity(Entity e) {
        return e != null && e.getPersistentDataContainer().has(minionKey, PersistentDataType.BYTE);
    }

    public boolean isWeakPointEntity(Entity e) {
        return e != null && e.getPersistentDataContainer().has(weakPointKey, PersistentDataType.BYTE);
    }

    public boolean hasFallImmunity(UUID playerUuid) {
        return System.currentTimeMillis() < fallImmunityUntil.getOrDefault(playerUuid, 0L);
    }

    public boolean isActive() {
        return active;
    }

    public String getStatusMessage() {
        return "§8[§6🎃§8] §7Activo: " + (active ? "§aSÍ (Fase " + currentPhase + "/3 · ❤ " + (int) currentHealth + "/" + (int) maxHealth + ")" : "§cNO")
                + " §8| §7Superficies: §b" + walkableLocations.size()
                + " §8| §7Trono en: §f" + (bossSpawn != null ? bossSpawn.getBlockX() + "," + bossSpawn.getBlockY() + "," + bossSpawn.getBlockZ() : "N/A");
    }
}
