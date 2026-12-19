package com.thundermc.jobs;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

public class PlayerJobData {

    private JobType activeJob;
    private final Map<JobType, Double> dailyEarnedByJob = new EnumMap<>(JobType.class);
    private final Map<JobType, Boolean> limitNotifiedByJob = new EnumMap<>(JobType.class);
    private LocalDate cycleDate;
    private int streak;
    private LocalDate lastCompletedDate;
    private boolean bossBarEnabled = false;
    private double lastPayout = 0.0;
    private double recentGain = 0.0;
    private long recentGainUntilMs = 0L;

    // Progresión de Maestría (Puntos de Oficio y Grados, persistente)
    private final Map<JobType, Integer> masteryLevel = new EnumMap<>(JobType.class);
    private final Map<JobType, Double> masteryXp = new EnumMap<>(JobType.class);

    // Barra de Energía (0..100) y Boost Activo (30s)
    private double energy = 0.0;
    private long boostUntilMs = 0L;
    private boolean boostVisualActive = false;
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
            dailyEarnedByJob.put(type, 0.0);
            limitNotifiedByJob.put(type, false);
        }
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
        if (job == null) return;
        dailyEarnedByJob.put(job, Math.max(0.0, dailyEarned));
    }

    public void addDailyEarned(JobType job, double amount) {
        if (job == null) return;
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

    // =========================================================================
    // MAESTRÍA (GRADO DE OFICIO Y PUNTOS DE OFICIO)
    // =========================================================================
    public int getMasteryLevel(JobType job) {
        if (job == null) return 1;
        return masteryLevel.getOrDefault(job, 1);
    }

    public void setMasteryLevel(JobType job, int level) {
        if (job != null) {
            masteryLevel.put(job, Math.max(1, level));
        }
    }

    public double getMasteryXp(JobType job) {
        if (job == null) return 0.0;
        return masteryXp.getOrDefault(job, 0.0);
    }

    public void setMasteryXp(JobType job, double xp) {
        if (job != null) {
            masteryXp.put(job, Math.max(0.0, xp));
        }
    }

    public static double getXpRequiredForLevel(int currentLevel) {
        return 150.0 + Math.max(0, currentLevel - 1) * 75.0;
    }

    public static String getRankTitle(int grade) {
        if (grade >= 51) return "Amatista";
        int clamped = Math.max(1, Math.min(50, grade));
        int tier = (clamped - 1) / 10;
        return switch (tier) {
            case 0 -> "Bronce";
            case 1 -> "Hierro";
            case 2 -> "Oro";
            case 3 -> "Diamante";
            default -> "Esmeralda";
        };
    }

    public static String getRankSymbol(int grade) {
        if (grade >= 51) return "\uEC5B";
        int clamped = Math.max(1, Math.min(50, grade));
        int tier = (clamped - 1) / 10;
        int sub = (clamped - 1) % 10;
        char base = switch (tier) {
            case 0 -> '\uEC02';
            case 1 -> '\uEC12';
            case 2 -> '\uEC22';
            case 3 -> '\uEC42';
            default -> '\uEC32';
        };
        return String.valueOf((char) (base + sub));
    }

    public static String getRankColorStart(int grade) {
        if (grade >= 51) return "#9B5DE5";
        int clamped = Math.max(1, Math.min(50, grade));
        int tier = (clamped - 1) / 10;
        return switch (tier) {
            case 0 -> "#CD7F32";
            case 1 -> "#B8C4D4";
            case 2 -> "#FEEB00";
            case 3 -> "#1FD6A8";
            default -> "#47E647";
        };
    }

    public static String getRankColorEnd(int grade) {
        if (grade >= 51) return "#E0A3FF";
        int clamped = Math.max(1, Math.min(50, grade));
        int tier = (clamped - 1) / 10;
        return switch (tier) {
            case 0 -> "#E8A864";
            case 1 -> "#FFFFFF";
            case 2 -> "#FF9E00";
            case 3 -> "#78FFF0";
            default -> "#A3FF75";
        };
    }

    public static int getRankSubLevel(int grade) {
        if (grade >= 51) return 10;
        int clamped = Math.max(1, Math.min(50, grade));
        return ((clamped - 1) % 10) + 1;
    }

    public static String formatRankAndRoman(int grade) {
        if (grade >= 51) return "Amatista";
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

    /**
     * Carga energía si el jugador no está completamente estático.
     * @return true si acaba de alcanzar el 100% y se activó el Boost de 30s.
     */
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
