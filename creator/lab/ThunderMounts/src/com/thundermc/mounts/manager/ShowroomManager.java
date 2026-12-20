package com.thundermc.mounts.manager;

import com.thundermc.mounts.ThunderMounts;
import com.thundermc.mounts.model.MountData;
import com.thundermc.mounts.model.MountSkin;
import com.thundermc.mounts.model.MountTier;
import com.thundermc.mounts.util.MountAnimationPlayer;
import com.thundermc.mounts.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.SkeletonHorse;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.ZombieHorse;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Showroom 3D Inmersivo con UI grafica de Resource Pack (ItemDisplay + TextDisplay) en GameMode.SPECTATOR.
 * - Izquierda: Caballo mirando SIEMPRE AL FRENTE (estatico, sin rotar) con tu armadura actual y estela.
 * - Derecha: Panel RPG dorado 128x128 + botones graficos pixel-art con hover + cursor de raton real.
 */
public class ShowroomManager {

    private static final MountSkin[] CATALOG = MountSkin.values();
    private static final Display.Brightness FULL_BRIGHT = new Display.Brightness(15, 15);
    private static final Color BG_TRANSP = Color.fromARGB(0, 0, 0, 0);
    private static final AxisAngle4f ZERO_ROT = new AxisAngle4f(0f, 0f, 0f, 1f);
    private static final Vector3f ZERO_TRANS = new Vector3f(0f, 0f, 0f);

    private static class GraphicButton {
        final String id;
        final double u, v;
        final double halfW, halfH;
        final float scaleX, scaleY;
        String normalIaId;
        String hoverIaId;
        ItemDisplay bgDisplay;
        TextDisplay labelDisplay;
        Component normalLabel;
        Component hoverLabel;
        boolean hovered = false;

        GraphicButton(String id, double u, double v, double halfW, double halfH, float scaleX, float scaleY,
                      String normalIaId, String hoverIaId) {
            this.id = id;
            this.u = u;
            this.v = v;
            this.halfW = halfW;
            this.halfH = halfH;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.normalIaId = normalIaId;
            this.hoverIaId = hoverIaId;
        }

        boolean hitTest(double hu, double hv) {
            return Math.abs(hu - u) <= halfW && Math.abs(hv - v) <= halfH;
        }
    }

    private static class ShowroomSession {
        final UUID playerId;
        final Location returnLocation;
        final GameMode originalGameMode;
        final boolean originalAllowFlight;
        final boolean originalFlying;
        final float originalFlySpeed;

        final Location cameraLocation;
        final Vector forward;
        final Vector right;

        final Location horseBase;
        final float horseFrontYaw;

        final Location panelCenter;
        final Vector panelNormal;
        final Vector panelRight;
        final float panelYaw;

        AbstractHorse previewHorse;
        ItemDisplay panelBgDisplay;
        TextDisplay headerDisplay;
        TextDisplay specDisplay;
        ItemDisplay cursorDisplay;
        ArmorStand clickCatcher;
        final List<GraphicButton> buttons = new ArrayList<>();

        int skinIndex;
        String hoveredButtonId = null;
        long lastClickMs = 0L;

        ShowroomSession(Player p, Location viewerLoc, Location manualPedestal, int startIdx) {
            this.playerId = p.getUniqueId();
            this.returnLocation = p.getLocation().clone();
            this.originalGameMode = p.getGameMode();
            this.originalAllowFlight = p.getAllowFlight();
            this.originalFlying = p.isFlying();
            this.originalFlySpeed = p.getFlySpeed();
            this.skinIndex = Math.max(0, Math.min(CATALOG.length - 1, startIdx));

            // Direccion EXACTA de la camara definida con /montura admin setpreview
            double yawRad = Math.toRadians(viewerLoc.getYaw());
            this.forward = new Vector(-Math.sin(yawRad), 0, Math.cos(yawRad)).normalize();
            this.right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

            this.cameraLocation = viewerLoc.clone();
            Location eyeOrigin = cameraLocation.clone().add(0, 1.62, 0);

            // Caballo a la IZQUIERDA (2.75m frente, -0.88m izq) o en el pedestal exacto fijado con setpedestal
            if (manualPedestal != null && manualPedestal.getWorld() != null
                    && manualPedestal.getWorld().equals(viewerLoc.getWorld())) {
                this.horseBase = manualPedestal.clone();
                this.horseFrontYaw = manualPedestal.getYaw();
            } else {
                this.horseBase = viewerLoc.clone()
                        .add(forward.clone().multiply(2.75))
                        .add(right.clone().multiply(-0.88));
                // Mirando SIEMPRE AL FRENTE hacia la camara (ligero perfil 3/4 de +14 grados hacia el centro)
                Vector toCam = cameraLocation.toVector().subtract(horseBase.toVector());
                float faceCamYaw = (float) Math.toDegrees(Math.atan2(-toCam.getX(), toCam.getZ()));
                this.horseFrontYaw = faceCamYaw;
            }

            // Panel UI grafico BIEN CERCA a la DERECHA (1.98m frente, +0.76m derecha)
            this.panelCenter = eyeOrigin.clone()
                    .add(forward.clone().multiply(1.98))
                    .add(right.clone().multiply(0.76))
                    .add(0, -0.06, 0);

            Vector toEye = eyeOrigin.toVector().subtract(panelCenter.toVector());
            toEye.setY(0);
            if (toEye.lengthSquared() < 0.001) toEye = forward.clone().multiply(-1);
            this.panelNormal = toEye.normalize();
            this.panelRight = new Vector(panelNormal.getZ(), 0, -panelNormal.getX()).normalize();
            this.panelYaw = (float) Math.toDegrees(Math.atan2(-panelNormal.getX(), panelNormal.getZ()));
        }

        MountSkin currentSkin() {
            return CATALOG[Math.max(0, Math.min(skinIndex, CATALOG.length - 1))];
        }

        void cleanupAllEntities() {
            if (previewHorse != null && !previewHorse.isDead()) previewHorse.remove();
            if (panelBgDisplay != null && !panelBgDisplay.isDead()) panelBgDisplay.remove();
            if (headerDisplay != null && !headerDisplay.isDead()) headerDisplay.remove();
            if (specDisplay != null && !specDisplay.isDead()) specDisplay.remove();
            if (cursorDisplay != null && !cursorDisplay.isDead()) cursorDisplay.remove();
            if (clickCatcher != null && !clickCatcher.isDead()) clickCatcher.remove();
            for (GraphicButton b : buttons) {
                if (b.bgDisplay != null && !b.bgDisplay.isDead()) b.bgDisplay.remove();
                if (b.labelDisplay != null && !b.labelDisplay.isDead()) b.labelDisplay.remove();
                b.bgDisplay = null;
                b.labelDisplay = null;
            }
            buttons.clear();
            previewHorse = null;
            panelBgDisplay = null;
            headerDisplay = null;
            specDisplay = null;
            cursorDisplay = null;
            clickCatcher = null;
        }
    }

    private final ThunderMounts plugin;
    private final Map<UUID, ShowroomSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, ItemStack> uiItemCache = new ConcurrentHashMap<>();
    private final File restoreFile;
    private YamlConfiguration restoreConfig;
    private BukkitTask loopTask;
    private int tickCount = 0;

    public ShowroomManager(ThunderMounts plugin) {
        this.plugin = plugin;
        this.restoreFile = new File(plugin.getDataFolder(), "showroom_restore.yml");
        loadRestoreFile();
        startLoop();
    }

    private void loadRestoreFile() {
        if (!restoreFile.exists()) {
            try {
                restoreFile.getParentFile().mkdirs();
                restoreFile.createNewFile();
            } catch (IOException ignored) {}
        }
        restoreConfig = YamlConfiguration.loadConfiguration(restoreFile);
    }

    private synchronized void saveRestoreFile() {
        try {
            restoreConfig.save(restoreFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Error guardando showroom_restore.yml: " + e.getMessage());
        }
    }

    public boolean isInShowroom(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    public void clearUiCache() {
        uiItemCache.clear();
    }

    public Location getViewerLocation() {
        String wName = plugin.getConfig().getString("showroom.world", "SpawnBrutal");
        World w = Bukkit.getWorld(wName);
        if (w == null && !Bukkit.getWorlds().isEmpty()) w = Bukkit.getWorlds().get(0);
        if (w == null) return null;
        return new Location(w,
                plugin.getConfig().getDouble("showroom.viewer.x", -21.5),
                plugin.getConfig().getDouble("showroom.viewer.y", 85.0),
                plugin.getConfig().getDouble("showroom.viewer.z", 0.5),
                (float) plugin.getConfig().getDouble("showroom.viewer.yaw", -90.0),
                (float) plugin.getConfig().getDouble("showroom.viewer.pitch", 4.0));
    }

    public Location getManualPedestalLocation() {
        if (!plugin.getConfig().getBoolean("showroom.use-manual-pedestal", false)) {
            return null;
        }
        String wName = plugin.getConfig().getString("showroom.world", "SpawnBrutal");
        World w = Bukkit.getWorld(wName);
        if (w == null) return null;
        return new Location(w,
                plugin.getConfig().getDouble("showroom.pedestal.x", -15.5),
                plugin.getConfig().getDouble("showroom.pedestal.y", 85.0),
                plugin.getConfig().getDouble("showroom.pedestal.z", 0.5),
                (float) plugin.getConfig().getDouble("showroom.pedestal.yaw", 90.0),
                0f);
    }

    /** Fija la posicion exacta de camara mirando al fondo que quieras matchear */
    public void setPreviewLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        plugin.getConfig().set("showroom.world", loc.getWorld().getName());
        plugin.getConfig().set("showroom.viewer.x", round2(loc.getX()));
        plugin.getConfig().set("showroom.viewer.y", round2(loc.getY()));
        plugin.getConfig().set("showroom.viewer.z", round2(loc.getZ()));
        plugin.getConfig().set("showroom.viewer.yaw", round2(loc.getYaw()));
        plugin.getConfig().set("showroom.viewer.pitch", round2(loc.getPitch()));
        plugin.saveConfig();
    }

    /** Opcional: fija el bloque y angulo exacto donde se coloca el caballo en tu escenario */
    public void setPedestalLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        plugin.getConfig().set("showroom.world", loc.getWorld().getName());
        plugin.getConfig().set("showroom.use-manual-pedestal", true);
        plugin.getConfig().set("showroom.pedestal.x", round2(loc.getX()));
        plugin.getConfig().set("showroom.pedestal.y", round2(loc.getY()));
        plugin.getConfig().set("showroom.pedestal.z", round2(loc.getZ()));
        plugin.getConfig().set("showroom.pedestal.yaw", round2(loc.getYaw()));
        plugin.saveConfig();
    }

    public void clearManualPedestal() {
        plugin.getConfig().set("showroom.use-manual-pedestal", false);
        plugin.saveConfig();
    }

    public void enterShowroom(Player player, MountSkin startSkin) {
        if (isInShowroom(player.getUniqueId())) {
            ShowroomSession existing = sessions.get(player.getUniqueId());
            if (existing != null && startSkin != null) {
                existing.skinIndex = indexOf(startSkin);
                spawnOrRefreshHorse(player, existing, true);
                refreshPanelVisuals(player, existing);
            }
            return;
        }

        Location viewerLoc = getViewerLocation();
        if (viewerLoc == null || viewerLoc.getWorld() == null) {
            player.sendMessage(TextUtil.color("&c✖ Mundo del Showroom no encontrado."));
            return;
        }

        plugin.getMountManager().despawnMount(player, false);
        MountData data = plugin.getMountManager().getMountData(player);
        int startIdx = indexOf(startSkin != null ? startSkin : data.getSelectedSkin());

        ShowroomSession session = new ShowroomSession(player, viewerLoc, getManualPedestalLocation(), startIdx);
        saveCrashBackup(player, session);
        sessions.put(player.getUniqueId(), session);

        player.closeInventory();
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 10, 0, false, false, false));
        player.setGameMode(GameMode.SPECTATOR);
        player.setFlySpeed(0.0f);
        player.teleport(session.cameraLocation);

        buildGraphicUiPanel(player, session);
        spawnOrRefreshHorse(player, session, true);
        refreshPanelVisuals(player, session);

        player.playSound(session.cameraLocation, Sound.BLOCK_BEACON_ACTIVATE, 0.65f, 1.35f);
        player.sendActionBar(TextUtil.component("&#FEEB00Apunta y haz Click Izq &8| &fShift: &7Salir &8| &fF: &7Recentrar"));
    }

    public void recalibrateView(Player player) {
        ShowroomSession s = sessions.get(player.getUniqueId());
        if (s == null) return;
        player.teleport(s.cameraLocation);
        player.playSound(s.cameraLocation, Sound.UI_BUTTON_CLICK, 0.7f, 1.35f);
    }

    public void exitShowroom(Player player, boolean teleportBack) {
        ShowroomSession session = sessions.remove(player.getUniqueId());
        if (session == null) return;

        session.cleanupAllEntities();
        player.setSpectatorTarget(null);
        player.setGameMode(session.originalGameMode);
        player.setAllowFlight(session.originalAllowFlight);
        if (session.originalAllowFlight) player.setFlying(session.originalFlying);
        player.setFlySpeed(session.originalFlySpeed);
        clearCrashBackup(player.getUniqueId());

        if (teleportBack && session.returnLocation != null && session.returnLocation.getWorld() != null) {
            player.teleport(session.returnLocation);
            player.playSound(session.returnLocation, Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.8f, 1.1f);
        }
        player.sendActionBar(TextUtil.component("&7Has salido del Showroom."));
    }

    public void handleScreenClick(Player player) {
        ShowroomSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        long now = System.currentTimeMillis();
        if (now - session.lastClickMs < 260L) return;
        session.lastClickMs = now;

        updateHoverAndCursor(player, session);
        if (session.hoveredButtonId == null) return;

        MountSkin skin = session.currentSkin();
        switch (session.hoveredButtonId) {
            case "PREV" -> {
                session.skinIndex = (session.skinIndex - 1 + CATALOG.length) % CATALOG.length;
                player.playSound(session.cameraLocation, Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                spawnOrRefreshHorse(player, session, true);
                refreshPanelVisuals(player, session);
            }
            case "NEXT" -> {
                session.skinIndex = (session.skinIndex + 1) % CATALOG.length;
                player.playSound(session.cameraLocation, Sound.UI_BUTTON_CLICK, 0.8f, 1.25f);
                spawnOrRefreshHorse(player, session, true);
                refreshPanelVisuals(player, session);
            }
            case "PREVIEW_VFX" -> {
                MountAnimationPlayer.playEnter(plugin, session.horseBase, skin, player);
                for (int k = 1; k <= 3; k++) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (isInShowroom(player.getUniqueId())) {
                            MountAnimationPlayer.playTraceStep(session.horseBase, skin, player);
                        }
                    }, k * 5L);
                }
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (isInShowroom(player.getUniqueId())) {
                        MountAnimationPlayer.playExit(session.horseBase, skin, player);
                    }
                }, 24L);
            }
            case "ACTION_MAIN" -> {
                MountData data = plugin.getMountManager().getMountData(player);
                if (data.hasUnlockedSkin(skin)) {
                    if (data.getSelectedSkin() == skin) {
                        player.playSound(session.cameraLocation, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.0f);
                    } else {
                        data.setSelectedSkin(skin);
                        plugin.getMountManager().saveDataAsync();
                        player.playSound(session.cameraLocation, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.35f);
                        player.sendActionBar(TextUtil.component("&a✔ Skin &" + skin.getRarity().getHex() + "&l" + skin.getDisplayName() + " &aequipada."));
                        refreshPanelVisuals(player, session);
                    }
                } else {
                    if (plugin.getMountManager().purchaseSkin(player, skin)) {
                        MountAnimationPlayer.playEnter(plugin, session.horseBase, skin, player);
                        refreshPanelVisuals(player, session);
                    }
                }
            }
            case "EXIT" -> exitShowroom(player, true);
        }
    }

    // ==================== PANEL GRAFICO 3D (ITEMDISPLAY + TEXTDISPLAY) ====================

    private void buildGraphicUiPanel(Player player, ShowroomSession s) {
        // 1. Fondo RPG pixel-art 128x128 (1.60 x 1.60 bloques -> u,v in [-0.80, +0.80])
        s.panelBgDisplay = spawnFlatUiItem(player, panelPoint(s, 0.0, 0.0, 0.0), s.panelYaw,
                resolveUiItem("thunder_mounts:ui_panel_bg"), 1.60f, 1.60f);

        // 2. Cabecera de texto sobre la banda superior dorada/zafiro (v = +0.58)
        s.headerDisplay = spawnTransparentText(player, panelPoint(s, 0.0, 0.56, 0.015),
                s.panelYaw, Component.empty(), 0.44f, 220);

        // 3. Ficha tecnica sobre el recuadro interior (v = +0.11)
        s.specDisplay = spawnTransparentText(player, panelPoint(s, 0.0, 0.08, 0.015),
                s.panelYaw, Component.empty(), 0.36f, 230);

        // 4. Fila 1 de botones graficos (v = -0.34)
        addGraphicButton(player, s, "PREV",        -0.49, -0.34, 0.19, 0.10, 0.40f, 0.42f,
                "thunder_mounts:ui_btn_prev", "thunder_mounts:ui_btn_prev_hover", false);
        addGraphicButton(player, s, "PREVIEW_VFX",  0.00, -0.34, 0.27, 0.10, 0.56f, 0.42f,
                "thunder_mounts:ui_btn_vfx", "thunder_mounts:ui_btn_vfx_hover", true);
        addGraphicButton(player, s, "NEXT",         0.49, -0.34, 0.19, 0.10, 0.40f, 0.42f,
                "thunder_mounts:ui_btn_next", "thunder_mounts:ui_btn_next_hover", false);

        // 5. Fila 2 de botones graficos (v = -0.60)
        addGraphicButton(player, s, "ACTION_MAIN", -0.22, -0.60, 0.43, 0.11, 0.90f, 0.44f,
                "thunder_mounts:ui_btn_buy", "thunder_mounts:ui_btn_buy_hover", true);
        addGraphicButton(player, s, "EXIT",         0.47, -0.60, 0.22, 0.11, 0.46f, 0.44f,
                "thunder_mounts:ui_btn_exit", "thunder_mounts:ui_btn_exit_hover", true);

        // 6. Cursor real de flecha de raton (16x16 pixel art, z = +0.045)
        s.cursorDisplay = spawnFlatUiItem(player, panelPoint(s, 0.0, 0.0, 0.045), s.panelYaw,
                resolveUiItem("thunder_mounts:ui_cursor"), 0.14f, 0.14f);

        // 7. Entidad invisible clicable en SPECTATOR
        s.clickCatcher = s.panelCenter.getWorld().spawn(panelPoint(s, 0, -25, 0), ArmorStand.class, as -> {
            as.setVisibleByDefault(false);
            as.setInvisible(true);
            as.setSmall(true);
            as.setMarker(false);
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setPersistent(false);
            as.setSilent(true);
        });
        player.showEntity(plugin, s.clickCatcher);
    }

    private void addGraphicButton(Player player, ShowroomSession s, String id,
                                  double u, double v, double halfW, double halfH,
                                  float scaleX, float scaleY, String normalIa, String hoverIa, boolean withLabel) {
        GraphicButton b = new GraphicButton(id, u, v, halfW, halfH, scaleX, scaleY, normalIa, hoverIa);
        b.bgDisplay = spawnFlatUiItem(player, panelPoint(s, u, v, 0.015), s.panelYaw,
                resolveUiItem(normalIa), scaleX, scaleY);
        if (withLabel) {
            b.labelDisplay = spawnTransparentText(player, panelPoint(s, u, v - 0.045, 0.028),
                    s.panelYaw, Component.empty(), 0.36f, 160);
        }
        s.buttons.add(b);
    }

    private void refreshPanelVisuals(Player player, ShowroomSession s) {
        MountSkin skin = s.currentSkin();
        MountData data = plugin.getMountManager().getMountData(player);
        boolean unlocked = data.hasUnlockedSkin(skin);
        boolean equipped = data.getSelectedSkin() == skin;
        int zafiros = plugin.getEconomyBridge().getZafiros(player.getUniqueId());

        if (s.headerDisplay != null && !s.headerDisplay.isDead()) {
            s.headerDisplay.text(TextUtil.component(
                    "&" + skin.getRarity().getHex() + "&l" + skin.getDisplayName()
                            + " &8(" + (s.skinIndex + 1) + "/" + CATALOG.length + ")\n"
                            + "&8[&" + skin.getRarity().getHex() + skin.getRarity().getLabel() + "&8]"
            ));
        }

        if (s.specDisplay != null && !s.specDisplay.isDead()) {
            String priceLine = skin.getZafiroPrice() <= 0
                    ? "&aGRATIS"
                    : (unlocked ? "&aDesbloqueada" : "&b💎 " + skin.getZafiroPrice() + " Zafiros");
            String stateLine = equipped ? "&a&l★ EQUIPADA"
                    : (unlocked ? "&a✔ TUYA" : "&c🔒 BLOQUEADA");

            String body = "&7" + skin.getDescription() + "\n"
                    + "&e✦ Estela: &f" + skin.getTrace().getDisplayName() + "\n\n"
                    + "&a⚡ Entrada: &f" + skin.getEnterAnim().getDisplayName()
                    + "  &8·  &b💨 Salida: &f" + skin.getExitAnim().getDisplayName() + "\n"
                    + "&7Precio: " + priceLine + "  &8|  " + stateLine + "  &8|  &b💎 " + zafiros;
            s.specDisplay.text(TextUtil.component(body));
        }

        for (GraphicButton b : s.buttons) {
            switch (b.id) {
                case "PREVIEW_VFX" -> {
                    b.normalLabel = TextUtil.component("&f&l✨ Probar");
                    b.hoverLabel  = TextUtil.component("&#FEEB00&l✨ Probar");
                }
                case "ACTION_MAIN" -> {
                    if (equipped) {
                        b.normalIaId = "thunder_mounts:ui_btn_equip";
                        b.hoverIaId  = "thunder_mounts:ui_btn_equip_hover";
                        b.normalLabel = TextUtil.component("&f&l★ EQUIPADA");
                        b.hoverLabel  = TextUtil.component("&#FEEB00&l★ EQUIPADA");
                    } else if (unlocked) {
                        b.normalIaId = "thunder_mounts:ui_btn_equip";
                        b.hoverIaId  = "thunder_mounts:ui_btn_equip_hover";
                        b.normalLabel = TextUtil.component("&f&l✔ EQUIPAR");
                        b.hoverLabel  = TextUtil.component("&#FEEB00&l✔ EQUIPAR");
                    } else {
                        b.normalIaId = "thunder_mounts:ui_btn_buy";
                        b.hoverIaId  = "thunder_mounts:ui_btn_buy_hover";
                        b.normalLabel = TextUtil.component("&f&l💎 COMPRAR (" + skin.getZafiroPrice() + ")");
                        b.hoverLabel  = TextUtil.component("&#FEEB00&l💎 COMPRAR (" + skin.getZafiroPrice() + ")");
                    }
                }
                case "EXIT" -> {
                    b.normalLabel = TextUtil.component("&f&l✖ Salir");
                    b.hoverLabel  = TextUtil.component("&#FEEB00&l✖ Salir");
                }
            }
            applyButtonVisual(b);
        }
    }

    private void applyButtonVisual(GraphicButton b) {
        if (b.bgDisplay != null && !b.bgDisplay.isDead()) {
            b.bgDisplay.setItemStack(resolveUiItem(b.hovered ? b.hoverIaId : b.normalIaId));
        }
        if (b.labelDisplay != null && !b.labelDisplay.isDead() && b.normalLabel != null) {
            b.labelDisplay.text(b.hovered ? b.hoverLabel : b.normalLabel);
        }
    }

    private void spawnOrRefreshHorse(Player player, ShowroomSession s, boolean playEnterAnim) {
        if (s.previewHorse != null && !s.previewHorse.isDead()) s.previewHorse.remove();

        MountSkin skin = s.currentSkin();
        MountTier tier = plugin.getMountManager().getMountData(player).getTier();

        Location loc = s.horseBase.clone();
        loc.setYaw(s.horseFrontYaw);
        loc.setPitch(0f);
        World w = loc.getWorld();
        if (w == null) return;

        AbstractHorse entity;
        if (skin.getEntityType() == EntityType.SKELETON_HORSE) {
            entity = w.spawn(loc, SkeletonHorse.class, h -> {
                h.setVisibleByDefault(false);
                h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            });
        } else if (skin.getEntityType() == EntityType.ZOMBIE_HORSE) {
            entity = w.spawn(loc, ZombieHorse.class, h -> {
                h.setVisibleByDefault(false);
                h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            });
        } else {
            entity = w.spawn(loc, Horse.class, h -> {
                h.setVisibleByDefault(false);
                if (skin.getColor() != null) h.setColor(skin.getColor());
                if (skin.getStyle() != null) h.setStyle(skin.getStyle());
                h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
                h.getInventory().setArmor(tier.createArmorStack());
            });
        }
        entity.setTamed(true);
        entity.setAdult();
        entity.setAI(false);
        entity.setGravity(false);
        entity.setSilent(true);
        entity.setInvulnerable(true);
        entity.setPersistent(false);
        entity.setCollidable(false);
        entity.setRotation(s.horseFrontYaw, 0f);
        player.showEntity(plugin, entity);
        s.previewHorse = entity;

        if (playEnterAnim) {
            MountAnimationPlayer.playEnter(plugin, s.horseBase, skin, player);
        }
    }

    private Location panelPoint(ShowroomSession s, double u, double v, double zOff) {
        return s.panelCenter.clone()
                .add(s.panelRight.clone().multiply(u))
                .add(0, v, 0)
                .add(s.panelNormal.clone().multiply(zOff));
    }

    private ItemDisplay spawnFlatUiItem(Player viewer, Location loc, float yaw, ItemStack stack, float sx, float sy) {
        World w = loc.getWorld();
        if (w == null) return null;
        Location placed = loc.clone();
        placed.setYaw(yaw);
        placed.setPitch(0f);
        ItemDisplay display = w.spawn(placed, ItemDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setGravity(false);
            d.setItemStack(stack);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(FULL_BRIGHT);
            d.setShadowRadius(0f);
            d.setShadowStrength(0f);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(ZERO_TRANS, ZERO_ROT, new Vector3f(sx, sy, 1.0f), ZERO_ROT));
        });
        viewer.showEntity(plugin, display);
        return display;
    }

    private TextDisplay spawnTransparentText(Player viewer, Location loc, float yaw, Component text, float scale, int lineWidth) {
        World w = loc.getWorld();
        if (w == null) return null;
        Location placed = loc.clone();
        placed.setYaw(yaw);
        placed.setPitch(0f);
        TextDisplay display = w.spawn(placed, TextDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setGravity(false);
            d.text(text);
            d.setBillboard(Display.Billboard.FIXED);
            d.setAlignment(TextDisplay.TextAlignment.CENTER);
            d.setLineWidth(lineWidth);
            d.setBackgroundColor(BG_TRANSP);
            d.setShadowed(true);
            d.setBrightness(FULL_BRIGHT);
            d.setTransformation(new Transformation(ZERO_TRANS, ZERO_ROT, new Vector3f(scale, scale, scale), ZERO_ROT));
        });
        viewer.showEntity(plugin, display);
        return display;
    }

    private ItemStack resolveUiItem(String iaId) {
        ItemStack cached = uiItemCache.get(iaId);
        if (cached != null) return cached.clone();
        try {
            Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object custom = cs.getMethod("getInstance", String.class).invoke(null, iaId);
            if (custom != null) {
                Object raw = cs.getMethod("getItemStack").invoke(custom);
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    uiItemCache.put(iaId, stack.clone());
                    return stack.clone();
                }
            }
        } catch (Throwable ignored) {}
        return new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
    }

    private void updateHoverAndCursor(Player player, ShowroomSession s) {
        Location eye = player.getEyeLocation();
        Vector rayDir = eye.getDirection().normalize();

        double denom = rayDir.dot(s.panelNormal);
        if (Math.abs(denom) < 1e-4) {
            clearHover(s);
            return;
        }
        Vector diff = s.panelCenter.toVector().subtract(eye.toVector());
        double t = diff.dot(s.panelNormal) / denom;
        if (t <= 0.3 || t > 7.5) {
            clearHover(s);
            return;
        }

        Vector hit = eye.toVector().add(rayDir.clone().multiply(t));
        Vector rel = hit.subtract(s.panelCenter.toVector());
        double u = rel.dot(s.panelRight);
        double v = rel.getY();

        boolean insidePanel = Math.abs(u) <= 0.84 && Math.abs(v) <= 0.84;
        if (s.cursorDisplay != null && !s.cursorDisplay.isDead()) {
            if (insidePanel) {
                // Desplazar centro del sprite 16x16 para que la punta superior izquierda coincida con (u, v)
                s.cursorDisplay.teleport(panelPoint(s, u + 0.055, v - 0.055, 0.045));
                s.cursorDisplay.setItemStack(resolveUiItem("thunder_mounts:ui_cursor"));
            } else {
                s.cursorDisplay.setItemStack(new ItemStack(Material.AIR));
            }
        }

        GraphicButton hitBtn = null;
        for (GraphicButton b : s.buttons) {
            boolean nowHover = insidePanel && b.hitTest(u, v);
            if (nowHover) hitBtn = b;
            if (b.hovered != nowHover) {
                b.hovered = nowHover;
                applyButtonVisual(b);
                if (nowHover) {
                    player.playSound(eye, Sound.UI_BUTTON_CLICK, 0.25f, 1.85f);
                }
            }
        }
        s.hoveredButtonId = hitBtn != null ? hitBtn.id : null;

        if (s.clickCatcher != null && !s.clickCatcher.isDead()) {
            if (hitBtn != null) {
                Location catchLoc = eye.clone().add(rayDir.clone().multiply(1.35)).add(0, -0.5, 0);
                s.clickCatcher.teleport(catchLoc);
            } else {
                s.clickCatcher.teleport(panelPoint(s, 0, -25, 0));
            }
        }
    }

    private void clearHover(ShowroomSession s) {
        s.hoveredButtonId = null;
        for (GraphicButton b : s.buttons) {
            if (b.hovered) {
                b.hovered = false;
                applyButtonVisual(b);
            }
        }
        if (s.cursorDisplay != null && !s.cursorDisplay.isDead()) {
            s.cursorDisplay.setItemStack(new ItemStack(Material.AIR));
        }
        if (s.clickCatcher != null && !s.clickCatcher.isDead()) {
            s.clickCatcher.teleport(panelPoint(s, 0, -25, 0));
        }
    }

    private void startLoop() {
        loopTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (sessions.isEmpty()) return;
            tickCount++;

            for (Map.Entry<UUID, ShowroomSession> entry : sessions.entrySet()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                ShowroomSession s = entry.getValue();
                if (p == null || !p.isOnline()) {
                    s.cleanupAllEntities();
                    sessions.remove(entry.getKey());
                    continue;
                }

                // Camara anclada en pivote fijo permitiendo mover el raton suavemente
                Location cur = p.getLocation();
                if (cur.getWorld().equals(s.cameraLocation.getWorld())
                        && cur.distanceSquared(s.cameraLocation) > 0.01) {
                    Location pinned = s.cameraLocation.clone();
                    pinned.setYaw(cur.getYaw());
                    pinned.setPitch(cur.getPitch());
                    p.teleport(pinned);
                }

                updateHoverAndCursor(p, s);

                // Caballo SIEMPRE mirando al frente (sin rotar), solo particulas suaves de su estela
                if (s.previewHorse != null && !s.previewHorse.isDead()) {
                    if (tickCount % 6 == 0) {
                        MountAnimationPlayer.playTraceStep(s.horseBase, s.currentSkin(), p);
                        double ang = Math.toRadians((tickCount * 12) % 360);
                        p.spawnParticle(Particle.DUST,
                                s.horseBase.getX() + Math.cos(ang) * 1.05,
                                s.horseBase.getY() + 0.05,
                                s.horseBase.getZ() + Math.sin(ang) * 1.05,
                                1, 0, 0, 0, 0,
                                new Particle.DustOptions(Color.fromRGB(238, 204, 112), 0.75f));
                    }
                }
            }
        }, 2L, 2L);
    }

    // ==================== BACKUP ANTI-CRASH DE GAMEMODE & UBICACION ====================

    private void saveCrashBackup(Player p, ShowroomSession s) {
        String base = "pending." + p.getUniqueId();
        restoreConfig.set(base + ".location", s.returnLocation);
        restoreConfig.set(base + ".gamemode", s.originalGameMode.name());
        restoreConfig.set(base + ".allow-flight", s.originalAllowFlight);
        restoreConfig.set(base + ".fly-speed", s.originalFlySpeed);
        saveRestoreFile();
    }

    private void clearCrashBackup(UUID uuid) {
        restoreConfig.set("pending." + uuid, null);
        saveRestoreFile();
    }

    public void restoreIfCrashed(Player p) {
        String base = "pending." + p.getUniqueId();
        if (!restoreConfig.contains(base)) return;

        String gmName = restoreConfig.getString(base + ".gamemode", "SURVIVAL");
        try {
            p.setGameMode(GameMode.valueOf(gmName));
        } catch (IllegalArgumentException ignored) {
            p.setGameMode(GameMode.SURVIVAL);
        }
        p.setAllowFlight(restoreConfig.getBoolean(base + ".allow-flight", false));
        p.setFlySpeed((float) restoreConfig.getDouble(base + ".fly-speed", 0.1));
        Location ret = restoreConfig.getLocation(base + ".location");
        if (ret != null && ret.getWorld() != null) {
            p.teleport(ret);
        }
        clearCrashBackup(p.getUniqueId());
    }

    public void shutdown() {
        if (loopTask != null) loopTask.cancel();
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                exitShowroom(p, true);
            } else {
                ShowroomSession s = sessions.remove(uuid);
                if (s != null) s.cleanupAllEntities();
            }
        }
        sessions.clear();
    }

    private static int indexOf(MountSkin skin) {
        for (int i = 0; i < CATALOG.length; i++) {
            if (CATALOG[i] == skin) return i;
        }
        return 0;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
