package com.thundermc.jobs;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Conector liviano con Vault Economy mediante reflexión para evitar dependencias
 * de compilación externas y mantener compatibilidad limpia con Paper 1.21.11.
 */
public class VaultHook {

    private Object economy;
    private Method depositMethod;

    public boolean setup(Logger logger) {
        Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
        if (vault == null || !vault.isEnabled()) {
            logger.warning("Vault no encontrado o deshabilitado. No se podrá depositar dinero.");
            return false;
        }
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(economyClass);
            if (rsp == null) {
                logger.warning("No hay proveedor de Economy registrado en Vault.");
                return false;
            }
            economy = rsp.getProvider();
            depositMethod = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            logger.info("Hook de Vault Economy conectado correctamente.");
            return true;
        } catch (Exception e) {
            logger.warning("Error conectando con Vault Economy: " + e.getMessage());
            economy = null;
            depositMethod = null;
            return false;
        }
    }

    public boolean isAvailable() {
        return economy != null && depositMethod != null;
    }

    public void deposit(OfflinePlayer player, double amount) {
        if (!isAvailable() || amount <= 0) return;
        try {
            depositMethod.invoke(economy, player, amount);
        } catch (Exception ignored) {
        }
    }
}
