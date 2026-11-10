package com.thundermc.homes.manager;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;
import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.model.HomeSlotConfig;
import com.thundermc.homes.model.SlotCategory;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.*;

public class HomeManager {

    private final ThunderHomes plugin;
    private Essentials essentials;
    private final Map<Integer, HomeSlotConfig> slotConfigs = new LinkedHashMap<>();
    private final List<HomeSlotConfig> orderedSlots = new ArrayList<>();

    public HomeManager(ThunderHomes plugin) {
        this.plugin = plugin;
        setupEssentials();
        loadConfiguration();
    }

    private void setupEssentials() {
        if (Bukkit.getPluginManager().getPlugin("Essentials") instanceof Essentials ess) {
            this.essentials = ess;
        } else {
            plugin.getLogger().severe("¡EssentialsX no encontrado! ThunderHomes requiere EssentialsX.");
        }
    }

    public void loadConfiguration() {
        slotConfigs.clear();
        orderedSlots.clear();

        ConfigurationSection rows = plugin.getConfig().getConfigurationSection("rows");
        if (rows == null) return;

        int order = 1;

        // Fila 1: Progresión (Slots 10 al 16)
        ConfigurationSection progSec = rows.getConfigurationSection("progression.slots");
        if (progSec != null) {
            for (String key : progSec.getKeys(false)) {
                int slot = Integer.parseInt(key);
                ConfigurationSection itemSec = progSec.getConfigurationSection(key);
                if (itemSec != null) {
                    String rankId = itemSec.getString("rank-id", "user");
                    String rankName = itemSec.getString("rank-name", "&7Usuario");
                    String perm = itemSec.getString("permission", "thundermc.homes." + rankId);
                    boolean defUnlocked = itemSec.getBoolean("default-unlocked", false);

                    HomeSlotConfig config = new HomeSlotConfig(slot, SlotCategory.PROGRESSION,
                            rankId, rankName, perm, defUnlocked, order++);
                    slotConfigs.put(slot, config);
                    orderedSlots.add(config);
                }
            }
        }

        // Fila 2: VIP (Slots 19 al 25)
        String vipPerm = rows.getString("vip.permission", "group.vip");
        String vipRankName = rows.getString("vip.rank-name", "&#FFAA00VIP");
        List<Integer> vipSlots = rows.getIntegerList("vip.slots");
        for (int slot : vipSlots) {
            HomeSlotConfig config = new HomeSlotConfig(slot, SlotCategory.VIP, "vip",
                    vipRankName, vipPerm, false, order++);
            slotConfigs.put(slot, config);
            orderedSlots.add(config);
        }

        // Fila 3: VIP+ (Slots 28 al 34)
        String vipPlusPerm = rows.getString("vip_plus.permission", "group.vipplus");
        String vipPlusRankName = rows.getString("vip_plus.rank-name", "&#00FFAAVIP+");
        List<Integer> vipPlusSlots = rows.getIntegerList("vip_plus.slots");
        for (int slot : vipPlusSlots) {
            HomeSlotConfig config = new HomeSlotConfig(slot, SlotCategory.VIP_PLUS, "vipplus",
                    vipPlusRankName, vipPlusPerm, false, order++);
            slotConfigs.put(slot, config);
            orderedSlots.add(config);
        }

        // Fila 4: MVP (Slots 37 al 43)
        String mvpPerm = rows.getString("mvp.permission", "group.mvp");
        String mvpRankName = rows.getString("mvp.rank-name", "&#55FFFFMVP");
        List<Integer> mvpSlots = rows.getIntegerList("mvp.slots");
        for (int slot : mvpSlots) {
            HomeSlotConfig config = new HomeSlotConfig(slot, SlotCategory.MVP, "mvp",
                    mvpRankName, mvpPerm, false, order++);
            slotConfigs.put(slot, config);
            orderedSlots.add(config);
        }
    }

    public boolean isSlotUnlocked(Player player, HomeSlotConfig config) {
        if (config.isDefaultUnlocked()) return true;
        if (player.hasPermission("thunderhomes.admin") || player.hasPermission("thundermc.homes.admin")
                || player.hasPermission("thunderhomes.home.*") || player.isOp()) return true;

        String perm = config.getPermission();
        if (player.hasPermission(perm)) return true;

        // Fallbacks comunes para LuckPerms
        if (player.hasPermission("group." + config.getRankId())) return true;
        if (player.hasPermission("essentials.sethome.multiple." + config.getRankId())) return true;

        return false;
    }

    public int getUnlockedHomesCount(Player player) {
        int count = 0;
        for (HomeSlotConfig config : orderedSlots) {
            if (isSlotUnlocked(player, config)) {
                count++;
            }
        }
        return count;
    }

    public List<String> getPlayerHomes(Player player) {
        if (essentials == null) return Collections.emptyList();
        User user = essentials.getUser(player);
        if (user == null) return Collections.emptyList();
        return new ArrayList<>(user.getHomes());
    }

    public Location getHomeLocation(Player player, String homeName) {
        if (essentials == null) return null;
        User user = essentials.getUser(player);
        if (user == null) return null;
        try {
            return user.getHome(homeName);
        } catch (Exception e) {
            return null;
        }
    }

    public void teleportPlayerHome(Player player, String homeName) {
        Location loc = getHomeLocation(player, homeName);
        if (loc != null) {
            player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
            player.spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.1);
        }
        player.performCommand("home " + homeName);
    }

    public void deletePlayerHome(Player player, String homeName) {
        player.playSound(player.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 1.0f, 1.0f);
        player.performCommand("delhome " + homeName);
    }

    public void setPlayerHome(Player player, String homeName) {
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        player.performCommand("sethome " + homeName);
    }

    public boolean hasHome(Player player, String homeName) {
        if (essentials == null) return false;
        User user = essentials.getUser(player);
        if (user == null) return false;
        return user.hasHome(homeName);
    }

    public HomeSlotConfig getSlotConfig(int slot) {
        return slotConfigs.get(slot);
    }

    public List<HomeSlotConfig> getOrderedSlots() {
        return Collections.unmodifiableList(orderedSlots);
    }

    public Map<Integer, HomeSlotConfig> getSlotConfigs() {
        return Collections.unmodifiableMap(slotConfigs);
    }
}
