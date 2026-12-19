package com.thundermc.jobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JobManager {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final ThunderJobsPlugin plugin;
    private final VaultHook vaultHook;
    private final File dataFile;

    private final Map<UUID, PlayerJobData> playerData = new HashMap<>();
    private final Map<UUID, BossBar> activeBossBars = new HashMap<>();
    private final Map<UUID, Long> lastCoinSoundAt = new HashMap<>();
    private final CoinEffectManager coinEffectManager;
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
    private String bossBarWorkingFormat;
    private String bossBarCompletedFormat;
    private String bossBarGainSuffixFormat;
    private int progressBarLength;
    private String progressBarFilled;
    private String progressBarEmpty;
    private String guiTitle;

    private final DecimalFormat moneyFormat;

    public JobManager(ThunderJobsPlugin plugin, VaultHook vaultHook) {
        this.plugin = plugin;
        this.vaultHook = vaultHook;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.coinEffectManager = new CoinEffectManager(plugin);

        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        this.moneyFormat = new DecimalFormat("#,##0", symbols);

        loadConfig();
        loadData();
    }

    public void loadConfig() {
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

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
        bossBarWorkingFormat = cfg.getString("bossbar.format-working",
                "&6%symbol% %job% &8| &fGanado: &f\uE957 &#FEEB00+$%last_pay% &8[%bar%&8]");
        bossBarCompletedFormat = cfg.getString("bossbar.format-completed",
                "&a✔ %symbol% %job% &8| &f\uE957 &#FEEB00+$%earned% &8[%bar%&8] &aCompletado");
        bossBarGainSuffixFormat = cfg.getString("bossbar.gain-suffix-format", "");
        progressBarLength = Math.max(4, cfg.getInt("bossbar.progress-bar.length", 10));
        progressBarFilled = cfg.getString("bossbar.progress-bar.filled", "&a|");
        progressBarEmpty = cfg.getString("bossbar.progress-bar.empty", "&7|");
        guiTitle = cfg.getString("gui.title", "&0&l|&r &0Trabajos ▶ &6ThunderMC");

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

        // Bloqueo de coins y Flowstate al alcanzar el límite diario del trabajo, pero sigue ganando PO + displays + sonidos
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

        // 4. Puntos de Oficio (PO) solo mientras no se haya alcanzado el tope diario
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
            onDailyLimitCompleted(player, data);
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
        if (amount <= 0 || job == null) return;
        int prevLevel = data.getMasteryLevel(job);
        int level = prevLevel;
        double xp = data.getMasteryXp(job) + amount;
        double required = PlayerJobData.getXpRequiredForLevel(level);
        boolean leveledUp = false;
        while (xp >= required && level < 51) {
            xp -= required;
            level++;
            required = PlayerJobData.getXpRequiredForLevel(level);
            leveledUp = true;
        }
        if (level >= 51) {
            xp = 0.0;
        }
        data.setMasteryLevel(job, level);
        data.setMasteryXp(job, xp);
        if (leveledUp && player != null && player.isOnline()) {
            coinEffectManager.playMasteryLevelUp(player, job, getJobDisplayName(job), level);
            if (prevLevel < 51 && level == 51) {
                Bukkit.broadcastMessage(color("&6&lMAESTRÍA FINAL &8| &e" + player.getName()
                        + " &fha alcanzado la maestría &f" + PlayerJobData.getRankSymbol(51) + " &#9B5DE5Amatista &fen &e" + getJobDisplayName(job) + "&f!"));
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "eco give " + player.getName() + " 25000");
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "xp add " + player.getName() + " 1000 points");
                player.sendMessage(color("&d&lMAESTRÍA AMATISTA &8| &a+$25,000 &7y &b+1,000 XP &7por completar los 50 niveles!"));
            }
        }
    }

    public CoinEffectManager getCoinEffectManager() {
        return coinEffectManager;
    }

    public Material getArtisanSpecialOrder() {
        List<Material> pool = new ArrayList<>();
        pool.addAll(artisanCrafts.keySet());
        pool.addAll(artisanCrops.keySet());
        if (pool.isEmpty()) return null;
        long block = Instant.now().getEpochSecond() / 7200L;
        int idx = (int) ((block * 7L + 3L) % pool.size());
        return pool.get(idx);
    }

    public double getAutoSmeltChance(int level) {
        return Math.min(0.35, Math.max(0, level - 1) * 0.035);
    }

    public double getBonusOrbChance(int level) {
        return Math.min(0.50, Math.max(0, level - 1) * 0.05);
    }

    public double getDoubleCraftChance(int level) {
        return Math.min(0.25, Math.max(0, level - 1) * 0.025);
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

    private void onDailyLimitCompleted(Player player, PlayerJobData data) {
        LocalDate cycle = getCurrentCycleDate();
        boolean firstTimeToday = data.getLastCompletedDate() == null || !data.getLastCompletedDate().equals(cycle);
        if (firstTimeToday) {
            if (streakEnabled) {
                if (data.getLastCompletedDate() != null && data.getLastCompletedDate().equals(cycle.minusDays(1))) {
                    data.setStreak(data.getStreak() + 1);
                } else {
                    data.setStreak(1);
                }
            }
            data.setLastCompletedDate(cycle);
            data.setLimitNotifiedToday(data.getActiveJob(), true);

            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            player.sendMessage(color(
                    "&a&l✔ JORNADA COMPLETADA &8| &7Alcanzaste tu máximo diario de &e$" + formatMoney(dailyLimit)
                            + "&7. &6Racha actual: &e" + data.getStreak() + " día(s)&7."));

            for (String cmd : dailyCompleteCommands) {
                if (cmd != null && !cmd.isBlank()) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
                }
            }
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
        PlayerJobData data = getData(player.getUniqueId());
        if (data.getActiveJob() == null) return;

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
        player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BIT, 0.85f, ELECTRO_ARP_PITCHES[step]);
        if (step % 4 == 0) {
            player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.80f, 1.1f);
        } else if (step % 2 == 1) {
            player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_HAT, 0.55f, 1.6f);
        }
    }

    public void sendProgressHud(Player player) {
        if (!bossBarFeatureEnabled) {
            removeBossBar(player);
            return;
        }
        PlayerJobData data = getData(player.getUniqueId());
        if (data.getActiveJob() == null) {
            removeBossBar(player);
            return;
        }
        // Siempre mantenemos ActionBar estable; BossBar libre para RankUp/Niveles
        removeBossBar(player);
        player.sendActionBar(formatHudComponent(data));
    }

    public void updateBossBar(Player player) {
        if (!bossBarFeatureEnabled) {
            removeBossBar(player);
            return;
        }
        PlayerJobData data = getData(player.getUniqueId());
        if (data.getActiveJob() == null || !data.isBossBarEnabled()) {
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
        String energyPart = " &8| &fFlowstate &8[" + eBar + "&8] &7" + Math.round(data.getEnergy()) + "%";
        return left + energyPart;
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

    private Component formatHudComponent(PlayerJobData data) {
        JobType job = data.getActiveJob();
        int grade = data.getMasteryLevel(job);
        String sym = PlayerJobData.getRankSymbol(grade);
        String cStart = PlayerJobData.getRankColorStart(grade);
        String rankRoman = PlayerJobData.formatRankAndRoman(grade);

        String jobSprite = getJobSprite(job);
        Component left = MM.deserialize(legacyToMiniMessage(
                "&f" + jobSprite + " &f" + getJobDisplayName(job)
                        + " &8[&f" + sym + " &" + cStart + rankRoman + "&8]"));

        if (data.isBoostActive()) {
            long remSec = (data.getBoostRemainingMs() + 999L) / 1000L;
            Component icon = MM.deserialize("<dark_gray> | </dark_gray><white>\uEC70 </white>");
            Component electricBoost = buildAnimatedElectricComponent("Flowstate x1.5");
            Component suffix = MM.deserialize(legacyToMiniMessage(" &7(" + remSec + "s)"));
            return left.append(icon).append(electricBoost).append(suffix);
        }

        if (hasReachedDailyLimit(data)) {
            return left;
        }

        double eRatio = Math.max(0.0, Math.min(1.0, data.getEnergy() / 100.0));
        Component preBar = MM.deserialize("<dark_gray> | </dark_gray><white>\uEC70 Flowstate </white><dark_gray>[</dark_gray>");
        Component animatedBattery = buildAnimatedBatteryComponent(eRatio, 8);
        Component postBar = MM.deserialize("<dark_gray>]</dark_gray> <gray>" + Math.round(data.getEnergy()) + "%</gray>");
        return left.append(preBar).append(animatedBattery).append(postBar);
    }

    private Component buildAnimatedBatteryComponent(double ratio, int length) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * length);
        int[][] yellowStops = {
                {255, 165, 0},   // #FFA500
                {255, 220, 0},   // #FFDC00
                {255, 252, 145}, // #FFFC91 (brillo móvil)
                {255, 220, 0}    // #FFDC00
        };
        double offset = (System.currentTimeMillis() % 900L) / 900.0;
        var builder = Component.text();
        TextColor emptyColor = TextColor.color(170, 170, 170); // &7 GRAY
        for (int i = 0; i < length; i++) {
            if (i < filled) {
                double t = ((i / (double) length) - offset) % 1.0;
                if (t < 0) t += 1.0;
                double scaled = t * yellowStops.length;
                int s0 = ((int) Math.floor(scaled)) % yellowStops.length;
                int s1 = (s0 + 1) % yellowStops.length;
                double frac = scaled - Math.floor(scaled);
                int r = (int) Math.round(yellowStops[s0][0] + (yellowStops[s1][0] - yellowStops[s0][0]) * frac);
                int g = (int) Math.round(yellowStops[s0][1] + (yellowStops[s1][1] - yellowStops[s0][1]) * frac);
                int b = (int) Math.round(yellowStops[s0][2] + (yellowStops[s1][2] - yellowStops[s0][2]) * frac);
                builder.append(Component.text("|", TextColor.color(r, g, b)));
            } else {
                builder.append(Component.text("|", emptyColor));
            }
        }
        return builder.build();
    }

    private Component buildAnimatedElectricComponent(String text) {
        // Paleta eléctrica amarillo-naranja: naranja vivo -> ámbar -> amarillo eléctrico -> destello blanco-amarillo
        int[][] stops = {
                {255, 145, 0},   // #FF9100
                {255, 200, 0},   // #FFC800
                {255, 245, 60},  // #FFF53C
                {255, 255, 195}, // #FFFFC3
                {255, 185, 0}    // #FFB900
        };
        double offset = (System.currentTimeMillis() % 850L) / 850.0;
        var builder = Component.text();
        int idx = 0;
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int charCount = Character.charCount(cp);
            String ch = text.substring(i, i + charCount);

            // Onda eléctrica rápida cada 10 caracteres
            double t = ((idx / 10.0) - offset) % 1.0;
            if (t < 0) t += 1.0;

            double scaled = t * stops.length;
            int s0 = ((int) Math.floor(scaled)) % stops.length;
            int s1 = (s0 + 1) % stops.length;
            double frac = scaled - Math.floor(scaled);

            int r = (int) Math.round(stops[s0][0] + (stops[s1][0] - stops[s0][0]) * frac);
            int g = (int) Math.round(stops[s0][1] + (stops[s1][1] - stops[s0][1]) * frac);
            int b = (int) Math.round(stops[s0][2] + (stops[s1][2] - stops[s0][2]) * frac);

            builder.append(Component.text(ch, TextColor.color(r, g, b)));
            i += charCount;
            idx++;
        }
        return builder.build();
    }

    private static String legacyToMiniMessage(String input) {
        if (input == null || input.isEmpty()) return "";
        String s = HEX_PATTERN.matcher(input).replaceAll("<#$1>");
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < s.length()) {
                String tag = switch (Character.toLowerCase(s.charAt(i + 1))) {
                    case '0' -> "<black>";
                    case '1' -> "<dark_blue>";
                    case '2' -> "<dark_green>";
                    case '3' -> "<dark_aqua>";
                    case '4' -> "<dark_red>";
                    case '5' -> "<dark_purple>";
                    case '6' -> "<gold>";
                    case '7' -> "<gray>";
                    case '8' -> "<dark_gray>";
                    case '9' -> "<blue>";
                    case 'a' -> "<green>";
                    case 'b' -> "<aqua>";
                    case 'c' -> "<red>";
                    case 'd' -> "<light_purple>";
                    case 'e' -> "<yellow>";
                    case 'f' -> "<white>";
                    case 'k' -> "<obfuscated>";
                    case 'l' -> "<bold>";
                    case 'm' -> "<strikethrough>";
                    case 'n' -> "<underlined>";
                    case 'o' -> "<italic>";
                    case 'r' -> "<reset>";
                    default -> null;
                };
                if (tag != null) {
                    out.append(tag);
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private String buildProgressBar(double ratio) {
        int filledCount = (int) Math.round(ratio * progressBarLength);
        filledCount = Math.max(0, Math.min(progressBarLength, filledCount));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < progressBarLength; i++) {
            sb.append(i < filledCount ? progressBarFilled : progressBarEmpty);
        }
        return sb.toString();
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
        return plugin.getConfig().getString("jobs." + job.getId() + ".display-name", job.getDefaultDisplayName());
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
        return plugin.getConfig().getString("jobs." + job.getId() + ".symbol", "");
    }

    public List<String> getJobDescription(JobType job) {
        return plugin.getConfig().getStringList("jobs." + job.getId() + ".description");
    }

    public Material getJobIcon(JobType job) {
        String matName = plugin.getConfig().getString("jobs." + job.getId() + ".icon", "PAPER");
        Material mat = Material.matchMaterial(matName);
        return mat != null ? mat : Material.PAPER;
    }

    private BarColor getJobBossBarColor(JobType job) {
        String colName = plugin.getConfig().getString("jobs." + job.getId() + ".bossbar-color", "YELLOW");
        try {
            return BarColor.valueOf(colName.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BarColor.YELLOW;
        }
    }

    public String formatMoney(double value) {
        return moneyFormat.format(Math.round(value));
    }

    public double getDailyLimit() {
        return dailyLimit;
    }

    public double getStreakMultiplier(PlayerJobData data) {
        if (!streakEnabled || data.getStreak() <= 0) return 1.0;
        return 1.0 + Math.min(maxBonus, data.getStreak() * bonusPerDay);
    }

    public String getGuiTitle() {
        return guiTitle;
    }

    public Map<Material, Double> getMinerBlocks() {
        return minerBlocks;
    }

    public Map<EntityType, Double> getHunterMobs() {
        return hunterMobs;
    }

    public Map<Material, Double> getArtisanCrops() {
        return artisanCrops;
    }

    public Map<Material, Double> getArtisanCrafts() {
        return artisanCrafts;
    }

    public double getArtisanBrewPerPotion() {
        return artisanBrewPerPotion;
    }

    public boolean isIgnorePlayerPlacedBlocks() {
        return ignorePlayerPlacedBlocks;
    }

    public boolean isIgnoreSilkTouch() {
        return ignoreSilkTouch;
    }

    public boolean isIgnoreSpawnerMobs() {
        return ignoreSpawnerMobs;
    }

    public double getMinMobDamageRatio() {
        return minMobDamageRatio;
    }

    public boolean isIgnoreCreative() {
        return ignoreCreative;
    }

    public void loadData() {
        playerData.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection playersSec = yml.getConfigurationSection("players");
        if (playersSec == null) return;

        LocalDate currentCycle = getCurrentCycleDate();
        for (String uuidStr : playersSec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                ConfigurationSection sec = playersSec.getConfigurationSection(uuidStr);
                if (sec == null) continue;

                String cycleStr = sec.getString("cycle-date", currentCycle.toString());
                PlayerJobData data = new PlayerJobData(LocalDate.parse(cycleStr));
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
                data.setBossBarEnabled(sec.getBoolean("bossbar", true));

                String lastComp = sec.getString("last-completed");
                if (lastComp != null && !lastComp.isEmpty()) {
                    data.setLastCompletedDate(LocalDate.parse(lastComp));
                }

                ConfigurationSection masterySec = sec.getConfigurationSection("mastery");
                if (masterySec != null) {
                    for (JobType type : JobType.values()) {
                        ConfigurationSection jSec = masterySec.getConfigurationSection(type.getId());
                        if (jSec != null) {
                            data.setMasteryLevel(type, jSec.getInt("level", 1));
                            data.setMasteryXp(type, jSec.getDouble("xp", 0.0));
                        }
                    }
                }

                ensureCycle(data, currentCycle);
                playerData.put(uuid, data);
            } catch (Exception ignored) {
            }
        }
    }

    public void saveData() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerJobData> entry : playerData.entrySet()) {
            String base = "players." + entry.getKey() + ".";
            PlayerJobData data = entry.getValue();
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
            }
        }
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            yml.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar data.yml: " + e.getMessage());
        }
    }
}
