package com.thunderstudios.bosses.model;

import java.util.UUID;

public class WeeklyPlayerStats {

    private final UUID playerUuid;
    private final String playerName;
    private int kills;
    private double totalDamage;

    public WeeklyPlayerStats(UUID playerUuid, String playerName, int kills, double totalDamage) {
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.kills = kills;
        this.totalDamage = totalDamage;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public String getPlayerName() {
        return playerName;
    }

    public int getKills() {
        return kills;
    }

    public void setKills(int kills) {
        this.kills = kills;
    }

    public double getTotalDamage() {
        return totalDamage;
    }

    public void setTotalDamage(double totalDamage) {
        this.totalDamage = totalDamage;
    }
}
