package com.thundermc.jobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JobManager {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final int[][] BATTERY_YELLOW_STOPS = {
            {255, 165, 0},
            {255, 220, 0},
            {255, 252, 145},
            {255, 220, 0}
    };
    private static final int[][] ELECTRIC_STOPS = {
            {255, 145, 0},
            {255, 200, 0},
            {255, 245, 60},
            {255, 255, 195},
            {255, 185, 0}
    };
    private static final TextColor EMPTY_BAR_COLOR = TextColor.color(170, 170, 170);
    private static final Component HUD_FLOW_ICON = MM.deserialize("<dark_gray> | </dark_gray><white>\uEC70 </white>");
    private static final Component HUD_FLOW_PRE_BAR = MM.deserialize("<dark_gray> | </dark_gray><white>\uEC70 Flowstate </white><dark_gray>[</dark_gray>");

    private static final ThreadLocal<DecimalFormat> MONEY_FORMAT = ThreadLocal.withInitial(() -> {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        return new DecimalFormat("#,##0", symbols);
    });

    private final ThunderJobsPlugin plugin;
    private final VaultHook vaultHook;
    private final File dataFile;
    private final Object saveLock = new Object();

    private final Map<UUID, PlayerJobData> playerData = new ConcurrentHashMap<>();
    private final Map<UUID, BossBar> activeBossBars = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCoinSoundAt = new ConcurrentHashMap<>();
    private final Map<String, Component> hudPrefixCache = new ConcurrentHashMap<>();
    private final CoinEffectManager coinEffectManager;

    // Config caches per JobType (eliminates repeated YAML lookups)
    private final Map<JobType, String> jobDisplayNames = new EnumMap<>(JobType.class);
    private final Map<JobType, String> jobSymbols = new EnumMap<>(JobType.class);
    private final Map<JobType, Material> jobIcons = new EnumMap<>(JobType.class);
    private final Map<JobType, BarColor> jobBossBarColors = new EnumMap<>(JobType.class);

    // Cached 2-hour special order
    private volatile long cachedSpecialOrderBlock = -1L;
    private volatile Material cachedSpecialOrder = null;

    private String coinSound;
    private float coinSoundVolume;

    // Tablas de pago por trabajo
    private final Map<Material, Double> minerBlocks = new EnumMap<>(Material.class);
    private final Map<EntityType, Double> hunterMobs = new EnumMap<>(EntityType.class);
    private final Map<Material, Double> artisanCrops = new EnumMap<>(Material.class);
    private final Map<Material, Double> artisanCrafts = new EnumMap<>(Material.class);
    private double artisanBrewPerPotion;

    // Configuración económica y anti-exploit
    private double dailyLimit;
    private LocalTime resetTime;
    private String resetTimeText;
    private boolean streakEnabled;
    private double bonusPerDay;
    private double maxBonus;
    private List<String> dailyCompleteCommands;

    private boolean ignorePlayerPlacedBlocks;
    private boolean ignoreSilkTouch;
    private boolean ignoreSpawnerMobs;
    private double minMobDamageRatio;
    private boolean ignoreCreative;

    private String displayMode;
    private boolean bossBarFeatureEnabled;
    private String guiTitle;

    public JobManager(ThunderJobsPlugin plugin, VaultHook vaultHook) {
        this.plugin = plugin;
        this.vaultHook = vaultHook;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.coinEffectManager = new CoinEffectManager(plugin);

        loadConfig();
        loadData();
    }

    public void loadConfig() {
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();
        hudPrefixCache.clear();
        cachedSpecialOrderBlock = -1L;

        dailyLimit = Math.max(1.0, cfg.getDouble("economy.daily-limit", 5000.0));
        coinSound = cfg.getString("economy.coin-sound", "thundermc_sb:coins_gain");
        coinSoundVolume = (float) cfg.getDouble("economy.coin-sound-volume", 0.5);
        resetTimeText = cfg.getString("economy.reset-time", "04:00");
        try {
            resetTime = LocalTime.parse(resetTimeText, DateTimeFormatter.ofPattern("H:mm"));
        } catch (Exception e) {
            resetTime = LocalTime.of(4, 0);
            resetTimeText = "04:00";
        }

        streakEnabled = cfg.getBoolean("streak.enabled", true);
        bonusPerDay = Math.max(0.0, cfg.getDouble("streak.bonus-per-day", 0.05));
        maxBonus = Math.max(0.0, cfg.getDouble("streak.max-bonus", 0.25));
        dailyCompleteCommands = cfg.getStringList("streak.daily-complete-commands");

        ignorePlayerPlacedBlocks = cfg.getBoolean("anti-exploit.ignore-player-placed-blocks", true);
        ignoreSilkTouch = cfg.getBoolean("anti-exploit.ignore-silk-touch", true);
        ignoreSpawnerMobs = cfg.getBoolean("anti-exploit.ignore-spawner-mobs", true);
        minMobDamageRatio = cfg.getDouble("anti-exploit.min-mob-damage-ratio", 0.50);
        ignoreCreative = cfg.getBoolean("anti-exploit.ignore-creative", true);

        displayMode = cfg.getString("bossbar.display-mode", "ACTIONBAR").trim().toUpperCase(Locale.ROOT);
        bossBarFeatureEnabled = cfg.getBoolean("bossbar.enabled", true);
        guiTitle = cfg.getString("gui.title", "&0&l|&r &0Trabajos ▶ &6ThunderMC");

        for (JobType type : JobType.values()) {
            jobDisplayNames.put(type, cfg.getString("jobs." + type.getId() + ".display-name", type.getDefaultDisplayName()));
            jobSymbols.put(type, cfg.getString("jobs." + type.getId() + ".symbol", ""));
            Material mat = Material.matchMaterial(cfg.getString("jobs." + type.getId() + ".icon", "PAPER"));
            jobIcons.put(type, mat != null ? mat : Material.PAPER);
            String colName = cfg.getString("jobs." + type.getId() + ".bossbar-color", "YELLOW");
            try {
                jobBossBarColors.put(type, BarColor.valueOf(colName.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                jobBossBarColors.put(type, BarColor.YELLOW);
            }
        }

        minerBlocks.clear();
        loadMaterialMap(cfg.getConfigurationSection("jobs.minero.blocks"), minerBlocks);

        hunterMobs.clear();
        ConfigurationSection mobSec = cfg.getConfigurationSection("jobs.cazador.mobs");
        if (mobSec != null) {
            for (String key : mobSec.getKeys(false)) {
                try {
                    EntityType type = EntityType.valueOf(key.trim().toUpperCase(Locale.ROOT));
                    double val = mobSec.getDouble(key, 0.0);
                    if (val > 0) hunterMobs.put(type, val);
                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning("Entidad inválida en cazador.mobs: " + key);
                }
            }
        }

        artisanCrops.clear();
        loadMaterialMap(cfg.getConfigurationSection("jobs.artesano.crops"), artisanCrops);

        artisanCrafts.clear();
        loadMaterialMap(cfg.getConfigurationSection("jobs.artesano.crafts"), artisanCrafts);
        // Protección extra contra dupe reversible incluso en configs viejas
        artisanCrafts.remove(Material.IRON_INGOT);
        artisanCrafts.remove(Material.NETHERITE_INGOT);

        artisanBrewPerPotion = Math.max(0.0, cfg.getDouble("jobs.artesano.brew-per-potion", 18.0));

        for (Player online : Bukkit.getOnlinePlayers()) {
            updateBossBar(online);
        }
    }

    private void loadMaterialMap(ConfigurationSection sec, Map<Material, Double> target) {
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            Material mat = Material.matchMaterial(key.trim().toUpperCase(Locale.ROOT));
            if (mat == null) {
                plugin.getLogger().warning("Material inválido en config.yml: " + key);
                continue;
            }
            double val = sec.getDouble(key, 0.0);
            if (val > 0) target.put(mat, val);
        }
    }

    public LocalDate getCurrentCycleDate() {
        LocalDateTime now = LocalDateTime.now();
        if (now.toLocalTime().isBefore(resetTime)) {
            return now.toLocalDate().minusDays(1);
        }
        return now.toLocalDate();
    }

    /**
     * Consulta segura desde hilo Netty (sin mutación ni computeIfAbsent).
     */
    public boolean isPlayerBoostActive(UUID uuid) {
        if (uuid == null) return false;
        PlayerJobData data = playerData.get(uuid);
        return data != null && data.isBoostActive();
    }

    /**
     * Obtiene datos existentes sin crear entradas vacías para jugadores sin trabajo.
     */
    public PlayerJobData getDataIfPresent(UUID uuid) {
        PlayerJobData data = playerData.get(uuid);
        if (data != null) {
            ensureCycle(data, getCurrentCycleDate());
        }
        return data;
    }

    public PlayerJobData getData(UUID uuid) {
        LocalDate cycle = getCurrentCycleDate();
        PlayerJobData data = playerData.computeIfAbsent(uuid, id -> new PlayerJobData(cycle));
        ensureCycle(data, cycle);
        return data;
    }

    private void ensureCycle(PlayerJobData data, LocalDate currentCycle) {
        if (data.getCycleDate() == null || !data.getCycleDate().equals(currentCycle)) {
            data.setCycleDate(currentCycle);
            data.resetAllDailyEarned();

            if (data.getLastCompletedDate() != null) {
                LocalDate yesterday = currentCycle.minusDays(1);
                if (data.getLastCompletedDate().isBefore(yesterday)) {
                    data.setStreak(0);
                }
            }
        }
    }

    public void onPlayerQuit(Player player) {
        UUID uuid = player.getUniqueId();
        removeBossBar(player);
        lastCoinSoundAt.remove(uuid);
        coinEffectManager.clearPlayer(uuid);
        // Evitar retener registros completamente vacíos en RAM
        PlayerJobData data = playerData.get(uuid);
        if (data != null && !data.hasPersistentProgress()) {
            playerData.remove(uuid, data);
        }
    }

    public static String color(String text) {
        if (text == null) return "";
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            matcher.appendReplacement(sb, net.md_5.bungee.api.ChatColor.of("#" + hex).toString());
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public void setJob(Player player, JobType job) {
        PlayerJobData data = getData(player.getUniqueId());
        data.setActiveJob(job);
        if (job == null) {
            removeBossBar(player);
            player.sendMessage(color("&6&lTRABAJOS &8| &7Has salido de tu trabajo actual."));
        } else {
            sendProgressHud(player);
            player.sendMessage(color("&6&lTRABAJOS &8| &7Ahora trabajas de &e" + getJobDisplayName(job) + "&7."));
        }
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.1f);
    }

    public boolean toggleBossBar(Player player) {
        PlayerJobData data = getData(player.getUniqueId());
        boolean next = !data.isBossBarEnabled();
        data.setBossBarEnabled(next);
        if (next) {
            updateBossBar(player);
        } else {
            removeBossBar(player);
        }
        return next;
    }

    public boolean grantMasteryReward(Player player, double money, int vanillaXp) {
        if (player == null || !player.isOnline()) return false;
        if (money > 0 && vaultHook.isAvailable()) {
            if (!vaultHook.deposit(player, money)) {
                return false;
            }
        }
        if (vanillaXp > 0) {
            player.giveExp(vanillaXp);
        }
        return true;
    }

    public double pay(Player player, JobType requiredJob, double baseAmount) {
        return pay(player, requiredJob, baseAmount, null, 1.0, null);
    }

    public double pay(Player player, JobType requiredJob, double baseAmount, Location effectOrigin) {
        return pay(player, requiredJob, baseAmount, effectOrigin, 1.0, null);
    }

    private static final long BOOST_DURATION_MS = 30000L;
    private static final double ENERGY_PER_ACTION = 0.50;

    public boolean hasReachedDailyLimit(PlayerJobData data) {
        return data == null || hasReachedDailyLimit(data, data.getActiveJob());
    }

    public boolean hasReachedDailyLimit(PlayerJobData data, JobType job) {
        return data == null || job == null || (dailyLimit - data.getDailyEarned(job)) <= 0.001;
    }

    public double pay(Player player, JobType requiredJob, double baseAmount, Location effectOrigin, double specialMultiplier, String specialTag) {
        if (baseAmount <= 0 || player == null || !player.isOnline()) return 0.0;
        PlayerJobData data = getData(player.getUniqueId());
        if (data.getActiveJob() != requiredJob) return 0.0;

        double remaining = dailyLimit - data.getDailyEarned(requiredJob);

        if (remaining <= 0.001) {
            double postLimitXp = Math.max(1.0, baseAmount * 0.50) * specialMultiplier;
            addMasteryXp(player, data, requiredJob, postLimitXp);
            if (!data.isLimitNotifiedToday(requiredJob)) {
                data.setLimitNotifiedToday(requiredJob, true);
                player.sendMessage(color(
                        "&a&lTRABAJOS &8| &7Has alcanzado tu tope diario de &e$" + formatMoney(dailyLimit)
                                + " &7en &f" + getJobDisplayName(requiredJob) + "&7. Sigues ganando &bPO&7 hasta las &f" + resetTimeText + "&7."));
            }
            sendProgressHud(player);
            if (effectOrigin != null) {
                coinEffectManager.spawnCoinBurst(player, effectOrigin, formatMoney(postLimitXp),
                        CoinEffectManager.BurstStyle.POST_LIMIT, null);
            }
            return 0.0;
        }

        // 2. Barra de Energía (0..100%) -> Activa 30s de Flowstate x1.50
        Location pLoc = player.getLocation();
        boolean justActivatedBoost = data.addEnergy(ENERGY_PER_ACTION, pLoc.getX(), pLoc.getZ(), pLoc.getYaw(), pLoc.getPitch(), BOOST_DURATION_MS);
        if (justActivatedBoost) {
            data.setBoostVisualActive(true);
            coinEffectManager.playBoostActivated(player);
            player.updateInventory();
        }
        boolean boostActive = data.isBoostActive();
        double boostMult = boostActive ? 1.50 : 1.0;

        // 3. Golpe Crítico de Monedas (7% base, 12% durante Flowstate)
        double critChance = boostActive ? 0.12 : 0.07;
        boolean isSpecial = specialMultiplier > 1.01;
        boolean isCrit = !isSpecial && ThreadLocalRandom.current().nextDouble() < critChance;
        double critMult = isCrit ? 2.0 : 1.0;

        // 4. Puntos de Oficio (PO)
        double xpGain = Math.max(1.0, baseAmount * 0.50) * specialMultiplier * boostMult * (isCrit ? 1.5 : 1.0);
        addMasteryXp(player, data, requiredJob, xpGain);

        double multiplier = 1.0;
        if (streakEnabled && data.getStreak() > 0) {
            multiplier += Math.min(maxBonus, data.getStreak() * bonusPerDay);
        }

        double rawPayout = baseAmount * multiplier * boostMult * critMult * specialMultiplier;
        double actualPayout = Math.min(remaining, rawPayout);
        if (actualPayout <= 0) return 0.0;

        vaultHook.deposit(player, actualPayout);
        if (coinSound != null && !coinSound.isEmpty() && coinSoundVolume > 0f) {
            long now = System.currentTimeMillis();
            Long prev = lastCoinSoundAt.get(player.getUniqueId());
            if (prev == null || (now - prev) >= 120L) {
                lastCoinSoundAt.put(player.getUniqueId(), now);
                float pitch = isCrit ? 1.25f : (isSpecial ? 1.15f : (boostActive ? 1.1f : 1.0f));
                player.playSound(pLoc, coinSound, coinSoundVolume, pitch);
            }
        }
        data.addDailyEarned(requiredJob, actualPayout);
        data.setLastPayout(actualPayout);
        data.addRecentGain(actualPayout, 3000L);

        if (dailyLimit - data.getDailyEarned(requiredJob) <= 0.001) {
            data.setDailyEarned(requiredJob, dailyLimit);
            onDailyLimitCompleted(player, data, requiredJob);
        }

        sendProgressHud(player);
        if (effectOrigin != null) {
            CoinEffectManager.BurstStyle style = isSpecial
                    ? CoinEffectManager.BurstStyle.SPECIAL
                    : (isCrit ? CoinEffectManager.BurstStyle.CRITICAL : CoinEffectManager.BurstStyle.NORMAL);
            String extraLabel = specialTag;
            if (extraLabel == null && boostActive) {
                extraLabel = "<#FF8C00>🔥x1.5</#FF8C00>";
            }
            coinEffectManager.spawnCoinBurst(player, effectOrigin, formatMoney(actualPayout), style, extraLabel);
        }
        return actualPayout;
    }

    public void addMasteryXp(Player player, PlayerJobData data, JobType job, double amount) {
        if (!Double.isFinite(amount) || amount <= 0 || job == null) return;
        int prevLevel = data.getMasteryLevel(job);
        int level = prevLevel;
        double xp = data.getMasteryXp(job) + amount;
        if (!Double.isFinite(xp)) return;
        boolean leveledUp = false;

        while (level < 10) {
            double required = PlayerJobData.getXpRequiredForLevel(level);
            if (xp < required) break;
            xp -= required;
            level++;
            leveledUp = true;
        }

        data.setMasteryLevel(job, level);

        if (leveledUp && player != null && player.isOnline()) {
            coinEffectManager.playMasteryLevelUp(player, job, getJobDisplayName(job), level);
            if (prevLevel < 10 && level >= 10) {
                Bukkit.broadcastMessage(color("&6&lMAESTRÍA FINAL &8| &e" + player.getName()
                        + " &fha alcanzado la maestría &f" + PlayerJobData.getRankSymbol(10) + " &#9B5DE5Amatista &fen &e" + getJobDisplayName(job) + "&f!"));
            }
            player.sendMessage(color("&e&lRECOMPENSA DISPONIBLE &8| &fTienes un cofre por reclamar en &e/trabajos &f(" + getJobDisplayName(job) + ")!"));
        }

        if (level >= 10) {
            int step = data.getAmethystStep(job);
            int clears = data.getAmethystClears(job);
            int guard = 0;
            while (guard++ < 30 && xp >= PlayerJobData.getAmethystStepXpRequired(step)) {
                double stepReq = PlayerJobData.getAmethystStepXpRequired(step);
                xp -= stepReq;
                data.markAmethystStepReady(job, step);
                if (player != null && player.isOnline()) {
                    coinEffectManager.playMasteryLevelUp(player, job, getJobDisplayName(job), 11);
                    player.sendMessage(color("&d&lCAMINO AMATISTA (" + (step + 1) + "/3) &8| &f¡Cofre disponible para reclamar en &e/trabajos&f!"));
                }
                step++;
                if (step >= 3) {
                    step = 0;
                    clears++;
                    if (player != null && player.isOnline()) {
                        player.sendMessage(color("&d&l✦ CAMINO AMATISTA COMPLETADO &8| &f¡Los 3 objetivos se han reiniciado para volver a farmear!"));
                    }
                }
            }
            data.setAmethystStep(job, step);
            data.setAmethystClears(job, clears);
        }

        data.setMasteryXp(job, xp);
    }

    public CoinEffectManager getCoinEffectManager() {
        return coinEffectManager;
    }

    public Material getArtisanSpecialOrder() {
        long block = Instant.now().getEpochSecond() / 7200L;
        if (block == cachedSpecialOrderBlock && cachedSpecialOrder != null) {
            return cachedSpecialOrder;
        }
        List<Material> pool = new ArrayList<>(artisanCrafts.size() + artisanCrops.size());
        pool.addAll(artisanCrafts.keySet());
        pool.addAll(artisanCrops.keySet());
        if (pool.isEmpty()) return null;
        int idx = (int) ((block * 7L + 3L) % pool.size());
        cachedSpecialOrder = pool.get(idx);
        cachedSpecialOrderBlock = block;
        return cachedSpecialOrder;
    }

    public double getAutoSmeltChance(int level) {
        return Math.min(0.35, Math.max(0, level - 1) * (0.35 / 8.0));
    }

    public double getBonusOrbChance(int level) {
        return Math.min(0.50, Math.max(0, level - 1) * (0.50 / 8.0));
    }

    public double getDoubleCraftChance(int level) {
        return Math.min(0.25, Math.max(0, level - 1) * (0.25 / 8.0));
    }

    public int getWorkersCount(JobType job) {
        if (job == null) return 0;
        int count = 0;
        for (PlayerJobData d : playerData.values()) {
            if (d.getActiveJob() == job) {
                count++;
            }
        }
        return count;
    }

    public void showSubtitle(Player player, String titleMm, String subtitleMm) {
        if (player == null || !player.isOnline()) return;
        Component title = (titleMm == null || titleMm.isEmpty()) ? Component.empty() : MM.deserialize(titleMm);
        Component sub = (subtitleMm == null || subtitleMm.isEmpty()) ? Component.empty() : MM.deserialize(subtitleMm);
        player.showTitle(Title.title(
                title,
                sub,
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(350))
        ));
    }

    public void cleanupEffects() {
        coinEffectManager.cleanupAll();
    }

    private void onDailyLimitCompleted(Player player, PlayerJobData data, JobType job) {
        LocalDate cycle = getCurrentCycleDate();
        boolean firstTimeToday = data.getLastCompletedDate() == null || !data.getLastCompletedDate().equals(cycle);
        data.setLimitNotifiedToday(job, true);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);

        if (firstTimeToday) {
            if (streakEnabled) {
                if (data.getLastCompletedDate() != null && data.getLastCompletedDate().equals(cycle.minusDays(1))) {
                    data.setStreak(data.getStreak() + 1);
                } else {
                    data.setStreak(1);
                }
            }
            data.setLastCompletedDate(cycle);

            player.sendMessage(color(
                    "&a&l✔ JORNADA COMPLETADA &8| &7Alcanzaste tu máximo diario de &e$" + formatMoney(dailyLimit)
                            + " &7en &f" + getJobDisplayName(job) + "&7. &6Racha actual: &e" + data.getStreak() + " día(s)&7."));

            for (String cmd : dailyCompleteCommands) {
                if (cmd != null && !cmd.isBlank()) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
                }
            }
        } else {
            player.sendMessage(color(
                    "&a&l✔ TOPE DE OFICIO COMPLETADO &8| &7Alcanzaste los &e$" + formatMoney(dailyLimit)
                            + " &7en &f" + getJobDisplayName(job) + "&7. Sigues ganando &bPO&7 hasta las &f" + resetTimeText + "&7."));
        }
    }

    private static final float[] ELECTRO_ARP_PITCHES = {
            0.79f, 1.19f, 1.41f, 1.59f,
            0.94f, 1.41f, 1.59f, 1.89f,
            0.89f, 1.33f, 1.59f, 1.78f,
            1.06f, 1.41f, 1.78f, 2.00f
    };

    public void tickStableActionBar(Player player, int tickStep) {
        if (player == null || !player.isOnline()) return;
        PlayerJobData data = getDataIfPresent(player.getUniqueId());
        if (data == null || data.getActiveJob() == null) return;

        boolean fullSecond = (tickStep % 10 == 0);
        boolean batteryAnimTick = (tickStep % 2 == 0) && data.getEnergy() > 0.0;
        boolean boostActive = data.isBoostActive();
        if (data.isBoostVisualActive() && !boostActive) {
            data.setBoostVisualActive(false);
            player.updateInventory();
        }
        if (!boostActive && !fullSecond && !batteryAnimTick) return;

        if (boostActive) {
            playElectroshockStep(player, tickStep);
        }
        sendProgressHud(player);
    }

    private void playElectroshockStep(Player player, int tickStep) {
        int step = Math.floorMod(tickStep, ELECTRO_ARP_PITCHES.length);
        Location loc = player.getLocation();
        player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BIT, SoundCategory.RECORDS, 0.70f, ELECTRO_ARP_PITCHES[step]);
        if (step % 4 == 0) {
            player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.RECORDS, 0.65f, 1.1f);
        } else if (step % 2 == 1) {
            player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.RECORDS, 0.45f, 1.6f);
        }
    }

    public void sendProgressHud(Player player) {
        if (!bossBarFeatureEnabled) {
            removeBossBar(player);
            return;
        }
        PlayerJobData data = getDataIfPresent(player.getUniqueId());
        if (data == null || data.getActiveJob() == null) {
            removeBossBar(player);
            return;
        }
        if ("ACTIONBAR".equals(displayMode) || "BOTH".equals(displayMode)) {
            player.sendActionBar(formatHudComponent(data));
        }
        if (data.isBossBarEnabled() && ("BOSSBAR".equals(displayMode) || "BOTH".equals(displayMode))) {
            updateBossBarInternal(player, data, formatHudText(data));
        } else {
            removeBossBar(player);
        }
    }

    public void updateBossBar(Player player) {
        if (!bossBarFeatureEnabled) {
            removeBossBar(player);
            return;
        }
        PlayerJobData data = getDataIfPresent(player.getUniqueId());
        if (data == null || data.getActiveJob() == null || !data.isBossBarEnabled()) {
            removeBossBar(player);
            return;
        }
        if ("BOSSBAR".equals(displayMode) || "BOTH".equals(displayMode)) {
            updateBossBarInternal(player, data, formatHudText(data));
        } else {
            removeBossBar(player);
        }
    }

    private String buildRawHudText(PlayerJobData data) {
        JobType job = data.getActiveJob();
        int grade = data.getMasteryLevel(job);
        String sym = PlayerJobData.getRankSymbol(grade);
        String cStart = PlayerJobData.getRankColorStart(grade);
        String rankRoman = PlayerJobData.formatRankAndRoman(grade);

        String jobSprite = getJobSprite(job);
        String left = "&f" + jobSprite + " &f" + getJobDisplayName(job)
                + " &8[&f" + sym + " &" + cStart + rankRoman + "&8]";
        if (hasReachedDailyLimit(data)) {
            return left;
        }
        double eRatio = Math.max(0.0, Math.min(1.0, data.getEnergy() / 100.0));
        String eBar = buildColoredBar(eRatio, 8, "&e|", "&7|");
        return left + " &8| &fFlowstate &8[" + eBar + "&8] &7" + Math.round(data.getEnergy()) + "%";
    }

    private String buildColoredBar(double ratio, int length, String filledChar, String emptyChar) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * length);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(i < filled ? filledChar : emptyChar);
        }
        return sb.toString();
    }

    private String formatHudText(PlayerJobData data) {
        return color(buildRawHudText(data));
    }

    private Component getCachedHudPrefix(JobType job, int grade) {
        String key = job.name() + ":" + grade;
        return hudPrefixCache.computeIfAbsent(key, k -> {
            String sym = PlayerJobData.getRankSymbol(grade);
            String cStart = PlayerJobData.getRankColorStart(grade);
            String rankRoman = PlayerJobData.formatRankAndRoman(grade);
            String jobSprite = getJobSprite(job);
            return MM.deserialize("<white>" + jobSprite + " " + getJobDisplayName(job)
                    + "</white> <dark_gray>[</dark_gray><white>" + sym + " </white><" + cStart + ">"
                    + rankRoman + "</" + cStart + "><dark_gray>]</dark_gray>");
        });
    }

    private Component formatHudComponent(PlayerJobData data) {
        JobType job = data.getActiveJob();
        int grade = data.getMasteryLevel(job);
        Component left = getCachedHudPrefix(job, grade);

        if (data.isBoostActive()) {
            long remSec = (data.getBoostRemainingMs() + 999L) / 1000L;
            Component electricBoost = buildAnimatedElectricComponent("Flowstate x1.5");
            Component suffix = Component.text(" (" + remSec + "s)", EMPTY_BAR_COLOR);
            return left.append(HUD_FLOW_ICON).append(electricBoost).append(suffix);
        }

        if (hasReachedDailyLimit(data)) {
            return left;
        }

        double eRatio = Math.max(0.0, Math.min(1.0, data.getEnergy() / 100.0));
        Component animatedBattery = buildAnimatedBatteryComponent(eRatio, 8);
        Component postBar = Component.text("]", TextColor.color(85, 85, 85))
                .append(Component.text(" " + Math.round(data.getEnergy()) + "%", EMPTY_BAR_COLOR));
        return left.append(HUD_FLOW_PRE_BAR).append(animatedBattery).append(postBar);
    }

    private Component buildAnimatedBatteryComponent(double ratio, int length) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * length);
        double offset = (System.currentTimeMillis() % 900L) / 900.0;
        var builder = Component.text();
        for (int i = 0; i < length; i++) {
            if (i < filled) {
                double t = ((i / (double) length) - offset) % 1.0;
                if (t < 0) t += 1.0;
                double scaled = t * BATTERY_YELLOW_STOPS.length;
                int s0 = ((int) Math.floor(scaled)) % BATTERY_YELLOW_STOPS.length;
                int s1 = (s0 + 1) % BATTERY_YELLOW_STOPS.length;
                double frac = scaled - Math.floor(scaled);
                int r = (int) Math.round(BATTERY_YELLOW_STOPS[s0][0] + (BATTERY_YELLOW_STOPS[s1][0] - BATTERY_YELLOW_STOPS[s0][0]) * frac);
                int g = (int) Math.round(BATTERY_YELLOW_STOPS[s0][1] + (BATTERY_YELLOW_STOPS[s1][1] - BATTERY_YELLOW_STOPS[s0][1]) * frac);
                int b = (int) Math.round(BATTERY_YELLOW_STOPS[s0][2] + (BATTERY_YELLOW_STOPS[s1][2] - BATTERY_YELLOW_STOPS[s0][2]) * frac);
                builder.append(Component.text("|", TextColor.color(r, g, b)));
            } else {
                builder.append(Component.text("|", EMPTY_BAR_COLOR));
            }
        }
        return builder.build();
    }

    private Component buildAnimatedElectricComponent(String text) {
        double offset = (System.currentTimeMillis() % 850L) / 850.0;
        var builder = Component.text();
        int idx = 0;
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int charCount = Character.charCount(cp);
            String ch = text.substring(i, i + charCount);

            double t = ((idx / 10.0) - offset) % 1.0;
            if (t < 0) t += 1.0;

            double scaled = t * ELECTRIC_STOPS.length;
            int s0 = ((int) Math.floor(scaled)) % ELECTRIC_STOPS.length;
            int s1 = (s0 + 1) % ELECTRIC_STOPS.length;
            double frac = scaled - Math.floor(scaled);

            int r = (int) Math.round(ELECTRIC_STOPS[s0][0] + (ELECTRIC_STOPS[s1][0] - ELECTRIC_STOPS[s0][0]) * frac);
            int g = (int) Math.round(ELECTRIC_STOPS[s0][1] + (ELECTRIC_STOPS[s1][1] - ELECTRIC_STOPS[s0][1]) * frac);
            int b = (int) Math.round(ELECTRIC_STOPS[s0][2] + (ELECTRIC_STOPS[s1][2] - ELECTRIC_STOPS[s0][2]) * frac);

            builder.append(Component.text(ch, TextColor.color(r, g, b)));
            i += charCount;
            idx++;
        }
        return builder.build();
    }

    private void updateBossBarInternal(Player player, PlayerJobData data, String title) {
        double earned = data.getDailyEarned();
        double remaining = Math.max(0.0, dailyLimit - earned);
        double progress = Math.max(0.0, Math.min(1.0, earned / dailyLimit));
        boolean completed = remaining <= 0.001;

        BarColor barColor = completed ? BarColor.GREEN : getJobBossBarColor(data.getActiveJob());

        BossBar bar = activeBossBars.computeIfAbsent(player.getUniqueId(), id -> {
            BossBar created = Bukkit.createBossBar(title, barColor, BarStyle.SOLID);
            created.addPlayer(player);
            return created;
        });

        bar.setTitle(title);
        bar.setProgress(progress);
        bar.setColor(barColor);
        if (!bar.getPlayers().contains(player)) {
            bar.addPlayer(player);
        }
    }

    public void removeBossBar(Player player) {
        BossBar bar = activeBossBars.remove(player.getUniqueId());
        if (bar != null) {
            bar.removePlayer(player);
        }
    }

    public void resetPlayerDaily(UUID uuid) {
        PlayerJobData data = getData(uuid);
        data.resetAllDailyEarned();
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            updateBossBar(p);
        }
    }

    public String getJobDisplayName(JobType job) {
        if (job == null) return "Ninguno";
        return jobDisplayNames.getOrDefault(job, job.getDefaultDisplayName());
    }

    public String getJobSprite(JobType job) {
        if (job == null) return "";
        return switch (job) {
            case MINERO -> "\uE97A";
            case CAZADOR -> "\uEF04";
            case ARTESANO -> "\uEF05";
        };
    }

    public String getJobSymbol(JobType job) {
        if (job == null) return "";
        return jobSymbols.getOrDefault(job, "");
    }

    public Material getJobIcon(JobType job) {
        if (job == null) return Material.PAPER;
        return jobIcons.getOrDefault(job, Material.PAPER);
    }

    private BarColor getJobBossBarColor(JobType job) {
        if (job == null) return BarColor.YELLOW;
        return jobBossBarColors.getOrDefault(job, BarColor.YELLOW);
    }

    public String formatMoney(double value) {
        return MONEY_FORMAT.get().format(Math.round(value));
    }

    public double getDailyLimit() { return dailyLimit; }

    public double getStreakMultiplier(PlayerJobData data) {
        if (!streakEnabled || data.getStreak() <= 0) return 1.0;
        return 1.0 + Math.min(maxBonus, data.getStreak() * bonusPerDay);
    }

    public String getGuiTitle() { return guiTitle; }
    public Map<Material, Double> getMinerBlocks() { return minerBlocks; }
    public Map<EntityType, Double> getHunterMobs() { return hunterMobs; }
    public Map<Material, Double> getArtisanCrops() { return artisanCrops; }
    public Map<Material, Double> getArtisanCrafts() { return artisanCrafts; }
    public double getArtisanBrewPerPotion() { return artisanBrewPerPotion; }
    public boolean isIgnorePlayerPlacedBlocks() { return ignorePlayerPlacedBlocks; }
    public boolean isIgnoreSilkTouch() { return ignoreSilkTouch; }
    public boolean isIgnoreSpawnerMobs() { return ignoreSpawnerMobs; }
    public double getMinMobDamageRatio() { return minMobDamageRatio; }
    public boolean isIgnoreCreative() { return ignoreCreative; }

    public void loadData() {
        playerData.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection playersSec = yml.getConfigurationSection("players");
        if (playersSec == null) return;

        LocalDate currentCycle = getCurrentCycleDate();
        for (String uuidStr : playersSec.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(uuidStr);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("UUID inválido en data.yml: " + uuidStr);
                continue;
            }
            ConfigurationSection sec = playersSec.getConfigurationSection(uuidStr);
            if (sec == null) continue;

            LocalDate parsedCycle = currentCycle;
            String cycleStr = sec.getString("cycle-date");
            if (cycleStr != null && !cycleStr.isEmpty()) {
                try {
                    parsedCycle = LocalDate.parse(cycleStr);
                } catch (Exception e) {
                    plugin.getLogger().warning("cycle-date inválido para " + uuidStr + ", usando ciclo actual.");
                }
            }

            PlayerJobData data = new PlayerJobData(parsedCycle);
            data.setActiveJob(JobType.fromId(sec.getString("job")));
            ConfigurationSection dailySec = sec.getConfigurationSection("daily-earned-by-job");
            if (dailySec != null) {
                for (JobType type : JobType.values()) {
                    data.setDailyEarned(type, dailySec.getDouble(type.getId(), 0.0));
                }
            }
            ConfigurationSection notifiedSec = sec.getConfigurationSection("limit-notified-by-job");
            if (notifiedSec != null) {
                for (JobType type : JobType.values()) {
                    data.setLimitNotifiedToday(type, notifiedSec.getBoolean(type.getId(), false));
                }
            }
            data.setStreak(sec.getInt("streak", 0));
            data.setBossBarEnabled(sec.getBoolean("bossbar", false));

            String lastComp = sec.getString("last-completed");
            if (lastComp != null && !lastComp.isEmpty()) {
                try {
                    data.setLastCompletedDate(LocalDate.parse(lastComp));
                } catch (Exception e) {
                    plugin.getLogger().warning("last-completed inválido para " + uuidStr + ": " + lastComp);
                }
            }

            ConfigurationSection masterySec = sec.getConfigurationSection("mastery");
            if (masterySec != null) {
                for (JobType type : JobType.values()) {
                    ConfigurationSection jSec = masterySec.getConfigurationSection(type.getId());
                    if (jSec != null) {
                        data.setMasteryLevel(type, Math.min(10, jSec.getInt("level", 1)));
                        data.setMasteryXp(type, jSec.getDouble("xp", 0.0));
                        data.setAmethystStep(type, jSec.getInt("amethyst-step", 0));
                        data.setAmethystClears(type, jSec.getInt("amethyst-clears", 0));
                        data.setClaimedLevelMask(type, jSec.getInt("claimed-mask", 0));
                        data.setAmethystReadyMask(type, jSec.getInt("amethyst-ready-mask", 0));
                        data.setAmethystClaimedMask(type, jSec.getInt("amethyst-claimed-mask", 0));
                    }
                }
            }

            ensureCycle(data, currentCycle);
            if (data.hasPersistentProgress()) {
                playerData.put(uuid, data);
            }
        }
    }

    public void saveData() {
        synchronized (saveLock) {
            YamlConfiguration yml = new YamlConfiguration();
            for (Map.Entry<UUID, PlayerJobData> entry : playerData.entrySet()) {
                PlayerJobData data = entry.getValue();
                if (data == null || !data.hasPersistentProgress()) continue;

                String base = "players." + entry.getKey() + ".";
                yml.set(base + "job", data.getActiveJob() != null ? data.getActiveJob().getId() : null);
                for (JobType type : JobType.values()) {
                    yml.set(base + "daily-earned-by-job." + type.getId(), data.getDailyEarned(type));
                    yml.set(base + "limit-notified-by-job." + type.getId(), data.isLimitNotifiedToday(type));
                }
                yml.set(base + "cycle-date", data.getCycleDate() != null ? data.getCycleDate().toString() : null);
                yml.set(base + "streak", data.getStreak());
                yml.set(base + "bossbar", data.isBossBarEnabled());
                yml.set(base + "last-completed", data.getLastCompletedDate() != null ? data.getLastCompletedDate().toString() : null);
                for (JobType type : JobType.values()) {
                    String mBase = base + "mastery." + type.getId() + ".";
                    yml.set(mBase + "level", data.getMasteryLevel(type));
                    yml.set(mBase + "xp", data.getMasteryXp(type));
                    yml.set(mBase + "amethyst-step", data.getAmethystStep(type));
                    yml.set(mBase + "amethyst-clears", data.getAmethystClears(type));
                    yml.set(mBase + "claimed-mask", data.getClaimedLevelMask(type));
                    yml.set(mBase + "amethyst-ready-mask", data.getAmethystReadyMask(type));
                    yml.set(mBase + "amethyst-claimed-mask", data.getAmethystClaimedMask(type));
                }
            }
            try {
                if (!plugin.getDataFolder().exists()) {
                    plugin.getDataFolder().mkdirs();
                }
                File tmp = new File(plugin.getDataFolder(), "data.yml.tmp");
                yml.save(tmp);
                try {
                    Files.move(tmp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException atomicUnsupported) {
                    Files.move(tmp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                plugin.getLogger().severe("No se pudo guardar data.yml: " + e.getMessage());
            }
        }
    }
}
