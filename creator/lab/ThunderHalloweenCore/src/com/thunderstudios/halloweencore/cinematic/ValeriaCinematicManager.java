package com.thunderstudios.halloweencore.cinematic;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.BedrockCompat;
import com.thunderstudios.halloweencore.util.ColorUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class ValeriaCinematicManager {

    /**
     * Representa una línea de diálogo que se escribe letra por letra en el ActionBar
     * con sonido tick-tick y un sonido de roleplay al iniciar la frase.
     */
    private static class DialoguePart {
        final String rawText;
        final String soundName;
        final float soundVolume;
        final float soundPitch;
        final String secondarySoundName;
        final float secondaryVolume;
        final float secondaryPitch;
        final int holdTicks;

        DialoguePart(String rawText,
                     String soundName, float soundVolume, float soundPitch,
                     String secondarySoundName, float secondaryVolume, float secondaryPitch,
                     int holdTicks) {
            this.rawText = rawText;
            this.soundName = soundName;
            this.soundVolume = soundVolume;
            this.soundPitch = soundPitch;
            this.secondarySoundName = secondarySoundName;
            this.secondaryVolume = secondaryVolume;
            this.secondaryPitch = secondaryPitch;
            this.holdTicks = Math.max(20, holdTicks);
        }
    }

    /**
     * Representa un plano de cámara de la cinemática posterior al diálogo inicial.
     */
    private static class ShotDef {
        final String key;
        final String worldName;
        final int durationTicks;
        final double startX, startY, startZ;
        final float startYaw, startPitch;
        final double endX, endY, endZ;
        final float endYaw, endPitch;
        final String title;
        final String subtitle;
        final String actionbarLine;
        final String roleplaySound;
        final float roleplayPitch;

        ShotDef(String key, String worldName, int durationTicks,
                double startX, double startY, double startZ, float startYaw, float startPitch,
                double endX, double endY, double endZ, float endYaw, float endPitch,
                String title, String subtitle, String actionbarLine,
                String roleplaySound, float roleplayPitch) {
            this.key = key;
            this.worldName = worldName;
            this.durationTicks = Math.max(40, durationTicks);
            this.startX = startX;
            this.startY = startY;
            this.startZ = startZ;
            this.startYaw = startYaw;
            this.startPitch = startPitch;
            this.endX = endX;
            this.endY = endY;
            this.endZ = endZ;
            this.endYaw = endYaw;
            this.endPitch = endPitch;
            this.title = title;
            this.subtitle = subtitle;
            this.actionbarLine = actionbarLine;
            this.roleplaySound = roleplaySound;
            this.roleplayPitch = roleplayPitch;
        }
    }

    private static class ActiveCinematic {
        final UUID playerUuid;
        final Location originalLocation;
        final GameMode originalGameMode;
        final boolean originalAllowFlight;
        final boolean originalFlying;
        final boolean originalInvulnerable;
        final boolean openMenuOnFinish;
        BukkitTask task;

        ActiveCinematic(Player p, boolean openMenuOnFinish) {
            this.playerUuid = p.getUniqueId();
            this.originalLocation = p.getLocation().clone();
            this.originalGameMode = p.getGameMode();
            this.originalAllowFlight = p.getAllowFlight();
            this.originalFlying = p.isFlying();
            this.originalInvulnerable = p.isInvulnerable();
            this.openMenuOnFinish = openMenuOnFinish;
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final Map<UUID, ActiveCinematic> activeSessions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> npcInteractCooldown = new ConcurrentHashMap<>();

    public ValeriaCinematicManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isInCinematic(UUID uuid) {
        return activeSessions.containsKey(uuid);
    }

    public void handleValeriaInteract(Player player) {
        long now = System.currentTimeMillis();
        long last = npcInteractCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 750L) return;
        npcInteractCooldown.put(player.getUniqueId(), now);

        if (isInCinematic(player.getUniqueId())) {
            return;
        }

        HalloweenDatabase.PlayerStats stats = plugin.getDatabase().getOrCreateStats(player.getUniqueId(), player.getName());
        if (!stats.valeriaIntroSeen && plugin.getConfig().getBoolean("valeria.cinematic.enabled", true)) {
            stats.valeriaIntroSeen = true;
            plugin.getDatabase().savePlayerAsync(stats);
            startCinematic(player, true);
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8f, 1.2f);
            plugin.getGuiManager().openMainMenu(player);
        }
    }

    public void startCinematic(Player player, boolean openMenuOnFinish) {
        stopCinematic(player, false);

        final Location valeriaLookLoc = loadValeriaLookLocation(player);
        final List<DialoguePart> dialogueParts = loadDialogueParts();
        final boolean tourEnabled = plugin.getConfig().getBoolean("valeria.cinematic.tour-enabled", true);
        final List<ShotDef> tourShots = tourEnabled ? loadTourShots() : Collections.emptyList();
        final int charsPerTick = Math.max(1, plugin.getConfig().getInt("valeria.dialogue.chars-per-tick", 1));
        final boolean isBedrock = BedrockCompat.isBedrock(player);
        final Component headPrefix = isBedrock ? Component.empty() : resolveValeriaHeadPrefix();

        ActiveCinematic session = new ActiveCinematic(player, openMenuOnFinish);
        activeSessions.put(player.getUniqueId(), session);

        player.closeInventory();
        player.setInvulnerable(true);
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(valeriaLookLoc);

        // Pre-colorear las partes del diálogo inicial reemplazando %player%
        final List<String> coloredDialogueTexts = new ArrayList<>(dialogueParts.size());
        final List<Integer> dialogueVisibleLengths = new ArrayList<>(dialogueParts.size());
        for (DialoguePart part : dialogueParts) {
            String colored = ColorUtil.color(part.rawText
                    .replace("%player%", player.getName())
                    .replace("%player_name%", player.getName()));
            coloredDialogueTexts.add(colored);
            dialogueVisibleLengths.add(ColorUtil.countVisibleChars(colored));
        }

        session.task = new BukkitRunnable() {
            // Fase 0 = Diálogo Inicial mirando únicamente a Valeria
            // Fase 1 = Recorrido de cámaras por los puntos del evento (zonas, boss, caja)
            int phase = dialogueParts.isEmpty() ? 1 : 0;

            // Estado de Fase 0 (Diálogo de Valeria en ActionBar)
            int partIndex = 0;
            int tickInPart = 0;

            // Estado de Fase 1 (Planos de cámara)
            int shotIndex = 0;
            int tickInShot = 0;
            String currentShotColoredActionbar = "";
            int currentShotVisibleLen = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    stopCinematic(player, false);
                    cancel();
                    return;
                }

                // =============================================================
                // FASE 0: DIÁLOGO INICIAL MIRANDO ÚNICAMENTE A VALERIA
                // =============================================================
                if (phase == 0) {
                    if (partIndex >= dialogueParts.size()) {
                        if (tourShots.isEmpty()) {
                            stopCinematic(player, session.openMenuOnFinish);
                            cancel();
                            return;
                        }
                        phase = 1;
                        shotIndex = 0;
                        tickInShot = 0;
                        return;
                    }

                    // Mantener al jugador mirando fijamente a Valeria sin moverse de ahí
                    Location pLoc = player.getLocation();
                    if (!isBedrock
                            || !pLoc.getWorld().equals(valeriaLookLoc.getWorld())
                            || pLoc.distanceSquared(valeriaLookLoc) > 0.01
                            || Math.abs(pLoc.getYaw() - valeriaLookLoc.getYaw()) > 1.5f
                            || Math.abs(pLoc.getPitch() - valeriaLookLoc.getPitch()) > 1.5f) {
                        player.teleport(valeriaLookLoc);
                    }

                    DialoguePart part = dialogueParts.get(partIndex);
                    String fullColored = coloredDialogueTexts.get(partIndex);
                    int totalChars = dialogueVisibleLengths.get(partIndex);
                    int typingTicks = (int) Math.ceil((double) totalChars / (double) charsPerTick);
                    int totalPartTicks = typingTicks + part.holdTicks;

                    // Al empezar la parte del diálogo, reproducir sonidos de roleplay
                    if (tickInPart == 0) {
                        playSafeSound(player, part.soundName, part.soundVolume, part.soundPitch);
                        playSafeSound(player, part.secondarySoundName, part.secondaryVolume, part.secondaryPitch);
                    }

                    int revealedChars = Math.min(totalChars, (tickInPart + 1) * charsPerTick);
                    boolean stillTyping = revealedChars < totalChars;

                    String sliced = ColorUtil.typewriterSlice(fullColored, revealedChars);
                    String cursor = stillTyping ? ColorUtil.color(isBedrock ? "&7|" : "&7▌") : "";
                    String out = isBedrock ? BedrockCompat.sanitize(sliced + cursor) : (sliced + cursor);
                    player.sendActionBar(headPrefix.append(ColorUtil.component(out)));

                    // Sonido tick-tick mientras aparecen las letras en el ActionBar
                    if (stillTyping && (tickInPart % 2 == 0)) {
                        playTickSound(player);
                    }

                    tickInPart++;
                    if (tickInPart >= totalPartTicks) {
                        partIndex++;
                        tickInPart = 0;
                    }
                    return;
                }

                // =============================================================
                // FASE 1: PLANOS DE CINEMÁTICA DE LOS PUNTOS DEL EVENTO
                // =============================================================
                if (shotIndex >= tourShots.size()) {
                    stopCinematic(player, session.openMenuOnFinish);
                    cancel();
                    return;
                }

                ShotDef shot = tourShots.get(shotIndex);
                World shotWorld = Bukkit.getWorld(shot.worldName);
                if (shotWorld == null) {
                    shotWorld = player.getWorld();
                }

                if (tickInShot == 0) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 10, 0, false, false, false));
                    playSafeSound(player, shot.roleplaySound, 0.9f, shot.roleplayPitch);
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 0.95f);

                    if ((shot.title != null && !shot.title.isEmpty()) || (shot.subtitle != null && !shot.subtitle.isEmpty())) {
                        Title.Times times = Title.Times.times(
                                Duration.ofMillis(200),
                                Duration.ofMillis(Math.max(500L, (shot.durationTicks * 50L) - 450L)),
                                Duration.ofMillis(250)
                        );
                        player.showTitle(Title.title(
                                BedrockCompat.componentFor(player, shot.title),
                                BedrockCompat.componentFor(player, shot.subtitle),
                                times
                        ));
                    }

                    currentShotColoredActionbar = ColorUtil.color(shot.actionbarLine
                            .replace("%player%", player.getName())
                            .replace("%player_name%", player.getName()));
                    currentShotVisibleLen = ColorUtil.countVisibleChars(currentShotColoredActionbar);
                }

                int minTextTicks = currentShotVisibleLen > 0
                        ? ((int) Math.ceil((double) currentShotVisibleLen / (double) charsPerTick) + 45)
                        : 0;
                int effectiveDuration = Math.max(1, Math.max(shot.durationTicks, minTextTicks));

                // Movimiento suave de cámara
                double t = (double) tickInShot / (double) effectiveDuration;
                double smooth = easeInOutCubic(t);

                double cx = lerp(shot.startX, shot.endX, smooth);
                double cy = lerp(shot.startY, shot.endY, smooth);
                double cz = lerp(shot.startZ, shot.endZ, smooth);
                float cyaw = lerpAngle(shot.startYaw, shot.endYaw, (float) smooth);
                float cpitch = (float) lerp(shot.startPitch, shot.endPitch, smooth);

                Location camLoc = new Location(shotWorld, cx, cy, cz, cyaw, cpitch);
                player.teleport(camLoc);

                // Efecto máquina de escribir en el ActionBar también durante cada plano
                if (currentShotVisibleLen > 0) {
                    int revealed = Math.min(currentShotVisibleLen, (tickInShot + 1) * charsPerTick);
                    boolean typing = revealed < currentShotVisibleLen;
                    String slice = ColorUtil.typewriterSlice(currentShotColoredActionbar, revealed);
                    String cursor = typing ? ColorUtil.color(isBedrock ? "&7|" : "&7▌") : "";
                    String out = isBedrock ? BedrockCompat.sanitize(slice + cursor) : (slice + cursor);
                    player.sendActionBar(headPrefix.append(ColorUtil.component(out)));
                    if (typing && (tickInShot % 2 == 0)) {
                        playTickSound(player);
                    }
                }

                tickInShot++;
                if (tickInShot >= effectiveDuration) {
                    shotIndex++;
                    tickInShot = 0;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private Component resolveValeriaHeadPrefix() {
        if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            try {
                var npc = de.oliver.fancynpcs.api.FancyNpcsPlugin.get().getNpcManager().getNpc("Valeria");
                if (npc != null && npc.getData() != null && npc.getData().getSkinData() != null) {
                    String texVal = npc.getData().getSkinData().getTextureValue();
                    String texSig = npc.getData().getSkinData().getTextureSignature();
                    if (texVal != null && !texVal.isEmpty()) {
                        Class<?> objContentsCls = Class.forName("net.kyori.adventure.text.object.ObjectContents");
                        Class<?> headCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents");
                        Class<?> propCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$ProfileProperty");

                        Object prop = (texSig != null && !texSig.isEmpty())
                                ? headCls.getMethod("property", String.class, String.class, String.class).invoke(null, "textures", texVal, texSig)
                                : headCls.getMethod("property", String.class, String.class).invoke(null, "textures", texVal);

                        Object builder = objContentsCls.getMethod("playerHead").invoke(null);
                        Class<?> builderCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$Builder");
                        builderCls.getMethod("profileProperty", propCls).invoke(builder, prop);
                        builderCls.getMethod("hat", boolean.class).invoke(builder, true);
                        Object builtHead = builderCls.getMethod("build").invoke(builder);

                        Component headComp = (Component) Component.class.getMethod("object", objContentsCls).invoke(null, builtHead);
                        return headComp.append(Component.text(" "));
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("[ThunderHalloweenCore] No se pudo construir cabeza de Valeria: " + t.getMessage());
            }
        }
        return Component.empty();
    }

    private void playTickSound(Player player) {
        float jitter = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.14f;
        player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.45f, 1.75f + jitter);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.25f, 1.90f + jitter);
    }

    private void playSafeSound(Player player, String soundName, float volume, float pitch) {
        if (soundName == null || soundName.isBlank()) return;
        try {
            Sound s = Sound.valueOf(soundName.trim().toUpperCase(Locale.ROOT));
            player.playSound(player.getLocation(), s, volume, pitch);
        } catch (IllegalArgumentException ignored) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, volume, pitch);
        }
    }

    public void stopCinematic(Player player, boolean triggerMenu) {
        if (player == null) return;
        ActiveCinematic session = activeSessions.remove(player.getUniqueId());
        if (session == null) return;

        if (session.task != null) {
            session.task.cancel();
        }

        if (player.isOnline()) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
            Location returnLoc = loadReturnLocation(session.originalLocation);
            player.teleport(returnLoc);
            player.setGameMode(session.originalGameMode);
            player.setAllowFlight(session.originalAllowFlight);
            player.setFlying(session.originalFlying);
            player.setInvulnerable(session.originalInvulnerable);
            player.sendActionBar(ColorUtil.component(""));
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.85f, 1.15f);

            if (triggerMenu) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        plugin.getGuiManager().openMainMenu(player);
                    }
                }, 4L);
            }
        }
    }

    public void shutdownAll() {
        for (UUID uuid : new ArrayList<>(activeSessions.keySet())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                stopCinematic(p, false);
            } else {
                ActiveCinematic s = activeSessions.remove(uuid);
                if (s != null && s.task != null) s.task.cancel();
            }
        }
    }

    // =========================================================================
    // CONFIGURACIÓN IN-GAME DE PUNTOS DE CINEMÁTICA (/halloween setpoint ...)
    // =========================================================================

    /**
     * Guarda un punto de cinemática o evento directamente desde la posición y vista del jugador.
     *
     * @param pointType "npc", "zonas", "boss", "caja", "retorno", "bossspawn"
     * @param mode      "auto" (paneo suave hacia adelante), "fijo" (estático), "start", "end"
     * @param loc       Ubicación actual del jugador
     */
    public String savePointFromPlayer(String pointType, String mode, Location loc) {
        String key = pointType.toLowerCase(Locale.ROOT);
        String worldName = loc.getWorld() != null ? loc.getWorld().getName() : "Builds";
        double x = round2(loc.getX());
        double y = round2(loc.getY());
        double z = round2(loc.getZ());
        float yaw = round1(loc.getYaw());
        float pitch = round1(loc.getPitch());

        switch (key) {
            case "npc", "valeria" -> {
                String base = "valeria.cinematic.npc-view";
                plugin.getConfig().set(base + ".world", worldName);
                plugin.getConfig().set(base + ".x", x);
                plugin.getConfig().set(base + ".y", y);
                plugin.getConfig().set(base + ".z", z);
                plugin.getConfig().set(base + ".yaw", yaw);
                plugin.getConfig().set(base + ".pitch", pitch);
                plugin.saveConfig();
                return "Punto de vista a &6Valeria (NPC) &aguardado en &f" + worldName + " (" + x + ", " + y + ", " + z + " | yaw=" + yaw + ", pitch=" + pitch + ")";
            }
            case "retorno", "return", "salida" -> {
                String base = "valeria.cinematic.return-location";
                plugin.getConfig().set(base + ".world", worldName);
                plugin.getConfig().set(base + ".x", x);
                plugin.getConfig().set(base + ".y", y);
                plugin.getConfig().set(base + ".z", z);
                plugin.getConfig().set(base + ".yaw", yaw);
                plugin.getConfig().set(base + ".pitch", pitch);
                plugin.saveConfig();
                return "Punto de &6Retorno tras cinemática &aguardado en &f" + worldName + " (" + x + ", " + y + ", " + z + ")";
            }
            case "bossspawn", "spawnjefe" -> {
                String base = "hourly-boss.spawn-location";
                plugin.getConfig().set(base + ".world", worldName);
                plugin.getConfig().set(base + ".x", x);
                plugin.getConfig().set(base + ".y", y);
                plugin.getConfig().set(base + ".z", z);
                plugin.getConfig().set(base + ".yaw", yaw);
                plugin.getConfig().set(base + ".pitch", pitch);
                plugin.saveConfig();
                return "Punto de &6Aparición del Jefe Horario &aguardado en &f" + worldName + " (" + x + ", " + y + ", " + z + ")";
            }
            case "zonas", "mobs", "cofres", "boss", "jefe", "caja", "crate", "llave" -> {
                String shotKey = switch (key) {
                    case "zonas", "mobs", "cofres" -> "zonas";
                    case "boss", "jefe" -> "boss";
                    default -> "caja";
                };
                String base = "valeria.cinematic.shots." + shotKey;
                plugin.getConfig().set(base + ".world", worldName);

                String m = (mode == null) ? "auto" : mode.toLowerCase(Locale.ROOT);
                if (m.equals("start") || m.equals("inicio")) {
                    plugin.getConfig().set(base + ".start.x", x);
                    plugin.getConfig().set(base + ".start.y", y);
                    plugin.getConfig().set(base + ".start.z", z);
                    plugin.getConfig().set(base + ".start.yaw", yaw);
                    plugin.getConfig().set(base + ".start.pitch", pitch);
                    plugin.saveConfig();
                    return "Inicio de cámara (&estart&a) para &6" + shotKey.toUpperCase() + " &aguardado en &f(" + x + ", " + y + ", " + z + ")";
                } else if (m.equals("end") || m.equals("fin")) {
                    plugin.getConfig().set(base + ".end.x", x);
                    plugin.getConfig().set(base + ".end.y", y);
                    plugin.getConfig().set(base + ".end.z", z);
                    plugin.getConfig().set(base + ".end.yaw", yaw);
                    plugin.getConfig().set(base + ".end.pitch", pitch);
                    plugin.saveConfig();
                    return "Final de cámara (&eend&a) para &6" + shotKey.toUpperCase() + " &aguardado en &f(" + x + ", " + y + ", " + z + ")";
                } else if (m.equals("fijo") || m.equals("static")) {
                    plugin.getConfig().set(base + ".start.x", x);
                    plugin.getConfig().set(base + ".start.y", y);
                    plugin.getConfig().set(base + ".start.z", z);
                    plugin.getConfig().set(base + ".start.yaw", yaw);
                    plugin.getConfig().set(base + ".start.pitch", pitch);
                    plugin.getConfig().set(base + ".end.x", x);
                    plugin.getConfig().set(base + ".end.y", y);
                    plugin.getConfig().set(base + ".end.z", z);
                    plugin.getConfig().set(base + ".end.yaw", yaw);
                    plugin.getConfig().set(base + ".end.pitch", pitch);
                    plugin.saveConfig();
                    return "Plano fijo para &6" + shotKey.toUpperCase() + " &aguardado en &f(" + x + ", " + y + ", " + z + ")";
                } else {
                    // Modo "auto": inicia en tu posición actual y avanza 1.2 bloques suavemente en la dirección a la que miras
                    Vector dir = loc.getDirection().normalize().multiply(1.2);
                    double ex = round2(x + dir.getX());
                    double ey = round2(y + dir.getY());
                    double ez = round2(z + dir.getZ());

                    plugin.getConfig().set(base + ".start.x", x);
                    plugin.getConfig().set(base + ".start.y", y);
                    plugin.getConfig().set(base + ".start.z", z);
                    plugin.getConfig().set(base + ".start.yaw", yaw);
                    plugin.getConfig().set(base + ".start.pitch", pitch);
                    plugin.getConfig().set(base + ".end.x", ex);
                    plugin.getConfig().set(base + ".end.y", ey);
                    plugin.getConfig().set(base + ".end.z", ez);
                    plugin.getConfig().set(base + ".end.yaw", yaw);
                    plugin.getConfig().set(base + ".end.pitch", pitch);
                    plugin.saveConfig();
                    return "Plano cinemático para &6" + shotKey.toUpperCase() + " &aguardado en &f" + worldName + " (" + x + ", " + y + ", " + z + ")";
                }
            }
            default -> {
                return null;
            }
        }
    }

    private Location loadValeriaLookLocation(Player fallbackPlayer) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("valeria.cinematic.npc-view");
        if (sec != null) {
            String wName = sec.getString("world", "Builds");
            World w = Bukkit.getWorld(wName);
            if (w == null) w = fallbackPlayer.getWorld();
            return new Location(
                    w,
                    sec.getDouble("x", -1026.5),
                    sec.getDouble("y", 130.2),
                    sec.getDouble("z", 1009.5),
                    (float) sec.getDouble("yaw", 90.0),
                    (float) sec.getDouble("pitch", 4.0)
            );
        }
        return fallbackPlayer.getLocation().clone();
    }

    private Location loadReturnLocation(Location fallback) {
        if (!plugin.getConfig().getBoolean("valeria.cinematic.use-custom-return-location", false)) {
            return fallback;
        }
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("valeria.cinematic.return-location");
        if (sec == null) return fallback;
        String wName = sec.getString("world", fallback.getWorld().getName());
        World w = Bukkit.getWorld(wName);
        if (w == null) return fallback;
        return new Location(
                w,
                sec.getDouble("x", fallback.getX()),
                sec.getDouble("y", fallback.getY()),
                sec.getDouble("z", fallback.getZ()),
                (float) sec.getDouble("yaw", fallback.getYaw()),
                (float) sec.getDouble("pitch", fallback.getPitch())
        );
    }

    private List<DialoguePart> loadDialogueParts() {
        List<DialoguePart> list = new ArrayList<>();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("valeria.dialogue.parts");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                ConfigurationSection p = sec.getConfigurationSection(key);
                if (p == null) continue;
                String text = p.getString("text", "");
                if (text.isEmpty()) continue;
                String s1 = p.getString("sound", "ENTITY_VILLAGER_AMBIENT");
                float v1 = (float) p.getDouble("volume", 0.85);
                float pt1 = (float) p.getDouble("pitch", 1.25);
                String s2 = p.getString("secondary-sound", "");
                float v2 = (float) p.getDouble("secondary-volume", 0.6);
                float pt2 = (float) p.getDouble("secondary-pitch", 1.0);
                int hold = p.getInt("hold-ticks", 45);
                list.add(new DialoguePart(text, s1, v1, pt1, s2, v2, pt2, hold));
            }
        }
        return list;
    }

    private List<ShotDef> loadTourShots() {
        List<ShotDef> list = new ArrayList<>();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("valeria.cinematic.shots");
        if (sec == null) return list;

        String defaultWorld = plugin.getConfig().getString("valeria.cinematic.world", "Builds");

        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            if (!s.getBoolean("enabled", true)) continue;

            String wName = s.getString("world", defaultWorld);
            int dur = s.getInt("duration-ticks", 95);
            double sx = s.getDouble("start.x");
            double sy = s.getDouble("start.y");
            double sz = s.getDouble("start.z");
            float syaw = (float) s.getDouble("start.yaw");
            float spitch = (float) s.getDouble("start.pitch");

            double ex = s.getDouble("end.x", sx);
            double ey = s.getDouble("end.y", sy);
            double ez = s.getDouble("end.z", sz);
            float eyaw = (float) s.getDouble("end.yaw", syaw);
            float epitch = (float) s.getDouble("end.pitch", spitch);

            String title = s.getString("title", "");
            String subtitle = s.getString("subtitle", "");
            String actionbar = s.getString("actionbar", "");
            String rpSound = s.getString("sound", "ENTITY_ILLUSIONER_PREPARE_MIRROR");
            float rpPitch = (float) s.getDouble("pitch", 1.0);

            list.add(new ShotDef(key, wName, dur, sx, sy, sz, syaw, spitch, ex, ey, ez, eyaw, epitch, title, subtitle, actionbar, rpSound, rpPitch));
        }
        return list;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static float round1(float v) {
        return Math.round(v * 10.0f) / 10.0f;
    }

    private static double easeInOutCubic(double x) {
        return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static float lerpAngle(float a, float b, float t) {
        float diff = ((b - a + 540f) % 360f) - 180f;
        return a + diff * t;
    }
}
