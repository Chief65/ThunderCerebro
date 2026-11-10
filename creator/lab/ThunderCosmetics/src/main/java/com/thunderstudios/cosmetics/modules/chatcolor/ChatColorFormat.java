package com.thunderstudios.cosmetics.modules.chatcolor;

public class ChatColorFormat {

    private final String id;
    private final String displayName;
    private final String colorCode; // Ejemplo: "&a", "&#FFFF55", o "<gradient:#5da7ee:#3574ff>"
    private final String permission;

    public ChatColorFormat(String id, String displayName, String colorCode, String permission) {
        this.id = id;
        this.displayName = displayName;
        this.colorCode = colorCode;
        this.permission = permission;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getColorCode() {
        return colorCode;
    }

    public String getPermission() {
        return permission;
    }
}
