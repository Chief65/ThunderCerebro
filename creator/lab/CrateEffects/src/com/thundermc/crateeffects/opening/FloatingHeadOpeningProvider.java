package com.thundermc.crateeffects.opening;

import com.thundermc.crateeffects.CrateEffects;
import org.bukkit.entity.Player;
import su.nightexpress.excellentcrates.CratesPlugin;
import su.nightexpress.excellentcrates.api.opening.Opening;
import su.nightexpress.excellentcrates.crate.cost.Cost;
import su.nightexpress.excellentcrates.crate.impl.CrateSource;
import su.nightexpress.excellentcrates.opening.AbstractProvider;
import su.nightexpress.nightcore.config.FileConfig;

/**
 * Provider de apertura para cajas flotantes escaladas (ID: "floating_head").
 * Compatible con cabezas Base64, modelos 3D de ItemsAdder y materiales vanilla.
 */
public class FloatingHeadOpeningProvider extends AbstractProvider {

    private final CrateEffects effectsPlugin;

    public FloatingHeadOpeningProvider(CrateEffects effectsPlugin, CratesPlugin ecPlugin, String id) {
        super(ecPlugin, id);
        this.effectsPlugin = effectsPlugin;
    }

    @Override
    public void load(FileConfig config) {
    }

    @Override
    public Opening createOpening(Player player, CrateSource source, Cost cost) {
        return new FloatingHeadOpening(effectsPlugin, this.plugin, player, source, cost);
    }
}
