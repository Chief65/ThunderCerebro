package com.thunderstudios.loginscreen.session;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.thunderstudios.loginscreen.ThunderLoginScreenPlugin;
import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.skins.SkinData;
import de.oliver.fancynpcs.api.utils.NpcEquipmentSlot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class LoginScreenSession {

    public enum ScreenMode {
        LOGIN,
        REGISTER
    }

    public enum AuthPhase {
        WAITING_INPUT,
        REGISTER_CONFIRM,
        LOADING,
        PORTAL_TRANSITION,
        ENDED
    }

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final Random RANDOM = new Random();

    private static final double SCENE_DIST = 3.55;
    private static final double EYE_HEIGHT = 1.62;

    private final ThunderLoginScreenPlugin plugin;
    private final Player player;
    private final PlayerBackup backup;

    // Anclaje de cámara en el mundo real (estilo cinemática)
    private final Location cameraAnchor;
    private final Vector forwardVec;
    private final Vector rightVec;
    private final float baseCameraYaw;

    private ScreenMode mode;
    private AuthPhase phase = AuthPhase.WAITING_INPUT;
    private boolean playerOnRight = true;

    private int tickCounter = 0;
    private int loadingTicks = 0;
    private int portalTicks = 0;
    private static final int TOTAL_LOADING_TICKS = 60; // 3.0s de carga
    private static final int TOTAL_PORTAL_TICKS = 26;  // 1.3s de portal

    // Estado cinemático ambiental del personaje (idéntico a FancyAnimations)
    private Location npcBaseLocation;
    private float currentLookYaw;
    private float currentLookPitch;
    private float currentYawOffset = 0.0f;
    private float targetYawOffset = 0.0f;
    private int nextMicroRotTick = 50;
    private boolean isNodding = false;
    private int nodProgress = 0;
    private int nextNodTick = 75;
    private int nextGestureTick = 110;
    private final float tiltPhase = RANDOM.nextFloat() * 6.28f;

    // Únicamente las entidades estrictamente necesarias (cero saturación ni solapamiento)
    private final List<Entity> dynamicEntities = new ArrayList<>();
    private Npc playerNpc;
    private ArmorStand fallbackStand;

    // 3 únicos TextDisplays limpios y bien separados:
    // 1) Nick encima del personaje a la derecha
    // 2) Recuadro claro de Iniciar Sesión / Registro a la izquierda (arriba)
    // 3) Bloque de texto de contraseña / carga a la izquierda (abajo)
    private TextDisplay nickDisplay;
    private TextDisplay loginBoxDisplay;
    private TextDisplay inputBoxDisplay;

    public LoginScreenSession(ThunderLoginScreenPlugin plugin, Player player, ScreenMode initialMode, boolean playerOnRight) {
        this.plugin = plugin;
        this.player = player;
        this.mode = initialMode != null ? initialMode : ScreenMode.LOGIN;
        this.playerOnRight = playerOnRight;
        this.backup = new PlayerBackup(player);

        Location pLoc = player.getLocation().clone();
        this.baseCameraYaw = pLoc.getYaw();
        this.cameraAnchor = new Location(pLoc.getWorld(), pLoc.getX(), pLoc.getY(), pLoc.getZ(), baseCameraYaw, 2.0f);

        double yawRad = Math.toRadians(baseCameraYaw);
        // Vector frontal hacia donde mira la cámara
        this.forwardVec = new Vector(-Math.sin(yawRad), 0.0, Math.cos(yawRad)).normalize();
        // Vector derecho perpendicular en el plano horizontal
        this.rightVec = new Vector(-Math.cos(yawRad), 0.0, -Math.sin(yawRad)).normalize();
    }

    public void start() {
        // 1. Congelar e invisibilizar al jugador en el punto de cámara para que vea la escena limpia
        player.setGameMode(GameMode.ADVENTURE);
        player.setInvulnerable(true);
        player.setGravity(false);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setFlySpeed(0.0f);
        player.setWalkSpeed(0.0f);
        player.getInventory().setItemInMainHand(null);
        player.getInventory().setItemInOffHand(null);
        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 100000, 0, false, false, false));

        // Aislar visualmente de otros jugadores durante el inicio de sesión
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.equals(player)) {
                player.hidePlayer(plugin, other);
                other.hidePlayer(plugin, player);
            }
        }

        player.teleport(cameraAnchor);

        // 2. Construir escena limpia (Personaje con movimiento de ambiente + Recuadro de sesión + Bloque de texto)
        buildDynamicLayout();

        // 3. Sonido sutil de inicio
        player.playSound(player.getLocation(), Sound.UI_TOAST_IN, SoundCategory.MASTER, 0.9f, 1.15f);
    }

    public void buildDynamicLayout() {
        clearDynamicLayout();

        // Separación horizontal amplia para que NUNCA se encimen:
        // Personaje a la derecha (+1.22) y Recuadro de sesión a la izquierda (-1.12)
        double charSideOffset = playerOnRight ? 1.22 : -1.22;
        double panelSideOffset = playerOnRight ? -1.12 : 1.12;

        // 1. Posición base del personaje en el suelo frente a la cámara
        this.npcBaseLocation = computeSceneLocation(SCENE_DIST, charSideOffset, 0.0);
        // Orientado hacia la cámara con un leve ángulo natural de espera (20 grados hacia el centro)
        float faceCameraYaw = normalizeYaw(baseCameraYaw + 180.0f + (playerOnRight ? -20.0f : 20.0f));
        this.npcBaseLocation.setYaw(faceCameraYaw);
        this.npcBaseLocation.setPitch(0.0f);
        this.currentLookYaw = faceCameraYaw;
        this.currentLookPitch = 0.0f;

        // 2. Nick del jugador encima de su cabeza (estilo cinemático limpio)
        Location nickLoc = npcBaseLocation.clone().add(0, 2.18, 0);
        this.nickDisplay = spawnCleanBox(
                nickLoc,
                1.18f,
                Color.fromARGB(120, 0, 0, 0),
                "&f&l" + player.getName()
        );

        // 3. Spawnear a tu personaje real (con 1 tick de margen para asegurar carga limpia de paquetes)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase != AuthPhase.ENDED && player.isOnline()) {
                spawnRealCharacterNpc();
            }
        }, 1L);

        // 4. RECUADRO CLARO DE INICIAR SESIÓN (Arriba a la izquierda, separado verticalmente)
        Location loginBoxLoc = computeSceneLocation(SCENE_DIST - 0.15, panelSideOffset, EYE_HEIGHT + 0.22);
        this.loginBoxDisplay = spawnCleanBox(
                loginBoxLoc,
                1.05f,
                Color.fromARGB(190, 14, 19, 28),
                ""
        );

        // 5. BLOQUE DE TEXTO DE LA SESIÓN / CONTRASEÑA (Abajo a la izquierda, 0.68 bloques más abajo)
        Location inputBoxLoc = computeSceneLocation(SCENE_DIST - 0.15, panelSideOffset, EYE_HEIGHT - 0.46);
        this.inputBoxDisplay = spawnCleanBox(
                inputBoxLoc,
                1.00f,
                Color.fromARGB(225, 8, 12, 18),
                ""
        );

        refreshVisualState();
    }

    /**
     * Spawnea al personaje del jugador con su propia skin y su equipamiento real,
     * listo para el motor de animación de ambiente esperando.
     */
    private void spawnRealCharacterNpc() {
        if (npcBaseLocation == null || npcBaseLocation.getWorld() == null) return;

        if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            try {
                String npcName = "login_char_" + player.getUniqueId().toString().substring(0, 6);
                NpcData data = new NpcData(npcName, player.getUniqueId(), npcBaseLocation.clone());
                data.setType(EntityType.PLAYER);
                data.setDisplayName("<empty>");
                data.setShowInTab(false);
                data.setCollidable(false);
                data.setTurnToPlayer(false);
                data.setScale(1.08f); // Tamaño natural de cinemática
                data.setMirrorSkin(true);

                // Copiar textura firmada de la sesión del jugador
                String texVal = null;
                String texSig = null;
                PlayerProfile profile = player.getPlayerProfile();
                for (ProfileProperty prop : profile.getProperties()) {
                    if ("textures".equalsIgnoreCase(prop.getName())) {
                        texVal = prop.getValue();
                        texSig = prop.getSignature();
                        break;
                    }
                }
                if (texVal != null && texSig != null) {
                    SkinData skinData = new SkinData(player.getName(), SkinData.SkinVariant.AUTO, texVal, texSig);
                    data.setSkinData(skinData);
                } else {
                    data.setSkin(player.getName());
                }

                // Copiar armadura y mano principal real del jugador para que se vea exactamente como su personaje
                copyPlayerEquipmentToNpc(data);

                playerNpc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
                playerNpc.setSaveToFile(false);
                playerNpc.create();
                playerNpc.spawn(player);
                return;
            } catch (Throwable t) {
                plugin.getLogger().warning("Fallback de NPC en LoginScreen: " + t.getMessage());
            }
        }

        // Fallback con ArmorStand si FancyNpcs no está activo
        World w = npcBaseLocation.getWorld();
        fallbackStand = w.spawn(npcBaseLocation, ArmorStand.class, as -> {
            as.setVisibleByDefault(false);
            as.setPersistent(false);
            as.setGravity(false);
            as.setBasePlate(false);
            as.setArms(true);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            if (sm != null) {
                sm.setOwningPlayer(player);
                head.setItemMeta(sm);
            }
            as.getEquipment().setHelmet(head);
        });
        player.showEntity(plugin, fallbackStand);
        dynamicEntities.add(fallbackStand);
    }

    private void copyPlayerEquipmentToNpc(NpcData data) {
        try {
            ItemStack helmet = player.getInventory().getHelmet();
            if (helmet != null && helmet.getType() != Material.AIR) {
                data.addEquipment(NpcEquipmentSlot.HEAD, helmet.clone());
            }
            ItemStack chest = player.getInventory().getChestplate();
            if (chest != null && chest.getType() != Material.AIR) {
                data.addEquipment(NpcEquipmentSlot.CHEST, chest.clone());
            }
            ItemStack legs = player.getInventory().getLeggings();
            if (legs != null && legs.getType() != Material.AIR) {
                data.addEquipment(NpcEquipmentSlot.LEGS, legs.clone());
            }
            ItemStack boots = player.getInventory().getBoots();
            if (boots != null && boots.getType() != Material.AIR) {
                data.addEquipment(NpcEquipmentSlot.FEET, boots.clone());
            }
            ItemStack mainHand = backup.getMainHandItem();
            if (mainHand != null && mainHand.getType() != Material.AIR) {
                data.addEquipment(NpcEquipmentSlot.MAINHAND, mainHand.clone());
            }
            ItemStack offHand = backup.getOffHandItem();
            if (offHand != null && offHand.getType() != Material.AIR) {
                data.addEquipment(NpcEquipmentSlot.OFFHAND, offHand.clone());
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Actualiza únicamente el recuadro claro de iniciar sesión y el bloque de texto debajo.
     */
    public void refreshVisualState() {
        if (phase == AuthPhase.ENDED) return;

        String cursor = ((tickCounter / 10) % 2 == 0) ? "&b▌" : " ";

        if (phase == AuthPhase.WAITING_INPUT) {
            if (mode == ScreenMode.LOGIN) {
                loginBoxDisplay.text(colorize(
                        "   &#22D3EE&l⚡ INICIAR SESIÓN ⚡   \n" +
                        "&7 \n" +
                        "  &fEscribe tu contraseña en el  \n" +
                        "   &fchat para entrar al lobby   "
                ));
                inputBoxDisplay.text(colorize(
                        "  &7🔑 &f[ &7Escribe tu sesión..." + cursor + " &f]  "
                ));
            } else {
                loginBoxDisplay.text(colorize(
                        "     &#FACC15&l✦ REGISTRARSE ✦     \n" +
                        "&7 \n" +
                        "   &fCrea tu contraseña en el    \n" +
                        "    &fchat para registrarte      "
                ));
                inputBoxDisplay.text(colorize(
                        "  &7🔑 &f[ &7Nueva contraseña..." + cursor + " &f]  "
                ));
            }
        } else if (phase == AuthPhase.REGISTER_CONFIRM) {
            loginBoxDisplay.text(colorize(
                    "   &#FACC15&l✦ CONFIRMAR CLAVE ✦   \n" +
                    "&7 \n" +
                    "  &fVuelve a escribir tu clave   \n" +
                    "    &fen el chat para confirmar  "
            ));
            inputBoxDisplay.text(colorize(
                    "  &a✔ &f[ &a•••••••••• &f]  \n" +
                    "  &e🔒 &f[ &7Repite tu clave..." + cursor + " &f]  "
            ));
        } else if (phase == AuthPhase.LOADING) {
            int pct = Math.min(100, (int) Math.round(((double) loadingTicks / TOTAL_LOADING_TICKS) * 100.0));
            String bar = buildProgressBar(pct, 14);

            loginBoxDisplay.text(colorize(
                    "   &#22D3EE&l⚡ CARGANDO SESIÓN...   \n" +
                    "&7 \n" +
                    "   &7Verificando credenciales    \n" +
                    "    &7y conectando al Lobby      "
            ));
            inputBoxDisplay.text(colorize(
                    "  " + bar + " &f" + pct + "%  "
            ));
        } else if (phase == AuthPhase.PORTAL_TRANSITION) {
            loginBoxDisplay.text(colorize(
                    "    &#22C55E&l✔ ¡SESIÓN INICIADA!    \n" +
                    "&7 \n" +
                    "     &fEnviando al Lobby...      "
            ));
            inputBoxDisplay.text(colorize(
                    "   &a✔ &f[ &aACCESO CONCEDIDO &f]   "
            ));
        }
    }

    /**
     * Ciclo por tick (20 TPS): anima a tu personaje esperando y gestiona la barra de carga y el portal.
     */
    public void tick() {
        if (phase == AuthPhase.ENDED || !player.isOnline()) {
            return;
        }
        tickCounter++;

        // 1. Mantener al jugador fijo en el anclaje de cámara sin interrumpir el chat
        Location pLoc = player.getLocation();
        if (pLoc.getWorld() == null || !pLoc.getWorld().equals(cameraAnchor.getWorld())
                || pLoc.distanceSquared(cameraAnchor) > 0.04) {
            Location fixed = cameraAnchor.clone();
            fixed.setYaw(clampYawAround(pLoc.getYaw(), baseCameraYaw, 35.0f));
            fixed.setPitch(clampPitch(pLoc.getPitch(), 28.0f));
            player.teleport(fixed);
        }

        // 2. Movimiento de ambiente esperando del personaje (idéntico a FancyAnimations)
        tickCharacterAmbientWaiting();

        // 3. Parpadeo del cursor en el bloque de texto
        if (phase == AuthPhase.WAITING_INPUT || phase == AuthPhase.REGISTER_CONFIRM) {
            if (tickCounter % 10 == 0) {
                refreshVisualState();
            }
        }

        // 4. Progreso de la fase de carga
        if (phase == AuthPhase.LOADING) {
            loadingTicks++;
            if (loadingTicks % 2 == 0) {
                refreshVisualState();
            }
            if (loadingTicks % 4 == 0) {
                float pitch = 0.9f + ((float) loadingTicks / TOTAL_LOADING_TICKS) * 1.1f;
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.MASTER, 0.45f, pitch);
            }
            if (loadingTicks >= TOTAL_LOADING_TICKS) {
                triggerPortalTransition();
            }
        }

        // 5. Fase de sonido de portal y envío al Lobby
        if (phase == AuthPhase.PORTAL_TRANSITION) {
            portalTicks++;
            if (npcBaseLocation != null) {
                Location portalFocus = npcBaseLocation.clone().add(0, 1.0, 0);
                player.spawnParticle(Particle.PORTAL, portalFocus, 20, 0.45, 0.75, 0.45, 0.35);
                player.spawnParticle(Particle.REVERSE_PORTAL, portalFocus, 10, 0.4, 0.6, 0.4, 0.06);
            }

            if (portalTicks == TOTAL_PORTAL_TICKS - 6) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 18, 0, false, false, false));
            }

            if (portalTicks >= TOTAL_PORTAL_TICKS) {
                completeAndSendToLobby();
            }
        }
    }

    /**
     * Motor cinemático de espera ambiental (Respiración + Balanceo + Ladeo + Cabeceo + Mirada viva + Gestos).
     */
    private void tickCharacterAmbientWaiting() {
        if (npcBaseLocation == null) return;

        // 1. Respiración (Breathing): oscilación vertical senoidal suave
        double dy = Math.sin(tickCounter * 0.08) * 0.038;

        // 2. Balanceo de torso / hombros (Swaying)
        float dYaw = (float) (Math.sin(tickCounter * 0.04) * 4.2);

        // 3. Ladeo de cabeza (Head Tilt)
        float dPitch = (float) (Math.cos(tickCounter * 0.05 + tiltPhase) * 4.8);

        // 4. Cabeceo / Asentimiento periódico (Nodding)
        if (isNodding) {
            if (nodProgress <= 20) {
                double factor = Math.sin((nodProgress / 20.0) * Math.PI);
                dPitch += (float) (factor * 11.5);
                nodProgress++;
            } else {
                isNodding = false;
                nextNodTick = tickCounter + 75 + RANDOM.nextInt(110);
            }
        } else if (tickCounter >= nextNodTick) {
            isNodding = true;
            nodProgress = 0;
        }

        // 5. Micro-rotación de espera (mira a la cámara y de vez en cuando desvía levemente la vista)
        if (tickCounter >= nextMicroRotTick) {
            if (RANDOM.nextBoolean()) {
                // Volver a mirar directamente hacia la cámara
                targetYawOffset = 0.0f;
            } else {
                // Mirar levemente hacia un lado mientras espera (-16° a +16°)
                targetYawOffset = (RANDOM.nextFloat() * 2.0f - 1.0f) * 16.0f;
            }
            nextMicroRotTick = tickCounter + 55 + RANDOM.nextInt(85);
        }
        currentYawOffset += (targetYawOffset - currentYawOffset) * 0.06f;

        float desiredYaw = npcBaseLocation.getYaw() + currentYawOffset;
        float diffYaw = normalizeYaw(desiredYaw - currentLookYaw);
        currentLookYaw = normalizeYaw(currentLookYaw + diffYaw * 0.10f);

        float desiredPitch = npcBaseLocation.getPitch();
        currentLookPitch += (desiredPitch - currentLookPitch) * 0.10f;

        Location animLoc = npcBaseLocation.clone().add(0, dy, 0);
        animLoc.setYaw( normalizeYaw(currentLookYaw + dYaw) );
        animLoc.setPitch( clampPitch(currentLookPitch + dPitch, 45.0f) );

        // 6. Gesto periódico de brazo esperando (Arm Swing)
        boolean swingArm = false;
        if (tickCounter >= nextGestureTick) {
            swingArm = true;
            nextGestureTick = tickCounter + 95 + RANDOM.nextInt(130);
        }

        // 7. Aplicar movimiento y rotación de cabeza al NPC y sincronizar su Nick arriba
        if (playerNpc != null) {
            try {
                playerNpc.getData().setLocation(animLoc);
                playerNpc.move(player, swingArm);
            } catch (Throwable ignored) {
            }
        } else if (fallbackStand != null && fallbackStand.isValid()) {
            fallbackStand.teleport(animLoc);
        }

        if (nickDisplay != null && nickDisplay.isValid()) {
            nickDisplay.teleport(animLoc.clone().add(0, 2.18, 0));
        }
    }

    /**
     * Clic izquierdo/derecho para simular inicio de sesión rápido si el jugador hace clic.
     */
    public void handleScreenClick() {
        if (phase == AuthPhase.WAITING_INPUT || phase == AuthPhase.REGISTER_CONFIRM) {
            triggerLoadingSequence();
        }
    }

    /**
     * Entrada de contraseña por chat o comando (/login, /register).
     */
    public void handlePasswordInput(String rawInput) {
        if (phase == AuthPhase.LOADING || phase == AuthPhase.PORTAL_TRANSITION || phase == AuthPhase.ENDED) {
            return;
        }

        String trimmed = rawInput != null ? rawInput.trim() : "";
        if (trimmed.isEmpty()) return;

        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, SoundCategory.MASTER, 0.85f, 1.6f);

        String[] parts = trimmed.split("\\s+");
        if (mode == ScreenMode.REGISTER && phase == AuthPhase.WAITING_INPUT && parts.length == 1) {
            phase = AuthPhase.REGISTER_CONFIRM;
            refreshVisualState();
            return;
        }

        triggerLoadingSequence();
    }

    public void setMode(ScreenMode newMode) {
        if (newMode == null || this.mode == newMode) return;
        this.mode = newMode;
        this.phase = AuthPhase.WAITING_INPUT;
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.7f, 1.35f);
        refreshVisualState();
    }

    public void togglePlayerSide() {
        this.playerOnRight = !this.playerOnRight;
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.75f, 1.25f);
        buildDynamicLayout();
    }

    /**
     * Fase de carga ("de ahí sale como que está cargando si te has logueado correctamente").
     */
    public void triggerLoadingSequence() {
        if (phase == AuthPhase.LOADING || phase == AuthPhase.PORTAL_TRANSITION || phase == AuthPhase.ENDED) {
            return;
        }
        this.phase = AuthPhase.LOADING;
        this.loadingTicks = 0;

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, 0.85f, 1.3f);

        // El personaje asiente y saluda al confirmar la contraseña
        this.isNodding = true;
        this.nodProgress = 0;
        this.targetYawOffset = 0.0f;
        if (playerNpc != null) {
            try {
                playerNpc.move(player, true);
            } catch (Throwable ignored) {
            }
        }

        refreshVisualState();
    }

    /**
     * Sonido de portal y transición al Lobby.
     */
    private void triggerPortalTransition() {
        this.phase = AuthPhase.PORTAL_TRANSITION;
        this.portalTicks = 0;

        player.playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, SoundCategory.MASTER, 0.95f, 1.05f);
        player.playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, SoundCategory.MASTER, 0.75f, 1.0f);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.MASTER, 0.8f, 1.25f);

        if (playerNpc != null) {
            try {
                playerNpc.getData().setGlowing(true);
                playerNpc.getData().setGlowingColor(NamedTextColor.GREEN);
                playerNpc.update(player);
                playerNpc.move(player, true);
            } catch (Throwable ignored) {
            }
        }

        refreshVisualState();
    }

    private void completeAndSendToLobby() {
        Location lobbyLoc = backup.getOriginalLocation();
        plugin.getSessionManager().stopSession(player, false, lobbyLoc);

        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.MASTER, 0.9f, 1.1f);
        Title welcomeTitle = Title.title(
                colorize("&#FEEB00&l⚡ THUNDERMC ⚡"),
                colorize("&a✔ ¡Sesión iniciada correctamente!"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2400), Duration.ofMillis(600))
        );
        player.showTitle(welcomeTitle);
    }

    public void cleanup(Location customDestination) {
        this.phase = AuthPhase.ENDED;
        clearDynamicLayout();
        backup.restore(plugin, player, customDestination);
    }

    private void clearDynamicLayout() {
        if (playerNpc != null) {
            try {
                playerNpc.remove(player);
                playerNpc.removeForAll();
            } catch (Throwable ignored) {
            }
            playerNpc = null;
        }
        if (fallbackStand != null && fallbackStand.isValid()) {
            fallbackStand.remove();
            fallbackStand = null;
        }
        for (Entity e : dynamicEntities) {
            if (e != null && e.isValid()) {
                e.remove();
            }
        }
        dynamicEntities.clear();
    }

    private TextDisplay spawnCleanBox(Location loc, float scale, Color bgColor, String text) {
        World w = loc.getWorld();
        if (w == null) return null;

        TextDisplay td = w.spawn(loc, TextDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setShadowed(true);
            d.setSeeThrough(false);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setLineWidth(260);
            d.setBackgroundColor(bgColor);
            d.text(colorize(text));
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(2);
            d.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(scale, scale, scale),
                    new Quaternionf()
            ));
        });

        player.showEntity(plugin, td);
        dynamicEntities.add(td);
        return td;
    }

    private Location computeSceneLocation(double forwardDist, double rightOffset, double yOffset) {
        Location loc = cameraAnchor.clone();
        loc.add(forwardVec.clone().multiply(forwardDist));
        loc.add(rightVec.clone().multiply(rightOffset));
        loc.add(0.0, yOffset, 0.0);
        loc.setYaw(normalizeYaw(baseCameraYaw + 180.0f));
        loc.setPitch(0.0f);
        return loc;
    }

    private String buildProgressBar(int pct, int totalBars) {
        int filled = (int) Math.round((pct / 100.0) * totalBars);
        StringBuilder sb = new StringBuilder("&8[");
        for (int i = 0; i < totalBars; i++) {
            if (i < filled) {
                sb.append("&#22D3EE█");
            } else {
                sb.append("&8░");
            }
        }
        sb.append("&8]");
        return sb.toString();
    }

    private static float normalizeYaw(float yaw) {
        float y = yaw % 360.0f;
        if (y >= 180.0f) y -= 360.0f;
        if (y < -180.0f) y += 360.0f;
        return y;
    }

    private static float clampYawAround(float currentYaw, float centerYaw, float maxDelta) {
        float diff = normalizeYaw(currentYaw - centerYaw);
        if (diff > maxDelta) diff = maxDelta;
        if (diff < -maxDelta) diff = -maxDelta;
        return normalizeYaw(centerYaw + diff);
    }

    private static float clampPitch(float pitch, float maxAbs) {
        if (pitch > maxAbs) return maxAbs;
        if (pitch < -maxAbs) return -maxAbs;
        return pitch;
    }

    public static Component colorize(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        return LEGACY.deserialize(text);
    }

    public Player getPlayer() {
        return player;
    }

    public AuthPhase getPhase() {
        return phase;
    }

    public ScreenMode getMode() {
        return mode;
    }
}
