package com.thunderstudios.bosses.hologram;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.BossDefinition;
import com.thunderstudios.bosses.model.WeeklyPlayerStats;
import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.data.TextHologramData;
import de.oliver.fancyholograms.api.hologram.Hologram;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class LeaderboardHologramManager {

    private final ThunderBossesPlugin plugin;
    private final Map<String, Location> holoLocations = new ConcurrentHashMap<>();
    private final Map<String, TextDisplay> nativeDisplays = new ConcurrentHashMap<>();

    private BukkitTask rotationTask;
    private int cycleTick = 0; // 0 a 48 (24 pasos en Kills, 24 pasos en Daño -> 12s por top, triple de tiempo)
    private static final int TOTAL_STEPS = 48;
    private static final int BAR_LENGTH = 12;

    public LeaderboardHologramManager(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        // Cargar ubicaciones guardadas
        holoLocations.putAll(plugin.getDatabaseManager().getTopHologramLocations());

        // Ciclo de animacion de la barra y transicion cada 10 ticks (0.5s)
        rotationTask = new BukkitRunnable() {
            @Override
            public void run() {
                cycleTick = (cycleTick + 1) % TOTAL_STEPS;
                updateAllHolograms();
            }
        }.runTaskTimer(plugin, 40L, 10L);
    }

    public void stop() {
        if (rotationTask != null) {
            rotationTask.cancel();
            rotationTask = null;
        }
        cleanup();
    }

    public void setTopHologramLocation(String bossId, Location loc) {
        if (bossId == null || loc == null) return;
        holoLocations.put(bossId.toLowerCase(), loc);
        String holoName = "tb_top_" + bossId.toLowerCase();
        plugin.getDatabaseManager().saveTopHologramLocation(bossId, loc, holoName);

        updateHologram(bossId.toLowerCase(), loc);
    }

    private void updateAllHolograms() {
        for (Map.Entry<String, Location> entry : holoLocations.entrySet()) {
            updateHologram(entry.getKey(), entry.getValue());
        }
    }

    private void updateHologram(String bossId, Location loc) {
        BossDefinition def = plugin.getConfigManager().getBoss(bossId);
        if (def == null || loc == null || loc.getWorld() == null) return;

        int seasonId = plugin.getSeasonManager().getCurrentSeasonId();
        long remSec = plugin.getSeasonManager().getRemainingSeconds();

        long days = remSec / 86400;
        long hours = (remSec % 86400) / 3600;
        long mins = (remSec % 3600) / 60;
        String timerStr = String.format(Locale.US, "%dd %02dh %02dm", days, hours, mins);

        // Barra de progreso animada: &a&m       &8&m       
        int half = TOTAL_STEPS / 2; // 24 pasos (12 segundos)
        int progress = (cycleTick % half);
        int filled = (int) Math.round(((double) progress / (double) half) * BAR_LENGTH);
        String progressBar = "&a&m" + " ".repeat(Math.max(0, filled)) + "&8&m" + " ".repeat(Math.max(0, BAR_LENGTH - filled));

        boolean showKills = (cycleTick < half);
        List<String> lines = new ArrayList<>();

        if (showKills) {
            // --- TOP 10 VICTORIAS / KILLS ---
            lines.add("&#FF3300&l⚔ TOP ASESINOS: " + def.getDisplayName() + " &#FF3300&l⚔");
            lines.add("&7Temporada #" + seasonId + " | &f⏳ &eQuedan " + timerStr);
            lines.add("&8&m--------------------------------");

            List<WeeklyPlayerStats> topKills = plugin.getDatabaseManager().getTopKills(seasonId, bossId, 10);
            if (topKills.isEmpty()) {
                lines.add("&8&oAún no hay registros de muertes esta semana.");
            } else {
                for (int i = 0; i < topKills.size(); i++) {
                    WeeklyPlayerStats s = topKills.get(i);
                    String medal = (i == 0) ? "&e#1" : (i == 1) ? "&f#2" : (i == 2) ? "&c#3" : "&7#" + (i + 1);
                    lines.add(medal + " &f" + s.getPlayerName() + " &7- &a" + s.getKills() + " " + (s.getKills() == 1 ? "baja" : "bajas"));
                }
            }
            lines.add("&8&m--------------------------------");
            // Posicion del jugador personalizada via PlaceholderAPI estilo "25º Dragonmil65 14 KILLS"
            lines.add("%thunderbosses_my_top_kills_" + bossId + "%");
            lines.add(progressBar);
        } else {
            // --- TOP 10 DAÑO INFLIGIDO ---
            lines.add("&#FF3300&l⚡ TOP DAÑO: " + def.getDisplayName() + " &#FF3300&l⚡");
            lines.add("&7Temporada #" + seasonId + " | &f⏳ &eQuedan " + timerStr);
            lines.add("&8&m--------------------------------");

            List<WeeklyPlayerStats> topDamage = plugin.getDatabaseManager().getTopDamage(seasonId, bossId, 10);
            if (topDamage.isEmpty()) {
                lines.add("&8&oAún no hay registros de daño esta semana.");
            } else {
                for (int i = 0; i < topDamage.size(); i++) {
                    WeeklyPlayerStats s = topDamage.get(i);
                    String medal = (i == 0) ? "&e#1" : (i == 1) ? "&f#2" : (i == 2) ? "&c#3" : "&7#" + (i + 1);
                    lines.add(medal + " &f" + s.getPlayerName() + " &7- &c" + String.format(Locale.US, "%,.0f", s.getTotalDamage()) + " DMG");
                }
            }
            lines.add("&8&m--------------------------------");
            // Posicion del jugador personalizada via PlaceholderAPI estilo "25º Dragonmil65 28,450 DMG"
            lines.add("%thunderbosses_my_top_damage_" + bossId + "%");
            lines.add(progressBar);
        }

        // 1. Integracion con FancyHolograms
        String holoName = "tb_top_" + bossId;
        boolean hookedFancy = false;
        if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) {
            try {
                de.oliver.fancyholograms.api.HologramManager hm = FancyHologramsPlugin.get().getHologramManager();
                Hologram holo = hm.getHologram(holoName).orElse(null);

                if (holo == null) {
                    Location targetLoc = loc.clone().add(0.5, 2.5, 0.5);
                    TextHologramData data = new TextHologramData(holoName, targetLoc);
                    data.setBackground(Color.fromARGB(0, 0, 0, 0));
                    data.setText(lines);
                    holo = hm.create(data);
                    hm.addHologram(holo);
                    holo.createHologram();
                } else if (holo.getData() instanceof TextHologramData textData) {
                    textData.setText(lines);
                    textData.setBackground(Color.fromARGB(0, 0, 0, 0));
                    holo.updateHologram();
                    holo.refreshForViewers();
                }
                hookedFancy = true;
            } catch (Throwable t) {
                plugin.getLogger().warning("Error actualizando FancyHolograms Top: " + t.getMessage());
            }
        }

        // 2. Fallback nativo TextDisplay
        if (!hookedFancy) {
            TextDisplay display = nativeDisplays.get(bossId);
            if (display == null || !display.isValid()) {
                Location targetLoc = loc.clone().add(0.5, 2.5, 0.5);
                display = targetLoc.getWorld().spawn(targetLoc, TextDisplay.class, d -> {
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                    d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                });
                nativeDisplays.put(bossId, display);
            }
            String joined = String.join("\n", lines);
            display.text(LegacyComponentSerializer.legacySection().deserialize(joined));
        }
    }

    public void cleanup() {
        for (TextDisplay d : nativeDisplays.values()) {
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
        nativeDisplays.clear();
    }
}
