package com.thunderstudios.bosses.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class PlayerMailboxItem {

    private final long id;
    private final UUID playerUuid;
    private final String title;
    private final List<String> commands = new ArrayList<>();
    private boolean claimed;
    private final long createdAt;

    public PlayerMailboxItem(long id, UUID playerUuid, String title, List<String> commands, boolean claimed, long createdAt) {
        this.id = id;
        this.playerUuid = playerUuid;
        this.title = title;
        if (commands != null) {
            this.commands.addAll(commands);
        }
        this.claimed = claimed;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public String getTitle() {
        return title;
    }

    public List<String> getCommands() {
        return Collections.unmodifiableList(commands);
    }

    public boolean isClaimed() {
        return claimed;
    }

    public void setClaimed(boolean claimed) {
        this.claimed = claimed;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
