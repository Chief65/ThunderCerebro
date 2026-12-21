package com.thunderstudios.probe.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.Collections;
import java.util.List;

public final class ProbeConfig {

    private final ProbeMode configuredMode;
    private final ProbeMode effectiveMode;
    private final boolean sandboxFlagPresent;

    private final int maxBots;
    private final int botViewDistance;
    private final int arenaRadiusBlocks;
    private final int throttleHeapPercent;
    private final int criticalHeapPercent;
    private final double maxMsptAbort;
    private final int maxMsptConsecutiveBreaches;
    private final boolean cleanupPlayerdataOnDespawn;
    private final String botNamePrefix;

    private final boolean watchdogEnabled;
    private final long freezeThresholdMs;
    private final long watchdogPollIntervalMs;
    private final long captureCooldownMs;
    private final int sampleIntervalSeconds;

    private final boolean logCaptureEnabled;
    private final boolean captureWarnExceptions;

    private final int postCleanupDelaySeconds;
    private final boolean hintGcInSandbox;
    private final int maxHeapGrowthMb;
    private final int maxChunkGrowth;
    private final int maxEntityGrowth;
    private final int maxTaskGrowth;

    private final boolean economyAuditEnabled;
    private final double suspiciousDeltaThreshold;

    private final int aiTickInterval;
    private final List<String> testCommands;
    private final List<String> guiCommands;
    private final List<String> concurrencyCommands;
    private final boolean enableChatStress;
    private final List<String> chatMessages;
    private final boolean enablePveCombat;
    private final boolean enablePvpRealPlayers;
    private final List<String> sensitiveCommandKeywords;

    public ProbeConfig(FileConfiguration cfg, File dataFolder) {
        String rawMode = cfg.getString("mode", "PASSIVE").trim().toUpperCase();
        ProbeMode parsed;
        try {
            parsed = ProbeMode.valueOf(rawMode);
        } catch (IllegalArgumentException ex) {
            parsed = ProbeMode.PASSIVE;
        }
        this.configuredMode = parsed;

        File unlockFlag = new File(dataFolder, "SANDBOX_UNLOCK.flag");
        this.sandboxFlagPresent = unlockFlag.exists() && unlockFlag.isFile();

        if (configuredMode == ProbeMode.ACTIVE_SANDBOX && sandboxFlagPresent) {
            this.effectiveMode = ProbeMode.ACTIVE_SANDBOX;
        } else {
            this.effectiveMode = ProbeMode.PASSIVE;
        }

        this.maxBots = Math.max(1, Math.min(200, cfg.getInt("safety.max-bots", 16)));
        this.botViewDistance = Math.max(2, Math.min(8, cfg.getInt("safety.bot-view-distance", 2)));
        this.arenaRadiusBlocks = Math.max(4, Math.min(128, cfg.getInt("safety.arena-radius-blocks", 20)));
        this.throttleHeapPercent = Math.max(50, Math.min(95, cfg.getInt("safety.throttle-heap-percent", 82)));
        this.criticalHeapPercent = Math.max(throttleHeapPercent + 2, Math.min(98, cfg.getInt("safety.critical-heap-percent", 88)));
        this.maxMsptAbort = Math.max(60.0, cfg.getDouble("safety.max-mspt-abort", 145.0));
        this.maxMsptConsecutiveBreaches = Math.max(2, cfg.getInt("safety.max-mspt-consecutive-breaches", 5));
        this.cleanupPlayerdataOnDespawn = cfg.getBoolean("safety.cleanup-playerdata-on-despawn", true);
        String prefix = cfg.getString("safety.bot-name-prefix", "TProbe_");
        this.botNamePrefix = (prefix == null || prefix.isBlank()) ? "TProbe_" : prefix.substring(0, Math.min(10, prefix.length()));

        this.watchdogEnabled = cfg.getBoolean("watchdog.enabled", true);
        this.freezeThresholdMs = Math.max(25L, cfg.getLong("watchdog.freeze-threshold-ms", 50L));
        this.watchdogPollIntervalMs = Math.max(5L, cfg.getLong("watchdog.poll-interval-ms", 10L));
        this.captureCooldownMs = Math.max(100L, cfg.getLong("watchdog.capture-cooldown-ms", 250L));
        this.sampleIntervalSeconds = Math.max(1, cfg.getInt("watchdog.sample-interval-seconds", 2));

        this.logCaptureEnabled = cfg.getBoolean("log-capture.enabled", true);
        this.captureWarnExceptions = cfg.getBoolean("log-capture.capture-warn-exceptions", true);

        this.postCleanupDelaySeconds = Math.max(2, cfg.getInt("leak-detection.post-cleanup-delay-seconds", 8));
        this.hintGcInSandbox = cfg.getBoolean("leak-detection.hint-gc-in-sandbox", true);
        this.maxHeapGrowthMb = Math.max(8, cfg.getInt("leak-detection.max-heap-growth-mb", 48));
        this.maxChunkGrowth = Math.max(1, cfg.getInt("leak-detection.max-chunk-growth", 12));
        this.maxEntityGrowth = Math.max(1, cfg.getInt("leak-detection.max-entity-growth", 15));
        this.maxTaskGrowth = Math.max(1, cfg.getInt("leak-detection.max-task-growth", 5));

        this.economyAuditEnabled = cfg.getBoolean("economy-audit.enabled", true);
        this.suspiciousDeltaThreshold = Math.max(1.0, cfg.getDouble("economy-audit.suspicious-delta-threshold", 100000.0));

        this.aiTickInterval = Math.max(1, cfg.getInt("scenarios.ai-tick-interval", 4));
        this.testCommands = Collections.unmodifiableList(cfg.getStringList("scenarios.test-commands"));
        this.guiCommands = Collections.unmodifiableList(cfg.getStringList("scenarios.gui-commands"));
        this.concurrencyCommands = Collections.unmodifiableList(cfg.getStringList("scenarios.concurrency-commands"));
        this.enableChatStress = cfg.getBoolean("scenarios.enable-chat-stress", false);
        this.chatMessages = Collections.unmodifiableList(cfg.getStringList("scenarios.chat-messages"));
        this.enablePveCombat = cfg.getBoolean("scenarios.enable-pve-combat", true);
        this.enablePvpRealPlayers = cfg.getBoolean("scenarios.enable-pvp-real-players", false);
        this.sensitiveCommandKeywords = Collections.unmodifiableList(cfg.getStringList("scenarios.sensitive-command-keywords"));
    }

    public ProbeMode getConfiguredMode() { return configuredMode; }
    public ProbeMode getEffectiveMode() { return effectiveMode; }
    public boolean isSandboxFlagPresent() { return sandboxFlagPresent; }
    public boolean isActiveSandbox() { return effectiveMode == ProbeMode.ACTIVE_SANDBOX; }

    public int getMaxBots() { return maxBots; }
    public int getBotViewDistance() { return botViewDistance; }
    public int getArenaRadiusBlocks() { return arenaRadiusBlocks; }
    public int getThrottleHeapPercent() { return throttleHeapPercent; }
    public int getCriticalHeapPercent() { return criticalHeapPercent; }
    public double getMaxMsptAbort() { return maxMsptAbort; }
    public int getMaxMsptConsecutiveBreaches() { return maxMsptConsecutiveBreaches; }
    public boolean isCleanupPlayerdataOnDespawn() { return cleanupPlayerdataOnDespawn; }
    public String getBotNamePrefix() { return botNamePrefix; }

    public boolean isWatchdogEnabled() { return watchdogEnabled; }
    public long getFreezeThresholdMs() { return freezeThresholdMs; }
    public long getWatchdogPollIntervalMs() { return watchdogPollIntervalMs; }
    public long getCaptureCooldownMs() { return captureCooldownMs; }
    public int getSampleIntervalSeconds() { return sampleIntervalSeconds; }

    public boolean isLogCaptureEnabled() { return logCaptureEnabled; }
    public boolean isCaptureWarnExceptions() { return captureWarnExceptions; }

    public int getPostCleanupDelaySeconds() { return postCleanupDelaySeconds; }
    public boolean isHintGcInSandbox() { return hintGcInSandbox; }
    public int getMaxHeapGrowthMb() { return maxHeapGrowthMb; }
    public int getMaxChunkGrowth() { return maxChunkGrowth; }
    public int getMaxEntityGrowth() { return maxEntityGrowth; }
    public int getMaxTaskGrowth() { return maxTaskGrowth; }

    public boolean isEconomyAuditEnabled() { return economyAuditEnabled; }
    public double getSuspiciousDeltaThreshold() { return suspiciousDeltaThreshold; }

    public int getAiTickInterval() { return aiTickInterval; }
    public List<String> getTestCommands() { return testCommands; }
    public List<String> getGuiCommands() { return guiCommands; }
    public List<String> getConcurrencyCommands() { return concurrencyCommands; }
    public boolean isEnableChatStress() { return enableChatStress; }
    public List<String> getChatMessages() { return chatMessages; }
    public boolean isEnablePveCombat() { return enablePveCombat; }
    public boolean isEnablePvpRealPlayers() { return enablePvpRealPlayers; }
    public List<String> getSensitiveCommandKeywords() { return sensitiveCommandKeywords; }
}
