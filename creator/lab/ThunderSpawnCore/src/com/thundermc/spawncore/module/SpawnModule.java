package com.thundermc.spawncore.module;

public interface SpawnModule {
    String getId();
    void enable();
    void disable();
    void reload();
}
