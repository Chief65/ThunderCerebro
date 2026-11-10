package com.thunderstudios.cosmetics.model;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CosmeticsManager {

    private final Map<UUID, PlayerCosmetics> profiles = new ConcurrentHashMap<>();

    public PlayerCosmetics getProfile(UUID uuid) {
        return profiles.get(uuid);
    }

    public PlayerCosmetics getOrCreateProfile(UUID uuid) {
        return profiles.computeIfAbsent(uuid, PlayerCosmetics::new);
    }

    public void registerProfile(PlayerCosmetics profile) {
        profiles.put(profile.getUuid(), profile);
    }

    public PlayerCosmetics removeProfile(UUID uuid) {
        return profiles.remove(uuid);
    }

    public Collection<PlayerCosmetics> getAllProfiles() {
        return Collections.unmodifiableCollection(profiles.values());
    }
}
