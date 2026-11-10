package com.thunderstudios.cosmetics.modules.tag;

public class Tag {

    private final String id;
    private final String displayName;
    private final String tagFormat;
    private final String permission;
    private final String defaultColor;

    public Tag(String id, String displayName, String tagFormat, String permission, String defaultColor) {
        this.id = id;
        this.displayName = displayName;
        this.tagFormat = tagFormat;
        this.permission = permission;
        this.defaultColor = defaultColor != null ? defaultColor : "&7";
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getTagFormat() {
        return tagFormat;
    }

    public String getPermission() {
        return permission;
    }

    public String getDefaultColor() {
        return defaultColor;
    }
}
