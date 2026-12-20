package com.thundermc.drops.manager;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.database.DropDatabase;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
import com.thundermc.drops.model.DropTier;
import com.thundermc.drops.model.PendingDrop;
import com.thundermc.drops.model.PlayerDropData;
import com.thundermc.drops.util.TextUtil;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class DropManager {

    private final ThunderDropsPlugin plugin;
    private final NamespacedKey dropItemRarityKey;

    private final Map<UUID, PlayerDropData> cache = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerDropData> pendingSaves = new ConcurrentHashMap<>();
    private final Map<DropRarity, Double> rarityChances = new EnumMap<>(DropRarity.class);
    private final Map<DropRarity, List<DropReward>> pools = new EnumMap<>(DropRarity.class);
    private final Map<String, DropReward> rewardById = new HashMap<>();

    private String prefix;
    private int epicPityThreshold = 12;
    private int mythicPityThreshold = 45;
    private String zafirosCommand = "points give %player% %amount%";
    private double zafiroMoneyFallbackRate = 150.0;
    private boolean useThunderLevelsXp = true;
    private boolean broadcastMythic = true;
    private boolean broadcastDivine = true;

    public DropManager(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
        this.dropItemRarityKey = new NamespacedKey(plugin, "thunder_drop_rarity");
        loadConfig();
    }

    public void loadConfig() {
        plugin.reloadConfig();
        TextUtil.clearCaches();

        prefix = plugin.getConfig().getString("settings.prefix", "&8[&#FEEB00&lDrops&8] &r");
        epicPityThreshold = Math.max(1, plugin.getConfig().getInt("settings.pity.epic-threshold", 12));
        mythicPityThreshold = Math.max(1, plugin.getConfig().getInt("settings.pity.mythic-threshold", 45));
        zafirosCommand = plugin.getConfig().getString("settings.zafiros-command", "points give %player% %amount%");
        zafiroMoneyFallbackRate = Math.max(0.0, plugin.getConfig().getDouble("settings.zafiro-money-fallback-rate", 150.0));
        useThunderLevelsXp = plugin.getConfig().getBoolean("settings.use-thunderlevels-xp", true);
        broadcastMythic = plugin.getConfig().getBoolean("settings.broadcast-mythic", true);
        broadcastDivine = plugin.getConfig().getBoolean("settings.broadcast-divine", true);

        rarityChances.clear();
        rarityChances.put(DropRarity.SUPER, plugin.getConfig().getDouble("settings.rarity-chances.SUPER", 50.0));
        rarityChances.put(DropRarity.RARA, plugin.getConfig().getDouble("settings.rarity-chances.RARA", 28.0));
        rarityChances.put(DropRarity.EPICA, plugin.getConfig().getDouble("settings.rarity-chances.EPICA", 15.0));
        rarityChances.put(DropRarity.MITICA, plugin.getConfig().getDouble("settings.rarity-chances.MITICA", 5.5));
        rarityChances.put(DropRarity.DIVINA, plugin.getConfig().getDouble("settings.rarity-chances.DIVINA", 1.5));

        pools.clear();
        rewardById.clear();
        for (DropRarity r : DropRarity.values()) {
            pools.put(r, new ArrayList<>());
        }

        ConfigurationSection rewRoot = plugin.getConfig().getConfigurationSection("rewards");
        if (rewRoot != null) {
            for (DropRarity rarity : DropRarity.values()) {
                ConfigurationSection rSec = rewRoot.getConfigurationSection(rarity.getId());
                if (rSec == null) continue;
                for (String key : rSec.getKeys(false)) {
                    ConfigurationSection entry = rSec.getConfigurationSection(key);
                    if (entry == null) continue;
                    double weight = Math.max(0.01, entry.getDouble("weight", 10.0));
                    DropReward.RewardType type;
                    try {
                        type = DropReward.RewardType.valueOf(entry.getString("type", "MONEY").trim().toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        plugin.getLogger().warning("Tipo inválido en reward " + key + ", omitiendo.");
                        continue;
                    }
                    String name = entry.getString("name", key);
                    Material icon = Material.matchMaterial(entry.getString("icon", "CHEST"));
                    if (icon == null) icon = Material.CHEST;
                    String iaIcon = entry.getString("ia-icon", "");
                    double money = entry.getDouble("money", 0.0);
                    long xp = entry.getLong("xp", 0L);
                    int zafiros = entry.getInt("zafiros", 0);
                    Material itemMat = Material.matchMaterial(entry.getString("item-material", "DIAMOND"));
                    int itemAmt = Math.max(1, entry.getInt("item-amount", 1));
                    String cmd = entry.getString("command", "");
                    String permCheck = entry.getString("permission-check", "");
                    double dupComp = entry.getDouble("duplicate-compensation-money", 5000.0);
                    boolean bc = entry.getBoolean("broadcast", false);
                    List<String> lore = entry.getStringList("lore");

                    DropReward reward = new DropReward(
                            key, rarity, weight, type, name, icon, iaIcon,
                            money, xp, zafiros, itemMat != null ? itemMat : Material.DIAMOND,
                            itemAmt, cmd, permCheck, dupComp, bc, List.copyOf(lore)
                    );
                    pools.get(rarity).add(reward);
                    rewardById.put(key, reward);
                }
            }
        }
    }

    public void preloadPlayer(UUID uuid) {
        PlayerDropData pending = pendingSaves.get(uuid);
        if (pending != null) {
            cache.put(uuid, pending);
            return;
        }
        cache.computeIfAbsent(uuid, id -> plugin.getDatabase().loadPlayer(id));
    }

    public PlayerDropData getPlayerData(UUID uuid) {
        PlayerDropData data = cache.get(uuid);
        if (data != null) return data;
        PlayerDropData pending = pendingSaves.get(uuid);
        if (pending != null) {
            cache.put(uuid, pending);
            return pending;
        }
        return cache.computeIfAbsent(uuid, id -> plugin.getDatabase().loadPlayer(id));
    }

    public PlayerDropData getCachedOrDefault(UUID uuid) {
        PlayerDropData data = cache.get(uuid);
        if (data != null) return data;
        PlayerDropData pending = pendingSaves.get(uuid);
        if (pending != null) return pending;
        return new PlayerDropData(uuid);
    }

    public void unloadPlayer(UUID uuid) {
        TextUtil.clearBedrockCache(uuid);
        PlayerDropData data = cache.remove(uuid);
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
        List<PlayerDropData> all = new ArrayList<>(cache.values());
        all.addAll(pendingSaves.values());
        plugin.getDatabase().saveBatch(all);
    }

    public void saveAllAsync() {
        List<PlayerDropData> snap = new ArrayList<>(cache.values());
        if (snap.isEmpty()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.getDatabase().saveBatch(snap));
    }

    /**
     * Añade ThunderDrops estándar (Super) a la Bóveda del jugador.
     */
    public void giveStandardDrops(Player target, int amount, boolean notify) {
        if (target == null || amount <= 0) return;
        PlayerDropData data = getPlayerData(target.getUniqueId());
        data.addDrops(DropTier.STANDARD, amount);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.getDatabase().savePlayer(data));
        if (notify && target.isOnline()) {
            target.playSound(target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.35f);
            target.sendMessage(TextUtil.legacy(prefix + "&fRecibiste &#3CDB10&l+" + amount + " ThunderDrop"
                    + (amount > 1 ? "s" : "") + " &8(&eUsa /drops para abrirlo&8)"));
        }
    }

    public ItemStack createPhysicalDropItem(DropRarity minRarity, int amount) {
        DropRarity eff = minRarity != null ? minRarity : DropRarity.SUPER;
        String label = eff == DropRarity.SUPER ? "ThunderDrop" : ("ThunderDrop " + eff.getDisplayName());
        List<String> lore = List.of(
                " " + eff.getCanonicalLoreLine(),
                "",
                "&7Un orbe cargado de energía eléctrica.",
                "&7Haz &eClick Derecho &7para iniciar la",
                "&7ceremonia de &e4 toques &7al instante.",
                "",
                "&8• Calidad mínima: " + eff.getLegacyColor() + eff.getDisplayName()
        );
        ItemStack stack = TextUtil.makeItem(
                eff.getIaOrbId(),
                eff.getFallbackMaterial(),
                eff.getLegacyColor() + "&l⚡ " + label,
                lore,
                amount,
                eff != DropRarity.SUPER
        );
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(dropItemRarityKey, PersistentDataType.STRING, eff.getId());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public DropRarity readPhysicalDropRarity(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        String id = meta.getPersistentDataContainer().get(dropItemRarityKey, PersistentDataType.STRING);
        return DropRarity.fromId(id);
    }

    /**
     * Abre 1 ThunderDrop estándar guardado en la Bóveda (atómico en SQLite).
     */
    public PendingDrop beginOpeningFromVault(Player player) {
        PlayerDropData data = getPlayerData(player.getUniqueId());
        if (!data.consumeDrop(DropTier.STANDARD)) {
            return null;
        }
        return rollAndPersistPending(player, data, DropRarity.SUPER);
    }

    /**
     * Apertura inmediata de un ThunderDrop con calidad mínima garantizada (estilo Brawl Stars:
     * no se guarda en la Bóveda, se abre al reclamarlo).
     */
    public PendingDrop beginImmediateOpening(Player player, DropRarity guaranteedMinRarity) {
        PlayerDropData data = getPlayerData(player.getUniqueId());
        DropRarity minRar = guaranteedMinRarity != null ? guaranteedMinRarity : DropRarity.SUPER;
        return rollAndPersistPending(player, data, minRar);
    }

    private PendingDrop rollAndPersistPending(Player player, PlayerDropData data, DropRarity minRarity) {
        DropRarity finalRarity = rollFinalRarity(data, minRarity);
        DropReward reward = rollRewardFromPool(finalRarity);
        if (reward == null) {
            reward = new DropReward("fallback_money", finalRarity, 1.0, DropReward.RewardType.MONEY,
                    finalRarity.getLegacyColor() + "Bolsa de Monedas &8(&a+$1,000&8)",
                    Material.GOLD_INGOT, "", 1000.0, 0L, 0, Material.GOLD_INGOT, 1, "", "", 0.0, false, List.of());
        }

        data.recordOpening(finalRarity);
        DropRarity[] steps = buildTapUpgradeSequence(minRarity, finalRarity);

        plugin.getDatabase().savePlayer(data);
        long dbId = plugin.getDatabase().insertPending(player.getUniqueId(), minRarity.getId(), finalRarity.getId(), reward.id());

        return new PendingDrop(dbId, player.getUniqueId(), minRarity, steps, finalRarity, reward);
    }

    private DropRarity rollFinalRarity(PlayerDropData data, DropRarity minRarity) {
        if (minRarity == DropRarity.DIVINA) {
            return DropRarity.DIVINA;
        }

        DropRarity floor = minRarity;
        if (data.getPityMythic() + 1 >= mythicPityThreshold && floor.getIndex() < DropRarity.MITICA.getIndex()) {
            floor = DropRarity.MITICA;
        } else if (data.getPityEpic() + 1 >= epicPityThreshold && floor.getIndex() < DropRarity.EPICA.getIndex()) {
            floor = DropRarity.EPICA;
        }

        double totalWeight = 0.0;
        for (DropRarity r : DropRarity.values()) {
            if (r.getIndex() >= floor.getIndex()) {
                totalWeight += Math.max(0.0, rarityChances.getOrDefault(r, 0.0));
            }
        }
        if (totalWeight <= 0.0) return floor;

        double roll = ThreadLocalRandom.current().nextDouble() * totalWeight;
        double acc = 0.0;
        for (DropRarity r : DropRarity.values()) {
            if (r.getIndex() < floor.getIndex()) continue;
            acc += Math.max(0.0, rarityChances.getOrDefault(r, 0.0));
            if (roll <= acc) return r;
        }
        return floor;
    }

    private DropRarity[] buildTapUpgradeSequence(DropRarity start, DropRarity target) {
        DropRarity[] steps = new DropRarity[5];
        steps[0] = start;
        int cur = start.getIndex();
        int goal = Math.max(cur, target.getIndex());
        int jumpsNeeded = goal - cur;

        if (jumpsNeeded == 0) {
            for (int i = 1; i <= 4; i++) steps[i] = start;
            return steps;
        }

        int[] deltaAtTap = new int[5];
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int j = 0; j < jumpsNeeded; j++) {
            int chosenTap;
            if (jumpsNeeded == 4) {
                chosenTap = j + 1;
            } else {
                int tries = 0;
                do {
                    chosenTap = rng.nextInt(1, 5);
                    tries++;
                } while (deltaAtTap[chosenTap] >= 2 && tries < 10);
            }
            deltaAtTap[chosenTap]++;
        }

        for (int t = 1; t <= 4; t++) {
            cur = Math.min(goal, cur + deltaAtTap[t]);
            steps[t] = DropRarity.fromIndex(cur);
        }
        steps[4] = target;
        return steps;
    }

    private DropReward rollRewardFromPool(DropRarity rarity) {
        List<DropReward> list = pools.get(rarity);
        if (list == null || list.isEmpty()) return null;
        double total = 0.0;
        for (DropReward r : list) total += r.weight();
        double roll = ThreadLocalRandom.current().nextDouble() * total;
        double acc = 0.0;
        for (DropReward r : list) {
            acc += r.weight();
            if (roll <= acc) return r;
        }
        return list.get(list.size() - 1);
    }

    public void completeOpening(Player player, PendingDrop pending) {
        if (pending == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            plugin.getDatabase().deletePending(pending.dbId());
            plugin.getDatabase().insertHistory(pending.uuid(), pending.finalRarity(), pending.reward().displayName());
        });
        if (player == null || !player.isOnline()) return;

        deliverReward(player, pending.reward(), pending.finalRarity());
    }

    public void deliverPendingOnJoin(Player player) {
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<DropDatabase.PendingRecord> list = plugin.getDatabase().loadPending(uuid);
            if (list.isEmpty()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                for (DropDatabase.PendingRecord rec : list) {
                    DropRarity rar = DropRarity.fromId(rec.finalRarityId());
                    if (rar == null) rar = DropRarity.SUPER;
                    DropReward reward = rewardById.get(rec.rewardId());
                    if (reward == null) reward = rollRewardFromPool(rar);
                    final long delId = rec.id();
                    final DropRarity finalRar = rar;
                    final String rName = reward != null ? reward.displayName() : "Recompensa";
                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                        plugin.getDatabase().deletePending(delId);
                        plugin.getDatabase().insertHistory(uuid, finalRar, rName);
                    });
                    if (reward != null) {
                        player.sendMessage(TextUtil.legacy(prefix + "&eRecuperaste tu premio de un ThunderDrop interrumpido:"));
                        deliverReward(player, reward, finalRar);
                    }
                }
            });
        });
    }

    private void deliverReward(Player player, DropReward reward, DropRarity rarity) {
        if (reward.permissionCheck() != null && !reward.permissionCheck().isEmpty()
                && player.hasPermission(reward.permissionCheck())) {
            double comp = Math.max(500.0, reward.duplicateCompensationMoney());
            depositMoney(player, comp);
            player.sendMessage(TextUtil.legacy(prefix + "&eYa poseías " + reward.displayName()
                    + "&e. Recibiste compensación: &a+$" + TextUtil.formatMoney(comp)));
            return;
        }

        switch (reward.type()) {
            case MONEY -> depositMoney(player, reward.moneyAmount());
            case XP -> {
                if (useThunderLevelsXp && Bukkit.getPluginManager().isPluginEnabled("ThunderLevels")) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "tl addxp " + player.getName() + " " + reward.xpAmount());
                } else {
                    player.giveExp((int) Math.min(Integer.MAX_VALUE, reward.xpAmount()));
                }
            }
            case ZAFIROS -> {
                boolean hasPoints = Bukkit.getPluginManager().isPluginEnabled("PlayerPoints")
                        || Bukkit.getPluginManager().isPluginEnabled("ThunderCurrencys");
                if (hasPoints && zafirosCommand != null && !zafirosCommand.isBlank()) {
                    String cmd = zafirosCommand
                            .replace("%player%", player.getName())
                            .replace("%amount%", String.valueOf(reward.zafirosAmount()));
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                } else {
                    double fallbackMoney = reward.zafirosAmount() * zafiroMoneyFallbackRate;
                    depositMoney(player, fallbackMoney);
                    player.sendMessage(TextUtil.legacy(prefix + "&7(&bZafiros &7convertidos a &a+$" + TextUtil.formatMoney(fallbackMoney) + " &7en este nodo)"));
                }
            }
            case ITEM -> {
                ItemStack stack = TextUtil.resolveIaItem(reward.iaIconId());
                if (stack == null) {
                    stack = new ItemStack(reward.itemMaterial(), reward.itemAmount());
                } else {
                    stack.setAmount(reward.itemAmount());
                }
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
                for (ItemStack extra : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), extra);
                }
            }
            case COMMAND -> {
                if (reward.command() != null && !reward.command().isBlank()) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), reward.command().replace("%player%", player.getName()));
                }
            }
        }

        player.sendMessage(TextUtil.legacy(prefix + "&7Obtuviste " + rarity.getCanonicalLoreLine()
                + " &8→ &f" + reward.displayName()));

        boolean shouldBroadcast = reward.broadcast()
                || (rarity == DropRarity.DIVINA && broadcastDivine)
                || (rarity == DropRarity.MITICA && broadcastMythic);
        if (shouldBroadcast) {
            Bukkit.broadcast(TextUtil.legacy(prefix + "&e&l" + player.getName()
                    + " &7abrió un ThunderDrop " + rarity.getCanonicalLoreLine()
                    + " &7y ganó &f" + reward.displayName() + "&7!"));
        }
    }

    private void depositMoney(Player player, double amount) {
        if (amount <= 0) return;
        Economy eco = plugin.getEconomy();
        if (eco == null) return;
        EconomyResponse resp = eco.depositPlayer(player, amount);
        if (resp == null || !resp.transactionSuccess()) {
            plugin.getLogger().warning("Fallo depositando $" + amount + " a " + player.getName());
        }
    }

    public String getPrefix() { return prefix; }
    public int getEpicPityThreshold() { return epicPityThreshold; }
    public int getMythicPityThreshold() { return mythicPityThreshold; }
    public double getRarityChance(DropRarity r) { return rarityChances.getOrDefault(r, 0.0); }
    public List<DropReward> getRewardsForRarity(DropRarity r) {
        return Collections.unmodifiableList(pools.getOrDefault(r, Collections.emptyList()));
    }
}
