package com.thunderstudios.cosmetics.modules.glow;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor de Auras (Scoreboard Teams + setGlowing) mejorado desde FancyGlow.
 * Soporta 16 colores base + modos animados (rainbow, flashing) y mundos bloqueados.
 */
public class GlowManager {

    private final ThunderCosmeticsPlugin plugin;
    private volatile Map<String, AuraModel> registeredAuras = Collections.emptyMap();
    private final Map<UUID, String> activeGlows = new ConcurrentHashMap<>();
    private final Map<UUID, String> currentAnimatedColor = new ConcurrentHashMap<>();
    private final Map<String, UUID> nameToUuid = new ConcurrentHashMap<>();
    private volatile Set<String> disabledWorlds = Collections.emptySet();
    private GlowPacketHook packetHook;
    private BukkitTask animationTask;
    private int animTick = 0;

    private static final List<String> RAINBOW_SEQUENCE = List.of(
            "red", "gold", "yellow", "green", "aqua", "blue", "light_purple"
    );

    public GlowManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void setPacketHook(GlowPacketHook packetHook) {
        this.packetHook = packetHook;
    }

    public void loadAuras() {
        Map<String, AuraModel> loadedAuras = new LinkedHashMap<>();
        Set<String> loadedDisabled = new HashSet<>();

        File file = new File(plugin.getDataFolder(), "glows/glows.yml");
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("glows/glows.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String w : config.getStringList("disabled-worlds")) {
            loadedDisabled.add(w.toLowerCase());
        }

        ConfigurationSection section = config.getConfigurationSection("glows");
        if (section == null) {
            section = config.getConfigurationSection("auras");
        }
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String name = section.getString(key + ".name", key);
                String perm = section.getString(key + ".permission", "thundercosmetics.glow." + key.toLowerCase());
                String hex = section.getString(key + ".potion-color", "#FFFFFF");
                CosmeticQuality quality = CosmeticQuality.fromString(section.getString(key + ".quality", "SUPER"));
                List<String> desc = section.getStringList(key + ".description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Envuelve tu silueta con un brillo", "&7luminoso visible para todos.");
                }
                boolean animated = key.equalsIgnoreCase("rainbow") || key.equalsIgnoreCase("flashing")
                        || section.getBoolean(key + ".animated", false);

                Color potionColor = parseHexColor(hex);
                loadedAuras.put(key.toLowerCase(), new AuraModel(key.toLowerCase(), name, perm, potionColor, quality, desc, animated));
            }
        }

        this.registeredAuras = Collections.unmodifiableMap(loadedAuras);
        this.disabledWorlds = Collections.unmodifiableSet(loadedDisabled);

        startAnimationTask();
        plugin.getLogger().info("Cargados " + registeredAuras.size() + " glows cosmeticos.");
    }

    private boolean isVanished(Player player) {
        for (org.bukkit.metadata.MetadataValue meta : player.getMetadata("vanished")) {
            if (meta.asBoolean()) return true;
        }
        return false;
    }

    private void startAnimationTask() {
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }
        animationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (activeGlows.isEmpty()) return;
            animTick++;
            boolean rainbowStep = (animTick % 2) == 0;
            String rainbowColor = RAINBOW_SEQUENCE.get((animTick / 2) % RAINBOW_SEQUENCE.size());
            boolean flashOn = rainbowStep;

            for (Map.Entry<UUID, String> entry : activeGlows.entrySet()) {
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player == null || !player.isOnline()) continue;

                // Ocultar también glows estáticos en invisibilidad, vanish, spectator o mundos deshabilitados
                if (player.isInvisible() || isVanished(player)
                        || player.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || isWorldDisabled(player.getWorld().getName())) {
                    if (player.isGlowing()) player.setGlowing(false);
                    continue;
                }

                String mode = entry.getValue();
                if (mode.equals("rainbow")) {
                    if (!player.isGlowing()) player.setGlowing(true);
                    if (rainbowStep) {
                        currentAnimatedColor.put(entry.getKey(), rainbowColor);
                        applyTeamVisual(player, rainbowColor);
                    }
                } else if (mode.equals("flashing")) {
                    player.setGlowing(flashOn);
                } else {
                    if (!player.isGlowing()) player.setGlowing(true);
                }
            }
        }, 10L, 10L);
    }

    public void shutdown() {
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }
        cleanupTeams();
    }

    public boolean isWorldDisabled(String worldName) {
        return worldName != null && disabledWorlds.contains(worldName.toLowerCase());
    }

    public Collection<AuraModel> getAllAuras() {
        return Collections.unmodifiableCollection(registeredAuras.values());
    }

    public AuraModel getAura(String id) {
        if (id == null) return null;
        return registeredAuras.get(normalize(id));
    }

    public boolean isValidColor(String color) {
        return getAura(color) != null;
    }

    public boolean hasPermission(Player player, String colorName) {
        if (player.hasPermission("thundercosmetics.admin") || player.isOp()) return true;
        if (player.hasPermission("fancyglow.all_colors")
                || player.hasPermission("thundercosmetics.glow.*")
                || player.hasPermission("thundercosmetics.aura.*")) {
            return true;
        }
        String norm = normalize(colorName);
        AuraModel model = getAura(norm);
        if (model != null && player.hasPermission(model.getPermission())) return true;
        return player.hasPermission("thundercosmetics.aura." + norm) ||
               player.hasPermission("thundercosmetics.glow." + norm) ||
               player.hasPermission("fancyglow." + norm);
    }

    public void registerOnlinePlayer(Player player) {
        if (player != null) {
            nameToUuid.put(player.getName(), player.getUniqueId());
        }
    }

    public UUID getUuidByName(String playerName) {
        return playerName == null ? null : nameToUuid.get(playerName);
    }

    private void applyTeamVisual(Player player, String colorName) {
        if (packetHook != null && packetHook.hasExternalTeam(player.getName())) {
            removeScoreboardTeamGlow(player);
            packetHook.pushTeamColorUpdate(player, ColorUtil.parseNamedColor(colorName));
        } else {
            setScoreboardTeamGlow(player, colorName);
            if (packetHook != null) {
                packetHook.pushTeamColorUpdate(player, ColorUtil.parseNamedColor(colorName));
            }
        }
    }

    public boolean applyGlow(Player player, String colorName) {
        return applyGlow(player, colorName, false);
    }

    public boolean applyGlow(Player player, String colorName, boolean bypassPermission) {
        String norm = normalize(colorName);
        if (!isValidColor(norm) || (!bypassPermission && !hasPermission(player, norm))) {
            return false;
        }
        if (isWorldDisabled(player.getWorld().getName())) {
            return false;
        }

        nameToUuid.put(player.getName(), player.getUniqueId());
        String effective = norm.equals("rainbow")
                ? RAINBOW_SEQUENCE.get(0)
                : (norm.equals("flashing") ? "white" : norm);
        currentAnimatedColor.put(player.getUniqueId(), effective);
        activeGlows.put(player.getUniqueId(), norm);

        applyTeamVisual(player, effective);
        player.setGlowing(true);

        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveGlowColor(norm);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
        return true;
    }

    public void removeGlow(Player player) {
        player.setGlowing(false);
        removeScoreboardTeamGlow(player);
        activeGlows.remove(player.getUniqueId());
        currentAnimatedColor.remove(player.getUniqueId());
        if (packetHook != null) {
            packetHook.pushTeamColorUpdate(player, null);
        }

        PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(player.getUniqueId());
        if (profile != null) {
            profile.setActiveGlowColor(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }
    }

    /**
     * Limpia el estado visual del jugador al desconectarse SIN borrar su aura guardada en DB.
     */
    public void cleanupOnQuit(Player player) {
        player.setGlowing(false);
        removeScoreboardTeamGlow(player);
        activeGlows.remove(player.getUniqueId());
        currentAnimatedColor.remove(player.getUniqueId());
        nameToUuid.remove(player.getName());
        if (packetHook != null) {
            packetHook.removePlayer(player.getName());
        }
    }

    public void restorePlayerGlow(Player player) {
        nameToUuid.put(player.getName(), player.getUniqueId());
        String color = activeGlows.get(player.getUniqueId());
        if (color == null) return;
        if (isWorldDisabled(player.getWorld().getName())) {
            player.setGlowing(false);
            removeScoreboardTeamGlow(player);
            return;
        }
        if (isValidColor(color)) {
            String teamColor = color.equals("rainbow") ? RAINBOW_SEQUENCE.get(0)
                    : (color.equals("flashing") ? "white" : color);
            currentAnimatedColor.put(player.getUniqueId(), teamColor);
            applyTeamVisual(player, teamColor);
            player.setGlowing(true);
        }
    }

    public String resolveEffectiveColor(UUID uuid, String active) {
        if ("rainbow".equals(active)) {
            return currentAnimatedColor.getOrDefault(uuid, RAINBOW_SEQUENCE.get(0));
        }
        if ("flashing".equals(active)) {
            return "white";
        }
        return active;
    }

    private void setScoreboardTeamGlow(Player player, String colorName) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = "tcg_" + colorName;
        if (teamName.length() > 16) {
            teamName = teamName.substring(0, 16);
        }

        Team current = scoreboard.getEntryTeam(player.getName());
        if (current != null && current.getName().equals(teamName)) {
            return;
        }
        if (current != null && current.getName().startsWith("tcg_")) {
            current.removeEntry(player.getName());
        }

        Team team = scoreboard.getTeam(teamName);
        if (team == null) {
            team = scoreboard.registerNewTeam(teamName);
        }
        NamedTextColor nColor = ColorUtil.parseNamedColor(colorName);
        team.color(nColor);
        team.addEntry(player.getName());
    }

    private void removeScoreboardTeamGlow(Player player) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team team : scoreboard.getTeams()) {
            if (team.getName().startsWith("tcg_") && team.hasEntry(player.getName())) {
                team.removeEntry(player.getName());
            }
        }
    }

    public void setCachedGlow(UUID uuid, String color) {
        if (color == null || color.isEmpty()) {
            activeGlows.remove(uuid);
        } else {
            activeGlows.put(uuid, normalize(color));
        }
    }

    public void removePlayer(UUID uuid) {
        activeGlows.remove(uuid);
        currentAnimatedColor.remove(uuid);
    }

    public String getActiveGlow(UUID uuid) {
        return activeGlows.get(uuid);
    }

    public boolean isGlowing(UUID uuid) {
        return activeGlows.containsKey(uuid);
    }

    public void cleanupTeams() {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team team : new HashSet<>(scoreboard.getTeams())) {
            if (team.getName().startsWith("tcg_")) {
                team.unregister();
            }
        }
    }

    private String normalize(String input) {
        return input == null ? "" : input.toLowerCase().replace("-", "_").trim();
    }

    private Color parseHexColor(String hex) {
        try {
            String clean = hex.replace("#", "").trim();
            int rgb = Integer.parseInt(clean, 16);
            return Color.fromRGB(rgb);
        } catch (Exception e) {
            return Color.WHITE;
        }
    }
}
