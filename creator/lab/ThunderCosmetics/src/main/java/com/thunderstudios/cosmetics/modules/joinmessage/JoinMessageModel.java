package com.thunderstudios.cosmetics.modules.joinmessage;

import com.thunderstudios.cosmetics.model.CosmeticQuality;

import java.util.Collections;
import java.util.List;

/**
 * Representa un mensaje custom de entrada al servidor.
 */
public class JoinMessageModel {

    private final String id;
    private final String displayName;
    private final String messageFormat;
    private final String permission;
    private final CosmeticQuality quality;
    private final List<String> description;

    public JoinMessageModel(String id, String displayName, String messageFormat,
                            String permission, CosmeticQuality quality, List<String> description) {
        this.id = id;
        this.displayName = displayName;
        this.messageFormat = messageFormat;
        this.permission = permission;
        this.quality = quality != null ? quality : CosmeticQuality.SUPER;
        this.description = description != null ? description : Collections.emptyList();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getMessageFormat() { return messageFormat; }
    public String getPermission() { return permission; }
    public CosmeticQuality getQuality() { return quality; }
    public List<String> getDescription() { return description; }
}
