package com.thunderstudios.probe.diagnostics;

import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vault Economy invariant auditor.
 * Tracks bot balances across stress actions and flags negative balances, NaN/Infinity,
 * or unexpected delta spikes caused by race conditions or plugin bugs.
 */
public final class EconomyInvariantAuditor {

    private final ProbeConfig config;
    private final TelemetryDatabase db;
    private Economy economy;
    private final Map<UUID, Double> baselineBalances = new ConcurrentHashMap<>();

    public EconomyInvariantAuditor(ProbeConfig config, TelemetryDatabase db) {
        this.config = config;
        this.db = db;
    }

    public boolean hook() {
        if (!config.isEconomyAuditEnabled()) return false;
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return false;
        try {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (rsp != null) {
                this.economy = rsp.getProvider();
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean isHooked() { return economy != null; }

    public void recordBaseline(Player bot) {
        if (economy == null || bot == null) return;
        try {
            double bal = economy.getBalance(bot);
            baselineBalances.put(bot.getUniqueId(), bal);
        } catch (Throwable ignored) {}
    }

    public void verifyInvariant(long runId, Player bot, String contextAction) {
        if (economy == null || bot == null || runId <= 0) return;
        try {
            double current = economy.getBalance(bot);
            if (Double.isNaN(current) || Double.isInfinite(current)) {
                db.insertFinding(runId, "ECONOMY_INVARIANT", "CRITICAL", economy.getName(),
                        "Balance corrupto (NaN/Infinite) en " + bot.getName(),
                        "{\"bot\":\"" + bot.getName() + "\",\"action\":\"" + contextAction + "\",\"balance\":\"" + current + "\"}");
                return;
            }
            if (current < -0.001) {
                db.insertFinding(runId, "ECONOMY_INVARIANT", "HIGH", economy.getName(),
                        "Balance negativo detectado en " + bot.getName() + " (" + current + ")",
                        String.format(Locale.US, "{\"bot\":\"%s\",\"action\":\"%s\",\"balance\":%.4f}", bot.getName(), contextAction, current));
                return;
            }
            Double base = baselineBalances.get(bot.getUniqueId());
            if (base != null) {
                double delta = Math.abs(current - base);
                if (delta >= config.getSuspiciousDeltaThreshold()) {
                    db.insertFinding(runId, "ECONOMY_INVARIANT", "HIGH", economy.getName(),
                            "Salto anomalo de balance en " + bot.getName() + " (delta=" + String.format(Locale.US, "%.2f", delta) + ")",
                            String.format(Locale.US, "{\"bot\":\"%s\",\"action\":\"%s\",\"baseline\":%.2f,\"current\":%.2f,\"delta\":%.2f}",
                                    bot.getName(), contextAction, base, current, delta));
                    baselineBalances.put(bot.getUniqueId(), current);
                }
            }
        } catch (Throwable t) {
            db.insertFinding(runId, "ECONOMY_INVARIANT", "WARN", economy.getName(),
                    "Excepcion consultando balance Vault en " + bot.getName(),
                    "{\"error\":\"" + String.valueOf(t.getMessage()).replace("\"", "'") + "\"}");
        }
    }

    public void clearBot(UUID uuid) {
        baselineBalances.remove(uuid);
    }

    public void reset() {
        baselineBalances.clear();
    }
}
