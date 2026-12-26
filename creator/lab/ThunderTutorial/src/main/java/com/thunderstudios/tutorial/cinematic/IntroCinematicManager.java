package com.thunderstudios.tutorial.cinematic;

import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import com.thunderstudios.tutorial.storage.PlayerProgressStore.Stage;
import com.thunderstudios.tutorial.util.BedrockCompat;
import com.thunderstudios.tutorial.util.ColorUtil;
import com.thunderstudios.tutorial.util.ScoreboardCompat;
import net.kyori.adventure.key.Key;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;

import java.lang.reflect.Constructor;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Película Introductoria estilo MediEvil Resurrection:
 * - Cámara 100% fija dentro de caja negra hermética (setSpectatorTarget).
 * - Música clásica gótica de violines y cuerdas (intro_bgm) anclada con Emitter.self().
 * - Capas en Z (mirando hacia +Z: +X = Izquierda, -X = Derecha):
 *     z = +5.80 : Ilustración fija de la escena (grande, centrada en el ventanal gótico izquierdo).
 *     z = +5.55 : Muro de ladrillos de castillo 16:9 con hueco transparente en arco gótico a la izquierda.
 *     z = +5.25 : Párrafos blancos de texto subiendo LENTO y CONTINUO (estilo créditos Star Wars / MediEvil),
 *                 con 2-3 párrafos visibles a la vez sin tirones ni saltos.
 */
public class IntroCinematicManager {

    private record NarrationSlide(
            String audioKey,
            String slideModelKey,
            String displayText,
            int defaultDurationTicks,
            String ambientSoundKey,
            float ambientVol,
            float ambientPitch,
            boolean tripSfxMidway
    ) {}

    private static class ScrollingParagraph {
        final TextDisplay display;
        final Location loc;

        ScrollingParagraph(TextDisplay display, Location loc) {
            this.display = display;
            this.loc = loc;
        }
    }

    private static class CinematicSession {
        final UUID uuid;
        final Location returnLocation;
        final GameMode originalGameMode;
        final boolean originalAllowFlight;
        final boolean originalFlying;
        final boolean originalInvulnerable;
        final List<Entity> stageEntities = new ArrayList<>();
        ArmorStand cameraRig;
        BukkitTask stageTask;
        long startedAtTick;
        String activeVoiceKey;

        CinematicSession(Player p) {
            this.uuid = p.getUniqueId();
            this.returnLocation = p.getLocation().clone();
            this.originalGameMode = p.getGameMode();
            this.originalAllowFlight = p.getAllowFlight();
            this.originalFlying = p.isFlying();
            this.originalInvulnerable = p.isInvulnerable();
        }

        void clearSceneProps() {
            for (Entity e : stageEntities) {
                if (e != null && e.isValid()) e.remove();
            }
            stageEntities.clear();
        }

        void clearAll() {
            clearSceneProps();
            if (cameraRig != null && cameraRig.isValid()) cameraRig.remove();
            cameraRig = null;
        }
    }

    // Velocidad lenta y constante de créditos (~0.33 bloques/seg -> tarda ~20s en recorrer toda la pantalla)
    private static final double SCROLL_PER_2_TICKS = 0.033;
    private static final double START_Y_OFFSET = -3.45;
    private static final double DESPAWN_Y_OFFSET = 4.65;

    private final ThunderTutorialPlugin plugin;
    private final Map<UUID, CinematicSession> sessions = new ConcurrentHashMap<>();

    public IntroCinematicManager(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isInCinematic(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    public boolean canSkipNow(UUID uuid) {
        CinematicSession s = sessions.get(uuid);
        if (s == null) return false;
        long minSkipTicks = plugin.getConfig().getLong("cinematic.skip-unlock-ticks", 100L);
        return (Bukkit.getCurrentTick() - s.startedAtTick) >= minSkipTicks;
    }

    public Location getReturnLocation(UUID uuid) {
        CinematicSession s = sessions.get(uuid);
        return s != null ? s.returnLocation : null;
    }

    public void startIntro(Player player) {
        if (player == null || !player.isOnline()) return;
        stopCinematic(player, false);

        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.CINEMATIC);
        ScoreboardCompat.setVisible(player, false);

        CinematicSession session = new CinematicSession(player);
        session.startedAtTick = Bukkit.getCurrentTick();
        sessions.put(player.getUniqueId(), session);

        Location stageOrigin = plugin.loadLocation("locations.cinematic.stage", null);
        if (stageOrigin == null) {
            stageOrigin = player.getLocation().clone();
            stageOrigin.setY(Math.max(190.0, stageOrigin.getY() + 70.0));
        }
        // Cámara mirando exactamente al Sur (+Z): +X = IZQUIERDA, -X = DERECHA
        stageOrigin.setYaw(0f);
        stageOrigin.setPitch(0f);

        final Location camLoc = stageOrigin.clone();
        final Location center = stageOrigin.clone().add(0, 0, 5.8);
        // Panel 16:9 unificado ampliado (9.6x) para cubrir el 100% de toda la pantalla incluso en FOV alto
        final Location wallFrameLoc = stageOrigin.clone().add(0.0, 0.05, 5.45);
        // Columna de texto blanco BIEN DELANTE del muro (z = +4.65) y con yaw = 180° mirando a la cámara!
        final Location rightTextSpawn = stageOrigin.clone().add(-2.85, START_Y_OFFSET, 4.65);
        rightTextSpawn.setYaw(180f);
        rightTextSpawn.setPitch(0f);

        ArmorStand camRig = (ArmorStand) camLoc.getWorld().spawnEntity(camLoc, EntityType.ARMOR_STAND);
        camRig.setVisibleByDefault(false);
        camRig.setGravity(false);
        camRig.setMarker(true);
        camRig.setInvulnerable(true);
        camRig.setSilent(true);
        session.cameraRig = camRig;

        player.setGameMode(GameMode.SPECTATOR);
        player.setInvulnerable(true);
        player.teleport(camLoc);
        player.showEntity(plugin, camRig);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && camRig.isValid() && isInCinematic(player.getUniqueId())) {
                player.setSpectatorTarget(camRig);
            }
        }, 2L);

        // Caja negra hermética de 6 caras
        session.stageEntities.addAll(spawnBlackBox(player, center));

        // Música clásica gótica suave de fondo (volumen bajo para que destaque el narrador)
        playPinned(player, "thundertutorial:lore.intro_bgm", net.kyori.adventure.sound.Sound.Source.MASTER, 0.22f, 1.0f);

        final List<NarrationSlide> slides = buildSlides();
        final int skipUnlockTicks = plugin.getConfig().getInt("cinematic.skip-unlock-ticks", 100);
        final boolean isBedrock = BedrockCompat.isBedrock(player);

        session.stageTask = new BukkitRunnable() {
            int globalTick = 0;
            int phase = 0; // 0=Logo THUNDER, 1=Presenta..., 2=Survival Thunder, 3=Narración
            int phaseTick = 0;
            int slideIdx = 0;
            int slideTick = 0;

            ItemDisplay wallBackdrop;
            ItemDisplay activeVisual;
            TextDisplay introTitleText;
            final List<ScrollingParagraph> activeParagraphs = new ArrayList<>();
            String currentSlideModel = "";
            int currentSlideDuration = 160;

            private void clearIntroProps() {
                if (activeVisual != null && activeVisual.isValid()) {
                    activeVisual.remove();
                    session.stageEntities.remove(activeVisual);
                    activeVisual = null;
                }
                if (introTitleText != null && introTitleText.isValid()) {
                    introTitleText.remove();
                    session.stageEntities.remove(introTitleText);
                    introTitleText = null;
                }
                currentSlideModel = "";
            }

            @Override
            public void run() {
                if (!player.isOnline() || !sessions.containsKey(player.getUniqueId())) {
                    cancel();
                    return;
                }

                if (session.cameraRig != null && session.cameraRig.isValid()) {
                    if (player.getSpectatorTarget() == null || !player.getSpectatorTarget().equals(session.cameraRig)) {
                        player.setSpectatorTarget(session.cameraRig);
                    }
                }

                if (globalTick == skipUnlockTicks) {
                    player.sendActionBar(ColorUtil.component(isBedrock
                            ? "&8Agáchate o usa /tutorial stop para salir"
                            : "&8Pulsa &7[AGACHARSE] &8para saltar  &8|  &7/tutorial stop &8para salir"));
                }

                // FASE 0: LOGO THUNDER (más grande e imponente)
                if (phase == 0) {
                    if (phaseTick == 0) {
                        clearIntroProps();
                        activeVisual = spawnSlideDisplay(player, session, center.clone().add(0, 0.35, -0.4), "intro_logo_thunder", 7.8f, 7.8f, 15);
                        playPinned(player, "minecraft:entity.lightning_bolt.thunder", net.kyori.adventure.sound.Sound.Source.MASTER, 0.45f, 0.75f);
                        playPinned(player, "minecraft:block.beacon.activate", net.kyori.adventure.sound.Sound.Source.MASTER, 0.6f, 0.85f);
                    }
                    phaseTick++;
                    if (phaseTick >= 70) {
                        phase = 1;
                        phaseTick = 0;
                    }
                }
                // FASE 1: "Presenta..."
                else if (phase == 1) {
                    if (phaseTick == 0) {
                        clearIntroProps();
                        introTitleText = spawnStoryText(player, session, center.clone().add(0, 0.4, -0.4),
                                "&fPresenta...", 3.0f, TextDisplay.TextAlignment.CENTER, 240);
                        playPinned(player, "minecraft:block.amethyst_block.chime", net.kyori.adventure.sound.Sound.Source.MASTER, 0.85f, 0.8f);
                    }
                    phaseTick++;
                    if (phaseTick >= 60) {
                        phase = 2;
                        phaseTick = 0;
                    }
                }
                // FASE 2: "SURVIVAL THUNDER" / "Juega a lo Grande."
                else if (phase == 2) {
                    if (phaseTick == 0) {
                        clearIntroProps();
                        introTitleText = spawnStoryText(player, session, center.clone().add(0, 0.35, -0.4),
                                "&#FEEB00&lSURVIVAL THUNDER\n&fJuega a lo Grande.",
                                2.8f, TextDisplay.TextAlignment.CENTER, 280);
                        playPinned(player, "minecraft:item.goat_horn.sound.2", net.kyori.adventure.sound.Sound.Source.MASTER, 0.65f, 0.85f);
                    }
                    phaseTick++;
                    if (phaseTick >= 75) {
                        clearIntroProps();
                        // Escala 9.8x para llenar toda la pantalla 16:9 de borde a borde
                        wallBackdrop = spawnSlideDisplay(player, session, wallFrameLoc, "intro_slide_1", 9.8f, 9.8f, 14);
                        currentSlideModel = "intro_slide_1";
                        phase = 3;
                        slideIdx = 0;
                        slideTick = 0;
                    }
                }
                // FASE 3: MURO DE LADRILLOS + VIDRIERA IZQUIERDA + SCROLL CONTINUO LENTO DERECHA
                else if (phase == 3) {
                    // Mueve suavemente TODOS los párrafos activos hacia arriba cada 2 ticks (setTeleportDuration(2))
                    if (globalTick % 2 == 0 && !activeParagraphs.isEmpty()) {
                        Iterator<ScrollingParagraph> it = activeParagraphs.iterator();
                        while (it.hasNext()) {
                            ScrollingParagraph sp = it.next();
                            if (!sp.display.isValid()) {
                                it.remove();
                                continue;
                            }
                            sp.loc.add(0, SCROLL_PER_2_TICKS, 0);
                            if (sp.loc.getY() > camLoc.getY() + DESPAWN_Y_OFFSET) {
                                sp.display.remove();
                                session.stageEntities.remove(sp.display);
                                it.remove();
                            } else {
                                sp.display.teleport(sp.loc);
                            }
                        }
                    }

                    if (slideIdx >= slides.size()) {
                        // Pasa a Fase 4: Pantalla negra con doble animación de parpadeo antes de despertar en la cripta
                        if (slideTick >= 30) {
                            if (wallBackdrop != null && wallBackdrop.isValid()) {
                                wallBackdrop.remove();
                                session.stageEntities.remove(wallBackdrop);
                                wallBackdrop = null;
                            }
                            for (ScrollingParagraph sp : activeParagraphs) {
                                if (sp.display.isValid()) sp.display.remove();
                            }
                            activeParagraphs.clear();
                            phase = 4;
                            phaseTick = 0;
                        } else {
                            slideTick++;
                        }
                        globalTick++;
                        return;
                    }

                    NarrationSlide slide = slides.get(slideIdx);

                    if (slideTick == 0) {
                        // Cambia la escena dentro de la vidriera sin parpadeo (reemplazando el ItemStack del mismo Display)
                        if (!slide.slideModelKey.equals(currentSlideModel) && wallBackdrop != null && wallBackdrop.isValid()) {
                            wallBackdrop.setItemStack(resolveItemsAdderStack("thundertutorial:" + slide.slideModelKey));
                            currentSlideModel = slide.slideModelKey;
                        }

                        // Lanza el nuevo párrafo en la parte inferior derecha (yaw=180° preservado en cada teleport!)
                        String formatted = slide.displayText.replace("%player%", player.getName());
                        Location spawnAt = rightTextSpawn.clone();
                        spawnAt.setYaw(180f);
                        spawnAt.setPitch(0f);
                        TextDisplay td = spawnStoryText(player, session, spawnAt, formatted, 1.55f, TextDisplay.TextAlignment.CENTER, 195);
                        td.setTeleportDuration(2);
                        activeParagraphs.add(new ScrollingParagraph(td, spawnAt));

                        currentSlideDuration = plugin.getConfig().getInt("narrator.durations." + slide.audioKey, slide.defaultDurationTicks) + 12;

                        if (session.activeVoiceKey != null) {
                            player.stopSound(session.activeVoiceKey, SoundCategory.MASTER);
                        }
                        session.activeVoiceKey = "thundertutorial:lore." + slide.audioKey;
                        playPinned(player, session.activeVoiceKey, net.kyori.adventure.sound.Sound.Source.MASTER, 1.0f, 1.0f);

                        if (slide.ambientSoundKey != null) {
                            playPinned(player, slide.ambientSoundKey, net.kyori.adventure.sound.Sound.Source.MASTER, slide.ambientVol, slide.ambientPitch);
                        }
                    }

                    if (slide.tripSfxMidway && slideTick == 75) {
                        playPinned(player, "minecraft:entity.player.hurt", net.kyori.adventure.sound.Sound.Source.MASTER, 0.9f, 0.85f);
                        playPinned(player, "minecraft:block.stone.break", net.kyori.adventure.sound.Sound.Source.MASTER, 0.9f, 0.75f);
                    }

                    if (slide.audioKey.equals("narrator_09") && slideTick == 95) {
                        playPinned(player, "minecraft:entity.pig.ambient", net.kyori.adventure.sound.Sound.Source.MASTER, 0.95f, 1.15f);
                    }

                    slideTick++;
                    if (slideTick >= currentSlideDuration) {
                        slideIdx++;
                        slideTick = 0;
                    }
                }
                // FASE 4: PANTALLA NEGRA CON DOBLE PARPADEO AL DESPERTAR EN LA CRIPTA
                else if (phase == 4) {
                    if (phaseTick == 0) {
                        player.stopSound("thundertutorial:lore.intro_bgm", SoundCategory.MASTER);
                        // Quita los bloques/displays negros y sitúa al jugador ya en la Cripta bajo ceguera total (ojos cerrados)
                        if (session.cameraRig != null && session.cameraRig.isValid()) {
                            if (player.getGameMode() == GameMode.SPECTATOR) player.setSpectatorTarget(null);
                            session.cameraRig.remove();
                            session.cameraRig = null;
                        }
                        session.clearSceneProps();

                        Location cryptWake = plugin.loadLocation("locations.crypt.spawn", null);
                        if (cryptWake == null || cryptWake.getBlock().isLiquid()
                                || (cryptWake.getBlockX() == 60 && cryptWake.getBlockY() == 72 && cryptWake.getBlockZ() == 6)) {
                            cryptWake = session.returnLocation.clone();
                        }
                        player.setGameMode(GameMode.SURVIVAL);
                        player.teleport(cryptWake);
                        player.addPotionEffect(new org.bukkit.potion.PotionEffect(PotionEffectType.BLINDNESS, 140, 2, false, false, false));
                        playPinned(player, "minecraft:entity.warden.heartbeat", net.kyori.adventure.sound.Sound.Source.MASTER, 0.7f, 0.85f);
                    } else if (phaseTick == 20) {
                        // Parpadeo 1: abre los ojos un instante (destello de la cripta)
                        player.removePotionEffect(PotionEffectType.BLINDNESS);
                    } else if (phaseTick == 28) {
                        // Cierra los ojos otra vez (negro)
                        player.addPotionEffect(new org.bukkit.potion.PotionEffect(PotionEffectType.BLINDNESS, 80, 2, false, false, false));
                        playPinned(player, "minecraft:entity.warden.heartbeat", net.kyori.adventure.sound.Sound.Source.MASTER, 0.7f, 1.0f);
                    } else if (phaseTick == 46) {
                        // Parpadeo 2: abre los ojos un poco más
                        player.removePotionEffect(PotionEffectType.BLINDNESS);
                    } else if (phaseTick == 56) {
                        // Cierra un instante antes de despertar del todo
                        player.addPotionEffect(new org.bukkit.potion.PotionEffect(PotionEffectType.BLINDNESS, 40, 2, false, false, false));
                    } else if (phaseTick >= 70) {
                        // Despertar definitivo en la cripta con Valyr
                        player.removePotionEffect(PotionEffectType.BLINDNESS);
                        finishAndEnterCrypt(player);
                        cancel();
                        return;
                    }
                    phaseTick++;
                }

                globalTick++;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public void finishAndEnterCrypt(Player player) {
        Location fallback = getReturnLocation(player.getUniqueId());
        stopCinematic(player, true);
        ScoreboardCompat.setVisible(player, false);
        plugin.getCryptManager().enterCrypt(player, fallback);
    }

    public void stopCinematic(Player player, boolean restoreState) {
        if (player == null) return;
        CinematicSession s = sessions.remove(player.getUniqueId());
        if (s != null) {
            if (s.stageTask != null) s.stageTask.cancel();
            if (player.isOnline()) {
                player.stopSound("thundertutorial:lore.intro_bgm", SoundCategory.MASTER);
                if (s.activeVoiceKey != null) {
                    player.stopSound(s.activeVoiceKey, SoundCategory.MASTER);
                }
                if (player.getGameMode() == GameMode.SPECTATOR) {
                    player.setSpectatorTarget(null);
                }
            }
            s.clearAll();
        }
        plugin.getDialogueManager().stopDialogue(player, true);

        if (restoreState && player.isOnline() && s != null) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
            player.setGameMode(s.originalGameMode == GameMode.SPECTATOR ? GameMode.SURVIVAL : s.originalGameMode);
            player.setAllowFlight(s.originalAllowFlight);
            player.setFlying(s.originalFlying);
            player.setInvulnerable(s.originalInvulnerable);
        }
    }

    public void shutdownAll() {
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                stopCinematic(p, true);
                ScoreboardCompat.setVisible(p, true);
            }
        }
        sessions.clear();
    }

    private void playPinned(Player player, String soundKey, net.kyori.adventure.sound.Sound.Source source, float vol, float pitch) {
        if (player == null || !player.isOnline() || soundKey == null || soundKey.isBlank()) return;
        try {
            net.kyori.adventure.sound.Sound snd = net.kyori.adventure.sound.Sound.sound(
                    Key.key(soundKey), source, vol, pitch
            );
            player.playSound(snd, net.kyori.adventure.sound.Sound.Emitter.self());
        } catch (Throwable ignored) {
            player.playSound(player.getLocation(), soundKey, SoundCategory.MASTER, vol, pitch);
        }
    }

    private List<Entity> spawnBlackBox(Player p, Location center) {
        List<Entity> list = new ArrayList<>();
        // Caja negra hermética ampliada atrás (-18.0) por si cambia a F5
        list.add(spawnBlockDisplay(p, center.clone().add(-16, -8, 4.5), Material.BLACK_CONCRETE, 32f, 20f, 0.5f));
        list.add(spawnBlockDisplay(p, center.clone().add(-16, -8, -18.0), Material.BLACK_CONCRETE, 32f, 20f, 0.5f));
        list.add(spawnBlockDisplay(p, center.clone().add(-16, -8, -18.0), Material.BLACK_CONCRETE, 0.5f, 20f, 23f));
        list.add(spawnBlockDisplay(p, center.clone().add(15.5, -8, -18.0), Material.BLACK_CONCRETE, 0.5f, 20f, 23f));
        list.add(spawnBlockDisplay(p, center.clone().add(-16, 11.5, -18.0), Material.BLACK_CONCRETE, 32f, 0.5f, 23f));
        list.add(spawnBlockDisplay(p, center.clone().add(-16, -8.0, -18.0), Material.BLACK_CONCRETE, 32f, 0.5f, 23f));
        return list;
    }

    private BlockDisplay spawnBlockDisplay(Player p, Location loc, Material mat, float sx, float sy, float sz) {
        BlockDisplay bd = (BlockDisplay) loc.getWorld().spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        bd.setVisibleByDefault(false);
        bd.setBlock(mat.createBlockData());
        bd.setBrightness(new Display.Brightness(0, 0));
        applyTransform(bd, 0f, 0f, 0f, sx, sy, sz);
        p.showEntity(plugin, bd);
        return bd;
    }

    private ItemDisplay spawnSlideDisplay(Player p, CinematicSession s, Location loc, String modelName, float sx, float sy, int light) {
        Location l = loc.clone();
        l.setYaw(180f);
        l.setPitch(0f);
        ItemDisplay id = (ItemDisplay) l.getWorld().spawnEntity(l, EntityType.ITEM_DISPLAY);
        id.setVisibleByDefault(false);
        id.setBrightness(new Display.Brightness(light, light));
        id.setBillboard(Display.Billboard.FIXED);
        id.setItemStack(resolveItemsAdderStack("thundertutorial:" + modelName));
        applyTransform(id, 0f, 0f, 0f, sx, sy, 0.05f);
        p.showEntity(plugin, id);
        s.stageEntities.add(id);
        return id;
    }

    private ItemStack resolveItemsAdderStack(String namespacedId) {
        try {
            Class<?> csCls = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object cs = csCls.getMethod("getInstance", String.class).invoke(null, namespacedId);
            if (cs != null) {
                Object item = csCls.getMethod("getItemStack").invoke(cs);
                if (item instanceof ItemStack is) {
                    return is;
                }
            }
        } catch (Throwable ignored) {
        }
        return new ItemStack(Material.PAPER);
    }

    private TextDisplay spawnStoryText(Player p, CinematicSession s, Location loc, String text, float scale,
                                       TextDisplay.TextAlignment align, int lineWidth) {
        Location l = loc.clone();
        l.setYaw(180f);
        l.setPitch(0f);
        TextDisplay td = (TextDisplay) l.getWorld().spawnEntity(l, EntityType.TEXT_DISPLAY);
        td.setVisibleByDefault(false);
        td.text(ColorUtil.component(text));
        td.setBillboard(Display.Billboard.FIXED);
        td.setAlignment(align);
        td.setLineWidth(lineWidth);
        td.setShadowed(true);
        td.setBrightness(new Display.Brightness(15, 15));
        td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        applyTransform(td, 0f, 0f, 0f, scale, scale, scale);
        p.showEntity(plugin, td);
        s.stageEntities.add(td);
        return td;
    }

    private void applyTransform(Display display, float tx, float ty, float tz, float sx, float sy, float sz) {
        try {
            Class<?> vecCls = Class.forName("org.joml.Vector3f");
            Class<?> axisCls = Class.forName("org.joml.AxisAngle4f");
            Constructor<?> vecCtor = vecCls.getConstructor(float.class, float.class, float.class);
            Constructor<?> axisCtor = axisCls.getConstructor(float.class, float.class, float.class, float.class);
            Object transVec = vecCtor.newInstance(tx, ty, tz);
            Object scaleVec = vecCtor.newInstance(sx, sy, sz);
            Object zeroRot = axisCtor.newInstance(0f, 0f, 1f, 0f);
            Constructor<Transformation> trCtor = Transformation.class.getConstructor(vecCls, axisCls, vecCls, axisCls);
            display.setTransformation(trCtor.newInstance(transVec, zeroRot, scaleVec, zeroRot));
        } catch (Throwable ignored) {
        }
    }

    private List<NarrationSlide> buildSlides() {
        return List.of(
                new NarrationSlide("narrator_01", "intro_slide_1",
                        "&fHubo un tiempo en que las tierras\n&fde Thunder conocían la paz...\n&fhasta que un día, la sombra decidió\n&fdejar de esconderse.",
                        164, null, 0f, 1f, false),
                new NarrationSlide("narrator_02", "intro_slide_1",
                        "&fEl Mal tomó forma, se coronó\n&fen cenizas... y alzó ejércitos\n&finterminables de hueso y\n&facero oscuro.",
                        143, null, 0f, 1f, false),
                new NarrationSlide("narrator_03", "intro_slide_2",
                        "&fEl Imperio Thunder los combatió\n&fcon furia y honor... pero el\n&fenemigo era demasiado fuerte.",
                        125, null, 0f, 1f, false),
                new NarrationSlide("narrator_04", "intro_slide_2",
                        "&fPor cada monstruo que caía,\n&fdos ocupaban su lugar.\n&fEl destino del reino empezaba\n&fa oler a chamusquina...",
                        175, null, 0f, 1f, false),
                new NarrationSlide("narrator_05", "intro_slide_3",
                        "&fTodo se decidiría en una\n&fúltima cruzada:\n&fLa Gran Batalla\n&fcontra el Gran Rey del Mal.",
                        136, null, 0f, 1f, false),
                new NarrationSlide("narrator_06", "intro_slide_3",
                        "&fY al frente marchaba el héroe\n&fde nuestra historia:\n&fSir %player%\n&fUn caballero tan valeroso...\n&fcomo despistado.",
                        160, null, 0f, 1f, false),
                new NarrationSlide("narrator_07", "intro_slide_4",
                        "&fSonaron los cuernos. Los ejércitos\n&fcargaron. La gloria esperaba...\n&fpero el destino tenía un plan\n&fun tanto diferente.",
                        197, null, 0f, 1f, false),
                new NarrationSlide("narrator_08", "intro_slide_4",
                        "&fSir %player% no se había atado\n&fbien los cordones...\n&fTropezó, cayó inconsciente\n&fy se perdió toda la batalla.",
                        189, null, 0f, 1f, false),
                new NarrationSlide("narrator_09", "intro_slide_5",
                        "&fTodos lo dieron por muerto.\n&fPero su leal compañero,\n&fValyr el cerdo guerrero,\n&fse negó a dejarlo en ridículo.",
                        184, null, 0f, 1f, false),
                new NarrationSlide("narrator_10", "intro_slide_5",
                        "&fJuró que había derrotado al\n&fRey del Mal antes de caer.\n&fY así lo enterraron como a una\n&fLeyenda en la mejor cripta.",
                        202, null, 0f, 1f, false),
                new NarrationSlide("narrator_11", "intro_slide_6",
                        "&fEl Imperio Thunder venció\n&fal Rey del Mal... sin embargo,\n&fperdieron a demasiados camaradas\n&fen la cruzada.",
                        153, null, 0f, 1f, false),
                new NarrationSlide("narrator_12", "intro_slide_6",
                        "&fEl ejército del Mal terminó\n&fganando la guerra.\n&fHoy solo quedan ruinas...\n&fy una cripta por despertar.",
                        191, null, 0f, 1f, false)
        );
    }
}
