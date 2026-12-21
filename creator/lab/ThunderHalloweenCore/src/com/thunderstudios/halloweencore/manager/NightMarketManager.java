package com.thunderstudios.halloweencore.manager;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class NightMarketManager {

    public static class MarketOffer {
        public final String id;
        public final String displayName;
        public final Material iconMaterial;
        public final String serverItemId;
        public final String command;
        public final int giveAmount;
        public final int priceEssences;
        public final double priceMoney;
        public final int priceSouls;
        public final int priceXp;
        public final int maxStock;
        public final double weight;
        public final boolean exclusive;
        public final boolean megaExclusive;
        public final String requiredServerItemId;
        public final String requiredServerItemLabel;

        public MarketOffer(String id, String displayName, Material iconMaterial,
                           String serverItemId, String command, int giveAmount,
                           int priceEssences, double priceMoney, int priceSouls, int priceXp,
                           int maxStock, double weight, boolean exclusive, boolean megaExclusive,
                           String requiredServerItemId, String requiredServerItemLabel) {
            this.id = id;
            this.displayName = displayName;
            this.iconMaterial = iconMaterial;
            this.serverItemId = serverItemId;
            this.command = command;
            this.giveAmount = Math.max(1, giveAmount);
            this.priceEssences = Math.max(1, priceEssences);
            this.priceMoney = Math.max(0.0, priceMoney);
            this.priceSouls = Math.max(0, priceSouls);
            this.priceXp = Math.max(0, priceXp);
            this.maxStock = Math.max(1, maxStock);
            this.weight = Math.max(0.1, weight);
            this.exclusive = exclusive;
            this.megaExclusive = megaExclusive;
            this.requiredServerItemId = requiredServerItemId != null ? requiredServerItemId : "";
            this.requiredServerItemLabel = requiredServerItemLabel != null ? requiredServerItemLabel : "";
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final File stateFile;
    private YamlConfiguration stateYaml;

    private final Map<String, MarketOffer> catalog = new HashMap<>();
    private final List<String> catalogOrder = new ArrayList<>();

    private long cycleId = 1L;
    private long nextRotationMillis = 0L;
    private final List<String> activeOfferIds = new ArrayList<>();
    private final Set<String> revealingKeys = new HashSet<>();

    public NightMarketManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "nightmarket.yml");
        reloadCatalogAndState();
    }

    public void reloadCatalogAndState() {
        loadCatalog();
        loadState();
        ensureValidCycle();
    }

    private void loadCatalog() {
        catalog.clear();
        catalogOrder.clear();

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("nightmarket.items");
        if (sec == null) return;

        for (String id : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(id);
            if (s == null) continue;

            String name = s.getString("name", id);
            String matStr = s.getString("icon", "CHEST").toUpperCase();
            Material mat = Material.matchMaterial(matStr);
            if (mat == null || mat == Material.AIR) mat = Material.CHEST;

            String serverItem = s.getString("serveritem-id", "");
            String command = s.getString("command", "");
            int amount = Math.max(1, s.getInt("amount", 1));
            int priceEss = Math.max(0, s.getInt("price-essences", 50));
            double configuredMoney = s.getDouble("price-money", 0.0);
            double priceMoney = Double.isFinite(configuredMoney) ? Math.max(0.0, configuredMoney) : 0.0;
            int priceSouls = Math.max(0, s.getInt("price-souls", 0));
            int priceXp = Math.max(0, s.getInt("price-xp", 0));
            int stock = Math.max(1, s.getInt("stock", 1));
            double configuredWeight = s.getDouble("weight", 10.0);
            double weight = Double.isFinite(configuredWeight) ? Math.max(0.0, configuredWeight) : 0.0;
            boolean exclusive = s.getBoolean("exclusive", false);
            boolean megaExclusive = s.getBoolean("mega-exclusive", false);
            String reqItem = s.getString("required-serveritem-id", "");
            String reqItemLabel = s.getString("required-serveritem-name", reqItem);

            MarketOffer offer = new MarketOffer(
                    id, name, mat, serverItem, command, amount,
                    priceEss, priceMoney, priceSouls, priceXp,
                    stock, weight, exclusive, megaExclusive,
                    reqItem, reqItemLabel
            );
            catalog.put(id, offer);
            catalogOrder.add(id);
        }
    }

    private void loadState() {
        if (!stateFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                stateFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("[NightMarket] No se pudo crear nightmarket.yml: " + e.getMessage());
            }
        }
        // No sustituir silenciosamente compras/rotacion si el YAML se corrompe.
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(stateFile);
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException ex) {
            throw new IllegalStateException("nightmarket.yml invalido: no se sobrescribiran los datos", ex);
        }
        stateYaml = loaded;
        cycleId = stateYaml.getLong("cycle-id", 1L);
        nextRotationMillis = stateYaml.getLong("next-rotation-millis", 0L);
        activeOfferIds.clear();
        activeOfferIds.addAll(stateYaml.getStringList("active-offers"));
    }

    private void saveState() {
        if (stateYaml == null) return;
        stateYaml.set("cycle-id", cycleId);
        stateYaml.set("next-rotation-millis", nextRotationMillis);
        stateYaml.set("active-offers", activeOfferIds);
        try {
            java.nio.file.Path target = stateFile.toPath();
            java.nio.file.Path tmp = java.nio.file.Files.createTempFile(target.getParent(), ".nightmarket-", ".tmp");
            try {
                java.nio.file.Files.writeString(tmp, stateYaml.saveToString(), java.nio.charset.StandardCharsets.UTF_8);
                try {
                    java.nio.file.Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                    java.nio.file.Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                java.nio.file.Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("[NightMarket] Error guardando nightmarket.yml: " + e.getMessage());
        }
    }

    public void ensureValidCycle() {
        long now = System.currentTimeMillis();
        boolean missingOffers = activeOfferIds.size() < 5 && catalogOrder.size() >= 5;
        boolean invalidId = false;
        for (String id : activeOfferIds) {
            if (!catalog.containsKey(id)) {
                invalidId = true;
                break;
            }
        }
        if (now >= nextRotationMillis || missingOffers || invalidId || activeOfferIds.isEmpty()) {
            rerollNow();
        }
    }

    public void rerollNow() {
        long hours = Math.max(1L, plugin.getConfig().getLong("nightmarket.rotation-hours", 12L));
        long now = System.currentTimeMillis();
        cycleId++;
        nextRotationMillis = now + (hours * 3600_000L);
        activeOfferIds.clear();
        revealingKeys.clear();

        List<MarketOffer> pool = new ArrayList<>();
        for (String id : catalogOrder) {
            pool.add(catalog.get(id));
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int targetCount = Math.min(5, pool.size());

        for (int i = 0; i < targetCount; i++) {
            double totalWeight = 0.0;
            for (MarketOffer o : pool) totalWeight += o.weight;
            double pick = rng.nextDouble(0.0, Math.max(0.0001, totalWeight));
            double acc = 0.0;
            MarketOffer chosen = pool.get(0);
            for (MarketOffer o : pool) {
                acc += o.weight;
                if (acc >= pick) {
                    chosen = o;
                    break;
                }
            }
            activeOfferIds.add(chosen.id);
            pool.remove(chosen);
        }

        stateYaml.set("purchases", null);
        stateYaml.set("revealed", null);
        stateYaml.set("player_offers", null);
        stateYaml.set("rerolls", null);
        saveState();
    }

    public int getPlayerRerollsUsed(UUID playerUuid) {
        ensureValidCycle();
        if (stateYaml == null) return 0;
        return stateYaml.getInt("rerolls." + playerUuid, 0);
    }

    public double getNextRerollCost(UUID playerUuid) {
        int used = Math.max(0, getPlayerRerollsUsed(playerUuid));
        int shift = Math.min(used, 40);
        return 10000.0 * (1L << shift);
    }

    public void rerollForPlayer(UUID playerUuid) {
        ensureValidCycle();
        List<MarketOffer> pool = new ArrayList<>();
        for (String id : catalogOrder) {
            pool.add(catalog.get(id));
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int targetCount = Math.min(5, pool.size());
        List<String> chosenIds = new ArrayList<>(targetCount);

        for (int i = 0; i < targetCount; i++) {
            double totalWeight = 0.0;
            for (MarketOffer o : pool) totalWeight += o.weight;
            double pick = rng.nextDouble(0.0, Math.max(0.0001, totalWeight));
            double acc = 0.0;
            MarketOffer chosen = pool.get(0);
            for (MarketOffer o : pool) {
                acc += o.weight;
                if (acc >= pick) {
                    chosen = o;
                    break;
                }
            }
            chosenIds.add(chosen.id);
            pool.remove(chosen);
        }

        stateYaml.set("player_offers." + playerUuid, chosenIds);
        stateYaml.set("revealed." + playerUuid, null);
        int used = stateYaml.getInt("rerolls." + playerUuid, 0);
        stateYaml.set("rerolls." + playerUuid, used + 1);
        saveState();
    }

    public List<MarketOffer> getActiveOffers() {
        return getActiveOffers(null);
    }

    public List<MarketOffer> getActiveOffers(UUID playerUuid) {
        ensureValidCycle();
        List<String> ids = activeOfferIds;
        if (playerUuid != null && stateYaml != null) {
            List<String> custom = stateYaml.getStringList("player_offers." + playerUuid);
            if (custom != null && !custom.isEmpty()) {
                ids = custom;
            }
        }
        List<MarketOffer> out = new ArrayList<>();
        for (String id : ids) {
            MarketOffer o = catalog.get(id);
            if (o != null) out.add(o);
        }
        return out;
    }

    public List<MarketOffer> getAllCatalogOffers() {
        List<MarketOffer> out = new ArrayList<>(catalogOrder.size());
        for (String id : catalogOrder) {
            MarketOffer o = catalog.get(id);
            if (o != null) out.add(o);
        }
        return out;
    }

    // El slot de la suerte siempre es el primero (indice 0 -> slot 12)
    public int getLuckySlotIndex() {
        return 0;
    }

    private double getDiscountFactor(int index) {
        if (index == 0) {
            double discount = plugin.getConfig().getDouble("nightmarket.lucky-discount", 0.25);
            return Math.max(0.05, 1.0 - discount);
        }
        return 1.0;
    }

    public int getEffectiveEssences(MarketOffer offer, int index) {
        return Math.max(1, (int) Math.floor(offer.priceEssences * getDiscountFactor(index)));
    }

    public double getEffectiveMoney(MarketOffer offer, int index) {
        if (offer.priceMoney <= 0.0) return 0.0;
        return Math.round(offer.priceMoney * getDiscountFactor(index));
    }

    public int getEffectiveSouls(MarketOffer offer, int index) {
        if (offer.priceSouls <= 0) return 0;
        return Math.max(1, (int) Math.floor(offer.priceSouls * getDiscountFactor(index)));
    }

    public int getEffectiveXp(MarketOffer offer, int index) {
        if (offer.priceXp <= 0) return 0;
        return Math.max(1, (int) Math.floor(offer.priceXp * getDiscountFactor(index)));
    }

    public boolean isRevealed(UUID playerUuid, int index) {
        if (stateYaml == null) return false;
        return stateYaml.getBoolean("revealed." + playerUuid + ".slot_" + index, false);
    }

    public void setRevealed(UUID playerUuid, int index) {
        if (stateYaml == null) return;
        stateYaml.set("revealed." + playerUuid + ".slot_" + index, true);
        saveState();
    }

    public boolean isRevealing(UUID playerUuid, int index) {
        return revealingKeys.contains(playerUuid + ":" + index);
    }

    public int getPurchasedCount(UUID playerUuid, String offerId) {
        if (stateYaml == null) return 0;
        return stateYaml.getInt("purchases." + playerUuid + "." + offerId, 0);
    }

    public void incrementPurchasedCount(UUID playerUuid, String offerId) {
        if (stateYaml == null) return;
        int cur = getPurchasedCount(playerUuid, offerId);
        stateYaml.set("purchases." + playerUuid + "." + offerId, cur + 1);
        saveState();

        Player p = Bukkit.getPlayer(playerUuid);
        var st = plugin.getDatabase().getOrCreateStats(playerUuid, p != null ? p.getName() : null);
        st.nightMarketBuys += 1;
        plugin.getDatabase().savePlayerAsync(st);
    }

    public String getFormattedRemainingTime() {
        ensureValidCycle();
        long diff = Math.max(0L, nextRotationMillis - System.currentTimeMillis());
        long totalSec = diff / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        return String.format("%02d:%02d:%02d", h, m, s);
    }

    public ItemStack buildMysteryIcon(int index) {
        boolean isLucky = (index == 0);
        Material mat = isLucky ? Material.YELLOW_STAINED_GLASS_PANE : Material.PURPLE_STAINED_GLASS_PANE;
        ItemStack pane = new ItemStack(mat, 1);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            if (isLucky) {
                meta.setDisplayName(ColorUtil.color("&#FEEB00🍀 Carta de la Suerte &8(&a-25% DTO&8)"));
                meta.setLore(ColorUtil.colorList(List.of(
                        "&8ɴɪɢʜᴛ ᴍᴀʀᴋᴇᴛ • ᴏꜰᴇʀᴛᴀ ᴏᴄᴜʟᴛᴀ",
                        "",
                        " &7¡Esta carta tiene un &#FEEB0025% de descuento",
                        " &7en todos sus requisitos!",
                        "",
                        "&#FEEB00▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴅᴇꜱᴄᴜʙʀɪʀ"
                )));
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            } else {
                meta.setDisplayName(ColorUtil.color("&#FF6A00✦ Carta Misteriosa #" + (index + 1)));
                meta.setLore(ColorUtil.colorList(List.of(
                        "&8ɴɪɢʜᴛ ᴍᴀʀᴋᴇᴛ • ᴏꜰᴇʀᴛᴀ ᴏᴄᴜʟᴛᴀ",
                        "",
                        " &7Haz clic para revelar el objeto",
                        " &7disponible en esta rotación.",
                        "",
                        "&e▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴅᴇꜱᴄᴜʙʀɪʀ"
                )));
            }
            pane.setItemMeta(meta);
        }
        return pane;
    }

    public void startRevealAnimation(Player player, Inventory inv, int slot, int index, MarketOffer offer, Runnable onComplete) {
        String key = player.getUniqueId() + ":" + index;
        if (revealingKeys.contains(key)) return;
        revealingKeys.add(key);

        List<MarketOffer> pool = getAllCatalogOffers();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        final int totalSteps = 10;

        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!player.isOnline() || !player.getOpenInventory().getTopInventory().equals(inv)) {
                    setRevealed(player.getUniqueId(), index);
                    revealingKeys.remove(key);
                    cancel();
                    return;
                }

                step++;
                if (step < totalSteps) {
                    if (!pool.isEmpty()) {
                        MarketOffer rnd = pool.get(rng.nextInt(pool.size()));
                        ItemStack flash = new ItemStack(rnd.iconMaterial, 1);
                        ItemMeta fm = flash.getItemMeta();
                        if (fm != null) {
                            fm.setDisplayName(ColorUtil.color("&#FEEB00✦ ᴅᴇꜱᴄᴜʙʀɪᴇɴᴅᴏ..."));
                            flash.setItemMeta(fm);
                        }
                        inv.setItem(slot, flash);
                    }
                    float pitch = 0.8f + (step * 0.1f);
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, pitch);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, pitch);
                } else {
                    setRevealed(player.getUniqueId(), index);
                    revealingKeys.remove(key);
                    if (offer.megaExclusive || index == 0) {
                        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.25f);
                    } else {
                        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.35f);
                    }
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
                    if (onComplete != null) onComplete.run();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 2L);
    }

    public ItemStack buildStatusGlassPane(MarketOffer offer, int index, Player player,
                                          int playerEssences, double playerMoney, int playerSouls, int playerXp) {
        if (!isRevealed(player.getUniqueId(), index)) {
            return makePane(Material.GRAY_STAINED_GLASS_PANE, "&7🔒 Carta sin revelar");
        }
        int remainingStock = Math.max(0, offer.maxStock - getPurchasedCount(player.getUniqueId(), offer.id));
        boolean hasReqItem = offer.requiredServerItemId.isEmpty()
                || plugin.getBridge().countServerItem(player, offer.requiredServerItemId) >= 1;
        boolean canAfford = hasReqItem
                && playerEssences >= getEffectiveEssences(offer, index)
                && playerMoney >= getEffectiveMoney(offer, index)
                && playerSouls >= getEffectiveSouls(offer, index)
                && playerXp >= getEffectiveXp(offer, index);

        if (remainingStock <= 0) {
            return makePane(Material.RED_STAINED_GLASS_PANE, "&c✘ Sin stock en esta rotación");
        }
        if (!canAfford) {
            return makePane(Material.RED_STAINED_GLASS_PANE, "&c✘ Te faltan requisitos");
        }
        return makePane(Material.LIME_STAINED_GLASS_PANE, "&a✔ Puedes comprarlo");
    }

    private ItemStack makePane(Material mat, String name) {
        ItemStack pane = new ItemStack(mat, 1);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name));
            pane.setItemMeta(meta);
        }
        return pane;
    }

    public ItemStack buildOfferIcon(MarketOffer offer, int index, Player player,
                                    int playerEssences, double playerMoney, int playerSouls, int playerXp) {
        int remainingStock = Math.max(0, offer.maxStock - getPurchasedCount(player.getUniqueId(), offer.id));
        boolean isLucky = (index == 0);

        int effEss = getEffectiveEssences(offer, index);
        double effMoney = getEffectiveMoney(offer, index);
        int effSouls = getEffectiveSouls(offer, index);
        int effXp = getEffectiveXp(offer, index);

        boolean hasEss = playerEssences >= effEss;
        boolean hasMoney = playerMoney >= effMoney;
        boolean hasSouls = playerSouls >= effSouls;
        boolean hasXp = playerXp >= effXp;
        int haveReqItem = offer.requiredServerItemId.isEmpty()
                ? 1
                : plugin.getBridge().countServerItem(player, offer.requiredServerItemId);
        boolean hasReqItem = haveReqItem >= 1;
        boolean canAfford = hasReqItem && hasEss && hasMoney && hasSouls && hasXp;

        ItemStack base = resolveBaseIcon(offer);
        ItemMeta meta = base.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(offer.displayName));

            List<String> lore = new ArrayList<>();
            if (offer.megaExclusive) {
                lore.add("&8ᴇᴠᴏ • ꜱᴜᴘᴇʀ ᴇxᴄʟᴜꜱɪᴠᴏ");
            } else if (offer.exclusive) {
                lore.add("&8ᴇxᴄʟᴜꜱɪᴠᴏ • ꜱᴇᴛ ʜᴀʟʟᴏᴡᴇᴇɴ");
            } else {
                lore.add("&8ɴɪɢʜᴛ ᴍᴀʀᴋᴇᴛ • ʜᴀʟʟᴏᴡᴇᴇɴ");
            }
            lore.add("");

            if (isLucky) {
                lore.add("&#FEEB00🍀 ¡ꜱʟᴏᴛ ᴅᴇ ʟᴀ ꜱᴜᴇʀᴛᴇ! &a-25% ᴅᴛᴏ");
                lore.add("");
            }

            lore.add(" &7ᴄᴏꜱᴛᴇ ᴅᴇ ᴄᴏᴍᴘʀᴀ");
            if (!offer.requiredServerItemId.isEmpty()) {
                lore.add("  " + (hasReqItem ? "&a✔" : "&c✘") + " &#FF6A00" + offer.requiredServerItemLabel
                        + ": &f" + Math.min(1, haveReqItem) + "&7/&#FF6A001");
            }
            lore.add("  " + (hasEss ? "&a✔" : "&c✘") + " &#FF6A00Esencias: &f" + playerEssences + "&7/&#FF6A00" + effEss);
            if (effMoney > 0) {
                lore.add("  " + (hasMoney ? "&a✔" : "&c✘") + " &aDinero: &f$" + ColorUtil.formatMoney(playerMoney) + "&7/&a$" + ColorUtil.formatMoney(effMoney));
            }
            if (effSouls > 0) {
                lore.add("  " + (hasSouls ? "&a✔" : "&c✘") + " &3Almas: &f" + playerSouls + "&7/&3" + effSouls);
            }
            if (effXp > 0) {
                lore.add("  " + (hasXp ? "&a✔" : "&c✘") + " &eNiveles XP: &f" + playerXp + "&7/&e" + effXp);
            }
            lore.add("");
            lore.add(" &7ꜱᴛᴏᴄᴋ");
            lore.add(" &8▪ &fDisponible: " + (remainingStock > 0 ? "&a" + remainingStock + "&8/&7" + offer.maxStock : "&c0/" + offer.maxStock));
            lore.add("");

            if (remainingStock <= 0) {
                lore.add("&c✔ ᴀɢᴏᴛᴀᴅᴏ ʜᴀꜱᴛᴀ ʟᴀ ᴘʀᴏxɪᴍᴀ ʀᴏᴛᴀᴄɪᴏɴ");
            } else if (canAfford) {
                lore.add("&a▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴄᴏᴍᴘʀᴀʀ");
            } else {
                lore.add("&c✘ ᴛᴇ ꜰᴀʟᴛᴀɴ ʀᴇǫᴜɪꜱɪᴛᴏꜱ");
            }

            meta.setLore(ColorUtil.colorList(lore));
            if ((isLucky || offer.megaExclusive) && remainingStock > 0) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            base.setItemMeta(meta);
        }
        return base;
    }

    public ItemStack buildPreviewIcon(MarketOffer offer) {
        ItemStack base = resolveBaseIcon(offer);
        ItemMeta meta = base.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(offer.displayName));

            String rarityLabel;
            if (offer.megaExclusive) {
                rarityLabel = "&4★ ꜱᴜᴘᴇʀ ᴍᴇɢᴀ ᴇxᴄʟᴜꜱɪᴠᴏ (ᴇᴠᴏ)";
            } else if (offer.exclusive) {
                rarityLabel = "&#FF6A00◆ ᴇxᴄʟᴜꜱɪᴠᴏ";
            } else if (offer.weight > 12.0) {
                rarityLabel = "&a● ᴘʀᴏʙᴀʙɪʟɪᴅᴀᴅ ᴀʟᴛᴀ";
            } else {
                rarityLabel = "&7● ᴇꜱᴛᴀɴᴅᴀʀ";
            }

            List<String> lore = new ArrayList<>();
            lore.add(rarityLabel);
            lore.add("");
            lore.add(" &7ᴄᴏꜱᴛᴇ ʙᴀꜱᴇ");
            lore.add(" &#FF6A00♦ &fEsencias: &#FF6A00" + offer.priceEssences);
            if (offer.priceMoney > 0) lore.add(" &8▪ &fDinero: &a$" + ColorUtil.formatMoney(offer.priceMoney));
            if (offer.priceSouls > 0) lore.add(" &8▪ &fAlmas: &3" + offer.priceSouls);
            if (offer.priceXp > 0) lore.add(" &8▪ &fXP: &e" + offer.priceXp + " Niveles");
            lore.add("");
            lore.add(" &7ꜱᴛᴏᴄᴋ ᴘᴏʀ ʀᴏᴛᴀᴄɪᴏɴ: &f" + offer.maxStock);

            meta.setLore(ColorUtil.colorList(lore));
            if (offer.megaExclusive) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            base.setItemMeta(meta);
        }
        return base;
    }

    private ItemStack resolveBaseIcon(MarketOffer offer) {
        if (offer.serverItemId != null && !offer.serverItemId.isEmpty()) {
            ItemStack ie = plugin.getBridge().getServerItemTemplate(offer.serverItemId);
            if (ie != null) {
                ItemStack clone = ie.clone();
                clone.setAmount(offer.giveAmount);
                return clone;
            }
        }
        return new ItemStack(offer.iconMaterial, offer.giveAmount);
    }

    public void deliverOffer(Player player, MarketOffer offer) {
        if (offer.command != null && !offer.command.isEmpty()) {
            String cmd = offer.command.replace("%player%", player.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            return;
        }
        if (offer.serverItemId != null && !offer.serverItemId.isEmpty()) {
            plugin.getBridge().giveServerItem(player, offer.serverItemId, offer.giveAmount);
            return;
        }
        ItemStack give = new ItemStack(offer.iconMaterial, offer.giveAmount);
        var leftover = player.getInventory().addItem(give);
        for (ItemStack extra : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), extra);
        }
    }
}
