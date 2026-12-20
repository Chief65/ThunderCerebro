package com.thundermc.atlas;

import com.thundermc.atlas.command.AtlasCommand;
import com.thundermc.atlas.gui.AtlasGuiManager;
import com.thundermc.atlas.listener.AtlasListener;
import com.thundermc.atlas.manager.*;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderAtlasPlugin extends JavaPlugin {

    private ZoneManager zoneManager;
    private PlayerDataManager playerDataManager;
    private TeleportEffectManager teleportEffectManager;
    private CinematicTourManager cinematicTourManager;
    private HandMapManager handMapManager;
    private NavigationManager navigationManager;
    private AtlasGuiManager guiManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.zoneManager = new ZoneManager(this);
        this.playerDataManager = new PlayerDataManager(this);
        this.teleportEffectManager = new TeleportEffectManager(this);
        this.cinematicTourManager = new CinematicTourManager(this);
        this.handMapManager = new HandMapManager(this);
        this.navigationManager = new NavigationManager(this);
        this.guiManager = new AtlasGuiManager(this);

        getServer().getPluginManager().registerEvents(new AtlasListener(this), this);

        AtlasCommand cmdExec = new AtlasCommand(this);
        registerCmd("mapa", cmdExec);
        registerCmd("warps", cmdExec);

        // Descubrimiento ligero de zonas por proximidad (cada 40 ticks / 2s -> ~0.0 ms MSPT)
        Bukkit.getScheduler().runTaskTimer(this, this::tickZoneDiscovery, 60L, 40L);
        // Auto-guardado de datos de exploración cada 5 minutos
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> playerDataManager.save(), 6000L, 6000L);

        getLogger().info("ThunderAtlas v1.0.0 habilitado correctamente.");
    }

    @Override
    public void onDisable() {
        if (cinematicTourManager != null) cinematicTourManager.stopAll();
        if (teleportEffectManager != null) teleportEffectManager.cancelAll();
        if (navigationManager != null) navigationManager.shutdown();
        if (playerDataManager != null) playerDataManager.save();
    }

    private void registerCmd(String name, AtlasCommand exec) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }
    }

    private void tickZoneDiscovery() {
        double radius = getConfig().getDouble("settings.discovery-radius", 38.0);
        double radiusSq = radius * radius;
        String atlasWorld = zoneManager.getDefaultWorldName();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (cinematicTourManager.isInCinematic(p.getUniqueId())) continue;
            Location loc = p.getLocation();
            if (loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(atlasWorld)) continue;

            for (AtlasZone z : zoneManager.getZones()) {
                if (playerDataManager.hasDiscovered(p.getUniqueId(), z.getId())) continue;
                double dx = loc.getX() - z.getWarpX();
                double dz = loc.getZ() - z.getWarpZ();
                if (dx * dx + dz * dz <= radiusSq) {
                    if (playerDataManager.markDiscovered(p.getUniqueId(), z.getId())) {
                        p.sendActionBar(TextUtil.component("&#FEEB00✦ &7Zona descubierta: &" + z.getHexColor() + "&l" + z.getName()));
                        p.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.75f, 1.35f);
                    }
                }
            }
        }
    }

    public ZoneManager getZoneManager() { return zoneManager; }
    public PlayerDataManager getPlayerDataManager() { return playerDataManager; }
    public TeleportEffectManager getTeleportEffectManager() { return teleportEffectManager; }
    public CinematicTourManager getCinematicTourManager() { return cinematicTourManager; }
    public HandMapManager getHandMapManager() { return handMapManager; }
    public NavigationManager getNavigationManager() { return navigationManager; }
    public AtlasGuiManager getGuiManager() { return guiManager; }
}
