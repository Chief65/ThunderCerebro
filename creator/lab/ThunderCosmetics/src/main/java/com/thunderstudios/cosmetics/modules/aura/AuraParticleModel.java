package com.thunderstudios.cosmetics.modules.aura;

import com.thunderstudios.cosmetics.model.CosmeticQuality;
import org.bukkit.Color;
import org.bukkit.Particle;

import java.util.Collections;
import java.util.List;

/**
 * Representa un Aura de particulas ascendentes desde el suelo al estar quieto (estilo Super Saiyajin).
 */
public class AuraParticleModel {

    private final String id;
    private final String displayName;
    private final Particle particle;
    private final Particle secondaryParticle;
    private final Color dustColor;
    private final Color secondaryColor;
    private final int intervalTicks;
    private final String style;
    private final float size;
    private final String permission;
    private final CosmeticQuality quality;
    private final List<String> description;

    public AuraParticleModel(String id, String displayName, Particle particle, Color dustColor, float size,
                             String permission, CosmeticQuality quality, List<String> description) {
        this(id, displayName, particle, null, dustColor, size, permission, quality, description);
    }

    public AuraParticleModel(String id, String displayName, Particle particle, Particle secondaryParticle,
                             Color dustColor, float size, String permission, CosmeticQuality quality,
                             List<String> description) {
        this(id, displayName, particle, secondaryParticle, dustColor, null, 1, size, permission, quality, description);
    }

    public AuraParticleModel(String id, String displayName, Particle particle, Particle secondaryParticle,
                             Color dustColor, Color secondaryColor, int intervalTicks, float size,
                             String permission, CosmeticQuality quality, List<String> description) {
        this(id, displayName, particle, secondaryParticle, dustColor, secondaryColor, intervalTicks, "SPIRAL", size, permission, quality, description);
    }

    public AuraParticleModel(String id, String displayName, Particle particle, Particle secondaryParticle,
                             Color dustColor, Color secondaryColor, int intervalTicks, String style, float size,
                             String permission, CosmeticQuality quality, List<String> description) {
        this.id = id;
        this.displayName = displayName;
        this.particle = particle != null ? particle : Particle.DUST;
        this.secondaryParticle = secondaryParticle;
        this.dustColor = dustColor != null ? dustColor : Color.WHITE;
        this.secondaryColor = secondaryColor;
        this.intervalTicks = Math.max(1, intervalTicks);
        this.style = style != null ? style.toUpperCase() : "SPIRAL";
        this.size = size;
        this.permission = permission;
        this.quality = quality != null ? quality : CosmeticQuality.SUPER;
        this.description = description != null ? description : Collections.emptyList();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public Particle getParticle() { return particle; }
    public Particle getSecondaryParticle() { return secondaryParticle; }
    public Color getDustColor() { return dustColor; }
    public Color getSecondaryColor() { return secondaryColor; }
    public int getIntervalTicks() { return intervalTicks; }
    public String getStyle() { return style; }
    public float getSize() { return size; }
    public String getPermission() { return permission; }
    public CosmeticQuality getQuality() { return quality; }
    public List<String> getDescription() { return description; }
}
