package com.thunderstudios.koth.effects;

import com.thunderstudios.koth.ThunderKothPlugin;
import com.thunderstudios.koth.util.TextUtil;
import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.skins.SkinData;
import de.oliver.fancynpcs.api.utils.NpcEquipmentSlot;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.UUID;

public class InitiationCinematic {

    private final ThunderKothPlugin plugin;
    private Npc activeNpc;
    private ArmorStand fallbackStand;

    public InitiationCinematic(ThunderKothPlugin plugin) {
        this.plugin = plugin;
    }

    public void play(Location centerLoc, Runnable onFinish) {
        cleanup();
        World world = centerLoc.getWorld();
        if (world == null) {
            onFinish.run();
            return;
        }

        // 1. El Gladiador aparece en el centro exacto
        Location gladiatorLoc = centerLoc.clone();
        Player initialNearest = getNearestPlayer(centerLoc);
        if (initialNearest != null) {
            Vector dir = initialNearest.getLocation().toVector().subtract(centerLoc.toVector()).normalize();
            gladiatorLoc.setDirection(dir);
        }

        boolean spawned = spawnGladiatorNpc(gladiatorLoc);
        if (!spawned) {
            spawnFallbackGladiator(gladiatorLoc);
        }

        // 2. Animacion de salida y crecimiento mirando siempre al jugador mas cercano
        new BukkitRunnable() {
            int ticks = 0;
            final int GROW_TICKS = 36;
            final int HORN_TICK = 45;
            final int LIGHTNING_TICK = 52;
            final int END_TICK = 70;

            @Override
            public void run() {
                ticks++;

                // Mirar al jugador más cercano
                Player target = getNearestPlayer(centerLoc);
                if (target != null && activeNpc != null) {
                    Location currentLoc = activeNpc.getData().getLocation();
                    Vector dir = target.getLocation().toVector().subtract(currentLoc.toVector()).normalize();
                    currentLoc.setDirection(dir);
                    activeNpc.getData().setLocation(currentLoc);
                }

                // A) Animacion de Crecimiento (de 0.8x a 2.3x)
                if (ticks <= GROW_TICKS) {
                    double pct = (double) ticks / GROW_TICKS;
                    float currentScale = (float) (0.8 + (1.5 * pct));

                    if (activeNpc != null) {
                        activeNpc.getData().setScale(currentScale);
                        activeNpc.updateForAll();
                    }

                    // Vortice magico ascendente alrededor del centro
                    double angle = ticks * 0.45;
                    double radius = 1.8 * (1.0 - (pct * 0.4));
                    double yOff = pct * 2.2;
                    Location p1 = centerLoc.clone().add(Math.cos(angle) * radius, yOff, Math.sin(angle) * radius);
                    Location p2 = centerLoc.clone().add(Math.cos(angle + Math.PI) * radius, yOff, Math.sin(angle + Math.PI) * radius);

                    world.spawnParticle(Particle.FLAME, p1, 1, 0, 0, 0, 0);
                    world.spawnParticle(Particle.DUST, p2, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(254, 235, 0), 1.2f));
                }

                // B) Climax: Cuerno de guerra
                if (ticks == HORN_TICK) {
                    world.playSound(centerLoc, Sound.ITEM_GOAT_HORN_SOUND_0, SoundCategory.PLAYERS, 3.0f, 0.85f);
                    world.playSound(centerLoc, Sound.EVENT_RAID_HORN, SoundCategory.PLAYERS, 2.5f, 1.0f);

                    world.spawnParticle(Particle.SONIC_BOOM, centerLoc.clone().add(0, 2.2, 0), 1, 0, 0, 0, 0);
                    world.spawnParticle(Particle.SWEEP_ATTACK, centerLoc.clone().add(0, 2.0, 0), 5, 0.4, 0.2, 0.4, 0.05);
                }

                // C) Rayo y Titulo sincronizado
                if (ticks == LIGHTNING_TICK) {
                    world.strikeLightningEffect(centerLoc);
                    world.playSound(centerLoc, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.9f);

                    Title title = Title.title(
                            TextUtil.parseComponent("&#FEEB00&l⚔ ¡KOTH INICIADO! ⚔"),
                            TextUtil.parseComponent("&a¡Captura el punto central y domina la colina!"),
                            Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(3000), Duration.ofMillis(800))
                    );
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        p.showTitle(title);
                    }

                    world.spawnParticle(Particle.TOTEM_OF_UNDYING, centerLoc.clone().add(0, 2.5, 0), 60, 1.0, 1.0, 1.0, 0.25);
                }

                // D) Desaparicion limpia
                if (ticks >= END_TICK) {
                    cancel();

                    world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, centerLoc.clone().add(0, 1.5, 0), 40, 0.5, 0.8, 0.5, 0.05);
                    world.spawnParticle(Particle.FLAME, centerLoc.clone().add(0, 1.2, 0), 30, 0.4, 0.6, 0.4, 0.08);
                    world.spawnParticle(Particle.PORTAL, centerLoc.clone().add(0, 1.5, 0), 50, 0.5, 0.8, 0.5, 0.5);

                    cleanup();
                    onFinish.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private boolean spawnGladiatorNpc(Location loc) {
        if (!Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            return false;
        }

        try {
            String npcName = "koth_gladiator_" + UUID.randomUUID().toString().substring(0, 6);
            NpcData data = new NpcData(npcName, UUID.randomUUID(), loc);
            data.setType(EntityType.PLAYER);

            // Sin nametag segun solicitud directa
            data.setDisplayName("");

            // Skin de Mojang gladiator pre-firmada
            SkinData skinData = new SkinData("gladiator", SkinData.SkinVariant.AUTO, GladiatorSkin.VALUE, GladiatorSkin.SIGNATURE);
            data.setSkinData(skinData);

            data.setScale(0.8f);
            data.addEquipment(NpcEquipmentSlot.MAINHAND, new ItemStack(Material.GOAT_HORN));
            data.setShowInTab(false);
            data.setCollidable(false);

            // Orientado al jugador mas cercano
            data.setTurnToPlayer(true);
            data.setTurnToPlayerDistance(35);

            activeNpc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
            activeNpc.setSaveToFile(false);
            activeNpc.create();
            activeNpc.spawnForAll();
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo iniciar NPC via FancyNpcs: " + t.getMessage());
            return false;
        }
    }

    private void spawnFallbackGladiator(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        this.fallbackStand = world.spawn(loc, ArmorStand.class, as -> {
            as.setVisible(true);
            as.setArms(true);
            as.setBasePlate(false);
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setPersistent(false);
            as.setCustomNameVisible(false); // Sin nametag
            as.getEquipment().setItemInMainHand(new ItemStack(Material.GOAT_HORN));
        });
    }

    private Player getNearestPlayer(Location center) {
        if (center == null || center.getWorld() == null) return null;
        Player nearest = null;
        double minDstSq = Double.MAX_VALUE;
        for (Player p : center.getWorld().getPlayers()) {
            if (p.getGameMode() != GameMode.SPECTATOR) {
                double dstSq = p.getLocation().distanceSquared(center);
                if (dstSq < minDstSq) {
                    minDstSq = dstSq;
                    nearest = p;
                }
            }
        }
        return nearest;
    }

    public void cleanup() {
        if (activeNpc != null) {
            try {
                activeNpc.removeForAll();
            } catch (Throwable ignored) {}
            activeNpc = null;
        }
        if (fallbackStand != null && fallbackStand.isValid()) {
            fallbackStand.remove();
            fallbackStand = null;
        }
    }
}
