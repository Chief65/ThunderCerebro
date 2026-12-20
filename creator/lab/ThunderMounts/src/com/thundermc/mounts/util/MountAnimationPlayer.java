package com.thundermc.mounts.util;

import com.thundermc.mounts.ThunderMounts;
import com.thundermc.mounts.model.MountSkin;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Reproduce animaciones de entrada, salida y estela (trace) de cada skin.
 * Si privateViewer != null (Showroom 3D), los efectos solo se envian a ese jugador.
 */
public final class MountAnimationPlayer {

    private static final double VIEWER_RANGE_SQ = 28.0 * 28.0;

    private MountAnimationPlayer() {}

    public static void playEnter(ThunderMounts plugin, Location baseLoc, MountSkin skin, Player privateViewer) {
        if (baseLoc == null || baseLoc.getWorld() == null || skin == null) return;
        Location loc = baseLoc.clone();
        MountSkin.AnimType anim = skin.getEnterAnim();

        switch (anim) {
            case IMPACTO_RAYO -> {
                playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.4f, privateViewer);
                playSound(loc, Sound.ENTITY_HORSE_GALLOP, 0.9f, 1.15f, privateViewer);
                for (double y = 0.2; y <= 5.5; y += 0.35) {
                    spawnParticle(loc.clone().add(0, y, 0), Particle.ELECTRIC_SPARK, 3, 0.15, 0.1, 0.15, 0.05, null, privateViewer);
                }
                spawnRing(loc.clone().add(0, 0.4, 0), 1.6, 20, Particle.DUST, new Particle.DustOptions(Color.fromRGB(90, 235, 255), 1.5f), privateViewer);
            }
            case ANILLO_FUEGO -> {
                playSound(loc, Sound.ITEM_FIRECHARGE_USE, 0.9f, 1.1f, privateViewer);
                spawnRing(loc.clone().add(0, 0.3, 0), 1.5, 22, Particle.FLAME, null, privateViewer);
                Bukkit.getScheduler().runTaskLater(plugin, () ->
                        spawnRing(loc.clone().add(0, 0.9, 0), 1.2, 16, Particle.LAVA, null, privateViewer), 3L);
            }
            case EXPLOSION_ESCARCHA -> {
                playSound(loc, Sound.BLOCK_GLASS_BREAK, 0.7f, 1.5f, privateViewer);
                playSound(loc, Sound.BLOCK_POWDER_SNOW_STEP, 1.0f, 1.2f, privateViewer);
                spawnRing(loc.clone().add(0, 0.6, 0), 1.5, 24, Particle.SNOWFLAKE, null, privateViewer);
                spawnParticle(loc.clone().add(0, 1.0, 0), Particle.DUST, 18, 0.7, 0.6, 0.7, 0, new Particle.DustOptions(Color.fromRGB(160, 235, 255), 1.4f), privateViewer);
            }
            case PORTAL_ARCANO -> {
                playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.25f, privateViewer);
                spawnRing(loc.clone().add(0, 0.5, 0), 1.4, 22, Particle.PORTAL, null, privateViewer);
                spawnParticle(loc.clone().add(0, 1.0, 0), Particle.END_ROD, 16, 0.5, 0.6, 0.5, 0.05, null, privateViewer);
            }
            case ERUPCION_CRIPTA -> {
                playSound(loc, Sound.ENTITY_ZOMBIE_HORSE_AMBIENT, 0.9f, 0.9f, privateViewer);
                spawnRing(loc.clone().add(0, 0.3, 0), 1.5, 22, Particle.DUST, new Particle.DustOptions(Color.fromRGB(72, 232, 86), 1.6f), privateViewer);
                spawnParticle(loc.clone().add(0, 0.7, 0), Particle.SMOKE, 18, 0.6, 0.5, 0.6, 0.04, null, privateViewer);
            }
            case PULSO_SOMBRA -> {
                playSound(loc, Sound.ENTITY_PHANTOM_FLAP, 0.9f, 0.8f, privateViewer);
                spawnRing(loc.clone().add(0, 0.5, 0), 1.5, 20, Particle.LARGE_SMOKE, null, privateViewer);
                spawnParticle(loc.clone().add(0, 0.9, 0), Particle.DUST, 16, 0.5, 0.5, 0.5, 0, new Particle.DustOptions(Color.fromRGB(45, 45, 58), 1.5f), privateViewer);
            }
            case BROTE_ESMERALDA -> {
                playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.3f, privateViewer);
                spawnRing(loc.clone().add(0, 0.4, 0), 1.4, 18, Particle.HAPPY_VILLAGER, null, privateViewer);
                spawnParticle(loc.clone().add(0, 1.0, 0), Particle.COMPOSTER, 14, 0.6, 0.5, 0.6, 0.02, null, privateViewer);
            }
            case RAFAGA_VIENTO -> {
                playSound(loc, Sound.ENTITY_BREEZE_IDLE_AIR, 0.8f, 1.2f, privateViewer);
                spawnRing(loc.clone().add(0, 0.5, 0), 1.4, 18, Particle.CLOUD, null, privateViewer);
            }
            default -> {
                // DESTELLO_IMPERIAL
                playSound(loc, Sound.ENTITY_HORSE_ARMOR, 0.9f, 1.2f, privateViewer);
                spawnRing(loc.clone().add(0, 0.5, 0), 1.4, 18, Particle.DUST, new Particle.DustOptions(Color.fromRGB(254, 235, 0), 1.35f), privateViewer);
                spawnParticle(loc.clone().add(0, 1.0, 0), Particle.END_ROD, 10, 0.45, 0.45, 0.45, 0.03, null, privateViewer);
            }
        }
    }

    public static void playExit(Location baseLoc, MountSkin skin, Player privateViewer) {
        if (baseLoc == null || baseLoc.getWorld() == null || skin == null) return;
        Location loc = baseLoc.clone().add(0, 0.7, 0);
        MountSkin.AnimType anim = skin.getExitAnim();

        switch (anim) {
            case RELAMPAGO_SALIDA -> {
                playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.55f, 1.6f, privateViewer);
                spawnParticle(loc, Particle.ELECTRIC_SPARK, 24, 0.6, 0.7, 0.6, 0.12, null, privateViewer);
                spawnRing(loc, 1.2, 16, Particle.END_ROD, null, privateViewer);
            }
            case IMPLOSION_ARCANA -> {
                playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.85f, privateViewer);
                spawnParticle(loc, Particle.REVERSE_PORTAL, 26, 0.6, 0.6, 0.6, 0.08, null, privateViewer);
                spawnParticle(loc, Particle.DUST, 14, 0.4, 0.5, 0.4, 0, new Particle.DustOptions(Color.fromRGB(190, 90, 255), 1.4f), privateViewer);
            }
            case TORBELLINO_HIELO -> {
                playSound(loc, Sound.BLOCK_POWDER_SNOW_BREAK, 0.9f, 1.1f, privateViewer);
                spawnParticle(loc, Particle.SNOWFLAKE, 26, 0.6, 0.7, 0.6, 0.06, null, privateViewer);
                spawnRing(loc, 1.1, 16, Particle.CLOUD, null, privateViewer);
            }
            case CENIZA_DORADA -> {
                playSound(loc, Sound.BLOCK_FIRE_EXTINGUISH, 0.65f, 1.3f, privateViewer);
                spawnParticle(loc, Particle.DUST, 20, 0.55, 0.55, 0.55, 0, new Particle.DustOptions(Color.fromRGB(254, 196, 48), 1.4f), privateViewer);
                spawnParticle(loc, Particle.FLAME, 12, 0.4, 0.4, 0.4, 0.04, null, privateViewer);
            }
            case DISIPACION_OSCURA -> {
                playSound(loc, Sound.ENTITY_PHANTOM_AMBIENT, 0.7f, 0.75f, privateViewer);
                spawnParticle(loc, Particle.LARGE_SMOKE, 20, 0.55, 0.55, 0.55, 0.04, null, privateViewer);
            }
            default -> {
                playSound(loc, Sound.ENTITY_HORSE_ARMOR, 0.75f, 0.95f, privateViewer);
                spawnParticle(loc, Particle.POOF, 16, 0.45, 0.45, 0.45, 0.05, null, privateViewer);
            }
        }
    }

    public static void playTraceStep(Location baseLoc, MountSkin skin, Player privateViewer) {
        if (baseLoc == null || baseLoc.getWorld() == null || skin == null) return;
        MountSkin.TraceType trace = skin.getTrace();
        if (trace == null || trace == MountSkin.TraceType.NONE || trace.getParticle() == null) return;

        Object data = trace.getDustColor() != null ? new Particle.DustOptions(trace.getDustColor(), 1.25f) : null;
        spawnParticle(baseLoc.clone().add(0, 0.25, 0), trace.getParticle(), 2, 0.28, 0.12, 0.28, 0.01, data, privateViewer);
    }

    private static void spawnRing(Location center, double radius, int points, Particle particle, Object data, Player privateViewer) {
        for (int i = 0; i < points; i++) {
            double ang = (Math.PI * 2.0 * i) / points;
            Location pt = center.clone().add(Math.cos(ang) * radius, 0, Math.sin(ang) * radius);
            spawnParticle(pt, particle, 1, 0, 0, 0, 0, data, privateViewer);
        }
    }

    private static void spawnParticle(Location loc, Particle particle, int count, double ox, double oy, double oz, double speed, Object data, Player privateViewer) {
        if (privateViewer != null) {
            if (privateViewer.isOnline() && privateViewer.getWorld().equals(loc.getWorld())) {
                privateViewer.spawnParticle(particle, loc, count, ox, oy, oz, speed, data);
            }
            return;
        }
        World w = loc.getWorld();
        if (w == null) return;
        for (Player viewer : w.getPlayers()) {
            if (viewer.getLocation().distanceSquared(loc) <= VIEWER_RANGE_SQ) {
                viewer.spawnParticle(particle, loc, count, ox, oy, oz, speed, data);
            }
        }
    }

    private static void playSound(Location loc, Sound sound, float vol, float pitch, Player privateViewer) {
        if (privateViewer != null) {
            if (privateViewer.isOnline()) privateViewer.playSound(loc, sound, vol, pitch);
            return;
        }
        if (loc.getWorld() != null) {
            loc.getWorld().playSound(loc, sound, vol, pitch);
        }
    }
}
