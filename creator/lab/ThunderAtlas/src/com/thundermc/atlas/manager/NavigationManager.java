package com.thundermc.atlas.manager;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class NavigationManager {

    private static final int VISIBLE_ARROWS = 5;
    private static final double STEP_SPACING = 2.2;
    private static final double LATERAL_REANCHOR_DIST = 5.5;
    private static final double ARRIVAL_RADIUS = 16.0;

    private static final AxisAngle4f FLAT_GROUND_ROT = new AxisAngle4f((float) (-Math.PI / 2.0), 1f, 0f, 0f);
    private static final AxisAngle4f IDENTITY_ROT = new AxisAngle4f(0f, 0f, 0f, 1f);
    private static final Vector3f ZERO_TRANS = new Vector3f(0f, 0f, 0f);
    private static final Vector3f ARROW_SCALE = new Vector3f(1.55f, 1.55f, 1.0f);
    private static final Transformation FIXED_TRANSFORM = new Transformation(ZERO_TRANS, FLAT_GROUND_ROT, ARROW_SCALE, IDENTITY_ROT);
    private static final Display.Brightness FULL_BRIGHT = new Display.Brightness(15, 15);

    private static final Title.Times LIVE_SUBTITLE_TIMES = Title.Times.times(
            Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(150)
    );
    private static final Title.Times ARRIVAL_TITLE_TIMES = Title.Times.times(
            Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(450)
    );

    /**
     * Ruta anclada en el mundo: las flechas permanecen clavadas en el suelo a 60 FPS sin teletransportarse
     * en cada tick. Solo se recicla la flecha que el jugador ya sobrepaso o si se desvia >5.5 bloques.
     */
    private static class ActiveRoute {
        final String zoneId;
        double anchorX, anchorZ;
        double dirX, dirZ;
        float arrowYaw;
        double totalLength;
        int firstStepIndex = -1;
        final ItemDisplay[] displays = new ItemDisplay[VISIBLE_ARROWS];
        final int[] assignedStep = new int[VISIBLE_ARROWS];
        final boolean[] isBright = new boolean[VISIBLE_ARROWS];

        ActiveRoute(String zoneId) {
            this.zoneId = zoneId;
            for (int i = 0; i < VISIBLE_ARROWS; i++) {
                assignedStep[i] = Integer.MIN_VALUE;
            }
        }

        void anchorLine(double startX, double startZ, double destX, double destZ) {
            this.anchorX = startX;
            this.anchorZ = startZ;
            double dx = destX - startX;
            double dz = destZ - startZ;
            this.totalLength = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
            this.dirX = dx / totalLength;
            this.dirZ = dz / totalLength;
            float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            this.arrowYaw = targetYaw + 180.0f;
            this.firstStepIndex = -1;
            for (int i = 0; i < VISIBLE_ARROWS; i++) {
                assignedStep[i] = Integer.MIN_VALUE;
            }
        }

        void cleanup() {
            for (int i = 0; i < VISIBLE_ARROWS; i++) {
                if (displays[i] != null && !displays[i].isDead()) {
                    displays[i].remove();
                }
                displays[i] = null;
                assignedStep[i] = Integer.MIN_VALUE;
                isBright[i] = false;
            }
        }
    }

    private final ThunderAtlasPlugin plugin;
    private final Map<UUID, ActiveRoute> activeRoutes = new ConcurrentHashMap<>();
    private final BukkitTask task;
    private int tickCounter = 0;

    private ItemStack cachedNormalArrow;
    private ItemStack cachedBrightArrow;

    public NavigationManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickNavigation, 5L, 5L);
    }

    public boolean isNavigating(UUID uuid) {
        return activeRoutes.containsKey(uuid);
    }

    public String getActiveZoneId(UUID uuid) {
        ActiveRoute r = activeRoutes.get(uuid);
        return r != null ? r.zoneId : null;
    }

    public boolean isNavigatingTo(UUID uuid, String zoneId) {
        if (zoneId == null) return false;
        ActiveRoute r = activeRoutes.get(uuid);
        return r != null && r.zoneId.equalsIgnoreCase(zoneId);
    }

    public void toggleRoute(Player player, AtlasZone zone) {
        if (zone == null) return;
        if (isNavigatingTo(player.getUniqueId(), zone.getId())) {
            stopRoute(player, true);
            return;
        }
        startRoute(player, zone);
    }

    public void startRoute(Player player, AtlasZone zone) {
        if (zone == null) return;
        if (!player.getWorld().getName().equalsIgnoreCase(zone.getWorldName())) {
            player.sendMessage(TextUtil.color("&c✖ Debes estar en el mundo &f" + zone.getWorldName() + " &cpara usar la guía hacia &" + zone.getHexColor() + zone.getName() + "&c."));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
            return;
        }

        ActiveRoute old = activeRoutes.remove(player.getUniqueId());
        if (old != null) old.cleanup();

        Location pLoc = player.getLocation();
        ActiveRoute route = new ActiveRoute(zone.getId());
        route.anchorLine(pLoc.getX(), pLoc.getZ(), zone.getWarpX(), zone.getWarpZ());
        activeRoutes.put(player.getUniqueId(), route);

        player.closeInventory();
        player.playSound(pLoc, Sound.ITEM_SPYGLASS_USE, 1.0f, 1.15f);
        player.playSound(pLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        player.sendMessage(TextUtil.color(
                "&#FEEB00&lGUÍA ATLAS &8| &fSigue las &aflechas verdes en el suelo &fhacia &"
                        + zone.getHexColor() + "&l" + zone.getName()
                        + " &8(&e/mapa guiastop &8para cancelar)"
        ));

        updatePlayerRoute(player, route, zone, true);
    }

    public void stopRoute(Player player, boolean notify) {
        ActiveRoute removed = activeRoutes.remove(player.getUniqueId());
        if (removed != null) {
            removed.cleanup();
            player.clearTitle();
            if (notify) {
                player.playSound(player.getLocation(), Sound.ITEM_SPYGLASS_STOP_USING, 0.9f, 1.0f);
                player.sendMessage(TextUtil.color("&#FEEB00&lGUÍA ATLAS &8| &7Has desactivado la guía de ruta."));
            }
        }
    }

    public void removePlayer(UUID uuid) {
        ActiveRoute removed = activeRoutes.remove(uuid);
        if (removed != null) {
            removed.cleanup();
        }
    }

    public void shutdown() {
        if (task != null) task.cancel();
        for (ActiveRoute route : activeRoutes.values()) {
            route.cleanup();
        }
        activeRoutes.clear();
    }

    private void tickNavigation() {
        if (activeRoutes.isEmpty()) return;
        tickCounter++;
        boolean updateSubtitle = (tickCounter % 2 == 0);

        Iterator<Map.Entry<UUID, ActiveRoute>> it = activeRoutes.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActiveRoute> entry = it.next();
            ActiveRoute route = entry.getValue();
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || !p.isOnline()) {
                route.cleanup();
                it.remove();
                continue;
            }
            if (plugin.getCinematicTourManager().isInCinematic(p.getUniqueId())) {
                route.cleanup();
                continue;
            }

            AtlasZone zone = plugin.getZoneManager().getZone(route.zoneId);
            if (zone == null || p.getWorld() == null || !p.getWorld().getName().equalsIgnoreCase(zone.getWorldName())) {
                route.cleanup();
                p.clearTitle();
                it.remove();
                continue;
            }

            boolean arrived = updatePlayerRoute(p, route, zone, updateSubtitle);
            if (arrived) {
                route.cleanup();
                it.remove();
            }
        }
    }

    private boolean updatePlayerRoute(Player p, ActiveRoute route, AtlasZone zone, boolean updateSubtitle) {
        Location pLoc = p.getLocation();
        World world = pLoc.getWorld();
        if (world == null) return true;

        double dxDest = zone.getWarpX() - pLoc.getX();
        double dzDest = zone.getWarpZ() - pLoc.getZ();
        double horizDist = Math.sqrt(dxDest * dxDest + dzDest * dzDest);

        // Radio ampliado de llegada (16 bloques)
        if (horizDist <= ARRIVAL_RADIUS) {
            p.playSound(pLoc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.85f, 1.25f);
            p.showTitle(Title.title(
                    Component.empty(),
                    TextUtil.component("&a&l✔ Has llegado a &" + zone.getHexColor() + "&l" + zone.getName()),
                    ARRIVAL_TITLE_TIMES
            ));
            p.sendMessage(TextUtil.color("&#FEEB00&lGUÍA ATLAS &8| &a✔ Has llegado a &" + zone.getHexColor() + "&l" + zone.getName() + "&a."));
            spawnArrivalBurst(p, zone);
            return true;
        }

        // Proyección sobre la línea anclada actual
        double relX = pLoc.getX() - route.anchorX;
        double relZ = pLoc.getZ() - route.anchorZ;
        double along = relX * route.dirX + relZ * route.dirZ;
        double lateral = Math.abs(relX * (-route.dirZ) + relZ * route.dirX);

        // Solo re-anclamos la línea si el jugador se desvía lateralmente o retrocede mucho
        if (lateral > LATERAL_REANCHOR_DIST || along < -4.0) {
            route.anchorLine(pLoc.getX(), pLoc.getZ(), zone.getWarpX(), zone.getWarpZ());
            along = 0.0;
        }

        // Primer índice de flecha fija por delante del jugador (en múltiplos de STEP_SPACING)
        int startStep = Math.max(1, (int) Math.floor((along + 1.4) / STEP_SPACING) + 1);
        int maxStep = Math.max(startStep, (int) Math.floor((route.totalLength - 3.0) / STEP_SPACING));

        ItemStack normalStack = getNormalArrowItem();
        ItemStack brightStack = getBrightArrowItem();
        int pulseStep = startStep + (tickCounter % VISIBLE_ARROWS);

        double refY = pLoc.getY();
        for (int offset = 0; offset < VISIBLE_ARROWS; offset++) {
            int stepIdx = startStep + offset;
            int poolSlot = Math.floorMod(stepIdx, VISIBLE_ARROWS);

            if (stepIdx > maxStep) {
                if (route.displays[poolSlot] != null && !route.displays[poolSlot].isDead()) {
                    route.displays[poolSlot].remove();
                }
                route.displays[poolSlot] = null;
                route.assignedStep[poolSlot] = Integer.MIN_VALUE;
                continue;
            }

            boolean shouldBeBright = (stepIdx == pulseStep);
            ItemStack wantedStack = shouldBeBright ? brightStack : normalStack;
            ItemDisplay existing = route.displays[poolSlot];

            // Si esta entidad YA está clavada exactamente en stepIdx -> NO la teletransportamos (0 jitter, 60 FPS!)
            if (existing != null && !existing.isDead() && existing.isValid() && route.assignedStep[poolSlot] == stepIdx) {
                if (route.isBright[poolSlot] != shouldBeBright) {
                    existing.setItemStack(wantedStack);
                    route.isBright[poolSlot] = shouldBeBright;
                }
                refY = existing.getLocation().getY() - 0.04;
                continue;
            }

            // Solo movemos/creamos cuando se avanza a un step nuevo por delante
            double distFromAnchor = stepIdx * STEP_SPACING;
            double ax = route.anchorX + route.dirX * distFromAnchor;
            double az = route.anchorZ + route.dirZ * distFromAnchor;
            double ay = findWalkableSurfaceY(world, ax, refY, az);
            refY = ay;

            Location targetLoc = new Location(world, ax, ay + 0.04, az, route.arrowYaw, 0f);
            if (existing != null && !existing.isDead() && existing.isValid() && existing.getWorld().equals(world)) {
                existing.teleport(targetLoc);
                existing.setItemStack(wantedStack);
            } else {
                if (existing != null && !existing.isDead()) existing.remove();
                route.displays[poolSlot] = spawnPrivateArrow(p, targetLoc, wantedStack);
            }
            route.assignedStep[poolSlot] = stepIdx;
            route.isBright[poolSlot] = shouldBeBright;
        }
        route.firstStepIndex = startStep;

        if (updateSubtitle) {
            String arrowGlyph = getRelativeArrow(pLoc.getYaw(), dxDest, dzDest);
            int meters = (int) Math.round(horizDist);
            p.showTitle(Title.title(
                    Component.empty(),
                    TextUtil.component("&a&l" + arrowGlyph + " &" + zone.getHexColor() + "&l" + zone.getName() + " &8| &a" + meters + "m"),
                    LIVE_SUBTITLE_TIMES
            ));
        }
        return false;
    }

    private ItemDisplay spawnPrivateArrow(Player owner, Location loc, ItemStack stack) {
        World w = loc.getWorld();
        if (w == null) return null;
        ItemDisplay display = w.spawn(loc, ItemDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setGravity(false);
            d.setItemStack(stack);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBrightness(FULL_BRIGHT);
            d.setShadowRadius(0f);
            d.setShadowStrength(0f);
            d.setViewRange(0.8f);
            d.setTeleportDuration(0);
            d.setTransformation(FIXED_TRANSFORM);
        });
        owner.showEntity(plugin, display);
        return display;
    }

    private double findWalkableSurfaceY(World world, double x, double refY, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int baseY = (int) Math.floor(refY);

        for (int dist = 0; dist <= 6; dist++) {
            int[] candidates = (dist == 0) ? new int[]{0} : new int[]{dist, -dist};
            for (int dy : candidates) {
                if (dy > 4 || dy < -6) continue;
                int ty = baseY + dy;
                if (ty <= world.getMinHeight() + 1 || ty >= world.getMaxHeight() - 2) continue;
                Block ground = world.getBlockAt(bx, ty - 1, bz);
                Block feet = world.getBlockAt(bx, ty, bz);
                if (!ground.isPassable() && feet.isPassable()) {
                    double topY = ground.getBoundingBox().getMaxY();
                    return (topY > ty - 1 && topY <= ty + 0.1) ? topY : ty;
                }
            }
        }
        return refY;
    }

    private ItemStack getNormalArrowItem() {
        if (cachedNormalArrow != null) return cachedNormalArrow;
        ItemStack resolved = tryResolveIaItem("thunder_atlas:gps_arrow");
        if (resolved != null) {
            cachedNormalArrow = resolved;
            return resolved;
        }
        return new ItemStack(Material.LIME_DYE);
    }

    private ItemStack getBrightArrowItem() {
        if (cachedBrightArrow != null) return cachedBrightArrow;
        ItemStack resolved = tryResolveIaItem("thunder_atlas:gps_arrow_bright");
        if (resolved != null) {
            cachedBrightArrow = resolved;
            return resolved;
        }
        return new ItemStack(Material.EMERALD);
    }

    private ItemStack tryResolveIaItem(String iaId) {
        try {
            Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object custom = cs.getMethod("getInstance", String.class).invoke(null, iaId);
            if (custom != null) {
                Object raw = cs.getMethod("getItemStack").invoke(custom);
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    return stack.clone();
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void spawnArrivalBurst(Player p, AtlasZone zone) {
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(48, 255, 86), 1.5f);
        double cx = zone.getWarpX();
        double cy = zone.getWarpY() + 1.1;
        double cz = zone.getWarpZ();
        for (int i = 0; i < 16; i++) {
            double ang = (Math.PI * 2.0 * i) / 16.0;
            p.spawnParticle(Particle.DUST, cx + Math.cos(ang) * 1.4, cy, cz + Math.sin(ang) * 1.4, 1, 0, 0, 0, 0, dust);
        }
        p.spawnParticle(Particle.END_ROD, cx, cy + 0.5, cz, 10, 0.4, 0.5, 0.4, 0.04);
    }

    private String getRelativeArrow(float playerYaw, double dx, double dz) {
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double diff = ((targetYaw - playerYaw + 540.0) % 360.0) - 180.0;
        if (diff >= -22.5 && diff < 22.5) return "⬆";
        if (diff >= 22.5 && diff < 67.5) return "↗";
        if (diff >= 67.5 && diff < 112.5) return "➡";
        if (diff >= 112.5 && diff < 157.5) return "↘";
        if (diff >= 157.5 || diff < -157.5) return "⬇";
        if (diff >= -157.5 && diff < -112.5) return "↙";
        if (diff >= -112.5 && diff < -67.5) return "⬅";
        return "↖";
    }
}
