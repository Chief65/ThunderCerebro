package com.thundermc.jobs;

import java.time.LocalDate;

public class PlayerJobData {

    private JobType activeJob;
    private double dailyEarned;
    private LocalDate cycleDate;
    private int streak;
    private LocalDate lastCompletedDate;
    private boolean bossBarEnabled = true;
    private boolean limitNotifiedToday = false;
    private double lastPayout = 0.0;
    private double recentGain = 0.0;
    private long recentGainUntilMs = 0L;

    public PlayerJobData(LocalDate currentCycle) {
        this.cycleDate = currentCycle;
    }

    public JobType getActiveJob() {
        return activeJob;
    }

    public void setActiveJob(JobType activeJob) {
        this.activeJob = activeJob;
    }

    public double getDailyEarned() {
        return dailyEarned;
    }

    public void setDailyEarned(double dailyEarned) {
        this.dailyEarned = Math.max(0.0, dailyEarned);
    }

    public void addDailyEarned(double amount) {
        this.dailyEarned = Math.max(0.0, this.dailyEarned + amount);
    }

    public LocalDate getCycleDate() {
        return cycleDate;
    }

    public void setCycleDate(LocalDate cycleDate) {
        this.cycleDate = cycleDate;
    }

    public int getStreak() {
        return streak;
    }

    public void setStreak(int streak) {
        this.streak = Math.max(0, streak);
    }

    public LocalDate getLastCompletedDate() {
        return lastCompletedDate;
    }

    public void setLastCompletedDate(LocalDate lastCompletedDate) {
        this.lastCompletedDate = lastCompletedDate;
    }

    public boolean isBossBarEnabled() {
        return bossBarEnabled;
    }

    public void setBossBarEnabled(boolean bossBarEnabled) {
        this.bossBarEnabled = bossBarEnabled;
    }

    public boolean isLimitNotifiedToday() {
        return limitNotifiedToday;
    }

    public void setLimitNotifiedToday(boolean limitNotifiedToday) {
        this.limitNotifiedToday = limitNotifiedToday;
    }

    public double getLastPayout() {
        return lastPayout;
    }

    public void setLastPayout(double lastPayout) {
        this.lastPayout = Math.max(0.0, lastPayout);
    }

    public void addRecentGain(double amount, long durationMs) {
        long now = System.currentTimeMillis();
        if (now > this.recentGainUntilMs) {
            this.recentGain = amount;
        } else {
            this.recentGain += amount;
        }
        this.recentGainUntilMs = now + durationMs;
    }

    public double getActiveRecentGain() {
        if (System.currentTimeMillis() > this.recentGainUntilMs) {
            this.recentGain = 0.0;
            return 0.0;
        }
        return this.recentGain;
    }
}
