package com.thunderstudios.camps.manager;

import com.thunderstudios.camps.ThunderCampsPlugin;
import com.thunderstudios.camps.config.CampConfig;
import com.thunderstudios.camps.model.CampModels.CampData;
import com.thunderstudios.camps.model.CampModels.CampRewardHolder;
import com.thunderstudios.camps.model.CampModels.CampState;
import com.thunderstudios.camps.model.CampModels.MobSpec;
import com.thunderstudios.camps.model.CampModels.RewardEntry;
import com.thunderstudios.camps.model.CampModels.RewardSlot;
import com.thunderstudios.camps.util.MobSpawnerHelper;
import com.thunderstudios.camps.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CampManager {

    private final ThunderCampsPlugin plugin;
    private final CampConfig config;
    public final NamespacedKey campIdKey;
    public final NamespacedKey waveKey;
    public final NamespacedKey hologramKey;

    private BukkitTask mainTask;
    private int tickCounter = 0;
    private final Set<UUID> activeDialogues = new HashSet<>();

    public CampManager(ThunderCampsPlugin plugin, CampConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.campIdKey = new NamespacedKey(plugin, "camp_id");
        this.waveKey = new NamespacedKey(plugin, "camp_wave");
        this.hologramKey = new NamespacedKey(plugin, "camp_hologram");
    }

    public void startScheduler() {
        stopScheduler();
        initAllCampsIdle();
        mainTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 4L, 4L);
    }

    public void stopScheduler() {
        if (mainTask != null) {
            mainTask.cancel();
            mainTask = null;
        }
    }

    public void resetAutoTimer() {
        applyStaggeredSchedule(true);
    }

    public void initAllCampsIdle() {
        applyStaggeredSchedule(false);
    }

    private void applyStaggeredSchedule(boolean forceReset) {
        long now = System.currentTimeMillis();
        List<CampData> readyCamps = new ArrayList<>();
        for (CampData camp : config.camps.values()) {
            if (camp.isReady()) {
                readyCamps.add(camp);
            }
        }
        int total = readyCamps.size();
        if (total == 0) return;

        for (int i = 0; i < total; i++) {
            CampData camp = readyCamps.get(i);
            long intervalMs = getEffectiveIntervalMinutes(camp) * 60_000L;
            if (forceReset || camp.gridAnchorMillis <= 0L) {
                long remainingMs = Math.round(((double) (i + 1) / total) * intervalMs);
                camp.gridAnchorMillis = now + remainingMs;
            }
            if (forceReset || camp.nextSpawnMillis <= 0L) {
                camp.nextSpawnMillis = camp.gridAnchorMillis;
                camp.idleStartMillis = camp.nextSpawnMillis - intervalMs;
            }
            if (camp.state == CampState.IDLE) {
                createOrUpdateHologram(camp);
            }
        }
    }

    public int getEffectiveIntervalMinutes(CampData camp) {
        return (camp != null && camp.intervalMinutes > 0) ? camp.intervalMinutes : config.intervalMinutes;
    }

    public void scheduleNextSpawn(CampData camp, long fromMillis) {
        if (camp == null) return;
        long intervalMs = getEffectiveIntervalMinutes(camp) * 60_000L;
        long minNext = fromMillis + (intervalMs / 2L);
        long anchor = (camp.gridAnchorMillis > 0L) ? camp.gridAnchorMillis : fromMillis;
        long nextSlot;
        if (anchor >= minNext) {
            nextSlot = anchor;
        } else {
            long steps = ((minNext - anchor) + intervalMs - 1L) / intervalMs;
            nextSlot = anchor + (steps * intervalMs);
        }
        camp.idleStartMillis = fromMillis;
        camp.nextSpawnMillis = nextSlot;
    }

    public double getIdleProgress(CampData camp) {
        if (camp == null) return 0.0;
        if (camp.state.isActive()) return 1.0;
        long total = Math.max(1L, camp.nextSpawnMillis - camp.idleStartMillis);
        long elapsed = Math.max(0L, System.currentTimeMillis() - camp.idleStartMillis);
        return Math.max(0.0, Math.min(1.0, (double) elapsed / total));
    }

    public String getProgressBar(CampData camp) {
        final int totalSegments = 13;
        double progress = getIdleProgress(camp);
        int filled = (int) Math.round(progress * totalSegments);
        int empty = totalSegments - filled;

        StringBuilder sb = new StringBuilder();
        if (filled > 0) {
            sb.append("&e&m").append(" ".repeat(filled));
        }
        if (empty > 0) {
            sb.append("&7&m").append(" ".repeat(empty));
        }
        sb.append("&r");
        return sb.toString();
    }

    public String getProgressPercent(CampData camp) {
        return (int) Math.round(getIdleProgress(camp) * 100.0) + "%";
    }

    public String getFormattedCountdown(CampData camp) {
        if (camp == null) return "00:00";
        if (camp.state.isActive()) return "ACTIVO";
        long diff = Math.max(0L, camp.nextSpawnMillis - System.currentTimeMillis());
        long totalSec = diff / 1000L;
        long hours = totalSec / 3600L;
        long minutes = (totalSec % 3600L) / 60L;
        long seconds = totalSec % 60L;
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    public CampData getCamp(String id) {
        if (id == null) return null;
        return config.camps.get(id.toLowerCase());
    }

    public CampData getCampByChestBlock(Block block) {
        if (block == null) return null;
        Location bLoc = block.getLocation();
        for (CampData camp : config.camps.values()) {
            if (!camp.state.isActive() || camp.chestLocation == null) continue;
            if (camp.chestLocation.getWorld() != null
                    && camp.chestLocation.getWorld().equals(bLoc.getWorld())
                    && camp.chestLocation.getBlockX() == bLoc.getBlockX()
                    && camp.chestLocation.getBlockY() == bLoc.getBlockY()
                    && camp.chestLocation.getBlockZ() == bLoc.getBlockZ()) {
                return camp;
            }
        }
        return null;
    }

    public int countActiveCamps() {
        int count = 0;
        for (CampData camp : config.camps.values()) {
            if (camp.state.isActive()) count++;
        }
        return count;
    }

    private void tick() {
        tickCounter++;
        boolean isOneSecond = (tickCounter % 5 == 0);
        long now = System.currentTimeMillis();

        for (CampData camp : config.camps.values()) {
            if (!camp.isReady()) continue;

            if (camp.state == CampState.TRANSITION) {
                updateBossBar(camp);
                if (now >= camp.transitionEndMillis) {
                    startWave(camp, camp.nextWaveAfterTransition);
                }
                continue;
            }

            if (camp.state == CampState.WAVE_3 && !isOneSecond) {
                updateBossBar(camp);
            }

            if (!isOneSecond) continue;

            if (camp.state == CampState.IDLE) {
                if (config.schedulerEnabled && camp.nextSpawnMillis > 0L && now >= camp.nextSpawnMillis) {
                    boolean underMaxActive = (config.maxActiveCamps <= 0) || (countActiveCamps() < config.maxActiveCamps);
                    if (Bukkit.getOnlinePlayers().size() >= config.minPlayers && underMaxActive) {
                        startCamp(camp, false);
                        continue;
                    }
                }
                createOrUpdateHologram(camp);
            } else {
                tickActiveCamp(camp, now);
            }
        }
    }

    private void tickActiveCamp(CampData camp, long now) {
        // Timeout check (except if already unlocked, handled separately)
        if (camp.state != CampState.UNLOCKED
                && now - camp.activatedAtMillis >= config.timeoutMinutes * 60_000L) {
            stopCamp(camp, true);
            return;
        }

        switch (camp.state) {
            case WAITING_PLAYER -> {
                spawnAmbientChestParticles(camp.chestLocation, Particle.SMOKE);
                if (hasPlayerNearby(camp.spawnLocation, config.activationRadius)) {
                    startWave(camp, 1);
                }
            }
            case WAVE_1, WAVE_2, WAVE_3 -> {
                spawnAmbientChestParticles(camp.chestLocation, Particle.FLAME);
                if (now - camp.lastLeashCheckMillis >= 2000L) {
                    camp.lastLeashCheckMillis = now;
                    validateAndLeashMobs(camp);
                }
                updateBossBar(camp);
                if (camp.activeEntities.isEmpty()) {
                    onWaveCleared(camp);
                }
            }
            case TRANSITION -> {
                if (now >= camp.transitionEndMillis) {
                    startWave(camp, camp.nextWaveAfterTransition);
                }
            }
            case UNLOCKED -> {
                spawnAmbientChestParticles(camp.chestLocation, Particle.HAPPY_VILLAGER);
                if (camp.emptyAtMillis > 0 && now - camp.emptyAtMillis >= config.despawnAfterEmptySeconds * 1000L) {
                    stopCamp(camp, false);
                } else if (now - camp.unlockedAtMillis >= config.despawnAfterUnlockSeconds * 1000L) {
                    stopCamp(camp, false);
                }
            }
            default -> {}
        }
    }

    public boolean startCamp(CampData camp, boolean forceImmediateWave) {
        if (camp == null || !camp.isReady() || camp.state.isActive()) {
            return false;
        }

        UUID existingHolo = camp.hologramUuid;
        camp.resetRuntime();
        camp.hologramUuid = existingHolo;
        camp.activatedAtMillis = System.currentTimeMillis();
        camp.state = CampState.WAITING_PLAYER;

        // Colocar el bloque del cofre
        Block chestBlock = camp.chestLocation.getBlock();
        chestBlock.setType(config.chestMaterial, false);

        // Crear holograma encima del cofre
        createOrUpdateHologram(camp);

        // Crear BossBar
        camp.bossBar = Bukkit.createBossBar(
                "§6⚔ Campamento " + camp.displayName + " §7- §eEsperando jugadores",
                BarColor.YELLOW,
                BarStyle.SEGMENTED_10
        );

        // Anuncio global
        Location loc = camp.spawnLocation;
        String msg = config.msgCampSpawned
                .replace("%camp%", camp.displayName)
                .replace("%world%", loc.getWorld().getName())
                .replace("%x%", String.valueOf(loc.getBlockX()))
                .replace("%y%", String.valueOf(loc.getBlockY()))
                .replace("%z%", String.valueOf(loc.getBlockZ()));
        broadcast(msg);

        if (forceImmediateWave || hasPlayerNearby(camp.spawnLocation, config.activationRadius)) {
            startWave(camp, 1);
        } else {
            updateBossBar(camp);
        }
        return true;
    }

    public void startWave(CampData camp, int waveNumber) {
        List<MobSpec> specs = switch (waveNumber) {
            case 1 -> config.defaultWave1;
            case 2 -> config.defaultWave2;
            case 3 -> config.defaultWave3;
            default -> Collections.emptyList();
        };

        camp.state = switch (waveNumber) {
            case 1 -> CampState.WAVE_1;
            case 2 -> CampState.WAVE_2;
            case 3 -> CampState.WAVE_3;
            default -> CampState.UNLOCKED;
        };

        camp.activeEntities.clear();
        camp.minibossUuid = null;
        for (MobSpec spec : specs) {
            for (int i = 0; i < spec.amount; i++) {
                Location spawnLoc = MobSpawnerHelper.findSafeSpawnLocation(camp.spawnLocation, config.spawnRadius);
                Entity entity = MobSpawnerHelper.spawnMob(
                        spec, spawnLoc, camp.id, waveNumber, campIdKey, waveKey, plugin.getLogger()
                );
                if (entity != null) {
                    camp.activeEntities.add(entity.getUniqueId());
                    if (waveNumber == 3 && (spec.isMiniboss || camp.minibossUuid == null)) {
                        camp.minibossUuid = entity.getUniqueId();
                    }
                    MobSpawnerHelper.playEmergeAnimation(plugin, entity, spawnLoc, spec.isMiniboss);
                }
            }
        }

        camp.totalWaveMobs = Math.max(1, camp.activeEntities.size());
        createOrUpdateHologram(camp);
        updateBossBar(camp);

        // Notificar jugadores cercanos
        if (waveNumber == 1) {
            playWave1Intro(camp);
            sendValeriaActionBarNearby(camp);
            String msg = config.msgWaveStart
                    .replace("%wave%", "1")
                    .replace("%camp%", camp.displayName)
                    .replace("%count%", String.valueOf(camp.activeEntities.size()));
            notifyNearby(camp.spawnLocation, config.bossbarRadius, msg, null);
        } else if (waveNumber == 3) {
            notifyNearby(camp.spawnLocation, config.bossbarRadius, config.msgMinibossStart, Sound.ENTITY_WITHER_SPAWN);
        } else {
            String msg = config.msgWaveStart
                    .replace("%wave%", String.valueOf(waveNumber))
                    .replace("%camp%", camp.displayName)
                    .replace("%count%", String.valueOf(camp.activeEntities.size()));
            notifyNearby(camp.spawnLocation, config.bossbarRadius, msg, Sound.EVENT_RAID_HORN);
        }

        // Si por alguna razon no spawneo ningun mob, avanzar
        if (camp.activeEntities.isEmpty()) {
            onWaveCleared(camp);
        }
    }

    public void onMobDeath(UUID entityUuid, String campId) {
        CampData camp = getCamp(campId);
        if (camp == null || !camp.state.isWaveCombat()) return;

        if (camp.activeEntities.remove(entityUuid)) {
            createOrUpdateHologram(camp);
            updateBossBar(camp);
            if (camp.activeEntities.isEmpty()) {
                onWaveCleared(camp);
            }
        }
    }

    private void onWaveCleared(CampData camp) {
        if (camp.state == CampState.WAVE_1) {
            camp.state = CampState.TRANSITION;
            camp.nextWaveAfterTransition = 2;
            camp.transitionStartMillis = System.currentTimeMillis();
            camp.transitionEndMillis = camp.transitionStartMillis + (config.waveTransitionSeconds * 1000L);
            String msg = config.msgWaveCleared.replace("%wave%", "1");
            notifyNearby(camp.spawnLocation, config.bossbarRadius, msg, Sound.ENTITY_PLAYER_LEVELUP);
            createOrUpdateHologram(camp);
            updateBossBar(camp);
        } else if (camp.state == CampState.WAVE_2) {
            camp.state = CampState.TRANSITION;
            camp.nextWaveAfterTransition = 3;
            camp.transitionStartMillis = System.currentTimeMillis();
            camp.transitionEndMillis = camp.transitionStartMillis + (config.waveTransitionSeconds * 1000L);
            String msg = config.msgWaveCleared.replace("%wave%", "2");
            notifyNearby(camp.spawnLocation, config.bossbarRadius, msg, Sound.ENTITY_PLAYER_LEVELUP);
            createOrUpdateHologram(camp);
            updateBossBar(camp);
        } else if (camp.state == CampState.WAVE_3) {
            unlockChest(camp);
        }
    }

    private void unlockChest(CampData camp) {
        camp.state = CampState.UNLOCKED;
        camp.unlockedAtMillis = System.currentTimeMillis();
        createOrUpdateHologram(camp);
        updateBossBar(camp);

        Location cLoc = camp.chestLocation.clone().add(0.5, 0.5, 0.5);
        World w = cLoc.getWorld();
        if (w != null) {
            w.strikeLightningEffect(cLoc);
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, cLoc, 45, 0.6, 0.8, 0.6, 0.1);
        }

        stopCampMusic(camp);
        String msg = config.msgChestUnlocked.replace("%camp%", camp.displayName);
        notifyNearby(camp.spawnLocation, config.bossbarRadius, msg, Sound.UI_TOAST_CHALLENGE_COMPLETE);
    }

    private void playWave1Intro(CampData camp) {
        if (camp.spawnLocation == null || camp.spawnLocation.getWorld() == null) return;
        Location center = camp.spawnLocation;
        center.getWorld().strikeLightningEffect(center);

        double rSq = config.bossbarRadius * config.bossbarRadius;
        for (Player p : center.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(center) <= rSq) {
                p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_ROAR, 1.0f, 0.7f);
                p.playSound(p.getLocation(), Sound.AMBIENT_CAVE, 1.0f, 0.65f);
            }
        }

        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!camp.state.isActive() || center.getWorld() == null) {
                    cancel();
                    return;
                }
                step++;
                if (step == 1) {
                    for (Player p : center.getWorld().getPlayers()) {
                        if (p.getLocation().distanceSquared(center) <= rSq) {
                            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1.0f, 0.65f);
                            p.playSound(p.getLocation(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 0.9f, 0.75f);
                        }
                    }
                } else if (step == 2) {
                    for (Player p : center.getWorld().getPlayers()) {
                        if (p.getLocation().distanceSquared(center) <= rSq) {
                            p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 0.85f);
                            p.playSound(p.getLocation(), Sound.MUSIC_DISC_PIGSTEP, SoundCategory.RECORDS, 0.75f, 1.0f);
                        }
                    }
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 15L, 20L);
    }

    public void stopCampMusic(CampData camp) {
        if (camp.spawnLocation == null || camp.spawnLocation.getWorld() == null) return;
        double rSq = (config.bossbarRadius + 24.0) * (config.bossbarRadius + 24.0);
        for (Player p : camp.spawnLocation.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(camp.spawnLocation) <= rSq) {
                p.stopSound(Sound.MUSIC_DISC_PIGSTEP, SoundCategory.RECORDS);
            }
        }
    }

    public void sendValeriaActionBar(Player player) {
        if (player == null || !player.isOnline() || config.valeriaDialogue.isEmpty()) return;
        if (activeDialogues.contains(player.getUniqueId())) return;

        activeDialogues.add(player.getUniqueId());
        final List<CampConfig.DialoguePart> parts = new ArrayList<>(config.valeriaDialogue);
        final int charsPerTick = config.valeriaCharsPerTick;
        final Component headPrefix = resolveValeriaHeadPrefix();

        final List<String> coloredTexts = new ArrayList<>(parts.size());
        final List<Integer> visibleLens = new ArrayList<>(parts.size());
        for (CampConfig.DialoguePart part : parts) {
            String colored = TextUtil.color(part.rawText
                    .replace("%player%", player.getName())
                    .replace("%player_name%", player.getName()));
            coloredTexts.add(colored);
            visibleLens.add(TextUtil.countVisibleChars(colored));
        }

        new BukkitRunnable() {
            int partIndex = 0;
            int tickInPart = 0;

            @Override
            public void run() {
                if (!player.isOnline() || partIndex >= parts.size()) {
                    activeDialogues.remove(player.getUniqueId());
                    cancel();
                    return;
                }

                CampConfig.DialoguePart part = parts.get(partIndex);
                String fullColored = coloredTexts.get(partIndex);
                int totalChars = visibleLens.get(partIndex);
                int typingTicks = (int) Math.ceil((double) totalChars / (double) charsPerTick);
                int totalPartTicks = typingTicks + part.holdTicks;

                if (tickInPart == 0) {
                    playSafeSound(player, part.soundName, part.volume, part.pitch);
                }

                int revealedChars = Math.min(totalChars, (tickInPart + 1) * charsPerTick);
                boolean stillTyping = revealedChars < totalChars;

                String sliced = TextUtil.typewriterSlice(fullColored, revealedChars);
                String cursor = stillTyping ? TextUtil.color("&7▌") : "";
                player.sendActionBar(headPrefix.append(TextUtil.fromLegacySection(sliced + cursor)));

                if (stillTyping && (tickInPart % 2 == 0)) {
                    float jitter = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.14f;
                    player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.45f, 1.75f + jitter);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.25f, 1.90f + jitter);
                }

                tickInPart++;
                if (tickInPart >= totalPartTicks) {
                    partIndex++;
                    tickInPart = 0;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private Component resolveValeriaHeadPrefix() {
        if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            try {
                var npc = de.oliver.fancynpcs.api.FancyNpcsPlugin.get().getNpcManager().getNpc("Valeria");
                if (npc != null && npc.getData() != null && npc.getData().getSkinData() != null) {
                    String texVal = npc.getData().getSkinData().getTextureValue();
                    String texSig = npc.getData().getSkinData().getTextureSignature();
                    if (texVal != null && !texVal.isEmpty()) {
                        Class<?> objContentsCls = Class.forName("net.kyori.adventure.text.object.ObjectContents");
                        Class<?> headCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents");
                        Class<?> propCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$ProfileProperty");

                        Object prop = (texSig != null && !texSig.isEmpty())
                                ? headCls.getMethod("property", String.class, String.class, String.class).invoke(null, "textures", texVal, texSig)
                                : headCls.getMethod("property", String.class, String.class).invoke(null, "textures", texVal);

                        Object builder = objContentsCls.getMethod("playerHead").invoke(null);
                        Class<?> builderCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$Builder");
                        builderCls.getMethod("profileProperty", propCls).invoke(builder, prop);
                        builderCls.getMethod("hat", boolean.class).invoke(builder, true);
                        Object builtHead = builderCls.getMethod("build").invoke(builder);

                        Component headComp = (Component) Component.class.getMethod("object", objContentsCls).invoke(null, builtHead);
                        return headComp.append(Component.text(" "));
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("[ThunderCamps] No se pudo construir cabeza de Valeria via ObjectContents: " + t.getMessage());
            }
        }
        return TextUtil.parseMiniSafe(config.valeriaHeadTag);
    }

    private void playSafeSound(Player player, String soundName, float volume, float pitch) {
        if (soundName == null || soundName.isBlank()) return;
        try {
            Sound s = Sound.valueOf(soundName.trim().toUpperCase(Locale.ROOT));
            player.playSound(player.getLocation(), s, volume, pitch);
        } catch (IllegalArgumentException ignored) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, volume, pitch);
        }
    }

    private void sendValeriaActionBarNearby(CampData camp) {
        if (camp.spawnLocation == null || camp.spawnLocation.getWorld() == null) return;
        double rSq = config.bossbarRadius * config.bossbarRadius;
        for (Player p : camp.spawnLocation.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(camp.spawnLocation) <= rSq) {
                sendValeriaActionBar(p);
            }
        }
    }

    public void openRewardGui(CampData camp, Player opener) {
        if (camp == null || opener == null) return;

        if (!camp.lootGenerated) {
            CampRewardHolder holder = new CampRewardHolder(camp.id);
            Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.legacy(config.rewardGuiTitle));
            holder.setInventory(inv);
            camp.rewardInventory = inv;
            camp.rewardSlots.clear();

            List<RewardEntry> table = !camp.customRewards.isEmpty() ? camp.customRewards : config.defaultRewards;
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < inv.getSize(); i++) slots.add(i);
            Collections.shuffle(slots, rng);

            int slotIdx = 0;
            for (RewardEntry entry : table) {
                if (slotIdx >= slots.size()) break;
                if (rng.nextDouble() <= entry.chance) {
                    int amount = rollWeightedAmount(entry, rng);
                    ItemStack display = entry.item.clone();
                    display.setAmount(Math.min(display.getMaxStackSize(), amount));
                    int slot = slots.get(slotIdx++);
                    inv.setItem(slot, display);
                    camp.rewardSlots.put(slot, new RewardSlot(entry, display, amount));
                }
            }
            camp.lootGenerated = true;

            if (!camp.commandsExecuted) {
                camp.commandsExecuted = true;
                List<String> cmds = !camp.customCommands.isEmpty() ? camp.customCommands : config.defaultRewardCommands;
                for (String rawCmd : cmds) {
                    String parsed = rawCmd.replace("%player%", opener.getName());
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
                }
            }
        }

        if (camp.openedByPlayers.add(opener.getUniqueId())) {
            notifyHalloweenCoreChestOpened(opener);
        }

        if (camp.rewardInventory != null) {
            opener.openInventory(camp.rewardInventory);
            opener.playSound(opener.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.9f, 1.1f);
        }
    }

    private int rollWeightedAmount(RewardEntry entry, ThreadLocalRandom rng) {
        if (entry.minAmount >= entry.maxAmount) {
            return entry.minAmount;
        }
        if (entry.weightedDecay >= 0.9999) {
            return rng.nextInt(entry.minAmount, entry.maxAmount + 1);
        }
        int span = entry.maxAmount - entry.minAmount + 1;
        double[] weights = new double[span];
        double total = 0.0;
        double w = 1.0;
        for (int i = 0; i < span; i++) {
            weights[i] = w;
            total += w;
            w *= entry.weightedDecay;
        }
        double r = rng.nextDouble() * total;
        double acc = 0.0;
        for (int i = 0; i < span; i++) {
            acc += weights[i];
            if (r <= acc) {
                return entry.minAmount + i;
            }
        }
        return entry.maxAmount;
    }

    private void notifyHalloweenCoreChestOpened(Player player) {
        if (player == null) return;
        try {
            org.bukkit.plugin.Plugin hc = Bukkit.getPluginManager().getPlugin("ThunderHalloweenCore");
            if (hc == null || !hc.isEnabled()) return;
            Object gm = hc.getClass().getMethod("getGameplayManager").invoke(hc);
            if (gm != null) {
                gm.getClass().getMethod("recordCampChestOpened", Player.class).invoke(gm, player);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("[ThunderCamps] No se pudo registrar cofre en ThunderHalloweenCore: " + t.getMessage());
        }
    }

    public void claimRewardSlot(CampData camp, Player player, int slot) {
        if (camp == null || player == null || camp.rewardInventory == null) return;

        RewardSlot rs = camp.rewardSlots.remove(slot);
        if (rs == null) return;

        // Borrar del GUI antes de entregar para evitar cualquier race condition / dupeo
        camp.rewardInventory.setItem(slot, null);

        if (rs.entry.command != null && !rs.entry.command.isEmpty()) {
            String cmd = rs.entry.command
                    .replace("%player%", player.getName())
                    .replace("%amount%", String.valueOf(rs.amount));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        } else {
            ItemStack give = rs.displayItem.clone();
            var leftover = player.getInventory().addItem(give);
            for (ItemStack extra : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), extra);
            }
        }

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f);

        if (camp.rewardSlots.isEmpty()) {
            camp.emptyAtMillis = System.currentTimeMillis();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.getOpenInventory().getTopInventory().equals(camp.rewardInventory)) {
                    player.closeInventory();
                }
            }, 2L);
        }
    }

    private void validateAndLeashMobs(CampData camp) {
        Iterator<UUID> it = camp.activeEntities.iterator();
        boolean changed = false;

        while (it.hasNext()) {
            UUID uuid = it.next();
            Entity ent = Bukkit.getEntity(uuid);
            if (ent == null || !ent.isValid() || ent.isDead()) {
                it.remove();
                changed = true;
                continue;
            }

            if (ent.getWorld().equals(camp.spawnLocation.getWorld())) {
                double distSq = ent.getLocation().distanceSquared(camp.spawnLocation);
                if (distSq > config.leashRadius * config.leashRadius) {
                    Location safe = MobSpawnerHelper.findSafeSpawnLocation(camp.spawnLocation, config.spawnRadius);
                    ent.teleport(safe);
                }
            }
        }

        if (changed) {
            createOrUpdateHologram(camp);
        }
    }

    public void stopCamp(CampData camp, boolean announceTimeout) {
        stopCamp(camp, announceTimeout, true);
    }

    public void stopCamp(CampData camp, boolean announceTimeout, boolean keepIdleHologram) {
        if (camp == null) return;

        stopCampMusic(camp);

        if (camp.spawnLocation != null && camp.spawnLocation.getWorld() != null) {
            camp.spawnLocation.getChunk().load();
            for (Entity ent : camp.spawnLocation.getWorld().getEntities()) {
                String tag = ent.getPersistentDataContainer().get(campIdKey, PersistentDataType.STRING);
                if (camp.id.equalsIgnoreCase(tag)) {
                    removeEntityAndLinked(ent);
                }
            }
        }
        for (UUID uuid : camp.activeEntities) {
            Entity ent = Bukkit.getEntity(uuid);
            if (ent != null) removeEntityAndLinked(ent);
        }
        camp.activeEntities.clear();
        camp.minibossUuid = null;

        if (!keepIdleHologram) {
            removeAllCampHolograms(camp);
            camp.hologramUuid = null;
        }

        if (camp.bossBar != null) {
            camp.bossBar.removeAll();
            camp.bossBar = null;
        }

        if (camp.chestLocation != null && camp.chestLocation.getWorld() != null) {
            Block b = camp.chestLocation.getBlock();
            if (b.getType() == config.chestMaterial || b.getType() == Material.CHEST || b.getType() == Material.BARREL) {
                if (b.getState() instanceof Container container) {
                    container.getInventory().clear();
                }
                b.setType(Material.AIR, false);
            }
        }

        if (announceTimeout) {
            broadcast(config.msgCampTimeout.replace("%camp%", camp.displayName));
        }

        UUID preservedHolo = keepIdleHologram ? camp.hologramUuid : null;
        camp.resetRuntime();
        camp.hologramUuid = preservedHolo;
        scheduleNextSpawn(camp, System.currentTimeMillis());

        if (keepIdleHologram && camp.isReady()) {
            createOrUpdateHologram(camp);
        }
    }

    private void removeEntityAndLinked(Entity root) {
        if (root == null || root instanceof Player) return;
        Set<UUID> visited = new HashSet<>();
        removeLinkedRecursive(root, visited);
    }

    private void removeLinkedRecursive(Entity ent, Set<UUID> visited) {
        if (ent == null || ent instanceof Player || !visited.add(ent.getUniqueId())) return;
        Entity vehicle = ent.getVehicle();
        List<Entity> passengers = new ArrayList<>(ent.getPassengers());
        ent.remove();
        for (Entity p : passengers) {
            removeLinkedRecursive(p, visited);
        }
        if (vehicle != null) {
            removeLinkedRecursive(vehicle, visited);
        }
    }

    public void cleanupAllActive() {
        for (CampData camp : config.camps.values()) {
            stopCamp(camp, false, false);
        }
    }

    private void removeAllCampHolograms(CampData camp) {
        if (camp.hologramUuid != null) {
            Entity holo = Bukkit.getEntity(camp.hologramUuid);
            if (holo != null) holo.remove();
        }
        if (camp.chestLocation != null && camp.chestLocation.getWorld() != null) {
            Location holoLoc = camp.chestLocation.clone().add(0.5, 1.65, 0.5);
            for (Entity nearby : camp.chestLocation.getWorld().getNearbyEntities(holoLoc, 2.5, 3.5, 2.5)) {
                if (nearby instanceof TextDisplay td) {
                    String tag = td.getPersistentDataContainer().get(hologramKey, PersistentDataType.STRING);
                    if (camp.id.equalsIgnoreCase(tag) || tag == null) {
                        td.remove();
                    }
                }
            }
        }
    }

    public void createOrUpdateHologram(CampData camp) {
        if (camp.chestLocation == null || camp.chestLocation.getWorld() == null) return;

        double yOffset = (camp.state == CampState.IDLE) ? 1.5 : 1.95;
        Location holoLoc = camp.chestLocation.clone().add(0.5, yOffset, 0.5);
        TextDisplay display = null;

        // Buscar primero por UUID en memoria
        if (camp.hologramUuid != null) {
            Entity existing = Bukkit.getEntity(camp.hologramUuid);
            if (existing instanceof TextDisplay td && existing.isValid()) {
                display = td;
            }
        }

        // Buscar entidades TextDisplay cercanas y eliminar cualquier duplicado o remanente sin tag en el mismo punto
        for (Entity nearby : camp.chestLocation.getWorld().getNearbyEntities(holoLoc, 2.5, 3.5, 2.5)) {
            if (nearby instanceof TextDisplay td && td.isValid()) {
                String tag = td.getPersistentDataContainer().get(hologramKey, PersistentDataType.STRING);
                if (camp.id.equalsIgnoreCase(tag)) {
                    if (display == null) {
                        display = td;
                        camp.hologramUuid = td.getUniqueId();
                    } else if (!td.getUniqueId().equals(display.getUniqueId())) {
                        td.remove();
                    }
                } else if (tag == null) {
                    // Eliminar posibles hologramas huerfanos de versiones anteriores en el mismo cofre
                    td.remove();
                }
            }
        }

        if (display == null) {
            display = camp.chestLocation.getWorld().spawn(holoLoc, TextDisplay.class, td -> {
                td.setBillboard(Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(160, 15, 15, 20));
                td.setSeeThrough(false);
                td.setShadowed(true);
                td.getPersistentDataContainer().set(hologramKey, PersistentDataType.STRING, camp.id);
            });
            camp.hologramUuid = display.getUniqueId();
        } else if (display.getLocation().distanceSquared(holoLoc) > 0.02) {
            display.teleport(holoLoc);
        }

        List<String> lines = switch (camp.state) {
            case IDLE -> config.holoIdleLines;
            case WAITING_PLAYER -> config.holoWaitingLines;
            case WAVE_1, WAVE_2 -> config.holoWaveLines;
            case WAVE_3 -> config.holoMinibossLines;
            case TRANSITION -> config.holoTransitionLines;
            case UNLOCKED -> config.holoUnlockedLines;
        };

        String countdown = getFormattedCountdown(camp);
        String bar = getProgressBar(camp);
        String percent = getProgressPercent(camp);
        String remaining = String.valueOf(camp.activeEntities.size());

        float scale = 1.0f;
        boolean hasFondo = false;
        int fondoAlpha = 140;
        boolean hasShadow = true;

        Pattern scalePat = Pattern.compile("(?i)(?:!(?:scale|escala|size|tamano)[:=\\s]+([0-9]+(?:\\.[0-9]+)?)|[\\[<](?:scale|escala|size|tamano)[:=\\s]+([0-9]+(?:\\.[0-9]+)?)[\\]>])");
        Pattern fondoPat = Pattern.compile("(?i)(?:!(?:fondo|bg|background)(?:[:=]([0-9]{1,3}))?|[\\[<](?:fondo|bg|background)(?:[:=]([0-9]{1,3}))?[\\]>])");
        Pattern shadowPat = Pattern.compile("(?i)(?:!(?:sombra|shadow)|[\\[<](?:sombra|shadow)[\\]>])");

        List<String> cleanedLines = new ArrayList<>(lines.size());
        for (String rawLine : lines) {
            String working = rawLine
                    .replace("%camp%", camp.displayName)
                    .replace("%time%", countdown)
                    .replace("%countdown%", countdown)
                    .replace("%bar%", bar)
                    .replace("%progress_bar%", bar)
                    .replace("%percent%", percent)
                    .replace("%state%", camp.state.getLabel())
                    .replace("%remaining%", remaining);

            Matcher sm = scalePat.matcher(working);
            if (sm.find()) {
                String val = sm.group(1) != null ? sm.group(1) : sm.group(2);
                try {
                    scale = Math.max(0.2f, Math.min(5.0f, Float.parseFloat(val)));
                } catch (NumberFormatException ignored) {}
                working = sm.replaceAll("");
            }

            Matcher fm = fondoPat.matcher(working);
            if (fm.find()) {
                hasFondo = true;
                String a = fm.group(1) != null ? fm.group(1) : fm.group(2);
                if (a != null) {
                    try {
                        fondoAlpha = Math.max(0, Math.min(255, Integer.parseInt(a)));
                    } catch (NumberFormatException ignored) {}
                }
                working = fm.replaceAll("");
            }

            Matcher shm = shadowPat.matcher(working);
            if (shm.find()) {
                hasShadow = true;
                working = shm.replaceAll("");
            }

            cleanedLines.add(working.trim());
        }

        display.setBackgroundColor(hasFondo
                ? Color.fromARGB(fondoAlpha, 15, 15, 20)
                : Color.fromARGB(0, 0, 0, 0));
        display.setShadowed(hasShadow);
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new AxisAngle4f(0f, 0f, 0f, 1f),
                new Vector3f(scale, scale, scale),
                new AxisAngle4f(0f, 0f, 0f, 1f)
        ));

        String joined = String.join("\n", cleanedLines);
        display.text(TextUtil.fromLegacySection(TextUtil.color(joined)));
    }

    private void updateBossBar(CampData camp) {
        if (camp.bossBar == null || camp.spawnLocation == null || camp.spawnLocation.getWorld() == null) return;

        String title;
        double progress;
        BarColor color;

        switch (camp.state) {
            case WAITING_PLAYER -> {
                title = "§6⚔ Campamento " + camp.displayName + " §7- §eEsperando jugadores";
                progress = 1.0;
                color = BarColor.YELLOW;
            }
            case WAVE_1, WAVE_2 -> {
                title = "§c⚔ " + camp.displayName + " §8| §e" + camp.state.getLabel() + " §7(§f" + camp.activeEntities.size() + " restantes§7)";
                progress = Math.max(0.0, Math.min(1.0, (double) camp.activeEntities.size() / Math.max(1, camp.totalWaveMobs)));
                color = BarColor.RED;
            }
            case WAVE_3 -> {
                Entity mb = (camp.minibossUuid != null) ? Bukkit.getEntity(camp.minibossUuid) : null;
                if (mb instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                    AttributeInstance maxAttr = living.getAttribute(Attribute.GENERIC_MAX_HEALTH);
                    double maxHp = (maxAttr != null) ? maxAttr.getValue() : 100.0;
                    double hp = Math.max(0.0, living.getHealth());
                    String bossName = (living.getCustomName() != null && !living.getCustomName().isEmpty())
                            ? living.getCustomName()
                            : "§cMini Jefe";
                    title = "§4☠ " + bossName + " §7(§c" + (int) Math.ceil(hp) + "§7/§c" + (int) Math.ceil(maxHp) + " ❤§7)";
                    progress = Math.max(0.0, Math.min(1.0, hp / Math.max(1.0, maxHp)));
                } else {
                    title = "§4☠ " + camp.displayName + " §8| §cMINI JEFE §7(§f" + camp.activeEntities.size() + " restantes§7)";
                    progress = Math.max(0.0, Math.min(1.0, (double) camp.activeEntities.size() / Math.max(1, camp.totalWaveMobs)));
                }
                color = BarColor.PURPLE;
            }
            case TRANSITION -> {
                long total = Math.max(1L, camp.transitionEndMillis - camp.transitionStartMillis);
                long elapsed = Math.max(0L, System.currentTimeMillis() - camp.transitionStartMillis);
                title = "§e⏳ " + camp.displayName + " §7- Cargando Horda " + camp.nextWaveAfterTransition + "/3...";
                progress = Math.max(0.0, Math.min(1.0, (double) elapsed / total));
                color = BarColor.YELLOW;
            }
            case UNLOCKED -> {
                title = "§a🔓 ¡Campamento " + camp.displayName + " completado! Abre el cofre";
                progress = 1.0;
                color = BarColor.GREEN;
            }
            default -> {
                return;
            }
        }

        camp.bossBar.setTitle(title);
        camp.bossBar.setProgress(progress);
        camp.bossBar.setColor(color);

        double radiusSq = config.bossbarRadius * config.bossbarRadius;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().equals(camp.spawnLocation.getWorld())
                    && p.getLocation().distanceSquared(camp.spawnLocation) <= radiusSq) {
                if (!camp.bossBar.getPlayers().contains(p)) {
                    camp.bossBar.addPlayer(p);
                }
            } else {
                camp.bossBar.removePlayer(p);
            }
        }
    }

    private boolean hasPlayerNearby(Location center, double radius) {
        if (center == null || center.getWorld() == null) return false;
        double rSq = radius * radius;
        for (Player p : center.getWorld().getPlayers()) {
            if (!p.isDead() && p.getGameMode() != org.bukkit.GameMode.SPECTATOR
                    && p.getLocation().distanceSquared(center) <= rSq) {
                return true;
            }
        }
        return false;
    }

    private void spawnAmbientChestParticles(Location chestLoc, Particle particle) {
        if (chestLoc == null || chestLoc.getWorld() == null) return;
        Location pLoc = chestLoc.clone().add(0.5, 0.8, 0.5);
        chestLoc.getWorld().spawnParticle(particle, pLoc, 4, 0.35, 0.35, 0.35, 0.01);
    }

    private void broadcast(String rawMsg) {
        // Mensajes al chat deshabilitados por diseño (inmersión via ActionBar/BossBar/Holograma)
    }

    private void notifyNearby(Location center, double radius, String rawMsg, Sound sound) {
        if (center == null || center.getWorld() == null || sound == null) return;
        double rSq = radius * radius;
        for (Player p : center.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(center) <= rSq) {
                p.playSound(p.getLocation(), sound, 1.0f, 1.0f);
            }
        }
    }
}
