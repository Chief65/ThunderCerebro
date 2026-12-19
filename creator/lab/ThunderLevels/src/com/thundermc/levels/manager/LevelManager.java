package com.thundermc.levels.manager;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import com.thundermc.levels.util.TotemEffectUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LevelManager {

    private final ThunderLevelsPlugin plugin;
    private final List<Tier> tiers = new ArrayList<>();
    private final Map<UUID, PlayerLevelData> cache = new ConcurrentHashMap<>();
    private final Map<UUID, BossBar> activeBossBars = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> bossBarTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();
    private final DecimalFormat moneyFmt = new DecimalFormat("#,##0.##");

    private int maxLevel = 100;
    private long curveBase = 100;
    private long curveLinear = 60;
    private long curveQuadratic = 12;
    private int bossBarDuration = 5;

    public LevelManager(ThunderLevelsPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadConfigValues() {
        tiers.clear();
        maxLevel = plugin.getConfig().getInt("settings.max-level", 100);
        bossBarDuration = plugin.getConfig().getInt("settings.bossbar-duration-seconds", 5);
        curveBase = plugin.getConfig().getLong("settings.xp-curve.base", 100);
        curveLinear = plugin.getConfig().getLong("settings.xp-curve.linear", 60);
        curveQuadratic = plugin.getConfig().getLong("settings.xp-curve.quadratic", 12);

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("tiers");
        if (sec != null) {
            for (String id : sec.getKeys(false)) {
                ConfigurationSection t = sec.getConfigurationSection(id);
                if (t == null) continue;
                Material mat = Material.matchMaterial(t.getString("icon", "NETHER_STAR"));
                if (mat == null) mat = Material.NETHER_STAR;
                String baseSymbol = t.getString("symbol", "⭐");
                List<String> symbols = t.getStringList("symbols");
                if (symbols.isEmpty()) {
                    symbols = List.of(baseSymbol);
                }
                tiers.add(new Tier(
                        id.toLowerCase(),
                        t.getString("name", id),
                        t.getInt("min-level", 1),
                        t.getInt("max-level", 20),
                        t.getString("color-start", "#FFFFFF"),
                        t.getString("color-end", "#FFFFFF"),
                        baseSymbol,
                        List.copyOf(symbols),
                        t.getDouble("ascension-cost", 0.0),
                        mat
                ));
            }
        }
    }

    public List<Tier> getTiers() {
        return Collections.unmodifiableList(tiers);
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public Tier getTierForLevel(int level) {
        for (Tier tier : tiers) {
            if (level >= tier.minLevel() && level <= tier.maxLevel()) {
                return tier;
            }
        }
        return tiers.isEmpty() ? null : tiers.get(tiers.size() - 1);
    }

    public Tier getNextTier(Tier current) {
        if (current == null) return null;
        int idx = tiers.indexOf(current);
        if (idx >= 0 && idx + 1 < tiers.size()) {
            return tiers.get(idx + 1);
        }
        return null;
    }

    public long getXpRequired(int level) {
        if (level >= maxLevel) return 0L;
        return curveBase + ((long) level * curveLinear) + ((long) level * level * curveQuadratic);
    }

    public PlayerLevelData getPlayerData(UUID uuid) {
        return cache.computeIfAbsent(uuid, id -> plugin.getDatabase().loadPlayer(id));
    }

    public void unloadPlayer(UUID uuid) {
        hideBossBar(uuid);
        lastActivity.remove(uuid);
        PlayerLevelData data = cache.remove(uuid);
        if (data != null && data.isDirty()) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.getDatabase().savePlayer(data));
        }
    }

    public void saveAllSync() {
        plugin.getDatabase().saveBatch(cache.values());
    }

    public void saveAllAsync() {
        List<PlayerLevelData> snapshot = new ArrayList<>(cache.values());
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.getDatabase().saveBatch(snapshot));
    }

    public void markActive(UUID uuid) {
        lastActivity.put(uuid, System.currentTimeMillis());
    }

    public boolean isRecentlyActive(UUID uuid, long timeoutSeconds) {
        Long last = lastActivity.get(uuid);
        return last != null && (System.currentTimeMillis() - last) <= timeoutSeconds * 1000L;
    }

    public boolean isAscensionReady(PlayerLevelData data) {
        return false;
    }

    public void addXp(Player player, long amount) {
        if (player == null || !player.isOnline() || amount <= 0) return;
        PlayerLevelData data = getPlayerData(player.getUniqueId());
        if (data.getLevel() >= maxLevel) return;

        data.addXp(amount);
        boolean leveledUp = false;

        while (data.getLevel() < maxLevel) {
            long needed = getXpRequired(data.getLevel());
            if (needed <= 0 || data.getXp() < needed) break;

            data.setXp(data.getXp() - needed);
            data.setLevel(data.getLevel() + 1);
            leveledUp = true;
            onLevelReached(player, data.getLevel());
        }

        if (data.getLevel() >= maxLevel) {
            data.setXp(0L);
        }

        if (leveledUp) {
            TotemEffectUtil.playLevelUpCelebration(plugin, player, null, data.getLevel());
        }
        showProgressBossBar(player, data, amount);
    }

    public boolean tryAscend(Player player) {
        PlayerLevelData data = getPlayerData(player.getUniqueId());
        if (data.getLevel() >= maxLevel) {
            player.sendMessage(TextUtil.legacy(plugin.getPrefix() + plugin.getRawMessage("max-level")));
            return false;
        }

        Tier current = getTierForLevel(data.getLevel());
        Tier next = getNextTier(current);
        if (current == null || next == null || data.getLevel() < current.maxLevel()) {
            player.sendMessage(TextUtil.legacy(plugin.getPrefix() + plugin.getRawMessage("not-ready")
                    .replace("%level%", String.valueOf(data.getLevel()))));
            return false;
        }

        long needed = getXpRequired(data.getLevel());
        if (data.getXp() < needed) {
            player.sendMessage(TextUtil.legacy(plugin.getPrefix() + plugin.getRawMessage("not-ready")
                    .replace("%level%", String.valueOf(data.getLevel()))));
            return false;
        }

        double cost = next.ascensionCost();
        Economy eco = plugin.getEconomy();
        if (cost > 0 && eco != null) {
            if (!eco.has(player, cost)) {
                String msg = plugin.getRawMessage("not-enough-money")
                        .replace("%cost%", moneyFmt.format(cost))
                        .replace("%next_tier%", next.formatLegacy(next.name()));
                player.sendMessage(TextUtil.legacy(plugin.getPrefix() + msg));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return false;
            }
            eco.withdrawPlayer(player, cost);
        }

        data.setXp(0L);
        data.setLevel(data.getLevel() + 1);
        onLevelReached(player, data.getLevel());

        String broadcast = plugin.getRawMessage("ascension-success")
                .replace("%player%", player.getName())
                .replace("%tier%", next.formatLegacy(next.name()))
                .replace("%level%", String.valueOf(data.getLevel()));
        Bukkit.broadcast(TextUtil.legacy(plugin.getPrefix() + broadcast));
        TotemEffectUtil.playLevelUpCelebration(plugin, player, next.id(), 1);
        showProgressBossBar(player, data, 0L);
        return true;
    }

    private void onLevelReached(Player player, int newLevel) {
        player.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&7¡Subiste al nivel &7⭐ &b" + newLevel + "&7!"));
        List<String> cmds = plugin.getConfig().getStringList("level-rewards." + newLevel);
        for (String cmd : cmds) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
        }
        if (newLevel >= maxLevel) {
            player.sendMessage(TextUtil.legacy(plugin.getPrefix() + plugin.getRawMessage("max-level")));
        }
    }

    private void showProgressBossBar(Player player, PlayerLevelData data) {
        showProgressBossBar(player, data, 0L);
    }

    private void showProgressBossBar(Player player, PlayerLevelData data, long gainedXp) {
        long req = getXpRequired(data.getLevel());
        float progress = req <= 0 ? 1.0f : Math.max(0f, Math.min(1f, (float) data.getXp() / req));

        String levelLabel = "<gray>⭐ Nivel " + data.getLevel() + "</gray>";
        String curStr = TextUtil.formatCompact(data.getXp());
        String reqStr = TextUtil.formatCompact(req);
        String gainStr = gainedXp > 0 ? " <yellow>+" + TextUtil.formatCompact(gainedXp) + "</yellow>" : "";

        String title;
        if (data.getLevel() >= maxLevel) {
            title = levelLabel + " <dark_gray>(MÁXIMO)</dark_gray>";
        } else {
            title = levelLabel + " <dark_gray>" + curStr + "/" + reqStr + " EXP</dark_gray>" + gainStr;
        }

        BossBar bar = activeBossBars.computeIfAbsent(player.getUniqueId(), id ->
                BossBar.bossBar(TextUtil.mm(title), progress, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10));
        bar.color(BossBar.Color.YELLOW);
        bar.name(TextUtil.mm(title));
        bar.progress(progress);
        player.showBossBar(bar);

        BukkitTask prev = bossBarTasks.remove(player.getUniqueId());
        if (prev != null) prev.cancel();

        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> hideBossBar(player.getUniqueId()), bossBarDuration * 20L);
        bossBarTasks.put(player.getUniqueId(), task);
    }

    public void hideBossBar(UUID uuid) {
        BukkitTask task = bossBarTasks.remove(uuid);
        if (task != null) task.cancel();
        BossBar bar = activeBossBars.remove(uuid);
        if (bar != null) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.hideBossBar(bar);
        }
    }

    public String formatMoney(double amount) {
        return moneyFmt.format(amount);
    }
}
