package com.thundermc.jobs;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerJobData {

    private volatile JobType activeJob;
    private final Map<JobType, Double> dailyEarnedByJob = new ConcurrentHashMap<>();
    private final Map<JobType, Boolean> limitNotifiedByJob = new ConcurrentHashMap<>();
    private volatile LocalDate cycleDate;
    private volatile int streak;
    private volatile LocalDate lastCompletedDate;
    private volatile boolean bossBarEnabled = false;
    private volatile double lastPayout = 0.0;
    private volatile double recentGain = 0.0;
    private volatile long recentGainUntilMs = 0L;

    // Progresión de Maestría (Puntos de Oficio y Grados, persistente)
    private final Map<JobType, Integer> masteryLevel = new ConcurrentHashMap<>();
    private final Map<JobType, Double> masteryXp = new ConcurrentHashMap<>();
    private final Map<JobType, Integer> amethystStep = new ConcurrentHashMap<>();
    private final Map<JobType, Integer> amethystClears = new ConcurrentHashMap<>();
    private final Map<JobType, Integer> claimedLevelMask = new ConcurrentHashMap<>();
    private final Map<JobType, Integer> amethystReadyMask = new ConcurrentHashMap<>();
    private final Map<JobType, Integer> amethystClaimedMask = new ConcurrentHashMap<>();

    // Barra de Energía (0..100) y Boost Activo (30s)
    private volatile double energy = 0.0;
    private volatile long boostUntilMs = 0L;
    private volatile boolean boostVisualActive = false;
    private double lastActionX = Double.NaN;
    private double lastActionZ = Double.NaN;
    private float lastActionYaw = Float.NaN;
    private float lastActionPitch = Float.NaN;
    private long hunterFrenzyUntilMs = 0L;

    public PlayerJobData(LocalDate currentCycle) {
        this.cycleDate = currentCycle;
        for (JobType type : JobType.values()) {
            masteryLevel.put(type, 1);
            masteryXp.put(type, 0.0);
            amethystStep.put(type, 0);
            amethystClears.put(type, 0);
            claimedLevelMask.put(type, 0);
            amethystReadyMask.put(type, 0);
            amethystClaimedMask.put(type, 0);
            dailyEarnedByJob.put(type, 0.0);
            limitNotifiedByJob.put(type, false);
        }
    }

    public boolean hasPersistentProgress() {
        if (activeJob != null || streak > 0 || lastCompletedDate != null) return true;
        for (JobType type : JobType.values()) {
            if (getDailyEarned(type) > 0.0) return true;
            if (getMasteryLevel(type) > 1 || getMasteryXp(type) > 0.0) return true;
            if (getAmethystStep(type) > 0 || getAmethystClears(type) > 0) return true;
            if (getClaimedLevelMask(type) != 0 || getAmethystReadyMask(type) != 0 || getAmethystClaimedMask(type) != 0) return true;
        }
        return false;
    }

    public JobType getActiveJob() {
        return activeJob;
    }

    public void setActiveJob(JobType activeJob) {
        if (this.activeJob != activeJob) {
            this.energy = 0.0;
            this.boostUntilMs = 0L;
        }
        this.activeJob = activeJob;
    }

    public double getDailyEarned() {
        return getDailyEarned(activeJob);
    }

    public double getDailyEarned(JobType job) {
        if (job == null) return 0.0;
        return dailyEarnedByJob.getOrDefault(job, 0.0);
    }

    public void setDailyEarned(JobType job, double dailyEarned) {
        if (job == null || !Double.isFinite(dailyEarned)) return;
        dailyEarnedByJob.put(job, Math.max(0.0, dailyEarned));
    }

    public void addDailyEarned(JobType job, double amount) {
        if (job == null || !Double.isFinite(amount)) return;
        dailyEarnedByJob.put(job, Math.max(0.0, getDailyEarned(job) + amount));
    }

    public void resetAllDailyEarned() {
        for (JobType type : JobType.values()) {
            dailyEarnedByJob.put(type, 0.0);
            limitNotifiedByJob.put(type, false);
        }
    }

    public boolean isLimitNotifiedToday(JobType job) {
        if (job == null) return false;
        return limitNotifiedByJob.getOrDefault(job, false);
    }

    public void setLimitNotifiedToday(JobType job, boolean notified) {
        if (job == null) return;
        limitNotifiedByJob.put(job, notified);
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

    public double getLastPayout() {
        return lastPayout;
    }

    public void setLastPayout(double lastPayout) {
        if (Double.isFinite(lastPayout)) {
            this.lastPayout = Math.max(0.0, lastPayout);
        }
    }

    public void addRecentGain(double amount, long durationMs) {
        if (!Double.isFinite(amount)) return;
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

    // =========================================================================
    // MAESTRÍA (GRADO DE OFICIO Y PUNTOS DE OFICIO)
    // =========================================================================
    public int getMasteryLevel(JobType job) {
        if (job == null) return 1;
        return masteryLevel.getOrDefault(job, 1);
    }

    public void setMasteryLevel(JobType job, int level) {
        if (job != null) {
            masteryLevel.put(job, Math.max(1, Math.min(10, level)));
        }
    }

    public int getAmethystStep(JobType job) {
        if (job == null) return 0;
        return amethystStep.getOrDefault(job, 0);
    }

    public void setAmethystStep(JobType job, int step) {
        if (job != null) {
            amethystStep.put(job, Math.max(0, Math.min(2, step)));
        }
    }

    public int getAmethystClears(JobType job) {
        if (job == null) return 0;
        return amethystClears.getOrDefault(job, 0);
    }

    public void setAmethystClears(JobType job, int clears) {
        if (job != null) {
            amethystClears.put(job, Math.max(0, clears));
        }
    }

    public int getClaimedLevelMask(JobType job) {
        return job == null ? 0 : claimedLevelMask.getOrDefault(job, 0);
    }

    public void setClaimedLevelMask(JobType job, int mask) {
        if (job != null) claimedLevelMask.put(job, mask);
    }

    public boolean isLevelRewardClaimed(JobType job, int level) {
        if (job == null || level < 1 || level > 9) return false;
        return (getClaimedLevelMask(job) & (1 << (level - 1))) != 0;
    }

    public void markLevelRewardClaimed(JobType job, int level) {
        if (job == null || level < 1 || level > 9) return;
        claimedLevelMask.put(job, getClaimedLevelMask(job) | (1 << (level - 1)));
    }

    public int getAmethystReadyMask(JobType job) {
        return job == null ? 0 : amethystReadyMask.getOrDefault(job, 0);
    }

    public void setAmethystReadyMask(JobType job, int mask) {
        if (job != null) amethystReadyMask.put(job, mask);
    }

    public int getAmethystClaimedMask(JobType job) {
        return job == null ? 0 : amethystClaimedMask.getOrDefault(job, 0);
    }

    public void setAmethystClaimedMask(JobType job, int mask) {
        if (job != null) amethystClaimedMask.put(job, mask);
    }

    public boolean isAmethystStepReady(JobType job, int step) {
        if (job == null || step < 0 || step > 2) return false;
        return (getAmethystReadyMask(job) & (1 << step)) != 0;
    }

    public boolean isAmethystStepClaimed(JobType job, int step) {
        if (job == null || step < 0 || step > 2) return false;
        return (getAmethystClaimedMask(job) & (1 << step)) != 0;
    }

    public void markAmethystStepReady(JobType job, int step) {
        if (job == null || step < 0 || step > 2) return;
        // Limpiar bit claimed al volverse listo en nuevo ciclo para evitar conflicto visual
        amethystClaimedMask.put(job, getAmethystClaimedMask(job) & ~(1 << step));
        amethystReadyMask.put(job, getAmethystReadyMask(job) | (1 << step));
    }

    public void markAmethystStepClaimed(JobType job, int step) {
        if (job == null || step < 0 || step > 2) return;
        int ready = getAmethystReadyMask(job) & ~(1 << step);
        int claimed = getAmethystClaimedMask(job) | (1 << step);
        if (claimed == 0b111) {
            claimed = 0;
        }
        amethystReadyMask.put(job, ready);
        amethystClaimedMask.put(job, claimed);
    }

    public double getXpRequiredForMastery(JobType job) {
        int lvl = getMasteryLevel(job);
        if (lvl >= 10) {
            return getAmethystStepXpRequired(getAmethystStep(job));
        }
        return getXpRequiredForLevel(lvl);
    }

    public double getMasteryXp(JobType job) {
        if (job == null) return 0.0;
        return masteryXp.getOrDefault(job, 0.0);
    }

    public void setMasteryXp(JobType job, double xp) {
        if (job != null && Double.isFinite(xp)) {
            masteryXp.put(job, Math.max(0.0, xp));
        }
    }

    private static final double[] LEVEL_XP_REQ = {
            400.0,   // 1 -> 2 (Bronce I -> II)
            800.0,   // 2 -> 3 (Bronce II -> III)
            1500.0,  // 3 -> 4 (Bronce III -> Hierro I)
            2800.0,  // 4 -> 5 (Hierro I -> II)
            4500.0,  // 5 -> 6 (Hierro II -> III)
            6500.0,  // 6 -> 7 (Hierro III -> Oro I)
            9500.0,  // 7 -> 8 (Oro I -> II)
            13000.0, // 8 -> 9 (Oro II -> III)
            18000.0  // 9 -> 10 (Oro III -> Amatista)
    };
    public static final double[] LEVEL_REWARD_MONEY = {500, 1000, 2000, 3500, 5000, 7500, 10000, 15000, 25000};
    public static final int[] LEVEL_REWARD_XP = {50, 100, 200, 300, 400, 500, 650, 800, 1000};

    public static final double[] AMETHYST_STEP_XP = {10000.0, 15000.0, 25000.0};
    public static final double[] AMETHYST_STEP_MONEY = {5000.0, 8000.0, 12000.0};
    public static final int[] AMETHYST_STEP_VANILLA_XP = {500, 800, 1200};

    public static double getAmethystStepXpRequired(int step) {
        int idx = Math.max(0, Math.min(AMETHYST_STEP_XP.length - 1, step));
        return AMETHYST_STEP_XP[idx];
    }

    public static double getXpRequiredForLevel(int currentLevel) {
        if (currentLevel >= 10) {
            return AMETHYST_STEP_XP[0];
        }
        int idx = Math.max(0, Math.min(LEVEL_XP_REQ.length - 1, currentLevel - 1));
        return LEVEL_XP_REQ[idx];
    }

    public static String getRankTitle(int grade) {
        if (grade >= 10) return "Amatista";
        int clamped = Math.max(1, Math.min(9, grade));
        int tier = (clamped - 1) / 3;
        return switch (tier) {
            case 0 -> "Bronce";
            case 1 -> "Hierro";
            default -> "Oro";
        };
    }

    public static String getRankSymbol(int grade) {
        if (grade >= 10) return "\uEC5B";
        int clamped = Math.max(1, Math.min(9, grade));
        int tier = (clamped - 1) / 3;
        int sub = (clamped - 1) % 3;
        char base = switch (tier) {
            case 0 -> '\uEC02';
            case 1 -> '\uEC12';
            default -> '\uEC22';
        };
        return String.valueOf((char) (base + sub));
    }

    public static String getRankColorStart(int grade) {
        if (grade >= 10) return "#9B5DE5";
        int clamped = Math.max(1, Math.min(9, grade));
        int tier = (clamped - 1) / 3;
        return switch (tier) {
            case 0 -> "#CD7F32";
            case 1 -> "#B8C4D4";
            default -> "#FEEB00";
        };
    }

    public static String getRankColorEnd(int grade) {
        if (grade >= 10) return "#E0A3FF";
        int clamped = Math.max(1, Math.min(9, grade));
        int tier = (clamped - 1) / 3;
        return switch (tier) {
            case 0 -> "#E8A864";
            case 1 -> "#FFFFFF";
            default -> "#FF9E00";
        };
    }

    public static int getRankSubLevel(int grade) {
        if (grade >= 10) return Math.max(1, grade - 10);
        int clamped = Math.max(1, Math.min(9, grade));
        return ((clamped - 1) % 3) + 1;
    }

    public static String formatRankAndRoman(int grade) {
        if (grade >= 10) return "Amatista";
        return getRankTitle(grade) + " " + toRoman(getRankSubLevel(grade));
    }

    public static String toRoman(int number) {
        if (number <= 0) return "I";
        int[] values = {50, 40, 10, 9, 5, 4, 1};
        String[] numerals = {"L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int n = number;
        for (int i = 0; i < values.length; i++) {
            while (n >= values[i]) {
                n -= values[i];
                sb.append(numerals[i]);
            }
        }
        return sb.toString();
    }

    // =========================================================================
    // BARRA DE ENERGÍA (0..100) Y MODO BOOST (30s)
    // =========================================================================
    public double getEnergy() {
        return energy;
    }

    public boolean isBoostActive() {
        return System.currentTimeMillis() < boostUntilMs;
    }

    public long getBoostRemainingMs() {
        return Math.max(0L, boostUntilMs - System.currentTimeMillis());
    }

    public boolean isBoostVisualActive() {
        return boostVisualActive;
    }

    public void setBoostVisualActive(boolean boostVisualActive) {
        this.boostVisualActive = boostVisualActive;
    }

    public boolean addEnergy(double amount, double x, double z, float yaw, float pitch, long boostDurationMs) {
        if (isBoostActive()) {
            return false;
        }
        boolean moved = Double.isNaN(lastActionX)
                || Math.abs(x - lastActionX) > 0.08
                || Math.abs(z - lastActionZ) > 0.08
                || Math.abs(yaw - lastActionYaw) > 1.5f
                || Math.abs(pitch - lastActionPitch) > 1.5f;

        lastActionX = x;
        lastActionZ = z;
        lastActionYaw = yaw;
        lastActionPitch = pitch;

        double gain = moved ? amount : amount * 0.25;
        energy = Math.min(100.0, energy + gain);
        if (energy >= 100.0) {
            energy = 0.0;
            boostUntilMs = System.currentTimeMillis() + boostDurationMs;
            return true;
        }
        return false;
    }

    public void activateHunterFrenzy(long durationMs) {
        this.hunterFrenzyUntilMs = System.currentTimeMillis() + durationMs;
    }

    public boolean consumeHunterFrenzy() {
        long now = System.currentTimeMillis();
        if (now <= hunterFrenzyUntilMs) {
            hunterFrenzyUntilMs = 0L;
            return true;
        }
        return false;
    }
}
