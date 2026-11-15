package com.thunderstudios.halloweencore.integration;

import com.relevate.thundercurrencys.ThunderCurrencys;
import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class IntegrationBridge {

    private final ThunderHalloweenCorePlugin plugin;
    private final Map<String, ItemStack> serverItemCache = new HashMap<>();

    private Object vaultEconomy;
    private Method vaultGetBalance;
    private Method vaultWithdraw;
    private Method vaultDeposit;

    public IntegrationBridge(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        setupVault();
        reloadServerItemsCache();
    }

    public void setupVault() {
        try {
            Plugin v = Bukkit.getPluginManager().getPlugin("Vault");
            if (v == null) return;
            Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(ecoClass);
            if (rsp != null && rsp.getProvider() != null) {
                this.vaultEconomy = rsp.getProvider();
                this.vaultGetBalance = ecoClass.getMethod("getBalance", OfflinePlayer.class);
                this.vaultWithdraw = ecoClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
                this.vaultDeposit = ecoClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo enlazar Vault directamente: " + t.getMessage());
        }
    }

    public void reloadServerItemsCache() {
        serverItemCache.clear();
        File dbFile = new File("plugins/ItemEdit/database/server-database.yml");
        if (!dbFile.exists()) return;
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(dbFile);
            for (String key : yaml.getKeys(false)) {
                ItemStack item = yaml.getItemStack(key + ".item");
                if (item != null) {
                    serverItemCache.put(key.toLowerCase(Locale.ROOT), item.clone());
                }
            }
            plugin.getLogger().info("Cargados " + serverItemCache.size() + " ServerItems desde ItemEdit.");
        } catch (Throwable t) {
            plugin.getLogger().warning("Error leyendo server-database.yml de ItemEdit: " + t.getMessage());
        }
    }

    // ==================== ITEMEDIT (SERVERITEM) ====================

    public ItemStack getServerItemTemplate(String serverItemId) {
        if (serverItemId == null || serverItemId.isEmpty()) return null;
        String key = serverItemId.toLowerCase(Locale.ROOT);
        ItemStack cached = serverItemCache.get(key);
        if (cached != null) {
            return cached.clone();
        }
        // Fallback: try reflection on ItemEdit
        try {
            Plugin ie = Bukkit.getPluginManager().getPlugin("ItemEdit");
            if (ie != null) {
                Method getStorage = ie.getClass().getMethod("getServerStorage");
                Object storage = getStorage.invoke(ie);
                if (storage != null) {
                    Method getItem = storage.getClass().getMethod("getItem", String.class);
                    Object res = getItem.invoke(storage, serverItemId);
                    if (res instanceof ItemStack is) {
                        serverItemCache.put(key, is.clone());
                        return is.clone();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public boolean matchesServerItem(ItemStack candidate, String serverItemId) {
        if (candidate == null || candidate.getType().isAir()) return false;
        ItemStack template = getServerItemTemplate(serverItemId);
        if (template == null) return false;

        if (candidate.isSimilar(template)) {
            return true;
        }
        if (candidate.getType() != template.getType()) {
            return false;
        }
        ItemMeta candMeta = candidate.getItemMeta();
        ItemMeta tempMeta = template.getItemMeta();
        if (candMeta != null && tempMeta != null && candMeta.hasDisplayName() && tempMeta.hasDisplayName()) {
            return candMeta.getDisplayName().equals(tempMeta.getDisplayName());
        }
        return false;
    }

    public int countServerItem(Player player, String serverItemId) {
        if (player == null) return 0;
        int total = 0;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (ItemStack item : contents) {
            if (matchesServerItem(item, serverItemId)) {
                total += item.getAmount();
            }
        }
        return total;
    }

    public boolean takeServerItem(Player player, String serverItemId, int amount) {
        if (amount <= 0) return true;
        if (countServerItem(player, serverItemId) < amount) {
            return false;
        }
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (matchesServerItem(item, serverItemId)) {
                int stackAmt = item.getAmount();
                if (stackAmt <= remaining) {
                    remaining -= stackAmt;
                    player.getInventory().setItem(i, null);
                } else {
                    item.setAmount(stackAmt - remaining);
                    remaining = 0;
                }
            }
        }
        return remaining == 0;
    }

    public void giveServerItem(Player player, String serverItemId, int amount) {
        if (player == null || amount <= 0) return;
        ItemStack template = getServerItemTemplate(serverItemId);
        if (template != null) {
            int remaining = amount;
            int maxStack = Math.max(1, template.getMaxStackSize());
            while (remaining > 0) {
                int giveNow = Math.min(remaining, maxStack);
                ItemStack stack = template.clone();
                stack.setAmount(giveNow);
                HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
                for (ItemStack drop : leftovers.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
                remaining -= giveNow;
            }
        } else {
            // Command fallback via ItemEdit /si give
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "si give " + serverItemId + " " + amount + " " + player.getName());
        }
    }

    // ==================== VAULT (DINERO) ====================

    public double getMoney(Player player) {
        if (vaultEconomy == null) setupVault();
        if (vaultEconomy != null && vaultGetBalance != null) {
            try {
                Object res = vaultGetBalance.invoke(vaultEconomy, player);
                if (res instanceof Number num) {
                    return num.doubleValue();
                }
            } catch (Throwable ignored) {}
        }
        return 0.0;
    }

    public boolean takeMoney(Player player, double amount) {
        if (amount <= 0) return true;
        if (getMoney(player) < amount) return false;
        if (vaultEconomy != null && vaultWithdraw != null) {
            try {
                vaultWithdraw.invoke(vaultEconomy, player, amount);
                return true;
            } catch (Throwable t) {
                plugin.getLogger().warning("Error descontando dinero Vault: " + t.getMessage());
            }
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "eco take " + player.getName() + " " + amount);
        return true;
    }

    public void giveMoney(Player player, double amount) {
        if (amount <= 0) return;
        if (vaultEconomy != null && vaultDeposit != null) {
            try {
                vaultDeposit.invoke(vaultEconomy, player, amount);
                return;
            } catch (Throwable ignored) {}
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "eco give " + player.getName() + " " + (long) amount);
    }

    // ==================== THUNDERCURRENCYS (ALMAS) ====================

    private ThunderCurrencys getThunderCurrencys() {
        Plugin p = Bukkit.getPluginManager().getPlugin("ThunderCurrencys");
        if (p instanceof ThunderCurrencys tc) {
            return tc;
        }
        return null;
    }

    public int getSouls(Player player) {
        ThunderCurrencys tc = getThunderCurrencys();
        String currencyId = plugin.getConfig().getString("items.souls-currency-name", "almas");
        if (tc != null && tc.getEconomyManager() != null) {
            return tc.getEconomyManager().getBalance(player.getUniqueId(), currencyId);
        }
        return 0;
    }

    public boolean takeSouls(Player player, int amount) {
        if (amount <= 0) return true;
        ThunderCurrencys tc = getThunderCurrencys();
        String currencyId = plugin.getConfig().getString("items.souls-currency-name", "almas");
        if (tc != null && tc.getEconomyManager() != null) {
            if (tc.getEconomyManager().getBalance(player.getUniqueId(), currencyId) < amount) {
                return false;
            }
            return tc.getEconomyManager().removeBalance(player.getUniqueId(), currencyId, amount);
        }
        return false;
    }

    public void giveSouls(Player player, int amount) {
        if (amount <= 0) return;
        ThunderCurrencys tc = getThunderCurrencys();
        String currencyId = plugin.getConfig().getString("items.souls-currency-name", "almas");
        if (tc != null && tc.getEconomyManager() != null) {
            tc.getEconomyManager().addBalance(player.getUniqueId(), currencyId, amount);
            return;
        }
        String cmd = plugin.getConfig().getString("items.souls-command-give", "playerpoints:p give %player% %amount%")
                .replace("%player%", player.getName())
                .replace("%amount%", String.valueOf(amount));
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }
}
