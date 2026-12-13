package com.thunderstudios.cosmetics.gui;

public enum MenuCategory {
    TAGS("Etiquetas"),
    GLOWS("Glows"),
    AURAS("Auras"),
    MINIATURES("Miniaturas"),
    NICKCOLOR("Colores de Nick"),
    CHATCOLOR("Colores de Chat"),
    CHAT_SHADOWS("Sombras de Chat"),
    CHAT_FORMATS("Formatos de Chat"),
    TRAILS("Trails"),
    JOIN_MESSAGES("Bienvenidas");

    private final String titleName;

    MenuCategory(String titleName) {
        this.titleName = titleName;
    }

    public String getTitleName() {
        return titleName;
    }

    public MenuCategory nextCategory() {
        return switch (this) {
            case TAGS -> GLOWS;
            case GLOWS -> AURAS;
            case AURAS -> MINIATURES;
            case MINIATURES -> NICKCOLOR;
            case NICKCOLOR -> CHATCOLOR;
            case CHATCOLOR, CHAT_SHADOWS, CHAT_FORMATS -> TRAILS;
            case TRAILS -> JOIN_MESSAGES;
            case JOIN_MESSAGES -> TAGS;
        };
    }
}
