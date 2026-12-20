package com.thundermc.levels.manager;

import com.thundermc.levels.ThunderLevelsPlugin;
import com.thundermc.levels.model.PlayerLevelData;
import com.thundermc.levels.model.Tier;
import com.thundermc.levels.util.TextUtil;
import com.thundermc.levels.util.TotemEffectUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LevelManager {

    private final ThunderLevelsPlugin plugin;
    private final List<Tier> tiers = new ArrayList<>();
    private final Map<Integer, List<String>> levelRewards = new HashMap<>();
    private final Map<UUID, PlayerLevelData> cache = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerLevelData> pendingSaves = new ConcurrentHashMap<>();
    private final Map<UUID, BossBar> activeBossBars = new ConcurrentHashMap<>();
    private final Map<UUID, Long> bossBarExpiry = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();

    private static final ThreadLocal<DecimalFormat> MONEY_FMT = ThreadLocal.withInitial(() -> {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        return new DecimalFormat("#,##0.##", sym);
    });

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
        levelRewards.clear();

        maxLevel = Math.max(1, plugin.getConfig().getInt("settings.max-level", 100));
        bossBarDuration = Math.max(1, plugin.getConfig().getInt("settings.bossbar-duration-seconds", 5));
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
                        id.toLowerCase(Locale.ROOT),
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

        ConfigurationSection rewSec = plugin.getConfig().getConfigurationSection("level-rewards");
        if (rewSec != null) {
            for (String key : rewSec.getKeys(false)) {
                try {
                    int lvl = Integer.parseInt(key.trim());
                    List<String> cmds = rewSec.getStringList(key);
                    if (!cmds.isEmpty()) {
                        levelRewards.put(lvl, List.copyOf(cmds));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    public List<Tier> getTiers() {
        return Collections.unmodifiableList(tiers);
    }

    public List<String> getLevelRewards(int level) {
        return levelRewards.getOrDefault(level, Collections.emptyList());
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

    /**
     * Precarga asíncrona en AsyncPlayerPreLoginEvent evitando bloqueo del hilo principal
     * y protegiendo contra rollback por reconexión rápida.
     */
    public void preloadPlayer(UUID uuid) {
        PlayerLevelData pending = pendingSaves.get(uuid);
        if (pending != null) {
            cache.put(uuid, pending);
            return;
        }
        cache.computeIfAbsent(uuid, id -> plugin.getDatabase().loadPlayer(id));
    }

    public PlayerLevelData getPlayerData(UUID uuid) {
        PlayerLevelData cached = cache.get(uuid);
        if (cached != null) return cached;
        PlayerLevelData pending = pendingSaves.get(uuid);
        if (pending != null) {
            cache.put(uuid, pending);
            return pending;
        }
        return cache.computeIfAbsent(uuid, id -> plugin.getDatabase().loadPlayer(id));
    }

    /**
     * Consulta segura para PlaceholderAPI sin filtrar jugadores offline a cache (evita leak RAM).
     */
    public PlayerLevelData getCachedOrDefault(UUID uuid) {
        PlayerLevelData cached = cache.get(uuid);
        if (cached != null) return cached;
        PlayerLevelData pending = pendingSaves.get(uuid);
        if (pending != null) return pending;
        return new PlayerLevelData(uuid, 1, 0L);
    }

    public void unloadPlayer(UUID uuid) {
        hideBossBar(uuid);
        lastActivity.remove(uuid);
        TextUtil.clearBedrockCache(uuid);
        PlayerLevelData data = cache.remove(uuid);
        if (data != null && data.isDirty()) {
            pendingSaves.put(uuid, data);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    plugin.getDatabase().savePlayer(data);
                } finally {
                    pendingSaves.remove(uuid, data);
                }
            });
        }
    }

    public void saveAllSync() {
        List<PlayerLevelData> all = new ArrayList<>(cache.values());
        all.addAll(pendingSaves.values());
        plugin.getDatabase().saveBatch(all);
    }

    public void saveAllAsync() {
        List<PlayerLevelData> snapshot = new ArrayList<>(cache.values());
        if (snapshot.isEmpty()) return;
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
            Tier reachedTier = getTierForLevel(data.getLevel());
            TotemEffectUtil.playLevelUpCelebration(plugin, player, reachedTier != null ? reachedTier.id() : null, data.getLevel());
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
                        .replace("%cost%", formatMoney(cost))
                        .replace("%next_tier%", next.formatLegacy(next.name()));
                player.sendMessage(TextUtil.legacy(plugin.getPrefix() + msg));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return false;
            }
            EconomyResponse resp = eco.withdrawPlayer(player, cost);
            if (resp == null || !resp.transactionSuccess()) {
                player.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&cError al procesar el pago de ascensión."));
                return false;
            }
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
        Tier tier = getTierForLevel(newLevel);
        String tierLabel = tier != null ? tier.formatLegacy(tier.name()) : "";
        player.sendMessage(TextUtil.legacy(plugin.getPrefix() + "&7¡Subiste al nivel &e⭐ &f" + newLevel
                + (tierLabel.isEmpty() ? "" : " &8(" + tierLabel + "&8)") + "&7!"));
        List<String> cmds = getLevelRewards(newLevel);
        for (String cmd : cmds) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
        }
        if (newLevel >= maxLevel) {
            player.sendMessage(TextUtil.legacy(plugin.getPrefix() + plugin.getRawMessage("max-level")));
        }
    }

    private void showProgressBossBar(Player player, PlayerLevelData data, long gainedXp) {
        long req = getXpRequired(data.getLevel());
        float progress = req <= 0 ? 1.0f : Math.max(0f, Math.min(1f, (float) data.getXp() / req));

        Tier tier = getTierForLevel(data.getLevel());
        String tierHex = tier != null ? tier.flatHex() : "#FED814";
        String levelLabel = "<" + tierHex + ">⭐ Nivel " + data.getLevel() + "</" + tierHex + ">";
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

        bossBarExpiry.put(player.getUniqueId(), System.currentTimeMillis() + (bossBarDuration * 1000L));
    }

    public void sweepExpiredBossBars() {
        if (bossBarExpiry.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> entry : bossBarExpiry.entrySet()) {
            if (now >= entry.getValue()) {
                hideBossBar(entry.getKey());
            }
        }
    }

    public void hideBossBar(UUID uuid) {
        bossBarExpiry.remove(uuid);
        BossBar bar = activeBossBars.remove(uuid);
        if (bar != null) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.hideBossBar(bar);
        }
    }

    public String formatMoney(double amount) {
        return MONEY_FMT.get().format(amount);
    }
}
