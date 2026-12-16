package com.thundermc.jobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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

        dailyLimit = Math.max(1.0, cfg.getDouble("economy.daily-limit", 15000.0));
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
            data.setDailyEarned(0.0);
            data.setLimitNotifiedToday(false);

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
        return pay(player, requiredJob, baseAmount, null);
    }

    public double pay(Player player, JobType requiredJob, double baseAmount, Location effectOrigin) {
        if (baseAmount <= 0 || player == null || !player.isOnline()) return 0.0;
        PlayerJobData data = getData(player.getUniqueId());
        if (data.getActiveJob() != requiredJob) return 0.0;

        double remaining = dailyLimit - data.getDailyEarned();
        if (remaining <= 0.001) {
            if (!data.isLimitNotifiedToday()) {
                data.setLimitNotifiedToday(true);
                player.sendMessage(color(
                        "&a&lTRABAJOS &8| &7Has alcanzado tu tope diario de &e$" + formatMoney(dailyLimit)
                                + "&7. ¡Completa contratos diarios o vuelve a las &f" + resetTimeText + "&7!"));
            }
            sendProgressHud(player);
            return 0.0;
        }

        double multiplier = 1.0;
        if (streakEnabled && data.getStreak() > 0) {
            multiplier += Math.min(maxBonus, data.getStreak() * bonusPerDay);
        }

        double rawPayout = baseAmount * multiplier;
        double actualPayout = Math.min(remaining, rawPayout);
        if (actualPayout <= 0) return 0.0;

        vaultHook.deposit(player, actualPayout);
        if (coinSound != null && !coinSound.isEmpty() && coinSoundVolume > 0f) {
            long now = System.currentTimeMillis();
            Long prev = lastCoinSoundAt.get(player.getUniqueId());
            if (prev == null || (now - prev) >= 120L) {
                lastCoinSoundAt.put(player.getUniqueId(), now);
                player.playSound(player.getLocation(), coinSound, coinSoundVolume, 1.0f);
            }
        }
        data.addDailyEarned(actualPayout);
        data.setLastPayout(actualPayout);
        data.addRecentGain(actualPayout, 3000L);

        if (dailyLimit - data.getDailyEarned() <= 0.001) {
            data.setDailyEarned(dailyLimit);
            onDailyLimitCompleted(player, data);
        }

        sendProgressHud(player);
        if (effectOrigin != null) {
            coinEffectManager.spawnCoinBurst(player, effectOrigin, formatMoney(actualPayout));
        }
        return actualPayout;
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
            data.setLimitNotifiedToday(true);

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

    public void sendProgressHud(Player player) {
        if (!bossBarFeatureEnabled) {
            removeBossBar(player);
            return;
        }
        PlayerJobData data = getData(player.getUniqueId());
        if (data.getActiveJob() == null || !data.isBossBarEnabled()) {
            removeBossBar(player);
            return;
        }

        if ("ACTIONBAR".equals(displayMode) || "BOTH".equals(displayMode)) {
            player.sendActionBar(formatHudComponent(data));
        }
        if ("BOSSBAR".equals(displayMode) || "BOTH".equals(displayMode)) {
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
        double earned = data.getDailyEarned();
        double remaining = Math.max(0.0, dailyLimit - earned);
        double ratio = Math.max(0.0, Math.min(1.0, earned / dailyLimit));
        boolean completed = remaining <= 0.001;

        double recentGain = data.getActiveRecentGain();
        String gainSuffix = recentGain > 0.001
                ? bossBarGainSuffixFormat.replace("%gain%", formatMoney(recentGain))
                : "";

        String rawText = completed ? bossBarCompletedFormat : bossBarWorkingFormat;
        return rawText
                .replace("%symbol%", getJobSymbol(data.getActiveJob()))
                .replace("%job%", getJobDisplayName(data.getActiveJob()))
                .replace("%last_pay%", formatMoney(data.getLastPayout()))
                .replace("%earned%", formatMoney(earned))
                .replace("%limit%", formatMoney(dailyLimit))
                .replace("%remaining%", formatMoney(remaining))
                .replace("%streak%", String.valueOf(data.getStreak()))
                .replace("%reset%", resetTimeText)
                .replace("%gain_suffix%", gainSuffix)
                .replace("%bar%", buildProgressBar(ratio));
    }

    private String formatHudText(PlayerJobData data) {
        return color(buildRawHudText(data));
    }

    private Component formatHudComponent(PlayerJobData data) {
        return MM.deserialize(legacyToMiniMessage(buildRawHudText(data)));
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
        data.setDailyEarned(0.0);
        data.setLimitNotifiedToday(false);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            updateBossBar(p);
        }
    }

    public String getJobDisplayName(JobType job) {
        if (job == null) return "Ninguno";
        return plugin.getConfig().getString("jobs." + job.getId() + ".display-name", job.getDefaultDisplayName());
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
                data.setDailyEarned(sec.getDouble("daily-earned", 0.0));
                data.setStreak(sec.getInt("streak", 0));
                data.setBossBarEnabled(sec.getBoolean("bossbar", true));
                data.setLimitNotifiedToday(sec.getBoolean("limit-notified", false));

                String lastComp = sec.getString("last-completed");
                if (lastComp != null && !lastComp.isEmpty()) {
                    data.setLastCompletedDate(LocalDate.parse(lastComp));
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
            yml.set(base + "daily-earned", data.getDailyEarned());
            yml.set(base + "cycle-date", data.getCycleDate() != null ? data.getCycleDate().toString() : null);
            yml.set(base + "streak", data.getStreak());
            yml.set(base + "bossbar", data.isBossBarEnabled());
            yml.set(base + "limit-notified", data.isLimitNotifiedToday());
            yml.set(base + "last-completed", data.getLastCompletedDate() != null ? data.getLastCompletedDate().toString() : null);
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
