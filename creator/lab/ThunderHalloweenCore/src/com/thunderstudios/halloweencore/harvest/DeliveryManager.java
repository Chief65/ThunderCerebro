package com.thunderstudios.halloweencore.harvest;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

public class DeliveryManager {

    public static final int SLOT_COUNT = 7;

    public enum DeliverySize {
        SMALL("Entrega Pequeña", "&a&lᴇɴᴛʀᴇɢᴀ ᴘᴇǫᴜᴇɴᴀ", "&a"),
        MEDIUM("Entrega Mediana", "&6&lᴇɴᴛʀᴇɢᴀ ᴍᴇᴅɪᴀɴᴀ", "&6"),
        LARGE("Entrega Gigante", "&c&lᴇɴᴛʀᴇɢᴀ ɢɪɢᴀɴᴛᴇ", "&c"),
        SPECIAL("Entrega Especial", "&#FF4B4B&l✦ &#FFD031&lᴇɴᴛʀᴇɢᴀ ᴇꜱᴘᴇᴄɪᴀʟ &#FF4B4B&l✦", "&#FFD031");

        private final String label;
        private final String styledTitle;
        private final String colorPrefix;

        DeliverySize(String label, String styledTitle, String colorPrefix) {
            this.label = label;
            this.styledTitle = styledTitle;
            this.colorPrefix = colorPrefix;
        }

        public String getLabel() { return label; }
        public String getStyledTitle() { return styledTitle; }
        public String getColorPrefix() { return colorPrefix; }
    }

    public static class DeliveryContract {
        public final DeliverySize size;
        public final int reqRedShrub;
        public final int reqFireCoral;
        public final int reqCrimsonFungus;

        public final int rewardEssences;
        public final int rewardFragments;
        public final double rewardMoney;
        public final int rewardSouls;
        public final int rewardPoints;

        public boolean completed;
        public String completedBy;
        public long nextRefreshMs;

        public DeliveryContract(DeliverySize size, int reqRedShrub, int reqFireCoral, int reqCrimsonFungus,
                                int rewardEssences, int rewardFragments, double rewardMoney, int rewardSouls,
                                int rewardPoints, long nextRefreshMs) {
            this.size = size;
            this.reqRedShrub = reqRedShrub;
            this.reqFireCoral = reqFireCoral;
            this.reqCrimsonFungus = reqCrimsonFungus;
            this.rewardEssences = rewardEssences;
            this.rewardFragments = rewardFragments;
            this.rewardMoney = rewardMoney;
            this.rewardSouls = rewardSouls;
            this.rewardPoints = rewardPoints;
            this.completed = false;
            this.completedBy = null;
            this.nextRefreshMs = nextRefreshMs;
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final DeliveryContract[] globalSlots = new DeliveryContract[SLOT_COUNT];

    public DeliveryManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void clearAll() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            globalSlots[i] = null;
        }
    }

    public synchronized DeliveryContract[] getOrCreateSlots(Player player) {
        long now = System.currentTimeMillis();
        long cycleMs = getCycleSeconds() * 1000L;

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (globalSlots[i] == null) {
                long offsetMs = Math.round(((double) (i + 1) / SLOT_COUNT) * cycleMs);
                globalSlots[i] = generateContract(i, now + offsetMs);
            } else if (now >= globalSlots[i].nextRefreshMs) {
                long missedCycles = ((now - globalSlots[i].nextRefreshMs) / cycleMs) + 1;
                long nextMs = globalSlots[i].nextRefreshMs + (missedCycles * cycleMs);
                globalSlots[i] = generateContract(i, nextMs);
            }
        }
        return globalSlots;
    }

    public synchronized boolean tryDeliver(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= SLOT_COUNT) return false;
        DeliveryContract[] slots = getOrCreateSlots(player);
        DeliveryContract contract = slots[slotIndex];
        if (contract == null || contract.completed) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        int haveShrub = HarvestPlantType.RED_SHRUB.countInInventory(plugin, player);
        int haveFire = HarvestPlantType.FIRE_CORAL.countInInventory(plugin, player);
        int haveFungus = HarvestPlantType.CRIMSON_FUNGUS.countInInventory(plugin, player);

        if (haveShrub < contract.reqRedShrub
                || haveFire < contract.reqFireCoral
                || haveFungus < contract.reqCrimsonFungus) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            player.sendMessage(ColorUtil.component(getPrefix()
                    + "&cTe faltan plantas de Halloween para completar esta entrega."));
            return false;
        }

        // Marcar antes de consumir para garantizar atomicidad global
        contract.completed = true;
        contract.completedBy = player.getName();
        long now = System.currentTimeMillis();
        long cycleMs = getCycleSeconds() * 1000L;
        if (contract.nextRefreshMs - now < 30_000L) {
            contract.nextRefreshMs += cycleMs;
        }

        // Consumir ítems
        HarvestPlantType.RED_SHRUB.consumeFromInventory(plugin, player, contract.reqRedShrub);
        HarvestPlantType.FIRE_CORAL.consumeFromInventory(plugin, player, contract.reqFireCoral);
        HarvestPlantType.CRIMSON_FUNGUS.consumeFromInventory(plugin, player, contract.reqCrimsonFungus);

        // Entregar recompensas
        String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");

        if (contract.rewardEssences > 0) {
            plugin.getBridge().giveServerItem(player, essId, contract.rewardEssences);
        }
        if (contract.rewardFragments > 0) {
            plugin.getBridge().giveServerItem(player, fragId, contract.rewardFragments);
        }
        if (contract.rewardMoney > 0) {
            plugin.getBridge().giveMoney(player, contract.rewardMoney);
        }
        if (contract.rewardSouls > 0) {
            plugin.getBridge().giveSouls(player, contract.rewardSouls);
        }
        if (contract.rewardPoints > 0) {
            HalloweenDatabase.PlayerStats st = plugin.getDatabase().getOrCreateStats(player.getUniqueId(), player.getName());
            st.points += contract.rewardPoints;
            plugin.getDatabase().savePlayerAsync(st);
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.25f);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.3f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.0, 0), 18, 0.5, 0.5, 0.5, 0.05);

        player.sendMessage(ColorUtil.component(getPrefix() + "&a¡Has completado una " + contract.size.getStyledTitle() + "&a!"));
        return true;
    }

    private DeliveryContract generateContract(int slotIndex, long nextRefreshMs) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double specialChance = plugin.getConfig().getDouble("deliveries.special-chance", 0.03);

        DeliverySize size;
        if (rng.nextDouble() < specialChance) {
            size = DeliverySize.SPECIAL;
        } else {
            // Priorizar pequena y mediana sobre gigante
            int roll = rng.nextInt(100);
            if (roll < 48) {
                size = DeliverySize.SMALL;
            } else if (roll < 86) {
                size = DeliverySize.MEDIUM;
            } else {
                size = DeliverySize.LARGE;
            }
        }

        String key = size.name().toLowerCase();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("deliveries.tiers." + key);

        int reqShrub;
        int reqFire;
        int reqFungus;
        int rewEssences;
        int rewFragments;
        double rewMoney;
        int rewSouls;
        int rewPoints;

        switch (size) {
            case SMALL -> {
                reqShrub = randRange(sec, "req-red-shrub-min", "req-red-shrub-max", 240, 400);
                reqFire = randRange(sec, "req-fire-coral-min", "req-fire-coral-max", 5, 15);
                reqFungus = 0;
                rewEssences = randRange(sec, "reward-essences-min", "reward-essences-max", 0, 0);
                rewFragments = randRange(sec, "reward-fragments-min", "reward-fragments-max", 4, 8);
                rewMoney = randRangeDouble(sec, "reward-money-min", "reward-money-max", 3000.0, 5000.0);
                rewSouls = randRange(sec, "reward-souls-min", "reward-souls-max", 10, 20);
                rewPoints = (sec != null) ? sec.getInt("reward-points", 15) : 15;
            }
            case MEDIUM -> {
                reqShrub = randRange(sec, "req-red-shrub-min", "req-red-shrub-max", 640, 960);
                reqFire = randRange(sec, "req-fire-coral-min", "req-fire-coral-max", 40, 80);
                reqFungus = randRange(sec, "req-crimson-fungus-min", "req-crimson-fungus-max", 5, 15);
                rewEssences = randRange(sec, "reward-essences-min", "reward-essences-max", 1, 2);
                rewFragments = randRange(sec, "reward-fragments-min", "reward-fragments-max", 8, 14);
                rewMoney = randRangeDouble(sec, "reward-money-min", "reward-money-max", 8000.0, 12000.0);
                rewSouls = randRange(sec, "reward-souls-min", "reward-souls-max", 30, 50);
                rewPoints = (sec != null) ? sec.getInt("reward-points", 40) : 40;
            }
            case LARGE -> {
                reqShrub = randRange(sec, "req-red-shrub-min", "req-red-shrub-max", 1280, 1728);
                reqFire = randRange(sec, "req-fire-coral-min", "req-fire-coral-max", 120, 192);
                reqFungus = randRange(sec, "req-crimson-fungus-min", "req-crimson-fungus-max", 40, 64);
                rewEssences = randRange(sec, "reward-essences-min", "reward-essences-max", 3, 6);
                rewFragments = randRange(sec, "reward-fragments-min", "reward-fragments-max", 16, 24);
                rewMoney = randRangeDouble(sec, "reward-money-min", "reward-money-max", 20000.0, 30000.0);
                rewSouls = randRange(sec, "reward-souls-min", "reward-souls-max", 75, 120);
                rewPoints = (sec != null) ? sec.getInt("reward-points", 100) : 100;
            }
            case SPECIAL -> {
                reqShrub = randRange(sec, "req-red-shrub-min", "req-red-shrub-max", 1408, 1856);
                reqFire = randRange(sec, "req-fire-coral-min", "req-fire-coral-max", 160, 256);
                reqFungus = randRange(sec, "req-crimson-fungus-min", "req-crimson-fungus-max", 64, 128);
                rewEssences = randRange(sec, "reward-essences-min", "reward-essences-max", 10, 16);
                rewFragments = randRange(sec, "reward-fragments-min", "reward-fragments-max", 24, 36);
                rewMoney = randRangeDouble(sec, "reward-money-min", "reward-money-max", 40000.0, 60000.0);
                rewSouls = randRange(sec, "reward-souls-min", "reward-souls-max", 150, 250);
                rewPoints = (sec != null) ? sec.getInt("reward-points", 200) : 200;
            }
            default -> throw new IllegalStateException("Unexpected value: " + size);
        }

        return new DeliveryContract(size, reqShrub, reqFire, reqFungus,
                rewEssences, rewFragments, rewMoney, rewSouls, rewPoints, nextRefreshMs);
    }

    private int randRange(ConfigurationSection sec, String minKey, String maxKey, int defMin, int defMax) {
        int min = (sec != null) ? sec.getInt(minKey, defMin) : defMin;
        int max = (sec != null) ? sec.getInt(maxKey, defMax) : defMax;
        if (max <= min) return min;
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private double randRangeDouble(ConfigurationSection sec, String minKey, String maxKey, double defMin, double defMax) {
        double min = (sec != null) ? sec.getDouble(minKey, defMin) : defMin;
        double max = (sec != null) ? sec.getDouble(maxKey, defMax) : defMax;
        if (max <= min) return min;
        return Math.round(ThreadLocalRandom.current().nextDouble(min, max) / 100.0) * 100.0;
    }

    public int getCycleSeconds() {
        return Math.max(60, plugin.getConfig().getInt("deliveries.refresh-cycle-seconds", 300));
    }

    private String getPrefix() {
        return plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
    }

    public static String formatCountdown(long remainingMs) {
        long totalSec = Math.max(0L, remainingMs / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format("%02d:%02d", min, sec);
    }
}
