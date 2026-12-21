package com.thundermc.crateeffects;

import com.thundermc.crateeffects.ambient.AmbientEffectManager;
import com.thundermc.crateeffects.floating.FloatingCrateManager;
import com.thundermc.crateeffects.hologram.CrateHologramManager;
import com.thundermc.crateeffects.opening.FloatingHeadOpeningProvider;
import com.thundermc.crateeffects.opening.HalloweenOpeningProvider;
import com.thundermc.crateeffects.opening.ShulkerOpeningProvider;
import com.thundermc.crateeffects.preview.PreviewAnimationListener;
import com.thundermc.crateeffects.preview.PreviewAnimationManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.CratesPlugin;

public class CrateEffects extends JavaPlugin {

    private EffectConfig effectConfig;
    private ShulkerOpeningProvider shulkerProvider;
    private HalloweenOpeningProvider halloweenProvider;
    private FloatingHeadOpeningProvider floatingHeadProvider;
    private AmbientEffectManager ambientManager;
    private PreviewAnimationManager previewAnimationManager;
    private CrateHologramManager hologramManager;
    private FloatingCrateManager floatingCrateManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.effectConfig = new EffectConfig(this);
        this.effectConfig.load();

        // Gestor de Hologramas de Cajas (Doble TextDisplay sin fondo, estilo mockup)
        this.hologramManager = new CrateHologramManager(this);
        this.hologramManager.load();
        Bukkit.getPluginManager().registerEvents(this.hologramManager, this);

        // Gestor de Cajas Flotantes Escaladas (Cabeza Base64 / ItemsAdder / Material + Hitbox Interaction)
        this.floatingCrateManager = new FloatingCrateManager(this);
        this.floatingCrateManager.load();
        Bukkit.getPluginManager().registerEvents(this.floatingCrateManager, this);

        // Registro de Listeners desacoplados
        Bukkit.getPluginManager().registerEvents(new FireworkDamageListener(this), this);
        Bukkit.getPluginManager().registerEvents(new RewardEffectListener(this), this);

        // Gestor y Listener de Animación de Previews (Estilo ThunderHomes)
        this.previewAnimationManager = new PreviewAnimationManager(this);
        Bukkit.getPluginManager().registerEvents(new PreviewAnimationListener(this), this);

        // Registro de Comandos
        CrateEffectsCommand cmd = new CrateEffectsCommand(this);
        if (getCommand("crateeffects") != null) {
            getCommand("crateeffects").setExecutor(cmd);
            getCommand("crateeffects").setTabCompleter(cmd);
        }

        // Registro de Opening Providers en ExcellentCrates
        registerOpeningProviders();

        // Gestor de Efectos de Ambiente Pasivos
        this.ambientManager = new AmbientEffectManager(this);
        this.ambientManager.start();

        getLogger().info("CrateEffects v" + getDescription().getVersion() + " iniciado exitosamente (Modo Addon Seguro).");
    }

    public void registerOpeningProviders() {
        if (Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) {
            try {
                CratesPlugin ec = CratesAPI.getPlugin();

                // 1. Shulker Box CS:GO
                this.shulkerProvider = new ShulkerOpeningProvider(this, ec, "shulker_box");
                ec.getOpeningManager().loadProvider(this.shulkerProvider);
                getLogger().info("Provider de animacion 'shulker_box' registrado con exito en ExcellentCrates.");

                // 2. Halloween Pumpkin CS:GO
                this.halloweenProvider = new HalloweenOpeningProvider(this, ec, "halloween");
                ec.getOpeningManager().loadProvider(this.halloweenProvider);
                getLogger().info("Provider de animacion 'halloween' registrado con exito en ExcellentCrates.");

                // 3. Floating Head / Model CS:GO
                this.floatingHeadProvider = new FloatingHeadOpeningProvider(this, ec, "floating_head");
                ec.getOpeningManager().loadProvider(this.floatingHeadProvider);
                getLogger().info("Provider de animacion 'floating_head' registrado con exito en ExcellentCrates.");

            } catch (Throwable t) {
                getLogger().warning("Error al registrar providers en ExcellentCrates: " + t.getMessage());
            }
        }
    }

    @Override
    public void onDisable() {
        if (floatingCrateManager != null) {
            floatingCrateManager.stop();
        }
        if (hologramManager != null) {
            hologramManager.stop();
        }
        if (previewAnimationManager != null) {
            previewAnimationManager.cancelAll();
        }
        if (ambientManager != null) {
            ambientManager.stop();
        }
        Bukkit.getScheduler().cancelTasks(this);
        getLogger().info("CrateEffects detenido y tareas canceladas.");
    }

    public EffectConfig getEffectConfig() {
        return effectConfig;
    }

    public ShulkerOpeningProvider getShulkerProvider() {
        return shulkerProvider;
    }

    public HalloweenOpeningProvider getHalloweenProvider() {
        return halloweenProvider;
    }

    public AmbientEffectManager getAmbientManager() {
        return ambientManager;
    }

    public PreviewAnimationManager getPreviewAnimationManager() {
        return previewAnimationManager;
    }

    public CrateHologramManager getHologramManager() {
        return hologramManager;
    }

    public FloatingCrateManager getFloatingCrateManager() {
        return floatingCrateManager;
    }

    public FloatingHeadOpeningProvider getFloatingHeadProvider() {
        return floatingHeadProvider;
    }
}
