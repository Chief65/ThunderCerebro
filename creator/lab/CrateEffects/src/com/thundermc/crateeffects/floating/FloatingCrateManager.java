package com.thundermc.crateeffects.floating;

import com.thundermc.crateeffects.CrateEffects;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.crate.impl.Crate;
import su.nightexpress.excellentcrates.util.InteractType;
import su.nightexpress.excellentcrates.util.pos.WorldPos;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor central de Cajas Flotantes Escaladas conectadas directamente al motor de ExcellentCrates.
 * - Renderiza ItemDisplay escalado (Cabeza Base64, Modelo/Item de ItemsAdder o Material Vanilla).
 * - Superpone entidad Interaction invisible conectada a CrateManager.interactCrate (Clic Der = Abrir, Clic Izq = Preview).
 * - Interpolación fluida cada 4 ticks (60 FPS cliente, coste mínimo en servidor).
 * - Cero entidades huérfanas (setPersistent(false) + limpieza PDC al cargar chunks / apagar).
 */
public class FloatingCrateManager implements Listener {

    private final CrateEffects plugin;
    private final NamespacedKey entityTagKey;
    private final NamespacedKey crateIdKey;
    private final NamespacedKey posKey;

    private boolean enabled;
    private boolean defaultHidePhysicalBlock;

    private final Map<String, FloatingCrateSpec> specsByCrate = new ConcurrentHashMap<>();
    private final Map<String, FloatingInstance> instancesByPos = new ConcurrentHashMap<>();
    private final Set<String> pausedPositions = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> clickDebounce = new ConcurrentHashMap<>();

    private BukkitTask animationTask;
    private long tickCounter = 0;
    private String lastGlobalPositionsSignature = "";

    public static class FloatingInstance {
        public final String posKey;
        public final String crateId;
        public final Location blockLocation;
        public final FloatingCrateSpec spec;

        public ItemStack cachedItem;
        public boolean pendingItemsAdderRetry;
        public ItemDisplay display;
        public Interaction interaction;
        public float currentYaw;

        public FloatingInstance(String posKey, String crateId, Location blockLocation, FloatingCrateSpec spec) {
            this.posKey = posKey;
            this.crateId = crateId;
            this.blockLocation = blockLocation;
            this.spec = spec;
            this.currentYaw = spec.fixedYaw;
        }

        public Location getDisplayCenter() {
            return blockLocation.clone().add(0.5, spec.yOffset, 0.5);
        }

        public void removeEntities() {
            if (display != null) {
                try {
                    if (display.isValid()) display.remove();
                } catch (Throwable ignored) {}
                display = null;
            }
            if (interaction != null) {
                try {
                    if (interaction.isValid()) interaction.remove();
                } catch (Throwable ignored) {}
                interaction = null;
            }
        }
    }

    public FloatingCrateManager(CrateEffects plugin) {
        this.plugin = plugin;
        this.entityTagKey = new NamespacedKey(plugin, "ce_floating_entity");
        this.crateIdKey = new NamespacedKey(plugin, "ce_floating_crate_id");
        this.posKey = new NamespacedKey(plugin, "ce_floating_pos");
    }

    public void load() {
        stop();

        ConfigurationSection root = plugin.getConfig().getConfigurationSection("floating_crates");
        if (root == null) {
            this.enabled = false;
            return;
        }

        this.enabled = root.getBoolean("enabled", true);
        this.defaultHidePhysicalBlock = root.getBoolean("hide_physical_block", true);
        if (!this.enabled) {
            return;
        }

        ConfigurationSection cratesSec = root.getConfigurationSection("crates");
        if (cratesSec == null) {
            return;
        }

        for (String crateKey : cratesSec.getKeys(false)) {
            ConfigurationSection cSec = cratesSec.getConfigurationSection(crateKey);
            if (cSec == null) continue;
            if (!cSec.getBoolean("enabled", true)) continue;
            FloatingCrateSpec spec = FloatingCrateSpec.fromSection(crateKey, cSec, defaultHidePhysicalBlock);
            specsByCrate.put(spec.crateId, spec);
        }

        if (specsByCrate.isEmpty()) {
            return;
        }

        // Dar 15 ticks para que ExcellentCrates cargue todas sus crates y mundos
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            purgeOrphanEntitiesAllWorlds();
            spawnAllFromCrates();
            startAnimationLoop();
        }, 15L);

        // Reintentos diferidos para items de ItemsAdder (que cargan tras onEnable)
        Bukkit.getScheduler().runTaskLater(plugin, this::retryPendingItemsAdder, 80L);
        Bukkit.getScheduler().runTaskLater(plugin, this::retryPendingItemsAdder, 200L);
    }

    public void stop() {
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }

        for (FloatingInstance inst : instancesByPos.values()) {
            restorePhysicalBlock(inst);
            inst.removeEntities();
        }
        instancesByPos.clear();
        specsByCrate.clear();
        pausedPositions.clear();
        clickDebounce.clear();
        purgeOrphanEntitiesAllWorlds();
    }

    private void spawnAllFromCrates() {
        if (!Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) {
            return;
        }

        int count = 0;
        for (FloatingCrateSpec spec : specsByCrate.values()) {
            Crate crate = CratesAPI.getCrateManager().getCrateById(spec.crateId);
            if (crate == null) {
                plugin.getLogger().warning("[FloatingCrates] Crate '" + spec.crateId + "' no encontrada en ExcellentCrates.");
                continue;
            }

            Set<WorldPos> positions = crate.getBlockPositions();
            if (positions == null || positions.isEmpty()) {
                plugin.getLogger().warning("[FloatingCrates] Crate '" + spec.crateId + "' no tiene Block.Positions asignadas.");
                continue;
            }

            for (WorldPos wp : positions) {
                Location loc = wp.toLocation();
                if (loc == null || loc.getWorld() == null) continue;

                String key = serializePos(loc);
                FloatingInstance inst = new FloatingInstance(key, spec.crateId, loc, spec);
                resolveInstanceItem(inst);
                instancesByPos.put(key, inst);

                if (loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                    spawnEntitiesForInstance(inst);
                    hidePhysicalBlock(inst);
                }
                String itemDesc = (inst.cachedItem != null)
                        ? inst.cachedItem.getType().name() + (inst.pendingItemsAdderRetry ? " (PENDING_IA)" : " (OK)")
                        : "NULL";
                plugin.getLogger().info("[FloatingCrates] Crate '" + spec.crateId + "' -> " + spec.type + ":" + spec.value
                        + " [" + itemDesc + "] en " + key);
                count++;
            }
        }

        plugin.getLogger().info("[FloatingCrates] Desplegadas " + count + " cajas flotantes escaladas.");
    }

    private void resolveInstanceItem(FloatingInstance inst) {
        ItemStack built = FloatingItemFactory.buildItem(inst.spec, plugin.getLogger());
        if (built == null && inst.spec.type == FloatingCrateSpec.SourceType.ITEMSADDER) {
            inst.pendingItemsAdderRetry = true;
            inst.cachedItem = new ItemStack(Material.AMETHYST_CLUSTER);
        } else {
            inst.pendingItemsAdderRetry = false;
            inst.cachedItem = (built != null) ? built : new ItemStack(Material.ENDER_CHEST);
        }
    }

    public void retryPendingItemsAdder() {
        if (!enabled || instancesByPos.isEmpty()) return;
        for (FloatingInstance inst : instancesByPos.values()) {
            if (!inst.pendingItemsAdderRetry) continue;
            ItemStack built = FloatingItemFactory.buildItem(inst.spec, plugin.getLogger());
            if (built != null) {
                inst.cachedItem = built;
                inst.pendingItemsAdderRetry = false;
                if (inst.display != null && inst.display.isValid()) {
                    inst.display.setItemStack(built);
                }
                plugin.getLogger().info("[FloatingCrates] Item de ItemsAdder '" + inst.spec.value + "' aplicado a crate '" + inst.crateId + "'.");
            }
        }
    }

    private void spawnEntitiesForInstance(FloatingInstance inst) {
        if (pausedPositions.contains(inst.posKey)) return;

        Location center = inst.getDisplayCenter();
        World world = center.getWorld();
        if (world == null) return;
        if (!world.isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) return;

        inst.removeEntities();

        // 1. ItemDisplay escalado (Cabeza Base64 / ItemsAdder / Material)
        Location spawnLoc = center.clone();
        spawnLoc.setYaw(0.0f);
        spawnLoc.setPitch(0.0f);

        inst.display = world.spawn(spawnLoc, ItemDisplay.class, d -> {
            d.setItemStack(inst.cachedItem);
            d.setItemDisplayTransform(inst.spec.displayTransform);
            d.setBillboard(Display.Billboard.FIXED);
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1.5f);
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(4);
            d.setTransformation(buildTransform(inst.spec, inst.currentYaw, 0.0f, 0.0f, inst.spec.tiltAngle));

            if (inst.spec.glow) {
                d.setGlowing(true);
                try {
                    d.setGlowColorOverride(inst.spec.glowColor);
                } catch (Throwable ignored) {}
            }

            PersistentDataContainer pdc = d.getPersistentDataContainer();
            pdc.set(entityTagKey, PersistentDataType.BYTE, (byte) 1);
            pdc.set(crateIdKey, PersistentDataType.STRING, inst.crateId);
            pdc.set(posKey, PersistentDataType.STRING, inst.posKey);
        });

        // 2. Entidad Interaction invisible centrada exactamente sobre el volumen de la cabeza escalada
        Location hitboxLoc = center.clone().subtract(0.0, inst.spec.hitboxHeight * 0.5, 0.0);
        inst.interaction = world.spawn(hitboxLoc, Interaction.class, inter -> {
            inter.setInteractionWidth(inst.spec.hitboxWidth);
            inter.setInteractionHeight(inst.spec.hitboxHeight);
            inter.setResponsive(true);
            inter.setPersistent(false);

            PersistentDataContainer pdc = inter.getPersistentDataContainer();
            pdc.set(entityTagKey, PersistentDataType.BYTE, (byte) 1);
            pdc.set(crateIdKey, PersistentDataType.STRING, inst.crateId);
            pdc.set(posKey, PersistentDataType.STRING, inst.posKey);
        });
    }

    private Transformation buildTransform(FloatingCrateSpec spec, float yawDegrees, float bobY, float rollDegrees, float pitchDegrees) {
        Quaternionf rot = new Quaternionf()
                .rotateY((float) Math.toRadians(yawDegrees));
        if (Math.abs(rollDegrees) > 0.01f) {
            rot.rotateZ((float) Math.toRadians(rollDegrees));
        }
        if (Math.abs(pitchDegrees) > 0.01f) {
            rot.rotateX((float) Math.toRadians(pitchDegrees));
        }
        return new Transformation(
                new Vector3f(0.0f, bobY, 0.0f),
                rot,
                new Vector3f(spec.scale, spec.scale, spec.scale),
                new Quaternionf()
        );
    }

    private void startAnimationLoop() {
        if (animationTask != null) {
            animationTask.cancel();
        }
        tickCounter = 0;

        // Corre cada 4 ticks (5 updates/seg) con interpolación nativa de 4 ticks -> 60 FPS en cliente, mínimo MSPT
        animationTask = new BukkitRunnable() {
            @Override
            public void run() {
                tickCounter += 4;
                tickInstances();
            }
        }.runTaskTimer(plugin, 4L, 4L);
    }

    private void tickInstances() {
        if (!enabled) return;

        // Cada 20 ticks (1s):
        // 1. Verificar que los OpeningProviders sigan registrados (tras /crates reload)
        // 2. Sincronizar en vivo altas/bajas de Block.Positions desde /crates editor
        if (tickCounter % 20 == 0) {
            syncWithExcellentCrates();
        }

        if (instancesByPos.isEmpty()) return;

        for (FloatingInstance inst : instancesByPos.values()) {
            if (pausedPositions.contains(inst.posKey)) continue;

            Location bLoc = inst.blockLocation;
            World world = bLoc.getWorld();
            if (world == null) continue;
            if (!world.isChunkLoaded(bLoc.getBlockX() >> 4, bLoc.getBlockZ() >> 4)) continue;

            // Solo animar si hay algún jugador en radio de 48 bloques
            boolean nearby = false;
            for (Player p : world.getPlayers()) {
                if (p.getLocation().distanceSquared(bLoc) <= 2304.0) {
                    nearby = true;
                    break;
                }
            }
            if (!nearby) continue;

            if (inst.display == null || !inst.display.isValid() || inst.interaction == null || !inst.interaction.isValid()) {
                spawnEntitiesForInstance(inst);
                hidePhysicalBlock(inst);
                continue;
            }

            // Reintentar resolver item de ItemsAdder automáticamente si aún estaba pendiente tras el arranque
            if (inst.pendingItemsAdderRetry && tickCounter % 40 == 0) {
                ItemStack built = FloatingItemFactory.buildItem(inst.spec, plugin.getLogger());
                if (built != null) {
                    inst.cachedItem = built;
                    inst.pendingItemsAdderRetry = false;
                    if (inst.display != null && inst.display.isValid()) {
                        inst.display.setItemStack(built);
                    }
                    plugin.getLogger().info("[FloatingCrates] Item ItemsAdder '" + inst.spec.value + "' sincronizado en crate '" + inst.crateId + "'.");
                }
            }

            // Mantener ocultamiento client-side cada 1s para jugadores cercanos
            if (inst.spec.hidePhysicalBlock && tickCounter % 20 == 0) {
                hidePhysicalBlock(inst);
            }

            // 1. Actualizar rotación + levitación sinusoidal interpolada
            if (Math.abs(inst.spec.spinSpeed) > 0.001f) {
                inst.currentYaw = (inst.currentYaw + inst.spec.spinSpeed) % 360.0f;
            } else {
                inst.currentYaw = inst.spec.fixedYaw;
            }

            float bobY = (float) (Math.sin(tickCounter * inst.spec.bobSpeed) * inst.spec.bobAmplitude);
            float phase = (float) (tickCounter * inst.spec.wobbleSpeed + (inst.posKey.hashCode() & 0xFF) * 0.13);
            float rollDeg = (float) (Math.sin(phase) * inst.spec.wobbleRoll);
            float pitchDeg = inst.spec.tiltAngle + (float) (Math.cos(phase * 0.85) * (inst.spec.wobbleRoll * 0.45f));
            float yawSway = (float) (Math.sin(phase * 0.7) * inst.spec.wobbleYaw);

            inst.display.setInterpolationDelay(0);
            inst.display.setInterpolationDuration(4);
            inst.display.setTransformation(buildTransform(inst.spec, inst.currentYaw + yawSway, bobY, rollDeg, pitchDeg));

            // 2. Partículas ambientales: aura circular flotante bajo la caja (y efectos especiales en Mítica/Divina)
            if (inst.spec.particle != null && inst.spec.particleCount > 0 && tickCounter % 4 == 0) {
                spawnAmbientParticle(inst, bobY);
            }
        }
    }

    /**
     * Sincroniza en tiempo real (cada 1s) con ExcellentCrates:
     * - Si se desmatchea un bloque en /crates editor, elimina inmediatamente el modelo 3D, hitbox, partículas y holograma.
     * - Si se matchea un bloque nuevo, spawnea inmediatamente el modelo 3D sin necesidad de /crateeffects reload.
     * - Si /crates reload limpió los OpeningProviders custom, los re-registra automáticamente.
     */
    private void syncWithExcellentCrates() {
        if (!Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) return;
        try {
            var ec = CratesAPI.getPlugin();
            if (ec == null || ec.getCrateManager() == null) return;

            // 1. Auto-re-registro de OpeningProviders si /crates reload los limpió
            if (ec.getOpeningManager() != null && ec.getOpeningManager().getProviderById("floating_head") == null) {
                plugin.registerOpeningProviders();
            }

            // 2. Recolectar mapa vivo posKey -> (crateId, Location) de todas las crates de ExcellentCrates
            Map<String, String> desiredCrateByPos = new HashMap<>();
            Map<String, Location> desiredLocByPos = new HashMap<>();
            List<String> allEntriesForSig = new ArrayList<>();

            for (Crate crate : ec.getCrateManager().getCrates()) {
                if (crate == null || crate.getId() == null) continue;
                String cId = crate.getId().toLowerCase(Locale.ROOT);
                Set<WorldPos> positions = crate.getBlockPositions();
                if (positions == null) continue;
                for (WorldPos wp : positions) {
                    Location loc = wp.toLocation();
                    if (loc == null || loc.getWorld() == null) continue;
                    String pKey = serializePos(loc);
                    allEntriesForSig.add(cId + "@" + pKey);
                    if (specsByCrate.containsKey(cId)) {
                        desiredCrateByPos.put(pKey, cId);
                        desiredLocByPos.put(pKey, loc);
                    }
                }
            }

            // 3. Eliminar cajas flotantes cuyos bloques fueron desmatcheados o cambiados de crate
            List<String> toRemove = new ArrayList<>();
            for (Map.Entry<String, FloatingInstance> entry : instancesByPos.entrySet()) {
                String pKey = entry.getKey();
                FloatingInstance inst = entry.getValue();
                String desiredId = desiredCrateByPos.get(pKey);
                if (desiredId == null || !desiredId.equals(inst.crateId)) {
                    toRemove.add(pKey);
                }
            }
            for (String pKey : toRemove) {
                FloatingInstance old = instancesByPos.remove(pKey);
                pausedPositions.remove(pKey);
                if (old != null) {
                    restorePhysicalBlock(old);
                    old.removeEntities();
                    plugin.getLogger().info("[FloatingCrates] Bloque desmatcheado -> eliminada caja flotante '" + old.crateId + "' en " + pKey);
                }
            }

            // 4. Spawnear cajas flotantes recién matcheadas en /crates editor
            for (Map.Entry<String, String> entry : desiredCrateByPos.entrySet()) {
                String pKey = entry.getKey();
                if (instancesByPos.containsKey(pKey)) continue;
                String cId = entry.getValue();
                FloatingCrateSpec spec = specsByCrate.get(cId);
                Location loc = desiredLocByPos.get(pKey);
                if (spec == null || loc == null) continue;

                FloatingInstance inst = new FloatingInstance(pKey, cId, loc, spec);
                resolveInstanceItem(inst);
                instancesByPos.put(pKey, inst);
                if (loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                    spawnEntitiesForInstance(inst);
                    hidePhysicalBlock(inst);
                }
                plugin.getLogger().info("[FloatingCrates] Nuevo bloque enlazado -> desplegada caja '" + cId + "' en " + pKey);
            }

            // 5. Si cambió cualquier bloque de cualquier crate, sincronizar también los hologramas
            Collections.sort(allEntriesForSig);
            String sig = String.join("|", allEntriesForSig);
            if (!lastGlobalPositionsSignature.isEmpty() && !sig.equals(lastGlobalPositionsSignature)) {
                if (plugin.getHologramManager() != null) {
                    plugin.getHologramManager().spawnAllCrateHolograms();
                }
            }
            lastGlobalPositionsSignature = sig;
        } catch (Throwable ignored) {}
    }

    private void spawnAmbientParticle(FloatingInstance inst, float bobY) {
        String id = inst.crateId == null ? "" : inst.crateId.toLowerCase(Locale.ROOT);
        // Super (vote) y Rara (rara): sin partículas pasivas
        if (id.equals("vote") || id.equals("super") || id.equals("rara")) {
            return;
        }

        Location bLoc = inst.blockLocation;
        World world = bLoc.getWorld();
        if (world == null) return;

        double cx = bLoc.getX() + 0.5;
        double cz = bLoc.getZ() + 0.5;
        double baseY = bLoc.getY() + 0.14 + (bobY * 0.35);
        double radius = Math.max(0.62, inst.spec.scale * 0.42);

        try {
            if (id.equals("limitada") || id.equals("divina")) {
                // DIVINA: Aura estilo Caldero Trial (Trial Spawner Detection + Vault Connection + anillo dorado)
                double outerR = Math.max(0.85, inst.spec.scale * 0.45);
                double a1 = (tickCounter * 0.07) % (Math.PI * 2.0);
                Particle.DustOptions goldDust = new Particle.DustOptions(Color.fromRGB(254, 235, 0), 1.05f);

                // Anillo base de energía dorada + llamas Trial Spawner flotando alrededor de la base
                for (int i = 0; i < 6; i++) {
                    double th = a1 + (i * Math.PI * 2.0 / 6.0);
                    double px = cx + Math.cos(th) * outerR;
                    double pz = cz + Math.sin(th) * outerR;
                    world.spawnParticle(Particle.DUST, px, baseY, pz, 1, 0.0, 0.0, 0.0, 0.0, goldDust);
                    if (i % 2 == 0 && tickCounter % 8 == 0) {
                        world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, px, baseY + 0.05, pz,
                                1, 0.03, 0.04, 0.03, 0.008);
                    }
                }
                // Flujo vertical tipo Caldero Trial / Vault subiendo hacia el cofre celestial
                if (tickCounter % 8 == 0) {
                    double ta = (-tickCounter * 0.14) % (Math.PI * 2.0);
                    double tx = cx + Math.cos(ta) * (outerR * 0.65);
                    double tz = cz + Math.sin(ta) * (outerR * 0.65);
                    world.spawnParticle(Particle.VAULT_CONNECTION, tx, baseY + 0.35, tz, 1, 0.08, 0.15, 0.08, 0.01);
                    world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, cx, baseY + 0.12, cz, 2, 0.22, 0.08, 0.22, 0.01);
                }
            } else if (id.equals("mitica")) {
                // MÍTICA: Doble anillo demoníaco contrarrotatorio (carmesí + brasa) + llamas ascendentes
                double outerR = Math.max(0.72, inst.spec.scale * 0.45);
                double innerR = outerR * 0.62;
                double a1 = (tickCounter * 0.08) % (Math.PI * 2.0);
                double a2 = (-tickCounter * 0.11) % (Math.PI * 2.0);
                Particle.DustOptions crimson = new Particle.DustOptions(Color.fromRGB(208, 38, 38), 1.05f);
                Particle.DustOptions ember = new Particle.DustOptions(Color.fromRGB(255, 102, 16), 0.85f);

                for (int i = 0; i < 6; i++) {
                    double th = a1 + (i * Math.PI * 2.0 / 6.0);
                    world.spawnParticle(Particle.DUST, cx + Math.cos(th) * outerR, baseY, cz + Math.sin(th) * outerR,
                            1, 0.0, 0.0, 0.0, 0.0, crimson);
                }
                for (int i = 0; i < 4; i++) {
                    double th = a2 + (i * Math.PI * 2.0 / 4.0);
                    world.spawnParticle(Particle.DUST, cx + Math.cos(th) * innerR, baseY + 0.12, cz + Math.sin(th) * innerR,
                            1, 0.0, 0.0, 0.0, 0.0, ember);
                }
                if (tickCounter % 8 == 0) {
                    double fa = (tickCounter * 0.19) % (Math.PI * 2.0);
                    world.spawnParticle(Particle.FLAME,
                            cx + Math.cos(fa) * (outerR * 0.82), baseY + 0.05, cz + Math.sin(fa) * (outerR * 0.82),
                            0, 0.0, 0.025, 0.0, 1.0);
                }
            } else {
                // ESTÁNDAR (Super, Rara, Épica...): Aura circular flotante limpia por debajo de la caja
                double baseAngle = (tickCounter * 0.07) % (Math.PI * 2.0);
                Particle.DustOptions dust = new Particle.DustOptions(inst.spec.particleColor, 0.90f);
                for (int i = 0; i < 6; i++) {
                    double th = baseAngle + (i * Math.PI * 2.0 / 6.0);
                    double px = cx + Math.cos(th) * radius;
                    double pz = cz + Math.sin(th) * radius;
                    world.spawnParticle(Particle.DUST, px, baseY, pz, 1, 0.0, 0.0, 0.0, 0.0, dust);
                }
                // Destello sutil de la partícula temática (ej. SNOWFLAKE en Rara) cada 12 ticks
                if (inst.spec.particle != Particle.DUST && tickCounter % 12 == 0) {
                    double th = (tickCounter * 0.21) % (Math.PI * 2.0);
                    world.spawnParticle(inst.spec.particle,
                            cx + Math.cos(th) * (radius * 0.78), baseY + 0.06, cz + Math.sin(th) * (radius * 0.78),
                            1, 0.0, 0.02, 0.0, 0.005);
                }
            }
        } catch (Throwable ignored) {}
    }

    // ==================== INTERACCIÓN DIRECTA CON EXCELLENTCRATES ====================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRightClickInteraction(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Entity clicked = event.getRightClicked();
        if (!(clicked instanceof Interaction)) return;

        String crateId = clicked.getPersistentDataContainer().get(crateIdKey, PersistentDataType.STRING);
        String pKey = clicked.getPersistentDataContainer().get(posKey, PersistentDataType.STRING);
        if (crateId == null || pKey == null) return;

        event.setCancelled(true);
        handleCrateInteraction(event.getPlayer(), crateId, pKey, InteractType.CRATE_OPEN);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onLeftClickInteraction(EntityDamageByEntityEvent event) {
        Entity target = event.getEntity();
        if (!(target instanceof Interaction)) return;

        String crateId = target.getPersistentDataContainer().get(crateIdKey, PersistentDataType.STRING);
        String pKey = target.getPersistentDataContainer().get(posKey, PersistentDataType.STRING);
        if (crateId == null || pKey == null) return;

        event.setCancelled(true);
        if (event.getDamager() instanceof Player player) {
            handleCrateInteraction(player, crateId, pKey, InteractType.CRATE_PREVIEW);
        }
    }

    private void handleCrateInteraction(Player player, String crateId, String pKey, InteractType action) {
        long now = System.currentTimeMillis();
        Long last = clickDebounce.get(player.getUniqueId());
        if (last != null && (now - last) < 250L) {
            return;
        }
        clickDebounce.put(player.getUniqueId(), now);

        if (!Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) return;
        Crate crate = CratesAPI.getCrateManager().getCrateById(crateId);
        if (crate == null) return;

        FloatingInstance inst = instancesByPos.get(pKey);
        Block block = (inst != null && inst.blockLocation != null) ? inst.blockLocation.getBlock() : null;
        ItemStack hand = player.getInventory().getItemInMainHand();

        try {
            CratesAPI.getCrateManager().interactCrate(player, crate, action, hand, block);
        } catch (Throwable t) {
            plugin.getLogger().warning("[FloatingCrates] Error delegando interacción a ExcellentCrates: " + t.getMessage());
        }
    }

    // ==================== PAUSA DURANTE APERTURA Y CONSULTAS ====================

    public void pauseAt(Location blockLoc) {
        if (blockLoc == null) return;
        String key = serializePos(blockLoc);
        pausedPositions.add(key);
        FloatingInstance inst = instancesByPos.get(key);
        if (inst != null) {
            inst.removeEntities();
        }
    }

    public void resumeAt(Location blockLoc) {
        if (blockLoc == null) return;
        String key = serializePos(blockLoc);
        pausedPositions.remove(key);
        FloatingInstance inst = instancesByPos.get(key);
        if (inst != null && enabled) {
            spawnEntitiesForInstance(inst);
            if (inst.spec.hidePhysicalBlock) {
                hidePhysicalBlock(inst);
            }
        }
    }

    public FloatingCrateSpec getSpecForCrate(String crateId) {
        if (crateId == null) return null;
        return specsByCrate.get(crateId.toLowerCase(Locale.ROOT));
    }

    public ItemStack resolveItemForCrate(String crateId) {
        FloatingCrateSpec spec = getSpecForCrate(crateId);
        if (spec == null) return null;
        return FloatingItemFactory.buildItem(spec, plugin.getLogger());
    }

    public boolean isFloatingCrate(String crateId) {
        return crateId != null && specsByCrate.containsKey(crateId.toLowerCase(Locale.ROOT));
    }

    /**
     * Actualiza en vivo una caja flotante en config.yml y recarga el manager.
     */
    public void updateSpecInConfig(String crateId, String type, String value, double scale) {
        String id = crateId.toLowerCase(Locale.ROOT);
        String basePath = "floating_crates.crates." + id;
        plugin.getConfig().set("floating_crates.enabled", true);
        plugin.getConfig().set(basePath + ".enabled", true);
        plugin.getConfig().set(basePath + ".type", type.toLowerCase(Locale.ROOT));
        plugin.getConfig().set(basePath + ".value", value);
        plugin.getConfig().set(basePath + ".scale", scale);
        if (!plugin.getConfig().contains(basePath + ".y_offset")) {
            plugin.getConfig().set(basePath + ".y_offset", 1.15);
        }
        plugin.saveConfig();
        load();
    }

    // ==================== LIMPIEZA Y BLOQUE FÍSICO ====================

    private void hidePhysicalBlock(FloatingInstance inst) {
        if (!inst.spec.hidePhysicalBlock || inst.blockLocation == null || inst.blockLocation.getWorld() == null) return;
        if (inst.blockLocation.getBlock().getType().isAir()) return;

        var airData = Material.AIR.createBlockData();
        for (Player p : inst.blockLocation.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(inst.blockLocation) <= 6400.0) {
                p.sendBlockChange(inst.blockLocation, airData);
            }
        }
    }

    private void restorePhysicalBlock(FloatingInstance inst) {
        if (inst == null || inst.blockLocation == null || inst.blockLocation.getWorld() == null) return;
        var realData = inst.blockLocation.getBlock().getBlockData();
        for (Player p : inst.blockLocation.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(inst.blockLocation) <= 6400.0) {
                p.sendBlockChange(inst.blockLocation, realData);
            }
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            hideBlocksForPlayer(p);
        }, 10L);
    }

    @EventHandler
    public void onPlayerChangeWorld(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            hideBlocksForPlayer(p);
        }, 5L);
    }

    private void hideBlocksForPlayer(Player p) {
        var airData = Material.AIR.createBlockData();
        for (FloatingInstance inst : instancesByPos.values()) {
            if (!inst.spec.hidePhysicalBlock) continue;
            if (inst.blockLocation.getWorld() == null || !inst.blockLocation.getWorld().equals(p.getWorld())) continue;
            if (inst.blockLocation.getBlock().getType().isAir()) continue;
            p.sendBlockChange(inst.blockLocation, airData);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        for (Entity e : chunk.getEntities()) {
            if (e.getPersistentDataContainer().has(entityTagKey, PersistentDataType.BYTE)) {
                if (!isActiveEntity(e)) {
                    e.remove();
                }
            }
        }

        for (FloatingInstance inst : instancesByPos.values()) {
            if (pausedPositions.contains(inst.posKey)) continue;
            Location bLoc = inst.blockLocation;
            if (bLoc.getWorld() != null
                    && bLoc.getWorld().equals(chunk.getWorld())
                    && (bLoc.getBlockX() >> 4) == chunk.getX()
                    && (bLoc.getBlockZ() >> 4) == chunk.getZ()) {
                if (inst.display == null || !inst.display.isValid()) {
                    spawnEntitiesForInstance(inst);
                    hidePhysicalBlock(inst);
                }
            }
        }
    }

    private boolean isActiveEntity(Entity e) {
        UUID id = e.getUniqueId();
        for (FloatingInstance inst : instancesByPos.values()) {
            if (inst.display != null && inst.display.getUniqueId().equals(id)) return true;
            if (inst.interaction != null && inst.interaction.getUniqueId().equals(id)) return true;
        }
        return false;
    }

    private void purgeOrphanEntitiesAllWorlds() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getPersistentDataContainer().has(entityTagKey, PersistentDataType.BYTE)) {
                    e.remove();
                }
            }
        }
    }

    public static String serializePos(Location loc) {
        if (loc == null || loc.getWorld() == null) return "null";
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }
}
