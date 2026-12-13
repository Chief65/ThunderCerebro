package com.thundermc.mining.delivery;

import com.thundermc.mining.ThunderMiningPlugin;
import com.thundermc.mining.config.MiningNodeType;
import com.thundermc.mining.util.ItemBuilder;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class ChristmasDeliveryManager {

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
        public final int reqAmount;
        public final int rewardTokens;

        public boolean completed;
        public String completedBy;
        public long nextRefreshMs;

        public DeliveryContract(DeliverySize size, int reqAmount, int rewardTokens, long nextRefreshMs) {
            this.size = size;
            this.reqAmount = reqAmount;
            this.rewardTokens = rewardTokens;
            this.completed = false;
            this.completedBy = null;
            this.nextRefreshMs = nextRefreshMs;
        }
    }

    private final ThunderMiningPlugin plugin;
    private final DeliveryContract[] globalSlots = new DeliveryContract[SLOT_COUNT];

    public ChristmasDeliveryManager(ThunderMiningPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void clearAll() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            globalSlots[i] = null;
        }
    }

    public synchronized DeliveryContract[] getOrCreateSlots() {
        long now = System.currentTimeMillis();
        long cycleMs = getCycleSeconds() * 1000L;

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (globalSlots[i] == null) {
                long offsetMs = Math.round(((double) (i + 1) / SLOT_COUNT) * cycleMs);
                globalSlots[i] = generateContract(now + offsetMs);
            } else if (now >= globalSlots[i].nextRefreshMs) {
                long missedCycles = ((now - globalSlots[i].nextRefreshMs) / cycleMs) + 1;
                long nextMs = globalSlots[i].nextRefreshMs + (missedCycles * cycleMs);
                globalSlots[i] = generateContract(nextMs);
            }
        }
        return globalSlots;
    }

    public synchronized boolean tryDeliver(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= SLOT_COUNT) return false;
        DeliveryContract[] slots = getOrCreateSlots();
        DeliveryContract contract = slots[slotIndex];
        if (contract == null || contract.completed) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        ItemStack reqTemplate = getRequiredItemTemplate();
        if (reqTemplate == null) return false;

        int have = ItemBuilder.countMatchingItems(player, reqTemplate);
        if (have < contract.reqAmount) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            player.sendMessage(ItemBuilder.color(
                    "&#FEEB00&lENTREGAS &8» &cTe faltan &f" + (contract.reqAmount - have) + "x "
                            + ItemBuilder.plainName(reqTemplate) + " &cpara completar esta entrega."
            ));
            return false;
        }

        // Marcar antes de consumir para atomicidad global
        contract.completed = true;
        contract.completedBy = player.getName();
        long now = System.currentTimeMillis();
        long cycleMs = getCycleSeconds() * 1000L;
        if (contract.nextRefreshMs - now < 30_000L) {
            contract.nextRefreshMs += cycleMs;
        }

        ItemBuilder.consumeMatchingItems(player, reqTemplate, contract.reqAmount);

        ItemStack token = getRewardTokenTemplate().clone();
        token.setAmount(contract.rewardTokens);
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(token);
        if (!leftover.isEmpty()) {
            for (ItemStack extra : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), extra);
            }
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.25f);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.3f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.0, 0), 18, 0.5, 0.5, 0.5, 0.05);

        player.sendMessage(ItemBuilder.color(
                "&#FEEB00&lENTREGAS &8» &a¡Completaste una " + contract.size.getStyledTitle()
                        + " &ay recibiste &e" + contract.rewardTokens + "x " + ItemBuilder.plainName(token) + "&a!"
        ));
        return true;
    }

    public ItemStack getRequiredItemTemplate() {
        String nodeId = plugin.getConfig().getString("deliveries.required-node-id", "navidad_cristal");
        MiningNodeType type = plugin.getConfigManager().getType(nodeId);
        return type != null ? type.dropTemplate() : null;
    }

    public ItemStack getRewardTokenTemplate() {
        return ItemBuilder.fromConfig(plugin.getConfig().getConfigurationSection("deliveries.reward-token"));
    }

    private DeliveryContract generateContract(long nextRefreshMs) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double specialChance = plugin.getConfig().getDouble("deliveries.special-chance", 0.05);

        DeliverySize size;
        if (rng.nextDouble() < specialChance) {
            size = DeliverySize.SPECIAL;
        } else {
            int roll = rng.nextInt(100);
            if (roll < 48) size = DeliverySize.SMALL;
            else if (roll < 86) size = DeliverySize.MEDIUM;
            else size = DeliverySize.LARGE;
        }

        String key = size.name().toLowerCase();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("deliveries.tiers." + key);
        int reqMin = sec != null ? sec.getInt("req-min", 16) : 16;
        int reqMax = sec != null ? sec.getInt("req-max", 32) : 32;
        int tokMin = sec != null ? sec.getInt("reward-tokens-min", 1) : 1;
        int tokMax = sec != null ? sec.getInt("reward-tokens-max", 2) : 2;

        int reqAmt = randomRange(reqMin, reqMax);
        int rewTok = randomRange(tokMin, tokMax);
        return new DeliveryContract(size, reqAmt, rewTok, nextRefreshMs);
    }

    private int randomRange(int min, int max) {
        if (max <= min) return min;
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private long getCycleSeconds() {
        return Math.max(30L, plugin.getConfig().getLong("deliveries.refresh-cycle-seconds", 300L));
    }
}
