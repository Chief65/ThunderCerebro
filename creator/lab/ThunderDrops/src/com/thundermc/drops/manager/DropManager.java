package com.thundermc.drops.manager;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.database.DropDatabase;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
import com.thundermc.drops.model.DropTier;
import com.thundermc.drops.model.PendingDrop;
import com.thundermc.drops.model.PlayerDropData;
import com.thundermc.drops.util.TextUtil;
import com.thundermc.drops.util.TotemEffectUtil;
import net.kyori.adventure.title.Title;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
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

    private static final String LOOTBOX_ICON_GLYPH = "\uEF42";

    private static final class ReceiveBatch {
        int amount;
        DropTier tier;
        BukkitTask task;

        ReceiveBatch(int amount, DropTier tier) {
            this.amount = amount;
            this.tier = tier;
        }
    }

    private final ThunderDropsPlugin plugin;
    private final NamespacedKey dropItemRarityKey;

    private final Map<UUID, PlayerDropData> cache = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerDropData> pendingSaves = new ConcurrentHashMap<>();
    private final Map<UUID, ReceiveBatch> receiveBatches = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastTotemNoticeMs = new ConcurrentHashMap<>();
    private final Map<DropRarity, Double> rarityChances = new EnumMap<>(DropRarity.class);
    private final Map<DropRarity, List<DropReward>> pools = new EnumMap<>(DropRarity.class);
    private final Map<String, DropReward> rewardById = new HashMap<>();

    private String prefix;
    private boolean totemOnReceive = true;
    private boolean totemOnMythicDivineReveal = true;
    private long totemCooldownMs = 4000L;
    private long batchDelayTicks = 10L;
    private int epicPityThreshold = 12;
    private int mythicPityThreshold = 45;
    private String zafirosCommand = "points give %player% %amount%";
    private double zafiroMoneyFallbackRate = 150.0;
    private boolean useThunderLevelsXp = true;
    private boolean broadcastMythic = true;
    private boolean broadcastDivine = true;
    private boolean broadcastBossMax = true;

    public DropManager(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
        this.dropItemRarityKey = new NamespacedKey(plugin, "thunder_drop_rarity");
        loadConfig();
    }

    public void loadConfig() {
        plugin.reloadConfig();
        TextUtil.clearCaches();

        prefix = plugin.getConfig().getString("settings.prefix", "&8[&#FEEB00&lLootbox&8] &r");
        totemOnReceive = plugin.getConfig().getBoolean("settings.notifications.totem-on-receive", true);
        totemOnMythicDivineReveal = plugin.getConfig().getBoolean("settings.notifications.totem-on-mythic-divine-reveal", true);
        totemCooldownMs = Math.max(500L, plugin.getConfig().getLong("settings.notifications.totem-cooldown-ms", 4000L));
        batchDelayTicks = Math.max(1L, plugin.getConfig().getLong("settings.notifications.batch-delay-ticks", 10L));

        epicPityThreshold = Math.max(1, plugin.getConfig().getInt("settings.pity.epic-threshold", 12));
        mythicPityThreshold = Math.max(1, plugin.getConfig().getInt("settings.pity.mythic-threshold", 45));
        zafirosCommand = plugin.getConfig().getString("settings.zafiros-command", "points give %player% %amount%");
        zafiroMoneyFallbackRate = Math.max(0.0, plugin.getConfig().getDouble("settings.zafiro-money-fallback-rate", 150.0));
        useThunderLevelsXp = plugin.getConfig().getBoolean("settings.use-thunderlevels-xp", true);
        broadcastMythic = plugin.getConfig().getBoolean("settings.broadcast-mythic", true);
        broadcastDivine = plugin.getConfig().getBoolean("settings.broadcast-divine", true);
        broadcastBossMax = plugin.getConfig().getBoolean("settings.broadcast-boss-max", true);

        rarityChances.clear();
        rarityChances.put(DropRarity.SUPER, plugin.getConfig().getDouble("settings.rarity-chances.SUPER", 50.0));
        rarityChances.put(DropRarity.RARA, plugin.getConfig().getDouble("settings.rarity-chances.RARA", 28.0));
        rarityChances.put(DropRarity.EPICA, plugin.getConfig().getDouble("settings.rarity-chances.EPICA", 15.0));
        rarityChances.put(DropRarity.MITICA, plugin.getConfig().getDouble("settings.rarity-chances.MITICA", 5.5));
        rarityChances.put(DropRarity.DIVINA, plugin.getConfig().getDouble("settings.rarity-chances.DIVINA", 1.5));

        rarityChances.put(DropRarity.BOSS_1, plugin.getConfig().getDouble("settings.boss-tier-chances.BOSS_1", 60.0));
        rarityChances.put(DropRarity.BOSS_2, plugin.getConfig().getDouble("settings.boss-tier-chances.BOSS_2", 30.0));
        rarityChances.put(DropRarity.BOSS_3, plugin.getConfig().getDouble("settings.boss-tier-chances.BOSS_3", 10.0));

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
        lastTotemNoticeMs.remove(uuid);
        ReceiveBatch batch = receiveBatches.remove(uuid);
        if (batch != null && batch.task != null) {
            batch.task.cancel();
        }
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

    public void shutdownNotifications() {
        for (ReceiveBatch b : receiveBatches.values()) {
            if (b.task != null) b.task.cancel();
        }
        receiveBatches.clear();
        lastTotemNoticeMs.clear();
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
     * Compatibilidad: añade Lootboxes Super a la Bóveda.
     */
    public void giveStandardDrops(Player target, int amount, boolean notify) {
        giveDrops(target, DropTier.SUPER, amount, notify);
    }

    /**
     * Añade Lootboxes de CUALQUIER tipo (Super, Rara, Épica, Mítica, Divina o Jefes) a la Bóveda,
     * disparando la animación de Tótem + Título + Sonido con el sprite y color exacto de esa calidad.
     */
    public void giveDrops(Player target, DropTier tier, int amount, boolean notify) {
        if (target == null || amount <= 0) return;
        DropTier eff = tier != null ? tier : DropTier.SUPER;
        PlayerDropData data = getPlayerData(target.getUniqueId());
        data.addDrops(eff, amount);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.getDatabase().savePlayer(data));
        if (notify && target.isOnline()) {
            String label = formatTierPlural(eff, amount);
            target.sendMessage(TextUtil.legacy(prefix + "&fRecibiste " + eff.getColor() + "&l+" + amount + " " + label
                    + " &8(&eUsa /lootbox para abrirla" + (amount > 1 ? "s" : "") + "&8)"));
            queueReceiveCelebration(target, amount, eff);
        }
    }

    private String formatTierPlural(DropTier tier, int amount) {
        if (tier == DropTier.JEFES) {
            return amount > 1 ? "Lootboxes de Jefes" : "Lootbox de Jefes";
        }
        if (tier == DropTier.SUPER) {
            return amount > 1 ? "Lootboxes Super" : "Lootbox Super";
        }
        String base = tier.getBaseRarity().getDisplayName();
        return amount > 1 ? ("Lootboxes " + base + "s") : ("Lootbox " + base);
    }

    public void queueReceiveCelebration(Player target, int amount, DropTier tier) {
        if (target == null || !target.isOnline() || amount <= 0) return;
        UUID uuid = target.getUniqueId();
        DropTier eff = tier != null ? tier : DropTier.SUPER;

        ReceiveBatch existing = receiveBatches.get(uuid);
        if (existing != null) {
            existing.amount += amount;
            if (eff.ordinal() > existing.tier.ordinal()) {
                existing.tier = eff;
            }
            return;
        }

        ReceiveBatch batch = new ReceiveBatch(amount, eff);
        receiveBatches.put(uuid, batch);
        batch.task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            ReceiveBatch done = receiveBatches.remove(uuid);
            if (done == null || !target.isOnline()) return;
            triggerReceiveCelebration(target, done.amount, done.tier);
        }, batchDelayTicks);
    }

    private void triggerReceiveCelebration(Player target, int amount, DropTier tier) {
        if (target == null || !target.isOnline()) return;
        UUID uuid = target.getUniqueId();
        String labelUpper = formatTierPlural(tier, amount).toUpperCase(Locale.ROOT);
        int tierCount = getPlayerData(uuid).getCount(tier);
        long now = System.currentTimeMillis();
        long last = lastTotemNoticeMs.getOrDefault(uuid, 0L);

        boolean inCeremony = plugin.getCeremonyGui() != null && plugin.getCeremonyGui().isInCeremony(uuid);
        boolean canPlayTotem = totemOnReceive && !inCeremony && (now - last >= totemCooldownMs);

        if (canPlayTotem) {
            lastTotemNoticeMs.put(uuid, now);

            // 1. Animación de Tótem 100% client-side con el sprite Iconic Chest de esa calidad
            TotemEffectUtil.playCustomTotem(plugin, target, tier.getTotemIaId());

            // 2. Título con sprite + cantidad recibida y subtítulo con acción rápida
            boolean bedrock = TextUtil.isBedrockPlayer(target);
            String titlePrefix = bedrock ? "" : ("&#FFFFFF" + LOOTBOX_ICON_GLYPH + " ");
            target.showTitle(Title.title(
                    TextUtil.legacy(titlePrefix + tier.getColor() + "&l+" + amount + " " + labelUpper),
                    TextUtil.legacy("&7En Bóveda: &e" + tierCount + " &8· &fUsa &e/lootbox &fpara abrir"),
                    Title.Times.times(Duration.ofMillis(120), Duration.ofMillis(1900), Duration.ofMillis(380))
            ));

            // 3. Combo de sonido dinámico acorde a la calidad recibida
            float pitchBoost = Math.min(0.25f, (amount - 1) * 0.04f);
            target.playSound(target.getLocation(), Sound.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.85f, 1.15f + pitchBoost);
            target.playSound(target.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.25f + pitchBoost);
            if (tier == DropTier.DIVINA || tier == DropTier.MITICA || tier == DropTier.JEFES) {
                target.playSound(target.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.75f, 1.15f);
            } else {
                target.playSound(target.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.70f, 1.35f + pitchBoost);
            }

            target.spawnParticle(Particle.HAPPY_VILLAGER, target.getLocation().add(0, 1.2, 0), 14, 0.5, 0.4, 0.5, 0.02);
            target.spawnParticle(Particle.END_ROD, target.getLocation().add(0, 1.1, 0), 8, 0.4, 0.35, 0.4, 0.04);
        } else {
            target.sendActionBar(TextUtil.legacy(tier.getColor() + "&l+" + amount + " " + labelUpper
                    + " &8· &7Disponibles: &e" + tierCount + " &8(&e/lootbox&8)"));
            target.playSound(target.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.35f);
            target.playSound(target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.7f, 1.35f);
        }
    }

    public ItemStack createPhysicalDropItem(DropTier tier, int amount) {
        DropTier eff = tier != null ? tier : DropTier.SUPER;
        List<String> lore = eff.isBoss()
                ? List.of(
                        " " + DropRarity.BOSS_1.getCanonicalLoreLine(),
                        "",
                        "&7Un cofre forjado con botín de Jefes.",
                        "&7Haz &eClick Derecho &7para iniciar la",
                        "&7mejora interactiva de &e3 niveles&7.",
                        "",
                        "&8• Niveles posibles: &#FF6A1AI &8→ &#E61C5DII &8→ &#FFB800III"
                )
                : List.of(
                        " " + eff.getBaseRarity().getCanonicalLoreLine(),
                        "",
                        "&7Un cofre cargado de recompensas.",
                        "&7Haz &eClick Derecho &7para iniciar la",
                        "&7apertura interactiva de &e4 toques&7.",
                        "",
                        "&8• Calidad mínima: " + eff.getColor() + eff.getBaseRarity().getDisplayName()
                );

        ItemStack stack = TextUtil.makeItem(
                eff.getSmallIaId(),
                Material.CHEST,
                eff.getColor() + "&l" + eff.getDisplayName(),
                lore,
                amount,
                false
        );
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(dropItemRarityKey, PersistentDataType.STRING, eff.getId());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public DropTier readPhysicalDropTier(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        String id = meta.getPersistentDataContainer().get(dropItemRarityKey, PersistentDataType.STRING);
        return DropTier.fromId(id);
    }

    /**
     * Abre 1 Lootbox del tipo indicado consumida atómicamente de la Bóveda.
     */
    public PendingDrop beginOpeningFromVault(Player player, DropTier tier) {
        DropTier eff = tier != null ? tier : DropTier.SUPER;
        PlayerDropData data = getPlayerData(player.getUniqueId());
        if (!data.consumeDrop(eff)) {
            return null;
        }
        return rollAndPersistPending(player, data, eff);
    }

    /**
     * Apertura inmediata de cualquier tipo de Lootbox sin consumir de la Bóveda.
     */
    public PendingDrop beginImmediateOpening(Player player, DropTier tier) {
        PlayerDropData data = getPlayerData(player.getUniqueId());
        DropTier eff = tier != null ? tier : DropTier.SUPER;
        return rollAndPersistPending(player, data, eff);
    }

    private PendingDrop rollAndPersistPending(Player player, PlayerDropData data, DropTier tier) {
        DropRarity minRarity = tier.getBaseRarity();
        DropRarity finalRarity = tier.isBoss()
                ? rollBossRarity()
                : rollStandardFinalRarity(data, minRarity);

        DropReward reward = rollRewardFromPool(finalRarity);
        if (reward == null) {
            reward = new DropReward("fallback_money", finalRarity, 1.0, DropReward.RewardType.MONEY,
                    finalRarity.getLegacyColor() + "Bolsa de Monedas &8(&a+$1,000&8)",
                    Material.GOLD_INGOT, "", 1000.0, 0L, 0, Material.GOLD_INGOT, 1, "", "", 0.0, false, List.of());
        }

        data.recordOpening(finalRarity);
        int totalTaps = tier.getTotalTaps();
        DropRarity[] steps = tier.isBoss()
                ? buildBossTapSequence(finalRarity, totalTaps)
                : buildStandardTapSequence(minRarity, finalRarity, totalTaps);

        plugin.getDatabase().savePlayer(data);
        long dbId = plugin.getDatabase().insertPending(player.getUniqueId(), tier.getId(), finalRarity.getId(), reward.id());

        return new PendingDrop(dbId, player.getUniqueId(), tier, minRarity, totalTaps, steps, finalRarity, reward);
    }

    private DropRarity rollBossRarity() {
        DropRarity[] bossVals = DropRarity.bossValues();
        double totalWeight = 0.0;
        for (DropRarity r : bossVals) {
            totalWeight += Math.max(0.0, rarityChances.getOrDefault(r, 0.0));
        }
        if (totalWeight <= 0.0) return DropRarity.BOSS_1;
        double roll = ThreadLocalRandom.current().nextDouble() * totalWeight;
        double acc = 0.0;
        for (DropRarity r : bossVals) {
            acc += Math.max(0.0, rarityChances.getOrDefault(r, 0.0));
            if (roll <= acc) return r;
        }
        return DropRarity.BOSS_1;
    }

    private DropRarity rollStandardFinalRarity(PlayerDropData data, DropRarity minRarity) {
        if (minRarity == DropRarity.DIVINA) {
            return DropRarity.DIVINA;
        }

        DropRarity floor = minRarity;
        if (data.getPityMythic() + 1 >= mythicPityThreshold && floor.getIndex() < DropRarity.MITICA.getIndex()) {
            floor = DropRarity.MITICA;
        } else if (data.getPityEpic() + 1 >= epicPityThreshold && floor.getIndex() < DropRarity.EPICA.getIndex()) {
            floor = DropRarity.EPICA;
        }

        DropRarity[] stdVals = DropRarity.standardValues();
        double totalWeight = 0.0;
        for (DropRarity r : stdVals) {
            if (r.getIndex() >= floor.getIndex()) {
                totalWeight += Math.max(0.0, rarityChances.getOrDefault(r, 0.0));
            }
        }
        if (totalWeight <= 0.0) return floor;

        double roll = ThreadLocalRandom.current().nextDouble() * totalWeight;
        double acc = 0.0;
        for (DropRarity r : stdVals) {
            if (r.getIndex() < floor.getIndex()) continue;
            acc += Math.max(0.0, rarityChances.getOrDefault(r, 0.0));
            if (roll <= acc) return r;
        }
        return floor;
    }

    private DropRarity[] buildBossTapSequence(DropRarity target, int totalTaps) {
        DropRarity[] steps = new DropRarity[totalTaps + 1];
        steps[0] = DropRarity.BOSS_1;
        int targetLevel = Math.max(0, target.getIndex() - DropRarity.BOSS_1.getIndex()); // 0..2

        if (targetLevel == 0) {
            for (int i = 1; i <= totalTaps; i++) steps[i] = DropRarity.BOSS_1;
            return steps;
        }

        int[] deltaAtTap = new int[totalTaps + 1];
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (targetLevel == 2) {
            // 2 subidas distribuidas limpiamente entre los 3 toques
            int t1 = rng.nextInt(1, totalTaps);     // 1 o 2
            int t2 = rng.nextInt(t1 + 1, totalTaps + 1); // 2 o 3
            deltaAtTap[t1]++;
            deltaAtTap[t2]++;
        } else {
            // 1 subida aleatoria en alguno de los 3 toques
            deltaAtTap[rng.nextInt(1, totalTaps + 1)]++;
        }

        int cur = 0;
        for (int t = 1; t <= totalTaps; t++) {
            cur = Math.min(targetLevel, cur + deltaAtTap[t]);
            steps[t] = DropRarity.fromBossLevel(cur);
        }
        steps[totalTaps] = target;
        return steps;
    }

    private DropRarity[] buildStandardTapSequence(DropRarity start, DropRarity target, int totalTaps) {
        DropRarity[] steps = new DropRarity[totalTaps + 1];
        steps[0] = start;
        int cur = start.getIndex();
        int goal = Math.max(cur, target.getIndex());
        int jumpsNeeded = goal - cur;

        if (jumpsNeeded == 0) {
            for (int i = 1; i <= totalTaps; i++) steps[i] = start;
            return steps;
        }

        int[] deltaAtTap = new int[totalTaps + 1];
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int j = 0; j < jumpsNeeded; j++) {
            int chosenTap;
            if (jumpsNeeded == totalTaps) {
                chosenTap = j + 1;
            } else {
                int tries = 0;
                do {
                    chosenTap = rng.nextInt(1, totalTaps + 1);
                    tries++;
                } while (deltaAtTap[chosenTap] >= 2 && tries < 10);
            }
            deltaAtTap[chosenTap]++;
        }

        for (int t = 1; t <= totalTaps; t++) {
            cur = Math.min(goal, cur + deltaAtTap[t]);
            steps[t] = DropRarity.fromStandardIndex(cur);
        }
        steps[totalTaps] = target;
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
                        player.sendMessage(TextUtil.legacy(prefix + "&eRecuperaste tu premio de una Lootbox interrumpida:"));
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
                || (rarity == DropRarity.MITICA && broadcastMythic)
                || (rarity == DropRarity.BOSS_3 && broadcastBossMax);
        if (shouldBroadcast) {
            Bukkit.broadcast(TextUtil.legacy(prefix + "&e&l" + player.getName()
                    + " &7abrió una Lootbox " + rarity.getCanonicalLoreLine()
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
    public boolean isTotemOnMythicDivineReveal() { return totemOnMythicDivineReveal; }
    public int getEpicPityThreshold() { return epicPityThreshold; }
    public int getMythicPityThreshold() { return mythicPityThreshold; }
    public double getRarityChance(DropRarity r) { return rarityChances.getOrDefault(r, 0.0); }
    public List<DropReward> getRewardsForRarity(DropRarity r) {
        return Collections.unmodifiableList(pools.getOrDefault(r, Collections.emptyList()));
    }
}
