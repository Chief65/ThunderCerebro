package com.thunderstudios.cosmetics.modules.chatcolor;

import com.thunderstudios.cosmetics.model.CosmeticQuality;

import java.util.List;

/**
 * Formatos de texto de chat combinables (panel_5).
 */
public enum ChatFormatOption {
    BOLD("BOLD", "&#FEEB00&lNegrita", "&l", "<b>", "</b>",
            CosmeticQuality.RARA, List.of("&7Resalta tus mensajes en el chat", "&7con un trazo grueso y llamativo."), 20, 29),
    ITALIC("ITALIC", "&#1DC8FF&oCursiva", "&o", "<i>", "</i>",
            CosmeticQuality.SUPER, List.of("&7Inclina tus palabras en el chat", "&7para dar un toque elegante."), 21, 30),
    UNDERLINE("UNDERLINE", "&#3CDB10&nSubrayado", "&n", "<u>", "</u>",
            CosmeticQuality.RARA, List.of("&7Anade una linea inferior a todo", "&7tu texto en el chat general."), 22, 31),
    STRIKETHROUGH("STRIKETHROUGH", "&#D02626&mTachado", "&m", "<st>", "</st>",
            CosmeticQuality.EPICA, List.of("&7Cruza tus mensajes con una linea", "&7horizontal de estilo unico."), 23, 32),
    OBFUSCATED("OBFUSCATED", "&#EFFF00Magico &7(&kabc&7)", "&k", "<obf>", "</obf>",
            CosmeticQuality.DIVINA, List.of("&7Codifica tus letras con caracteres", "&7en movimiento constante."), 24, 33);

    private final String id;
    private final String displayName;
    private final String legacyCode;
    private final String miniOpen;
    private final String miniClose;
    private final CosmeticQuality quality;
    private final List<String> description;
    private final int candleSlot;
    private final int paneSlot;

    ChatFormatOption(String id, String displayName, String legacyCode, String miniOpen, String miniClose,
                     CosmeticQuality quality, List<String> description, int candleSlot, int paneSlot) {
        this.id = id;
        this.displayName = displayName;
        this.legacyCode = legacyCode;
        this.miniOpen = miniOpen;
        this.miniClose = miniClose;
        this.quality = quality;
        this.description = description;
        this.candleSlot = candleSlot;
        this.paneSlot = paneSlot;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getLegacyCode() { return legacyCode; }
    public String getMiniOpen() { return miniOpen; }
    public String getMiniClose() { return miniClose; }
    public CosmeticQuality getQuality() { return quality; }
    public List<String> getDescription() { return description; }
    public int getCandleSlot() { return candleSlot; }
    public int getPaneSlot() { return paneSlot; }

    public String getPermission() {
        return "thundercosmetics.chatformat." + id.toLowerCase();
    }

    public String getLegacyCompatPermission() {
        return "chatcolor.format." + id.toLowerCase();
    }
}
