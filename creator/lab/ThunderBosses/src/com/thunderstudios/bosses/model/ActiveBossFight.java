package com.thunderstudios.bosses.model;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class ActiveBossFight {

    private final BossDefinition definition;
    private final Entity bossEntity;
    private final long startTimeMillis;
    private final int timeLimitSeconds;

    private final Map<UUID, Double> damageMap = new ConcurrentHashMap<>();
    private final Map<UUID, String> nameMap = new ConcurrentHashMap<>();
    private boolean finished = false;

    public ActiveBossFight(BossDefinition definition, Entity bossEntity) {
        this.definition = definition;
        this.bossEntity = bossEntity;
        this.startTimeMillis = System.currentTimeMillis();
        this.timeLimitSeconds = definition.getCombatTimeLimitSeconds();
    }

    public synchronized void recordDamage(Player player, double amount) {
        if (player == null || amount <= 0.0 || finished) return;
        UUID uuid = player.getUniqueId();
        nameMap.put(uuid, player.getName());
        damageMap.merge(uuid, amount, Double::sum);
    }

    public int getRemainingSeconds() {
        long elapsedSeconds = (System.currentTimeMillis() - startTimeMillis) / 1000L;
        return (int) Math.max(0, timeLimitSeconds - elapsedSeconds);
    }

    public boolean isExpired() {
        return getRemainingSeconds() <= 0;
    }

    public List<Map.Entry<UUID, Double>> getTopDamageDealers() {
        return damageMap.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .collect(Collectors.toList());
    }

    public double getPlayerDamage(UUID uuid) {
        return damageMap.getOrDefault(uuid, 0.0);
    }

    public String getPlayerName(UUID uuid) {
        return nameMap.getOrDefault(uuid, "Desconocido");
    }

    public double getTotalDamage() {
        return damageMap.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public double getHealth() {
        if (bossEntity instanceof LivingEntity living && !living.isDead()) {
            return living.getHealth();
        }
        return 0.0;
    }

    public double getMaxHealth() {
        if (bossEntity instanceof LivingEntity living) {
            return living.getMaxHealth();
        }
        return definition.getMaxHealth();
    }

    public BossDefinition getDefinition() {
        return definition;
    }

    public Entity getBossEntity() {
        return bossEntity;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setFinished(boolean finished) {
        this.finished = finished;
    }
}
