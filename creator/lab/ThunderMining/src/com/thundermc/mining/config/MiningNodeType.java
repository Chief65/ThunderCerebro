package com.thundermc.mining.config;

import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public record MiningNodeType(
        String id,
        Material sourceMaterial,
        Material blockMaterial,
        Material cooldownMaterial,
        int cooldownSeconds,
        int minAmount,
        int maxAmount,
        List<SoundSpec> sounds,
        boolean particlesEnabled,
        List<ParticleSpec> particles,
        ItemStack dropTemplate
) {
    public record SoundSpec(Sound sound, float volume, float pitchMin, float pitchMax) {
    }

    public record ParticleSpec(Particle type, int count, double offset, double speed, double chance, Particle.DustOptions dustOptions) {
    }
}
