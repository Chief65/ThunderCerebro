package com.thunderstudios.halloweencore.manager;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BoosterManager {

    public static final long DURATION_MILLIS = 3600_000L; // 1 hora exacta
    private static final String GLOBAL_DB_KEY = "global";

    public enum BoosterType {
        PERSONAL_X2("personal_x2", false, 2, Material.DRAGON_BREATH,
                "&#FF6A00🎃 &6&lBooster de Fragmentos &#FF8C00x2 &8(&7Personal 1h&8)"),
        PERSONAL_X3("personal_x3", false, 3, Material.DRAGON_BREATH,
                "&#FF6A00🎃 &6&lBooster de Fragmentos &#FF6A00&lx3 &8(&7Personal 1h&8)"),
        GLOBAL_X2("global_x2", true, 2, Material.DRAGON_BREATH,
                "&#FF6A00🎃 &6&lBooster Global &#FF8C00x2 Fragmentos &8(&e1h Servidor&8)"),
        GLOBAL_X3("global_x3", true, 3, Material.DRAGON_BREATH,
                "&#FF6A00🎃 &6&lBooster Global &#FF6A00&lx3 Fragmentos &8(&e1h Servidor&8)");

        public final String id;
        public final boolean global;
        public final int multiplier;
        public final Material material;
        public final String displayName;

        BoosterType(String id, boolean global, int multiplier, Material material, String displayName) {
            this.id = id;
            this.global = global;
            this.multiplier = multiplier;
            this.material = material;
            this.displayName = displayName;
        }

        public static BoosterType fromId(String id) {
            if (id == null) return null;
            String norm = id.toLowerCase(Locale.ROOT).trim();
            for (BoosterType t : values()) {
                if (t.id.equals(norm)) return t;
            }
            return null;
        }
    }

    private static class ActivePersonalBooster {
        final int multiplier;
        final long expiresAt;
        BossBar bossBar;

        ActivePersonalBooster(int multiplier, long expiresAt) {
            this.multiplier = multiplier;
            this.expiresAt = expiresAt;
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final NamespacedKey boosterKey;

    private final Map<UUID, ActivePersonalBooster> personalBoosters = new ConcurrentHashMap<>();
    private volatile String globalHostName;
    private volatile UUID globalHostUuid;
    private volatile int globalMultiplier = 1;
    private volatile long globalExpiresAt = 0L;
    private BossBar globalBossBar;

    public BoosterManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.boosterKey = new NamespacedKey(plugin, "thc_booster_type");
        restoreFromDatabase();
        startTicker();
    }

    private void restoreFromDatabase() {
        long now = System.currentTimeMillis();
        for (HalloweenDatabase.StoredBooster sb : plugin.getDatabase().loadActiveBoosters()) {
            if (sb.expiresAt <= now) continue;
            if (GLOBAL_DB_KEY.equals(sb.boosterKey)) {
                this.globalHostUuid = sb.ownerUuid;
                this.globalHostName = sb.ownerName;
                this.globalMultiplier = Math.max(2, sb.multiplier);
                this.globalExpiresAt = sb.expiresAt;
                ensureGlobalBossBar();
            } else if (sb.boosterKey.startsWith("personal:") && sb.ownerUuid != null) {
                personalBoosters.put(sb.ownerUuid, new ActivePersonalBooster(Math.max(2, sb.multiplier), sb.expiresAt));
            }
        }
    }

    private void startTicker() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        long now = System.currentTimeMillis();

        // 1. Global Booster BossBar
        if (globalExpiresAt > 0L) {
            long rem = globalExpiresAt - now;
            if (rem <= 0L) {
                String oldHost = globalHostName != null ? globalHostName : "Jugador";
                int oldMult = globalMultiplier;
                clearGlobalBooster();
                String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
                Bukkit.broadcast(ColorUtil.component(prefix + "&7El multiplicador global &ex" + oldMult
                        + " Fragmentos &7de &f" + oldHost + " &7ha finalizado."));
            } else {
                ensureGlobalBossBar();
                double progress = Math.max(0.0, Math.min(1.0, (double) rem / DURATION_MILLIS));
                globalBossBar.setProgress(progress);
                globalBossBar.setTitle(ColorUtil.color(
                        "&#FF6A00🎃 &6&lMULTIPLICADOR GLOBAL &e&lx" + globalMultiplier
                                + " FRAGMENTOS &8┃ &fHost: &a" + (globalHostName != null ? globalHostName : "?")
                                + " &8┃ &e" + formatMmSs(rem / 1000L)));
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!globalBossBar.getPlayers().contains(p)) {
                        globalBossBar.addPlayer(p);
                    }
                }
            }
        }

        // 2. Personal Boosters BossBar & cleanup
        for (Map.Entry<UUID, ActivePersonalBooster> e : personalBoosters.entrySet()) {
            UUID uuid = e.getKey();
            ActivePersonalBooster pb = e.getValue();
            long rem = pb.expiresAt - now;
            if (rem <= 0L) {
                ActivePersonalBooster removed = personalBoosters.remove(uuid);
                if (removed != null && removed.bossBar != null) {
                    removed.bossBar.removeAll();
                }
                plugin.getDatabase().deleteBoosterStateAsync("personal:" + uuid);
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && removed != null) {
                    String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
                    p.sendMessage(ColorUtil.color(prefix + "&7Tu multiplicador personal &ex"
                            + removed.multiplier + " Fragmentos &7ha expirado."));
                }
            } else {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) {
                    ensurePersonalBossBar(p, pb, rem);
                }
            }
        }
    }

    private void ensurePersonalBossBar(Player player, ActivePersonalBooster pb, long remMillis) {
        if (pb.bossBar == null) {
            pb.bossBar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SEGMENTED_10);
        }
        double progress = Math.max(0.0, Math.min(1.0, (double) remMillis / DURATION_MILLIS));
        pb.bossBar.setProgress(progress);
        pb.bossBar.setTitle(ColorUtil.color(
                "&#FF6A00🎃 &6&lBOOSTER PERSONAL &e&lx" + pb.multiplier
                        + " FRAGMENTOS &8┃ &e" + formatMmSs(remMillis / 1000L)));
        if (!pb.bossBar.getPlayers().contains(player)) {
            pb.bossBar.addPlayer(player);
        }
    }

    private void ensureGlobalBossBar() {
        BarColor color = globalMultiplier >= 3 ? BarColor.PURPLE : BarColor.YELLOW;
        if (globalBossBar == null) {
            globalBossBar = Bukkit.createBossBar("", color, BarStyle.SEGMENTED_10);
        } else {
            globalBossBar.setColor(color);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!globalBossBar.getPlayers().contains(p)) {
                globalBossBar.addPlayer(p);
            }
        }
    }

    private void clearGlobalBooster() {
        globalHostUuid = null;
        globalHostName = null;
        globalMultiplier = 1;
        globalExpiresAt = 0L;
        if (globalBossBar != null) {
            globalBossBar.removeAll();
            globalBossBar = null;
        }
        plugin.getDatabase().deleteBoosterStateAsync(GLOBAL_DB_KEY);
    }

    public void shutdown() {
        if (globalBossBar != null) {
            globalBossBar.removeAll();
            globalBossBar = null;
        }
        for (ActivePersonalBooster pb : personalBoosters.values()) {
            if (pb.bossBar != null) {
                pb.bossBar.removeAll();
                pb.bossBar = null;
            }
        }
    }

    public void handlePlayerJoin(Player player) {
        if (isGlobalActive()) {
            ensureGlobalBossBar();
            globalBossBar.addPlayer(player);
        }
        ActivePersonalBooster pb = personalBoosters.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (pb != null && pb.expiresAt > now) {
            ensurePersonalBossBar(player, pb, pb.expiresAt - now);
        }
    }

    public boolean isGlobalActive() {
        return globalExpiresAt > System.currentTimeMillis() && globalMultiplier > 1;
    }

    public boolean stopGlobalBooster() {
        if (!isGlobalActive()) {
            return false;
        }
        clearGlobalBooster();
        return true;
    }

    public boolean stopPersonalBooster(UUID uuid) {
        if (uuid == null) return false;
        ActivePersonalBooster removed = personalBoosters.remove(uuid);
        if (removed == null) return false;
        if (removed.bossBar != null) {
            removed.bossBar.removeAll();
        }
        plugin.getDatabase().deleteBoosterStateAsync("personal:" + uuid);
        return true;
    }

    public int stopAllBoosters() {
        int count = 0;
        if (stopGlobalBooster()) count++;
        for (UUID uuid : new java.util.ArrayList<>(personalBoosters.keySet())) {
            if (stopPersonalBooster(uuid)) count++;
        }
        return count;
    }

    public int getEffectiveMultiplier(UUID playerUuid) {
        long now = System.currentTimeMillis();
        int globalMult = (globalExpiresAt > now) ? globalMultiplier : 1;
        ActivePersonalBooster pb = personalBoosters.get(playerUuid);
        int personalMult = (pb != null && pb.expiresAt > now) ? pb.multiplier : 1;
        return Math.max(globalMult, personalMult);
    }

    public ItemStack createBoosterItem(BoosterType type, int amount) {
        ItemStack item = new ItemStack(type.material, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(type.displayName));
            List<String> lore = type.global
                    ? List.of(
                            ColorUtil.color("&8ʙᴏᴏꜱᴛᴇʀ ɢʟᴏʙᴀʟ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026"),
                            "",
                            ColorUtil.color(" &7ᴇꜰᴇᴄᴛᴏ"),
                            ColorUtil.color("  &8● &7Multiplicador &6&lx" + type.multiplier + " &7de Fragmentos"),
                            ColorUtil.color("  &8● &7Alcance: &eTodo el servidor &8(&f1 hora&8)"),
                            ColorUtil.color("  &8● &7Muestra &6BossBar &7con tu nombre como Host"),
                            "",
                            ColorUtil.color(" &7ʀᴇɢʟᴀꜱ"),
                            ColorUtil.color("  &8● &cNo acumulable &7si hay otro global activo"),
                            "",
                            ColorUtil.color("&a▶ ᴄʟɪᴄᴋ ᴅᴇʀᴇᴄʜᴏ ᴘᴀʀᴀ ᴀᴄᴛɪᴠᴀʀ")
                    )
                    : List.of(
                            ColorUtil.color("&8ʙᴏᴏꜱᴛᴇʀ ᴘᴇʀꜱᴏɴᴀʟ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026"),
                            "",
                            ColorUtil.color(" &7ᴇꜰᴇᴄᴛᴏ"),
                            ColorUtil.color("  &8● &7Multiplicador &6&lx" + type.multiplier + " &7de Fragmentos"),
                            ColorUtil.color("  &8● &7Alcance: &eSolo tú &8(&f1 hora&8)"),
                            ColorUtil.color("  &8● &7Aplica en mobs, cofres y boss"),
                            "",
                            ColorUtil.color(" &7ʀᴇɢʟᴀꜱ"),
                            ColorUtil.color("  &8● &cNo acumulable &7con otro personal activo"),
                            "",
                            ColorUtil.color("&a▶ ᴄʟɪᴄᴋ ᴅᴇʀᴇᴄʜᴏ ᴘᴀʀᴀ ᴀᴄᴛɪᴠᴀʀ")
                    );
            meta.setLore(lore);
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            meta.getPersistentDataContainer().set(boosterKey, PersistentDataType.STRING, type.id);
            item.setItemMeta(meta);
        }
        return item;
    }

    public BoosterType getBoosterType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(boosterKey, PersistentDataType.STRING);
        return BoosterType.fromId(id);
    }

    public boolean tryActivateBooster(Player player, ItemStack handItem) {
        BoosterType type = getBoosterType(handItem);
        if (type == null) return false;

        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
        long now = System.currentTimeMillis();

        if (type.global) {
            if (isGlobalActive()) {
                long remSecs = Math.max(1L, (globalExpiresAt - now) / 1000L);
                player.sendMessage(ColorUtil.color(prefix + "&cYa hay un Multiplicador Global activo (&ex"
                        + globalMultiplier + " &cde &f" + (globalHostName != null ? globalHostName : "?")
                        + "&c). Quedan &e" + formatMmSs(remSecs) + "&c."));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                return true;
            }
            consumeOne(handItem);
            this.globalHostUuid = player.getUniqueId();
            this.globalHostName = player.getName();
            this.globalMultiplier = type.multiplier;
            this.globalExpiresAt = now + DURATION_MILLIS;
            plugin.getDatabase().saveBoosterStateAsync(GLOBAL_DB_KEY, player.getUniqueId(), player.getName(),
                    type.multiplier, this.globalExpiresAt);
            ensureGlobalBossBar();
            tick();

            Bukkit.broadcast(ColorUtil.component(prefix + "&a&l¡BOOSTER GLOBAL ACTIVADO! &f" + player.getName()
                    + " &7ha activado &e&lx" + type.multiplier + " Fragmentos &7para todo el servidor durante &e1 hora&7."));
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.2f);
            }
            return true;
        } else {
            ActivePersonalBooster current = personalBoosters.get(player.getUniqueId());
            if (current != null && current.expiresAt > now) {
                long remSecs = Math.max(1L, (current.expiresAt - now) / 1000L);
                player.sendMessage(ColorUtil.color(prefix + "&cYa tienes un Multiplicador Personal activo (&ex"
                        + current.multiplier + "&c). Te quedan &e" + formatMmSs(remSecs) + "&c."));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                return true;
            }
            consumeOne(handItem);
            long expires = now + DURATION_MILLIS;
            ActivePersonalBooster pb = new ActivePersonalBooster(type.multiplier, expires);
            personalBoosters.put(player.getUniqueId(), pb);
            ensurePersonalBossBar(player, pb, DURATION_MILLIS);
            plugin.getDatabase().saveBoosterStateAsync("personal:" + player.getUniqueId(), player.getUniqueId(),
                    player.getName(), type.multiplier, expires);
            player.sendMessage(ColorUtil.color(prefix + "&a¡Has activado tu Multiplicador Personal &e&lx"
                    + type.multiplier + " Fragmentos &adurante &e1 hora&a!"));
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.25f);
            return true;
        }
    }

    private void consumeOne(ItemStack stack) {
        int amt = stack.getAmount();
        if (amt <= 1) {
            stack.setAmount(0);
        } else {
            stack.setAmount(amt - 1);
        }
    }

    private static String formatMmSs(long totalSeconds) {
        long mins = totalSeconds / 60L;
        long secs = totalSeconds % 60L;
        return String.format("%02d:%02d", mins, secs);
    }
}
