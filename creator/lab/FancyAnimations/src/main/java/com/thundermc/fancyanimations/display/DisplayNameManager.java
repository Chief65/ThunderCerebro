package com.thundermc.fancyanimations.display;

import com.thundermc.fancyanimations.config.ConfigManager;
import com.thundermc.fancyanimations.network.PacketUtil;
import de.oliver.fancynpcs.api.Npc;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Gestor de Display Names fluidos con arquitectura Bicapa (Dual Virtual TextDisplays):
 * - Capa 1 (Título / Nombre): Sin fondo en reposo (transparente: 0), adquiere fondo negro
 *   translúcido (0x40000000), tamaño expandido (1.38) y flechas verdes (&a▶ &a&lNombre &a◀)
 *   ÚNICAMENTE cuando el jugador lo tiene seleccionado con el cursor.
 * - Capa 2 (Subtítulo): Background transparente (0), tamaño estándar (1.0) constante en
 *   ambas situaciones, texto permanente &7ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴠᴇʀ.
 * Ambas capas flotan sincronizadas milimétricamente con el eje Y de respiración del NPC.
 */
public class DisplayNameManager {

    private final JavaPlugin plugin;
    private final ConfigManager configManager;

    // Entity IDs virtuales triples para cada NPC (Título, Subtítulo, Ítem Flotante)
    private final AtomicInteger idCounter = new AtomicInteger(1_900_000_000);
    private final Map<String, Integer> npcTitleEntityIds = new ConcurrentHashMap<>();
    private final Map<String, Integer> npcSubtitleEntityIds = new ConcurrentHashMap<>();
    private final Map<String, Integer> npcTitleItemEntityIds = new ConcurrentHashMap<>();
    private final Map<String, UUID> npcTitleUuids = new ConcurrentHashMap<>();
    private final Map<String, UUID> npcSubtitleUuids = new ConcurrentHashMap<>();
    private final Map<String, UUID> npcTitleItemUuids = new ConcurrentHashMap<>();

    // Jugadores que actualmente tienen los TextDisplays e ItemDisplays spawneados en su cliente
    private final Map<String, Set<UUID>> trackingPlayers = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> trackingItemPlayers = new ConcurrentHashMap<>();
    private final Map<String, org.bukkit.inventory.ItemStack> resolvedItemCache = new ConcurrentHashMap<>();

    // Caché de nombres limpios antes de ocultar el nametag nativo de FancyNpcs
    private final Map<String, String> cachedOriginalNames = new ConcurrentHashMap<>();

    // NPCs cuya escala por defecto (1.2) ya fue verificada/aplicada
    private final Set<String> scaleInitializedNpcs = ConcurrentHashMap.newKeySet();

    private static final LegacyComponentSerializer LEGACY_HEX_SERIALIZER = LegacyComponentSerializer.builder()
            .character('§')
            .hexCharacter('#')
            .hexColors()
            .build();

    public DisplayNameManager(JavaPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public int getOrCreateTitleEntityId(String npcKey) {
        return npcTitleEntityIds.computeIfAbsent(npcKey.toLowerCase(), k -> idCounter.getAndAdd(3));
    }

    public int getOrCreateSubtitleEntityId(String npcKey) {
        return npcSubtitleEntityIds.computeIfAbsent(npcKey.toLowerCase(), k -> getOrCreateTitleEntityId(npcKey) + 1);
    }

    public int getOrCreateTitleItemEntityId(String npcKey) {
        return npcTitleItemEntityIds.computeIfAbsent(npcKey.toLowerCase(), k -> getOrCreateTitleEntityId(npcKey) + 2);
    }

    public UUID getOrCreateTitleUuid(String npcKey) {
        return npcTitleUuids.computeIfAbsent(npcKey.toLowerCase(), k -> UUID.randomUUID());
    }

    public UUID getOrCreateSubtitleUuid(String npcKey) {
        return npcSubtitleUuids.computeIfAbsent(npcKey.toLowerCase(), k -> UUID.randomUUID());
    }

    public UUID getOrCreateTitleItemUuid(String npcKey) {
        return npcTitleItemUuids.computeIfAbsent(npcKey.toLowerCase(), k -> UUID.randomUUID());
    }

    public void setCachedName(String npcKey, String newName) {
        if (newName != null && !newName.isEmpty()) {
            cachedOriginalNames.put(npcKey.toLowerCase(), newName);
        }
    }

    /**
     * Resuelve el nombre base del NPC (priorizando configuración custom, displayname previo o name).
     */
    public String resolveCleanName(Npc npc, String npcKey) {
        String custom = configManager.getNpcDisplayName(npcKey);
        if (custom != null && !custom.isEmpty()) {
            return custom;
        }

        String cached = cachedOriginalNames.get(npcKey.toLowerCase());
        if (cached != null) return cached;

        String dName = npc.getData().getDisplayName();
        if (dName != null && !dName.isEmpty() && !dName.equalsIgnoreCase("<empty>")) {
            cachedOriginalNames.put(npcKey.toLowerCase(), dName);
            return dName;
        }

        String name = npc.getData().getName();
        if (name != null && !name.isEmpty()) {
            cachedOriginalNames.put(npcKey.toLowerCase(), name);
            return name;
        }

        return "NPC";
    }

    /**
     * Oculta el nametag vanilla de FancyNpcs, asegura que el Glowing sea verde,
     * aplica la escala por defecto (1.2) si el NPC está en la escala base (1.0),
     * y detecta cambios de nombre dinámicos realizados mediante comandos de FancyNpcs.
     */
    public void ensureNpcConfigured(Npc npc, String npcKey) {
        boolean dirty = false;
        String lowerKey = npcKey.toLowerCase();

        if (!scaleInitializedNpcs.contains(lowerKey)) {
            scaleInitializedNpcs.add(lowerKey);
            float currentScale = npc.getData().getScale();
            float defaultScale = (float) configManager.getDefaultScale();
            if (currentScale <= 0.0f || Math.abs(currentScale - 1.0f) < 0.001f) {
                if (Math.abs(currentScale - defaultScale) > 0.001f) {
                    npc.getData().setScale(defaultScale);
                    dirty = true;
                }
            }
        }

        String current = npc.getData().getDisplayName();
        if (current != null && !current.equalsIgnoreCase("<empty>")) {
            String old = cachedOriginalNames.put(lowerKey, current);
            npc.getData().setDisplayName("<empty>");
            dirty = true;
            if (old == null || !old.equals(current)) {
                forceRefreshTitle(npc, npcKey);
            }
        }

        if (npc.getData().getGlowingColor() != NamedTextColor.YELLOW) {
            npc.getData().setGlowingColor(NamedTextColor.YELLOW);
            dirty = true;
        }

        if (dirty) {
            npc.updateForAll();
        }
    }

    public org.bukkit.inventory.ItemStack resolveTitleItemStack(Npc npc, String npcKey) {
        String rawId = configManager.getNpcTitleItem(npcKey);
        if (rawId == null && npc != null && npc.getData() != null) {
            if (npc.getData().getName() != null) {
                rawId = configManager.getNpcTitleItem(npc.getData().getName());
            }
            if (rawId == null && npc.getData().getId() != null) {
                rawId = configManager.getNpcTitleItem(npc.getData().getId());
            }
        }
        if (rawId == null || rawId.trim().isEmpty()) {
            return null;
        }
        return parseItemIdentifier(rawId.trim());
    }

    public org.bukkit.inventory.ItemStack parseItemIdentifier(String rawId) {
        if (rawId == null || rawId.trim().isEmpty()) return null;
        String key = rawId.trim().toLowerCase();
        if (resolvedItemCache.containsKey(key)) {
            return resolvedItemCache.get(key);
        }

        org.bukkit.Material mat = org.bukkit.Material.matchMaterial(rawId.trim());
        if (mat == null) {
            mat = org.bukkit.Material.matchMaterial(rawId.trim().toUpperCase());
        }
        if (mat != null && mat.isItem() && !mat.isAir()) {
            org.bukkit.inventory.ItemStack stack = new org.bukkit.inventory.ItemStack(mat, 1);
            resolvedItemCache.put(key, stack);
            return stack;
        }

        // Intentar resolver desde ItemEdit (server-database.yml)
        try {
            java.io.File ieFile = new java.io.File("plugins/ItemEdit/database/server-database.yml");
            if (ieFile.exists()) {
                org.bukkit.configuration.file.YamlConfiguration yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(ieFile);
                org.bukkit.inventory.ItemStack ieStack = yaml.getItemStack("items." + key);
                if (ieStack != null && !ieStack.getType().isAir()) {
                    org.bukkit.inventory.ItemStack clone = ieStack.clone();
                    clone.setAmount(1);
                    resolvedItemCache.put(key, clone);
                    return clone;
                }
            }
        } catch (Exception ignored) {
        }

        return null;
    }

    public void forceRefreshTitleItem(Npc npc) {
        resolvedItemCache.clear();
        if (npc == null || npc.getData() == null) return;
        String idKey = npc.getData().getId();
        String nameKey = npc.getData().getName();
        if (idKey != null) destroyTitleItemForNpc(idKey);
        if (nameKey != null) destroyTitleItemForNpc(nameKey);
    }

    private void destroyAllDisplaysForNpc(String key) {
        if (key == null) return;
        String lower = key.toLowerCase();
        Set<UUID> track = trackingPlayers.remove(lower);
        Integer titleId = npcTitleEntityIds.get(lower);
        Integer subId = npcSubtitleEntityIds.get(lower);
        if (track != null) {
            for (UUID pUuid : track) {
                Player p = Bukkit.getPlayer(pUuid);
                if (p != null && p.isOnline()) {
                    if (titleId != null) PacketUtil.destroyTextDisplay(p, titleId);
                    if (subId != null) PacketUtil.destroyTextDisplay(p, subId);
                }
            }
        }
        destroyTitleItemForNpc(key);
    }

    private void destroyTitleItemForNpc(String key) {
        String lower = key.toLowerCase();
        Set<UUID> itemTrack = trackingItemPlayers.remove(lower);
        Integer itemId = npcTitleItemEntityIds.get(lower);
        if (itemTrack != null && itemId != null) {
            for (UUID pUuid : itemTrack) {
                Player p = Bukkit.getPlayer(pUuid);
                if (p != null && p.isOnline()) {
                    PacketUtil.destroyTextDisplay(p, itemId);
                }
            }
        }
    }

    public void markScaleModified(String npcKey) {
        if (npcKey != null) {
            scaleInitializedNpcs.add(npcKey.toLowerCase());
        }
    }

    public void forceRefreshTitle(Npc npc, String npcKey) {
        int titleId = getOrCreateTitleEntityId(npcKey);
        Set<UUID> tracking = trackingPlayers.get(npcKey.toLowerCase());
        if (tracking == null || tracking.isEmpty()) return;

        String cleanName = resolveCleanName(npc, npcKey);
        float normalScale = (float) configManager.getTitleNormalScale();

        for (UUID pUuid : tracking) {
            Player p = Bukkit.getPlayer(pUuid);
            if (p != null && p.isOnline()) {
                Component titleComp = createTitleComponent(p, cleanName, false);
                PacketUtil.updateTextDisplay(p, titleId, titleComp, normalScale, 1, 0x40000000);
            }
        }
    }

    /**
     * Sincroniza la cinemática de las dos capas de TextDisplay en cada tick con la respiración del NPC.
     */
    public void tickNpc(Npc npc, String npcKey, Location animLoc, Collection<Player> nearbyPlayers, Set<UUID> aimingPlayerIds) {
        if (!configManager.isDisplayNamesEnabled()) return;
        if (configManager.isHideDisplayName(npcKey)
                || (npc != null && npc.getData() != null && npc.getData().getName() != null
                && configManager.isHideDisplayName(npc.getData().getName()))) {
            destroyAllDisplaysForNpc(npcKey);
            return;
        }

        ensureNpcConfigured(npc, npcKey);

        int titleId = getOrCreateTitleEntityId(npcKey);
        int subtitleId = getOrCreateSubtitleEntityId(npcKey);
        int titleItemId = getOrCreateTitleItemEntityId(npcKey);
        UUID titleUuid = getOrCreateTitleUuid(npcKey);
        UUID subtitleUuid = getOrCreateSubtitleUuid(npcKey);
        UUID titleItemUuid = getOrCreateTitleItemUuid(npcKey);

        String cleanName = resolveCleanName(npc, npcKey);
        String subtitleText = configManager.getNpcSubtitle(npcKey);
        org.bukkit.inventory.ItemStack titleItemStack = resolveTitleItemStack(npc, npcKey);

        float npcScale = npc.getData().getScale();
        if (npcScale <= 0) npcScale = 1.0f;

        double poseAdjust = resolvePoseHeightAdjustment(npc) * npcScale;
        double baseOffset = (configManager.getSubtitleHeightOffset() * npcScale) + poseAdjust;
        double subtitleOffset = baseOffset;
        double titleOffset = baseOffset + (configManager.getTitleHeightOffset() - configManager.getSubtitleHeightOffset());
        double titleItemOffset = baseOffset + (configManager.getTitleItemHeightOffset() - configManager.getSubtitleHeightOffset());

        Location titleLoc = animLoc.clone().add(0, titleOffset, 0);
        Location subtitleLoc = animLoc.clone().add(0, subtitleOffset, 0);
        Location titleItemLoc = animLoc.clone().add(0, titleItemOffset, 0);
        titleItemLoc.setYaw((Bukkit.getCurrentTick() * 4.5f) % 360.0f);
        titleItemLoc.setPitch(0.0f);

        Set<UUID> tracking = trackingPlayers.computeIfAbsent(npcKey.toLowerCase(), k -> ConcurrentHashMap.newKeySet());
        Set<UUID> trackingItem = trackingItemPlayers.computeIfAbsent(npcKey.toLowerCase(), k -> ConcurrentHashMap.newKeySet());
        Set<UUID> currentNearbyUuids = new HashSet<>();

        float normalTitleScale = (float) configManager.getTitleNormalScale();
        float hoverTitleScale = (float) configManager.getTitleHoverScale();
        float subScale = (float) configManager.getSubtitleScale();
        float itemScale = (float) configManager.getTitleItemScale();
        int interpTicks = configManager.getTitleInterpolationTicks();

        Component subComponent = parseText(subtitleText);

        for (Player p : nearbyPlayers) {
            UUID pUuid = p.getUniqueId();
            currentNearbyUuids.add(pUuid);

            boolean isAiming = aimingPlayerIds.contains(pUuid);
            float currentTitleScale = isAiming ? hoverTitleScale : normalTitleScale;
            // El background negro translúcido (0x40000000) en el título tanto en reposo como en selección
            int titleBg = 0x40000000;
            Component titleComponent = createTitleComponent(p, cleanName, isAiming);

            if (!tracking.contains(pUuid)) {
                // 1. Spawnea Capa Título (Background negro translúcido)
                PacketUtil.spawnTextDisplay(p, titleId, titleUuid, titleLoc, titleComponent, currentTitleScale, interpTicks, titleBg);

                // 2. Spawnea Capa Subtítulo (Background 0 = 100% transparente en ambas situaciones, tamaño 1.0)
                PacketUtil.spawnTextDisplay(p, subtitleId, subtitleUuid, subtitleLoc, subComponent, subScale, 1, 0);

                tracking.add(pUuid);
            } else {
                // Teleport sincronizado al eje Y de respiración en ambas capas
                PacketUtil.teleportTextDisplay(p, titleId, titleLoc);
                PacketUtil.teleportTextDisplay(p, subtitleId, subtitleLoc);
            }

            if (titleItemStack != null) {
                if (!trackingItem.contains(pUuid)) {
                    boolean isBedrock = isBedrockPlayer(p);
                    PacketUtil.spawnTitleItem(p, titleItemId, titleItemUuid, titleItemLoc, titleItemStack, itemScale, isBedrock);
                    trackingItem.add(pUuid);
                } else {
                    PacketUtil.teleportTitleItem(p, titleItemId, titleItemLoc);
                }
            } else if (trackingItem.remove(pUuid)) {
                PacketUtil.destroyTextDisplay(p, titleItemId);
            }
        }

        // Jugadores que salieron del rango -> Destruir todas las capas
        Iterator<UUID> it = tracking.iterator();
        while (it.hasNext()) {
            UUID trackedUuid = it.next();
            if (!currentNearbyUuids.contains(trackedUuid)) {
                Player p = Bukkit.getPlayer(trackedUuid);
                if (p != null && p.isOnline()) {
                    PacketUtil.destroyTextDisplay(p, titleId);
                    PacketUtil.destroyTextDisplay(p, subtitleId);
                }
                it.remove();
            }
        }

        Iterator<UUID> itemIt = trackingItem.iterator();
        while (itemIt.hasNext()) {
            UUID trackedUuid = itemIt.next();
            if (!currentNearbyUuids.contains(trackedUuid)) {
                Player p = Bukkit.getPlayer(trackedUuid);
                if (p != null && p.isOnline()) {
                    PacketUtil.destroyTextDisplay(p, titleItemId);
                }
                itemIt.remove();
            }
        }
    }

    /**
     * Notificación instantánea de cambio de hover (apuntar / desapuntar con cursor).
     * El título cambia entre escala normal (1.20) y hover (1.38) y color verde, manteniendo su fondo translúcido.
     */
    public void updateHover(Player player, Npc npc, String npcKey, boolean isAiming) {
        if (!configManager.isDisplayNamesEnabled()) return;

        int titleId = getOrCreateTitleEntityId(npcKey);
        Set<UUID> tracking = trackingPlayers.get(npcKey.toLowerCase());
        if (tracking == null || !tracking.contains(player.getUniqueId())) return;

        String cleanName = resolveCleanName(npc, npcKey);
        float scale = isAiming ? (float) configManager.getTitleHoverScale() : (float) configManager.getTitleNormalScale();
        int interpTicks = configManager.getTitleInterpolationTicks();
        Component text = createTitleComponent(player, cleanName, isAiming);

        PacketUtil.updateTextDisplay(player, titleId, text, scale, interpTicks, 0x40000000);
    }

    public Component createTitleComponent(Player player, String cleanName, boolean isAiming) {
        String strippedHex = cleanName.replaceAll("(?i)[&§]#[0-9a-f]{6}", "").replaceAll("<[^>]+>", "");
        String plain = ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', strippedHex));
        String format;
        if (isAiming) {
            if (configManager.isBedrockAdaptationEnabled() && isBedrockPlayer(player)) {
                format = configManager.getBedrockTitleHoverFormat();
            } else {
                format = configManager.getTitleHoverFormat();
            }
        } else {
            format = configManager.getTitleNormalFormat();
        }
        String raw = format.replace("%name%", plain);
        return parseText(raw);
    }

    public Component createTitleComponent(String cleanName, boolean isAiming) {
        return createTitleComponent(null, cleanName, isAiming);
    }

    private static Boolean floodgateAvailable = null;

    /**
     * Comprueba si el jugador proviene de Minecraft Bedrock (vía Floodgate API o prefijos).
     */
    public static boolean isBedrockPlayer(Player player) {
        if (player == null) return false;

        if (floodgateAvailable == null) {
            floodgateAvailable = Bukkit.getPluginManager().isPluginEnabled("floodgate");
        }

        if (floodgateAvailable) {
            try {
                return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());
            } catch (Throwable t) {
                floodgateAvailable = false;
            }
        }

        String name = player.getName();
        return name.startsWith(".") || name.startsWith("*");
    }

    /**
     * Parser universal robusto: soporta MiniMessage (<...>), códigos hex (&#RRGGBB / §#RRGGBB) y códigos clásicos (&a, &f, §a, etc.).
     */
    public static Component parseText(String raw) {
        if (raw == null || raw.isEmpty()) return Component.empty();

        // Si contiene tags de MiniMessage (<green>, <white>, <#FEEB00>, etc.) y no usa códigos hex legacy
        if (raw.contains("<") && raw.contains(">") && !raw.contains("&") && !raw.contains("§")) {
            try {
                return MiniMessage.miniMessage().deserialize(raw);
            } catch (Exception ignored) {
            }
        }

        // Normalizar hex tags (<#RRGGBB> y &#RRGGBB) al formato §#RRGGBB soportado por LEGACY_HEX_SERIALIZER
        String withHex = raw.replaceAll("(?i)<#([0-9a-f]{6})>", "§#$1")
                            .replaceAll("(?i)&#([0-9a-f]{6})", "§#$1");

        // Códigos estándar ampersand y sección
        String formatted = ChatColor.translateAlternateColorCodes('&', withHex);
        return LEGACY_HEX_SERIALIZER.deserialize(formatted);
    }

    public void removePlayer(UUID playerId) {
        Player p = Bukkit.getPlayer(playerId);
        for (Map.Entry<String, Set<UUID>> entry : trackingPlayers.entrySet()) {
            if (entry.getValue().remove(playerId)) {
                if (p != null && p.isOnline()) {
                    Integer titleId = npcTitleEntityIds.get(entry.getKey());
                    Integer subtitleId = npcSubtitleEntityIds.get(entry.getKey());
                    if (titleId != null) PacketUtil.destroyTextDisplay(p, titleId);
                    if (subtitleId != null) PacketUtil.destroyTextDisplay(p, subtitleId);
                }
            }
        }
        for (Map.Entry<String, Set<UUID>> entry : trackingItemPlayers.entrySet()) {
            if (entry.getValue().remove(playerId)) {
                if (p != null && p.isOnline()) {
                    Integer itemId = npcTitleItemEntityIds.get(entry.getKey());
                    if (itemId != null) PacketUtil.destroyTextDisplay(p, itemId);
                }
            }
        }
    }

    public void removeNpc(String npcKey) {
        Integer titleId = npcTitleEntityIds.remove(npcKey.toLowerCase());
        Integer subtitleId = npcSubtitleEntityIds.remove(npcKey.toLowerCase());
        Integer itemId = npcTitleItemEntityIds.remove(npcKey.toLowerCase());
        npcTitleUuids.remove(npcKey.toLowerCase());
        npcSubtitleUuids.remove(npcKey.toLowerCase());
        npcTitleItemUuids.remove(npcKey.toLowerCase());
        cachedOriginalNames.remove(npcKey.toLowerCase());
        scaleInitializedNpcs.remove(npcKey.toLowerCase());
        Set<UUID> tracking = trackingPlayers.remove(npcKey.toLowerCase());
        Set<UUID> trackingItem = trackingItemPlayers.remove(npcKey.toLowerCase());

        if (tracking != null) {
            for (UUID pUuid : tracking) {
                Player p = Bukkit.getPlayer(pUuid);
                if (p != null && p.isOnline()) {
                    if (titleId != null) PacketUtil.destroyTextDisplay(p, titleId);
                    if (subtitleId != null) PacketUtil.destroyTextDisplay(p, subtitleId);
                }
            }
        }
        if (trackingItem != null) {
            for (UUID pUuid : trackingItem) {
                Player p = Bukkit.getPlayer(pUuid);
                if (p != null && p.isOnline()) {
                    if (itemId != null) PacketUtil.destroyTextDisplay(p, itemId);
                }
            }
        }
    }

    public void destroyAll() {
        for (Map.Entry<String, Set<UUID>> entry : trackingPlayers.entrySet()) {
            Integer titleId = npcTitleEntityIds.get(entry.getKey());
            Integer subtitleId = npcSubtitleEntityIds.get(entry.getKey());
            for (UUID pUuid : entry.getValue()) {
                Player p = Bukkit.getPlayer(pUuid);
                if (p != null && p.isOnline()) {
                    if (titleId != null) PacketUtil.destroyTextDisplay(p, titleId);
                    if (subtitleId != null) PacketUtil.destroyTextDisplay(p, subtitleId);
                }
            }
        }
        for (Map.Entry<String, Set<UUID>> entry : trackingItemPlayers.entrySet()) {
            Integer itemId = npcTitleItemEntityIds.get(entry.getKey());
            for (UUID pUuid : entry.getValue()) {
                Player p = Bukkit.getPlayer(pUuid);
                if (p != null && p.isOnline()) {
                    if (itemId != null) PacketUtil.destroyTextDisplay(p, itemId);
                }
            }
        }
        trackingPlayers.clear();
        trackingItemPlayers.clear();
        npcTitleEntityIds.clear();
        npcSubtitleEntityIds.clear();
        npcTitleItemEntityIds.clear();
        npcTitleUuids.clear();
        npcSubtitleUuids.clear();
        npcTitleItemUuids.clear();
        cachedOriginalNames.clear();
        scaleInitializedNpcs.clear();
        resolvedItemCache.clear();
    }

    public static double resolvePoseHeightAdjustment(Npc npc) {
        if (npc == null || npc.getData() == null || npc.getData().getAttributes() == null) {
            return 0.0;
        }
        for (Map.Entry<de.oliver.fancynpcs.api.NpcAttribute, String> e : npc.getData().getAttributes().entrySet()) {
            if (e.getKey() != null && "pose".equalsIgnoreCase(e.getKey().getName()) && e.getValue() != null) {
                return switch (e.getValue().toLowerCase()) {
                    case "sitting" -> -0.55;
                    case "sleeping" -> -1.30;
                    case "crouching", "sneaking" -> -0.30;
                    case "swimming" -> -1.10;
                    default -> 0.0;
                };
            }
        }
        return 0.0;
    }
}
