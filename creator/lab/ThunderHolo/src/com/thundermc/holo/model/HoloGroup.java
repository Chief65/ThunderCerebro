package com.thundermc.holo.model;

import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.List;

/**
 * Plantilla de configuración compartida por un grupo de hologramas.
 */
public class HoloGroup {

    private final String id;
    private float scale = 1.0f;
    private Display.Billboard billboard = Display.Billboard.CENTER;
    private TextDisplay.TextAlignment textAlignment = TextDisplay.TextAlignment.CENTER;
    private String background = "TRANSPARENT";
    private boolean textShadow = true;
    private boolean seeThrough = false;
    private int visibilityDistance = 48;
    private int updateInterval = -1;
    private boolean smallCaps = false;
    private float translationY = 0.0f;
    private List<String> defaultLines = new ArrayList<>(List.of("&f{name}"));

    public HoloGroup(String id) {
        this.id = id;
    }

    public String getId() { return id; }

    public float getScale() { return scale; }
    public void setScale(float scale) { this.scale = scale; }

    public Display.Billboard getBillboard() { return billboard; }
    public void setBillboard(Display.Billboard billboard) { this.billboard = billboard; }

    public TextDisplay.TextAlignment getTextAlignment() { return textAlignment; }
    public void setTextAlignment(TextDisplay.TextAlignment textAlignment) { this.textAlignment = textAlignment; }

    public String getBackground() { return background; }
    public void setBackground(String background) { this.background = background; }

    public boolean isTextShadow() { return textShadow; }
    public void setTextShadow(boolean textShadow) { this.textShadow = textShadow; }

    public boolean isSeeThrough() { return seeThrough; }
    public void setSeeThrough(boolean seeThrough) { this.seeThrough = seeThrough; }

    public int getVisibilityDistance() { return visibilityDistance; }
    public void setVisibilityDistance(int visibilityDistance) { this.visibilityDistance = visibilityDistance; }

    public int getUpdateInterval() { return updateInterval; }
    public void setUpdateInterval(int updateInterval) { this.updateInterval = updateInterval; }

    public boolean isSmallCaps() { return smallCaps; }
    public void setSmallCaps(boolean smallCaps) { this.smallCaps = smallCaps; }

    public float getTranslationY() { return translationY; }
    public void setTranslationY(float translationY) { this.translationY = translationY; }

    public List<String> getDefaultLines() { return defaultLines; }
    public void setDefaultLines(List<String> defaultLines) {
        this.defaultLines = defaultLines != null ? new ArrayList<>(defaultLines) : new ArrayList<>(List.of("&f{name}"));
    }
}
