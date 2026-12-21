package com.thunderstudios.halloweencore.manager;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class MissionManager {

    public enum Difficulty {
        FACIL("&aFácil", "&a"),
        MEDIA("&eMedia", "&e"),
        DIFICIL("&6Difícil", "&6"),
        EXTREMA("&5Extrema", "&5");

        public final String label;
        public final String color;

        Difficulty(String label, String color) {
            this.label = label;
            this.color = color;
        }
    }

    public enum MetricType {
        MOB_KILLS,
        CHESTS_OPENED,
        BOSS_PARTICIPATIONS,
        NIGHTMARKET_BUYS,
        CRATE_OPENS
    }

    public enum Category {
        MOBS("mobs", 11, Material.CARVED_PUMPKIN, "&#FF6A00🎃 &6&lCaza de Mobs",
                "Mobs", "Elimina mobs y calabazas de Halloween", MetricType.MOB_KILLS, "Mata %n% mobs de Halloween"),
        CHESTS("chests", 12, Material.CHEST, "&#FF6A00📦 &6&lCofres de Campamento",
                "Cofres", "Saquea cofres de los campamentos", MetricType.CHESTS_OPENED, "Abre %n% cofres de campamentos"),
        BOSS("boss", 13, Material.NETHER_STAR, "&#FF6A00💀 &6&lCaza del Boss",
                "Boss", "Enfréntate al Jinete Calabaza", MetricType.BOSS_PARTICIPATIONS, "Participa en %n% caza(s) del Boss"),
        NIGHTMARKET("nightmarket", 14, Material.ENDER_CHEST, "&#FF6A00🏮 &6&lNightMarket",
                "Market", "Realiza compras en el NightMarket", MetricType.NIGHTMARKET_BUYS, "Compra %n% veces en el NightMarket"),
        CRATES("crates", 15, Material.ORANGE_CANDLE, "&#FF6A00🔑 &6&lCaja de Halloween",
                "Cajas", "Abre la Caja de Halloween en /cajas", MetricType.CRATE_OPENS, "Abre %n% veces la Caja de Halloween");

        public final String id;
        public final int menuSlot;
        public final Material icon;
        public final String displayName;
        public final String shortTitle;
        public final String subtitle;
        public final MetricType metric;
        public final String taskTemplate;

        Category(String id, int menuSlot, Material icon, String displayName, String shortTitle, String subtitle,
                 MetricType metric, String taskTemplate) {
            this.id = id;
            this.menuSlot = menuSlot;
            this.icon = icon;
            this.displayName = displayName;
            this.shortTitle = shortTitle;
            this.subtitle = subtitle;
            this.metric = metric;
            this.taskTemplate = taskTemplate;
        }

        public static Category fromMenuSlot(int slot) {
            for (Category c : values()) {
                if (c.menuSlot == slot) return c;
            }
            return null;
        }
    }

    public static class KeyReward {
        public final String keyId;
        public final int amount;

        public KeyReward(String keyId, int amount) {
            this.keyId = keyId;
            this.amount = amount;
        }
    }

    public static class MissionDef {
        public final String id;
        public final Category category;
        public final int index; // 0..26 (slot directo en GUI de 36 slots)
        public final Difficulty difficulty;
        public final String title;
        public final String description;
        public final int target;
        public final double moneyReward;
        public final int fragmentsReward;
        public final List<KeyReward> keyRewards;
        public final BoosterManager.BoosterType boosterReward;

        public MissionDef(String id, Category category, int index, Difficulty difficulty,
                          String title, String description, int target, double moneyReward, int fragmentsReward,
                          List<KeyReward> keyRewards, BoosterManager.BoosterType boosterReward) {
            this.id = id;
            this.category = category;
            this.index = index;
            this.difficulty = difficulty;
            this.title = title;
            this.description = description;
            this.target = target;
            this.moneyReward = moneyReward;
            this.fragmentsReward = fragmentsReward;
            this.keyRewards = keyRewards;
            this.boosterReward = boosterReward;
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final Map<Category, List<MissionDef>> byCategory = new EnumMap<>(Category.class);

    public MissionManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        registerAllCategories();
    }

    private void registerAllCategories() {
        registerCategory(Category.MOBS, new int[]{
                10, 25, 50, 75, 100, 150, 200, 250, 300,
                400, 500, 650, 800, 1000, 1250, 1500, 1750, 2000,
                2500, 3000, 3500, 4000, 4500, 5000,
                6500, 8000, 10000
        });
        registerCategory(Category.CHESTS, new int[]{
                1, 2, 3, 5, 8, 10, 12, 15, 20,
                25, 30, 35, 40, 50, 60, 70, 80, 90,
                100, 120, 140, 160, 180, 200,
                250, 300, 400
        });
        registerCategory(Category.BOSS, new int[]{
                1, 2, 3, 4, 5, 6, 7, 8, 10,
                12, 14, 16, 18, 20, 22, 25, 28, 30,
                35, 40, 45, 50, 55, 60,
                75, 90, 100
        });
        registerCategory(Category.NIGHTMARKET, new int[]{
                1, 2, 3, 4, 5, 6, 7, 8, 10,
                12, 14, 16, 18, 20, 22, 25, 28, 30,
                35, 40, 45, 50, 55, 60,
                75, 90, 100
        });
        registerCategory(Category.CRATES, new int[]{
                1, 2, 3, 4, 5, 6, 7, 8, 10,
                12, 15, 18, 20, 24, 28, 32, 36, 40,
                45, 50, 60, 70, 80, 90,
                100, 125, 150
        });
    }

    private void registerCategory(Category cat, int[] targets) {
        List<MissionDef> list = new ArrayList<>(27);
        for (int i = 0; i < 27; i++) {
            int target = targets[i];
            Difficulty diff;
            double money;
            int fragments;
            List<KeyReward> keys = new ArrayList<>();
            BoosterManager.BoosterType booster = null;

            if (i < 9) {
                diff = Difficulty.FACIL;
                money = 5000 + (i * 2500);
                fragments = 2 + (i / 2); // 2..6 fragmentos
                keys.add(new KeyReward(i % 2 == 0 ? "vote" : "rara", (i >= 6) ? 2 : 1));
                if (i == 8) booster = BoosterManager.BoosterType.PERSONAL_X2;
            } else if (i < 18) {
                diff = Difficulty.MEDIA;
                int step = i - 9;
                money = 30000 + (step * 5000);
                fragments = 8 + step; // 8..16 fragmentos
                keys.add(new KeyReward(step % 3 == 2 ? "mitica" : "rara", (step >= 5 && step % 3 != 2) ? 2 : 1));
                if (i == 17) booster = BoosterManager.BoosterType.PERSONAL_X3;
            } else if (i < 24) {
                diff = Difficulty.DIFICIL;
                int step = i - 18;
                money = 90000 + (step * 15000);
                fragments = 20 + (step * 3); // 20..35 fragmentos
                keys.add(new KeyReward(step % 2 == 0 ? "mitica" : "limited", (step >= 3 && step % 2 == 0) ? 2 : 1));
                if (i == 23) booster = BoosterManager.BoosterType.GLOBAL_X2;
            } else {
                diff = Difficulty.EXTREMA;
                int step = i - 24;
                money = 200000 + (step * 75000);
                fragments = (step == 0) ? 45 : (step == 1 ? 55 : 64); // 45, 55, 64 fragmentos
                keys.add(new KeyReward("limited", step + 1));
                keys.add(new KeyReward("mitica", 2));
                if (i == 26) {
                    keys.add(new KeyReward("halloween", 1));
                    booster = BoosterManager.BoosterType.GLOBAL_X3;
                }
            }

            String id = cat.id + "_" + (i + 1);
            String title = "Misión #" + (i + 1);
            String desc = cat.taskTemplate.replace("%n%", ColorUtil.formatNum(target));
            list.add(new MissionDef(id, cat, i, diff, title, desc, target, money, fragments, keys, booster));
        }
        byCategory.put(cat, list);
    }

    public List<MissionDef> getMissions(Category cat) {
        return Collections.unmodifiableList(byCategory.getOrDefault(cat, Collections.emptyList()));
    }

    public MissionDef getMission(Category cat, int slot) {
        List<MissionDef> list = byCategory.get(cat);
        if (list == null || slot < 0 || slot >= list.size()) return null;
        return list.get(slot);
    }

    public int getTotalMissionsCount() {
        return Category.values().length * 27;
    }

    public int getProgress(HalloweenDatabase.PlayerStats stats, MetricType metric) {
        return switch (metric) {
            case MOB_KILLS -> stats.mobsKilled;
            case CHESTS_OPENED -> stats.chestsOpened;
            case BOSS_PARTICIPATIONS -> stats.bossKills;
            case NIGHTMARKET_BUYS -> stats.nightMarketBuys;
            case CRATE_OPENS -> stats.crateOpens;
        };
    }

    public boolean isUnlocked(HalloweenDatabase.PlayerStats stats, MissionDef m) {
        if (m.index <= 0) return true;
        String prevId = m.category.id + "_" + m.index;
        return stats.claimedMissions.contains(prevId);
    }

    public int countClaimableInCategory(HalloweenDatabase.PlayerStats stats, Category cat) {
        int count = 0;
        for (MissionDef m : getMissions(cat)) {
            if (isUnlocked(stats, m) && !stats.claimedMissions.contains(m.id)
                    && getProgress(stats, cat.metric) >= m.target) {
                count++;
            }
        }
        return count;
    }

    public int countClaimedInCategory(HalloweenDatabase.PlayerStats stats, Category cat) {
        int count = 0;
        for (MissionDef m : getMissions(cat)) {
            if (stats.claimedMissions.contains(m.id)) {
                count++;
            }
        }
        return count;
    }

    public int countAllClaimable(HalloweenDatabase.PlayerStats stats) {
        int total = 0;
        for (Category c : Category.values()) {
            total += countClaimableInCategory(stats, c);
        }
        return total;
    }

    public boolean tryClaim(Player player, MissionDef m) {
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");

        if (stats.claimedMissions.contains(m.id)) {
            player.sendMessage(ColorUtil.color(prefix + "&cYa has reclamado esta misión."));
            return false;
        }
        if (!isUnlocked(stats, m)) {
            player.sendMessage(ColorUtil.color(prefix + "&cDebes completar y reclamar primero la &eMisión #" + m.index + "&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        int prog = getProgress(stats, m.category.metric);
        if (prog < m.target) {
            player.sendMessage(ColorUtil.color(prefix + "&cAún no completas esta misión (&f"
                    + ColorUtil.formatNum(prog) + "&7/&e" + ColorUtil.formatNum(m.target) + "&c)."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        db.markMissionClaimed(player.getUniqueId(), player.getName(), m.id);
        IntegrationBridge bridge = plugin.getBridge();

        if (m.moneyReward > 0) {
            bridge.giveMoney(player, m.moneyReward);
        }
        if (m.fragmentsReward > 0) {
            String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
            bridge.giveServerItem(player, fragId, m.fragmentsReward);
        }
        for (KeyReward kr : m.keyRewards) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    "excellentcrates key give " + player.getName() + " " + kr.keyId + " " + kr.amount);
        }
        if (m.boosterReward != null) {
            ItemStack boosterItem = plugin.getBoosterManager().createBoosterItem(m.boosterReward, 1);
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(boosterItem);
            for (ItemStack drop : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
        }

        player.sendMessage(ColorUtil.color(prefix + "&a&l¡MISIÓN COMPLETADA! &f" + m.category.displayName
                + " &8(" + m.title + ") &8▶ &a+$" + ColorUtil.formatMoney(m.moneyReward)
                + " &7+ &#FF8C00" + m.fragmentsReward + "x Fragmentos &7y llaves entregadas."));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.2f);
        return true;
    }
}
