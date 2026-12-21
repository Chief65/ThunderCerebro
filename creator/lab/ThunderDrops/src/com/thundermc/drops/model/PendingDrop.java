package com.thundermc.drops.model;

import java.util.UUID;

public record PendingDrop(
        long dbId,
        UUID uuid,
        DropTier sourceTier,
        DropRarity minRarity,
        int totalTaps,
        DropRarity[] tapSteps, // [0]=start, [1..totalTaps]=after tap 1..totalTaps
        DropRarity finalRarity,
        DropReward reward
) {}
