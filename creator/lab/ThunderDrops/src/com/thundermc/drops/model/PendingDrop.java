package com.thundermc.drops.model;

import java.util.UUID;

public record PendingDrop(
        long dbId,
        UUID uuid,
        DropRarity minRarity,
        DropRarity[] tapSteps, // 5 states: [0]=start, [1..4]=after tap 1..4
        DropRarity finalRarity,
        DropReward reward
) {}
