package com.thunderstudios.koth.hologram;

import com.thunderstudios.koth.ThunderKothPlugin;
import com.thunderstudios.koth.util.TextUtil;
import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.data.TextHologramData;
import de.oliver.fancyholograms.api.hologram.Hologram;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

public class KothHologramHook {

    private final ThunderKothPlugin plugin;
    private TextDisplay nativeDisplay;

    public KothHologramHook(ThunderKothPlugin plugin) {
        this.plugin = plugin;
    }

    public void updateIdle(Location centerLoc) {
        String holoName = plugin.getKothConfig().getFancyHologramName();
        boolean hookedFancy = false;

        // Fondo transparente segun directriz
        Color transparentBg = Color.fromARGB(0, 0, 0, 0);

        if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) {
            try {
                Hologram holo = FancyHologramsPlugin.get().getHologramManager().getHologram(holoName).orElse(null);
                if (holo != null && holo.getData() instanceof TextHologramData textData) {
                    textData.setScale(new Vector3f(1.0f, 1.0f, 1.0f));
                    textData.setBackground(transparentBg);
                    textData.setText(Arrays.asList(
                            "&#FEEB00&l⚔ " + plugin.getKothConfig().getKothName() + " ⚔",
                            "&7Estado: &cINACTIVO",
                            "&8Próximo evento pronto"
                    ));
                    holo.updateHologram();
                    holo.refreshForViewers();
                    hookedFancy = true;
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Error al actualizar FancyHolograms: " + t.getMessage());
            }
        }

        // Fallback TextDisplay nativo
        if (!hookedFancy && centerLoc != null && centerLoc.getWorld() != null) {
            ensureNativeDisplay(centerLoc);
            if (nativeDisplay != null) {
                nativeDisplay.text(TextUtil.parseComponent("&#FEEB00&l⚔ " + plugin.getKothConfig().getKothName() + " ⚔\n&7Estado: &cINACTIVO\n&8Próximo evento pronto"));
                nativeDisplay.setBackgroundColor(transparentBg);
                setNativeScale(1.0f);
            }
        }
    }

    public void updateActive(Location centerLoc, Player capper, int capturedSeconds, int requiredSeconds) {
        String holoName = plugin.getKothConfig().getFancyHologramName();
        boolean hookedFancy = false;

        Color transparentBg = Color.fromARGB(0, 0, 0, 0);

        List<String> lines;
        if (capper != null) {
            int bars = 10;
            int filled = (int) Math.round(((double) capturedSeconds / requiredSeconds) * bars);
            String bar = "&a" + "■".repeat(Math.max(0, filled)) + "&8" + "□".repeat(Math.max(0, bars - filled));

            lines = Arrays.asList(
                    "&#FEEB00&l⚔ " + plugin.getKothConfig().getKothName() + " ⚔",
                    "&a&lEN CURSO &7| &f⏳ &e" + (requiredSeconds - capturedSeconds) + "s",
                    "&#59E91F&l▶ CONQUISTADOR: &f&l" + capper.getName().toUpperCase(),
                    "&8[" + bar + "&8] &e" + capturedSeconds + "s&7/&e" + requiredSeconds + "s"
            );
        } else {
            lines = Arrays.asList(
                    "&#FEEB00&l⚔ " + plugin.getKothConfig().getKothName() + " ⚔",
                    "&a&lEN CURSO",
                    "&7Dominador: &a&lNinguno",
                    "&8¡Entra al punto para capturar la colina!"
            );
        }

        if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) {
            try {
                Hologram holo = FancyHologramsPlugin.get().getHologramManager().getHologram(holoName).orElse(null);
                if (holo != null && holo.getData() instanceof TextHologramData textData) {
                    textData.setScale(new Vector3f(1.4f, 1.4f, 1.4f));
                    textData.setBackground(transparentBg);
                    textData.setText(lines);
                    holo.updateHologram();
                    holo.refreshForViewers();
                    hookedFancy = true;
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Error al actualizar FancyHolograms: " + t.getMessage());
            }
        }

        if (!hookedFancy && centerLoc != null && centerLoc.getWorld() != null) {
            ensureNativeDisplay(centerLoc);
            if (nativeDisplay != null) {
                String fullText = String.join("\n", lines);
                nativeDisplay.text(TextUtil.parseComponent(fullText));
                nativeDisplay.setBackgroundColor(transparentBg);
                setNativeScale(1.4f);
            }
        }
    }

    private void ensureNativeDisplay(Location centerLoc) {
        if (nativeDisplay != null && nativeDisplay.isValid()) {
            return;
        }

        Location displayLoc = centerLoc.clone().add(0, 4.2, 0);
        nativeDisplay = centerLoc.getWorld().spawn(displayLoc, TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setInvulnerable(true);
        });
    }

    private void setNativeScale(float scale) {
        if (nativeDisplay == null || !nativeDisplay.isValid()) return;
        Transformation t = new Transformation(
                new Vector3f(0, 0, 0),
                new AxisAngle4f(),
                new Vector3f(scale, scale, scale),
                new AxisAngle4f()
        );
        nativeDisplay.setTransformation(t);
    }

    public void cleanup() {
        if (nativeDisplay != null && nativeDisplay.isValid()) {
            nativeDisplay.remove();
            nativeDisplay = null;
        }
    }
}
