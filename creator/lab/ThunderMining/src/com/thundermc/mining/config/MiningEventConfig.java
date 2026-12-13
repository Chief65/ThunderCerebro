package com.thundermc.mining.config;

import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.inventory.ItemStack;

public record MiningEventConfig(
        String id,
        EventType type,
        String displayName,
        int durationSeconds,
        int multiplier,
        int specialCount,
        Material specialMaterial,
        Particle specialParticle,
        int specialMinAmount,
        int specialMaxAmount,
        ItemStack specialReward,
        int bombCount,
        Material bombMaterial,
        Particle bombParticle,
        double bombDamage
) {
    public enum EventType {
        MULTIPLIER,
        SPECIAL_AND_BOMBS
    }
}
