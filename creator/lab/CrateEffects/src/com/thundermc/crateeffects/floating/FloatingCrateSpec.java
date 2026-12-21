package com.thundermc.crateeffects.floating;

import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.ItemDisplay;

import java.util.Locale;

/**
 * Especificación inmutable de render, física, partículas e interacción para una caja flotante.
 * Soporta 3 orígenes de modelo: HEAD (textura Base64/URL/hash), ITEMSADDER (namespace:id) y MATERIAL (vanilla).
 */
public class FloatingCrateSpec {

    public enum SourceType {
        HEAD,
        ITEMSADDER,
        MATERIAL;

        public static SourceType parse(String raw) {
            if (raw == null) return HEAD;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "itemsadder", "ia", "custom" -> ITEMSADDER;
                case "material", "vanilla", "block", "item" -> MATERIAL;
                default -> HEAD;
            };
        }
    }

    public final String crateId;
    public final SourceType type;
    public final String value;
    public final int customModelData;

    public final float scale;
    public final double yOffset;
    public final double bobAmplitude;
    public final double bobSpeed;
    public final float spinSpeed;
    public final float fixedYaw;
    public final float tiltAngle;
    public final float wobbleRoll;
    public final float wobbleYaw;
    public final double wobbleSpeed;

    public final boolean glow;
    public final Color glowColor;

    public final Particle particle;
    public final Color particleColor;
    public final int particleCount;

    public final float hitboxWidth;
    public final float hitboxHeight;
    public final ItemDisplay.ItemDisplayTransform displayTransform;
    public final boolean hidePhysicalBlock;

    public FloatingCrateSpec(
            String crateId,
            SourceType type,
            String value,
            int customModelData,
            float scale,
            double yOffset,
            double bobAmplitude,
            double bobSpeed,
            float spinSpeed,
            float fixedYaw,
            float tiltAngle,
            float wobbleRoll,
            float wobbleYaw,
            double wobbleSpeed,
            boolean glow,
            Color glowColor,
            Particle particle,
            Color particleColor,
            int particleCount,
            float hitboxWidth,
            float hitboxHeight,
            ItemDisplay.ItemDisplayTransform displayTransform,
            boolean hidePhysicalBlock
    ) {
        this.crateId = crateId;
        this.type = type;
        this.value = value;
        this.customModelData = customModelData;
        this.scale = scale;
        this.yOffset = yOffset;
        this.bobAmplitude = bobAmplitude;
        this.bobSpeed = bobSpeed;
        this.spinSpeed = spinSpeed;
        this.fixedYaw = fixedYaw;
        this.tiltAngle = tiltAngle;
        this.wobbleRoll = wobbleRoll;
        this.wobbleYaw = wobbleYaw;
        this.wobbleSpeed = wobbleSpeed;
        this.glow = glow;
        this.glowColor = glowColor;
        this.particle = particle;
        this.particleColor = particleColor;
        this.particleCount = particleCount;
        this.hitboxWidth = hitboxWidth;
        this.hitboxHeight = hitboxHeight;
        this.displayTransform = displayTransform;
        this.hidePhysicalBlock = hidePhysicalBlock;
    }

    public static FloatingCrateSpec fromSection(String crateId, ConfigurationSection sec, boolean defaultHideBlock) {
        SourceType type = SourceType.parse(sec.getString("type", "head"));
        String value = sec.getString("value", "");
        int cmd = sec.getInt("custom_model_data", 0);

        float scale = (float) Math.max(0.25, Math.min(6.0, sec.getDouble("scale", 2.0)));
        double yOffset = sec.getDouble("y_offset", 1.10);
        double bobAmplitude = Math.max(0.0, Math.min(1.0, sec.getDouble("bob_amplitude", 0.12)));
        double bobSpeed = Math.max(0.0, Math.min(1.0, sec.getDouble("bob_speed", 0.08)));
        float spinSpeed = (float) sec.getDouble("spin_speed", 3.5);
        float fixedYaw = (float) sec.getDouble("fixed_yaw", 0.0);
        float tiltAngle = (float) sec.getDouble("tilt_angle", 6.0);
        float wobbleRoll = (float) Math.max(0.0, Math.min(25.0, sec.getDouble("wobble_roll", 5.5)));
        float wobbleYaw = (float) Math.max(0.0, Math.min(35.0, sec.getDouble("wobble_yaw", 7.0)));
        double wobbleSpeed = Math.max(0.0, Math.min(0.5, sec.getDouble("wobble_speed", 0.06)));

        boolean glow = sec.getBoolean("glow", false);
        Color glowColor = parseHexColor(sec.getString("glow_color", "#FFD700"), Color.fromRGB(255, 215, 0));

        Particle particle = parseParticle(sec.getString("particle", "END_ROD"));
        Color particleColor = parseHexColor(sec.getString("particle_color", "#00BFFF"), Color.fromRGB(0, 191, 255));
        int particleCount = Math.max(0, Math.min(20, sec.getInt("particle_count", 2)));

        float defaultHitbox = Math.max(0.8f, Math.min(2.5f, scale * 0.58f));
        float hitboxWidth = (float) Math.max(0.4, Math.min(3.0, sec.getDouble("hitbox_width", defaultHitbox)));
        float hitboxHeight = (float) Math.max(0.4, Math.min(3.0, sec.getDouble("hitbox_height", defaultHitbox)));

        ItemDisplay.ItemDisplayTransform transform = parseTransform(sec.getString("display_transform", "FIXED"));
        boolean hideBlock = sec.getBoolean("hide_physical_block", defaultHideBlock);

        return new FloatingCrateSpec(
                crateId.toLowerCase(Locale.ROOT),
                type,
                value,
                cmd,
                scale,
                yOffset,
                bobAmplitude,
                bobSpeed,
                spinSpeed,
                fixedYaw,
                tiltAngle,
                wobbleRoll,
                wobbleYaw,
                wobbleSpeed,
                glow,
                glowColor,
                particle,
                particleColor,
                particleCount,
                hitboxWidth,
                hitboxHeight,
                transform,
                hideBlock
        );
    }

    public static Color parseHexColor(String hex, Color fallback) {
        if (hex == null || hex.isBlank()) return fallback;
        try {
            String clean = hex.trim().replace("#", "");
            if (clean.length() == 6) {
                int rgb = Integer.parseInt(clean, 16);
                return Color.fromRGB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    public static Particle parseParticle(String name) {
        if (name == null || name.isBlank() || name.equalsIgnoreCase("NONE")) return null;
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Particle.END_ROD;
        }
    }

    public static ItemDisplay.ItemDisplayTransform parseTransform(String name) {
        if (name == null || name.isBlank()) return ItemDisplay.ItemDisplayTransform.FIXED;
        try {
            return ItemDisplay.ItemDisplayTransform.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return ItemDisplay.ItemDisplayTransform.FIXED;
        }
    }
}
