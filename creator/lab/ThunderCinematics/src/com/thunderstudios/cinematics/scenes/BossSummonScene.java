package com.thunderstudios.cinematics.scenes;

import com.thunderstudios.cinematics.camera.CameraPath;
import com.thunderstudios.cinematics.camera.OrbitCameraPath;
import com.thunderstudios.cinematics.engine.CinematicSession;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class BossSummonScene implements CinematicScene {

    private final String id = "boss_summon";
    private final int totalTicks = 100; // 5 segundos exactos

    private final OrbitCameraPath cameraPathPhase1 = new OrbitCameraPath(45.0, 115.0, 10.5, 7.5, 4.0, 2.5, 1.2);
    private final OrbitCameraPath cameraPathPhase2 = new OrbitCameraPath(115.0, 140.0, 7.5, 5.0, 2.5, 1.0, 1.6);

    private ArmorStand bossAvatar;
    private ItemDisplay haloDisplay;
    private final List<org.bukkit.entity.Entity> tempEntities = new ArrayList<>();

    private float shakeTrauma = 0.0f;

    @Override
    public String getId() {
        return id;
    }

    @Override
    public int getTotalTicks() {
        return totalTicks;
    }

    @Override
    public void onStart(CinematicSession session) {
        Location focalPoint = session.getFocalPoint();
        World world = focalPoint.getWorld();
        if (world == null) return;

        shakeTrauma = 0.0f;

        // 1. Sonido inicial de alarma y cuerno de guerra
        for (Player p : session.getViewers()) {
            p.playSound(focalPoint, Sound.ITEM_GOAT_HORN_SOUND_0, 2.0f, 0.7f);
            p.playSound(focalPoint, Sound.ENTITY_WARDEN_HEARTBEAT, 2.0f, 0.7f);
            p.playSound(focalPoint, Sound.AMBIENT_CAVE, 1.5f, 0.5f);

            p.sendActionBar(LegacyComponentSerializer.legacySection().deserialize(
                    "§4§l☠ PERTURBACIÓN EN LA TIERRA ☠ §7Un mal ancestral despierta..."
            ));
        }

        // 2. Spawn de Avatar del Jefe (oculto 2 metros bajo tierra, listo para emerger en tick 45)
        Location avatarLoc = focalPoint.clone().subtract(0, 2.2, 0);
        avatarLoc.setYaw(180.0f); // Mirando hacia el ángulo de cámara principal

        bossAvatar = world.spawn(avatarLoc, ArmorStand.class, s -> {
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setArms(true);
            s.setBasePlate(false);
            s.setVisible(true);
            s.setPersistent(false);

            // Equipamiento tematico del Jinete Calabaza
            s.getEquipment().setHelmet(new ItemStack(Material.JACK_O_LANTERN));

            ItemStack chest = new ItemStack(Material.LEATHER_CHESTPLATE);
            org.bukkit.inventory.meta.LeatherArmorMeta cm = (org.bukkit.inventory.meta.LeatherArmorMeta) chest.getItemMeta();
            cm.setColor(Color.fromRGB(28, 25, 23));
            chest.setItemMeta(cm);
            s.getEquipment().setChestplate(chest);

            ItemStack legs = new ItemStack(Material.LEATHER_LEGGINGS);
            org.bukkit.inventory.meta.LeatherArmorMeta lm = (org.bukkit.inventory.meta.LeatherArmorMeta) legs.getItemMeta();
            lm.setColor(Color.fromRGB(32, 28, 25));
            legs.setItemMeta(lm);
            s.getEquipment().setLeggings(legs);

            ItemStack boots = new ItemStack(Material.LEATHER_BOOTS);
            org.bukkit.inventory.meta.LeatherArmorMeta bm = (org.bukkit.inventory.meta.LeatherArmorMeta) boots.getItemMeta();
            bm.setColor(Color.fromRGB(20, 18, 16));
            boots.setItemMeta(bm);
            s.getEquipment().setBoots(boots);

            s.getEquipment().setItemInMainHand(new ItemStack(Material.NETHERITE_AXE));
            s.getEquipment().setItemInOffHand(new ItemStack(Material.AIR));

            s.setGlowing(true);
        });
        tempEntities.add(bossAvatar);

        // 3. Corona / Halo oscuro flotante (ItemDisplay)
        haloDisplay = world.spawn(avatarLoc.clone().add(0, 2.3, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.WITHER_SKELETON_SKULL));
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf(),
                    new Vector3f(0.8f, 0.8f, 0.8f),
                    new Quaternionf()
            ));
            d.setPersistent(false);
        });
        tempEntities.add(haloDisplay);
    }

    @Override
    public Location getCameraLocation(CinematicSession session, int currentTick) {
        Location focalPoint = session.getFocalPoint();
        World world = focalPoint.getWorld();
        if (world == null) return focalPoint;

        Location camLoc;
        if (currentTick <= 45) {
            double prog = (double) currentTick / 45.0;
            camLoc = cameraPathPhase1.getCameraLocation(prog, focalPoint, world);
        } else {
            double prog = (double) (currentTick - 45) / 55.0;
            camLoc = cameraPathPhase2.getCameraLocation(prog, focalPoint, world);
        }

        // Aplicar vibracion de camara (Shake) si hubo rayos o rugidos
        if (shakeTrauma > 0.001f) {
            float offsetX = (float) ((Math.random() - 0.5) * shakeTrauma);
            float offsetY = (float) ((Math.random() - 0.5) * shakeTrauma);
            float offsetZ = (float) ((Math.random() - 0.5) * shakeTrauma);
            camLoc.add(offsetX, offsetY, offsetZ);
            shakeTrauma *= 0.88f; // Decaimiento suave
        }

        return camLoc;
    }

    @Override
    public void onTick(CinematicSession session, int currentTick) {
        Location focalPoint = session.getFocalPoint();
        World world = focalPoint.getWorld();
        if (world == null) return;

        // --- FASE 1: Formacion del Glifo Ritual (Ticks 0 a 35) ---
        if (currentTick <= 35) {
            double radius = 1.0 + (currentTick * 0.08); // Se expande de 1m a 3.8m
            for (int i = 0; i < 6; i++) {
                double angle = (currentTick * 0.2) + (i * (Math.PI / 3.0));
                double px = focalPoint.getX() + Math.cos(angle) * radius;
                double pz = focalPoint.getZ() + Math.sin(angle) * radius;
                world.spawnParticle(Particle.FLAME, px, focalPoint.getY() + 0.05, pz, 1, 0, 0, 0, 0.01);
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, px, focalPoint.getY() + 0.01, pz, 1, 0, 0.005, 0, 0.002);
            }

            if (currentTick == 20) {
                // Primer rayo cosmico heraldo
                world.strikeLightningEffect(focalPoint.clone().add(1.8, 0, 1.8));
                shakeTrauma = 0.25f;
                world.playSound(focalPoint, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.8f, 0.85f);
            }
        }

        // --- FASE 2: La Grieta y Grieta Sismica (Ticks 35 a 50) ---
        if (currentTick == 35) {
            // Segundo rayo cosmico
            world.strikeLightningEffect(focalPoint.clone().add(-1.8, 0, -1.8));
            shakeTrauma = 0.35f;
            world.playSound(focalPoint, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.0f, 0.75f);
            world.playSound(focalPoint, Sound.ENTITY_WARDEN_HEARTBEAT, 2.0f, 1.0f);
        }

        if (currentTick >= 35 && currentTick <= 50) {
            world.spawnParticle(Particle.LAVA, focalPoint.clone().add(0, 0.1, 0), 6, 0.4, 0.1, 0.4, 0.05);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, focalPoint.clone().add(0, 0.02, 0), 8, 0.5, 0.02, 0.5, 0.02);
        }

        // --- FASE 3: El Despertar del Coloso (Ticks 50 a 85) ---
        if (currentTick == 50) {
            // Rayo mayor al centro exacto
            world.strikeLightningEffect(focalPoint);
            shakeTrauma = 0.60f; // Fuerte sacudida de pantalla

            world.playSound(focalPoint, Sound.ENTITY_WITHER_SPAWN, 2.0f, 0.65f);
            world.playSound(focalPoint, Sound.ENTITY_WARDEN_ROAR, 2.0f, 0.60f);

            world.spawnParticle(Particle.EXPLOSION_EMITTER, focalPoint.clone().add(0, 0.5, 0), 1);
            world.spawnParticle(Particle.LAVA, focalPoint.clone().add(0, 1.0, 0), 30, 0.5, 0.5, 0.5, 0.1);
        }

        // Ascenso gradual del Avatar desde el suelo (Ticks 50 a 65)
        if (currentTick >= 50 && currentTick <= 65) {
            float progress = (float) (currentTick - 50) / 15.0f; // 0.0 a 1.0
            double targetY = focalPoint.getY() - 2.2 + (progress * 2.2);

            Location currentLoc = focalPoint.clone();
            currentLoc.setY(targetY);
            currentLoc.setYaw(180.0f);

            if (bossAvatar != null && bossAvatar.isValid()) {
                bossAvatar.teleport(currentLoc);
            }
            if (haloDisplay != null && haloDisplay.isValid()) {
                haloDisplay.teleport(currentLoc.clone().add(0, 2.3, 0));
            }

            world.spawnParticle(Particle.FLAME, currentLoc.clone().add(0, 0.5, 0), 5, 0.3, 0.3, 0.3, 0.03);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, currentLoc.clone().add(0, 0.01, 0), 4, 0.4, 0.01, 0.4, 0.01);
        }

        // Anuncio Titular y Onda Expansiva (Tick 65)
        if (currentTick == 65) {
            shakeTrauma = 0.40f;
            world.playSound(focalPoint, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.8f);

            // Particulas epicas de shockwave
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, focalPoint.clone().add(0, 1.5, 0), 100, 1.0, 1.0, 1.0, 0.3);
            world.spawnParticle(Particle.FLAME, focalPoint.clone().add(0, 1.0, 0), 80, 0.8, 0.5, 0.8, 0.08);

            Component titleComp = LegacyComponentSerializer.legacySection().deserialize("§6§l🎃 §e§lEL JINETE CALABAZA §6§l🎃");
            Component subtitleComp = LegacyComponentSerializer.legacySection().deserialize("§e« ¡Nadie escapará del juicio de las sombras! »");

            Title title = Title.title(titleComp, subtitleComp, Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1800), Duration.ofMillis(400)));

            for (Player p : session.getViewers()) {
                p.showTitle(title);
            }
        }

        // Llamas majestuosas en el avatar final (Ticks 65 a 90)
        if (currentTick >= 65 && currentTick <= 90) {
            if (currentTick % 2 == 0) {
                world.spawnParticle(Particle.FLAME, focalPoint.clone().add(0, 1.2, 0), 4, 0.4, 0.6, 0.4, 0.02);
            }
        }
    }

    @Override
    public void onEnd(CinematicSession session) {
        // Limpieza atómica de entidades temporales
        for (org.bukkit.entity.Entity e : tempEntities) {
            if (e != null && e.isValid()) {
                e.remove();
            }
        }
        tempEntities.clear();
        bossAvatar = null;
        haloDisplay = null;

        // Notificacion al jugador
        for (Player p : session.getViewers()) {
            p.sendMessage(LegacyComponentSerializer.legacySection().deserialize(
                    "§c§l[!] §a¡La cinemática ha culminado! §eEl jefe está listo para el combate."
            ));
        }
    }
}
