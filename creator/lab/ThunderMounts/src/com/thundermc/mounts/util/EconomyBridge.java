package com.thundermc.mounts.util;

import com.relevate.thundercurrencys.ThunderCurrencys;
import com.relevate.thundercurrencys.manager.EconomyManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;

/**
 * Puente seguro hacia Vault (monedas para subir nivel 1-30) y ThunderCurrencys (Zafiros para skins).
 */
public class EconomyBridge {

    private Economy vaultEconomy;
    private EconomyManager thunderCurrencyManager;
    private final String sapphireCurrencyId;

    public EconomyBridge(String sapphireCurrencyId) {
        this.sapphireCurrencyId = sapphireCurrencyId != null ? sapphireCurrencyId : "zafiros";
        hookAll();
    }

    public void hookAll() {
        // 1. Vault
        if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (rsp != null) {
                this.vaultEconomy = rsp.getProvider();
            }
        }
        // 2. ThunderCurrencys (Zafiros)
        Plugin tc = Bukkit.getPluginManager().getPlugin("ThunderCurrencys");
        if (tc instanceof ThunderCurrencys thunderCurrencys && tc.isEnabled()) {
            this.thunderCurrencyManager = thunderCurrencys.getEconomyManager();
        }
    }

    public boolean hasVault() {
        if (vaultEconomy == null) hookAll();
        return vaultEconomy != null;
    }

    public double getVaultBalance(Player player) {
        if (!hasVault()) return 0.0;
        return vaultEconomy.getBalance(player);
    }

    public boolean withdrawVault(Player player, double amount) {
        if (amount <= 0) return true;
        if (!hasVault()) return false;
        if (vaultEconomy.getBalance(player) < amount) return false;
        return vaultEconomy.withdrawPlayer(player, amount).transactionSuccess();
    }

    public boolean hasZafirosApi() {
        if (thunderCurrencyManager == null) hookAll();
        return thunderCurrencyManager != null;
    }

    public int getZafiros(UUID uuid) {
        if (!hasZafirosApi()) return 0;
        try {
            return thunderCurrencyManager.getBalance(uuid, sapphireCurrencyId);
        } catch (Throwable t) {
            return 0;
        }
    }

    public boolean withdrawZafiros(UUID uuid, int amount) {
        if (amount <= 0) return true;
        if (!hasZafirosApi()) return false;
        try {
            return thunderCurrencyManager.removeBalance(uuid, sapphireCurrencyId, amount);
        } catch (Throwable t) {
            return false;
        }
    }
}
