package com.thunderstudios.bosses.hologram;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.ActiveBossFight;
import com.thunderstudios.bosses.model.BossDefinition;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BossHologramHook {

    private final ThunderBossesPlugin plugin;
    private final Map<UUID, TextDisplay> combatHolograms = new ConcurrentHashMap<>();

    public BossHologramHook(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void spawnCombatHologram(Entity boss, BossDefinition def) {
        // Desactivado a peticion del Sr Ramos: solo se muestra el nombre nativo del mob y su BossBar de vida
    }

    public void updateCombatHologram(ActiveBossFight fight) {
        // Desactivado a peticion del Sr Ramos: sin textos flotantes encima del boss
    }

    public void removeCombatHologram(UUID bossUuid) {
        if (bossUuid == null) return;
        TextDisplay d = combatHolograms.remove(bossUuid);
        if (d != null && d.isValid()) {
            d.remove();
        }
    }

    public void cleanup() {
        for (TextDisplay d : combatHolograms.values()) {
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
        combatHolograms.clear();
    }
}
