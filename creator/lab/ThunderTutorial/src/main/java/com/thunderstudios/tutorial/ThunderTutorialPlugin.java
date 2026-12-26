package com.thunderstudios.tutorial;

import com.thunderstudios.tutorial.cinematic.IntroCinematicManager;
import com.thunderstudios.tutorial.commands.TutorialCommand;
import com.thunderstudios.tutorial.crypt.CryptTutorialManager;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager;
import com.thunderstudios.tutorial.listeners.TutorialListeners;
import com.thunderstudios.tutorial.progression.RefugeGuideManager;
import com.thunderstudios.tutorial.storage.PlayerProgressStore;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderTutorialPlugin extends JavaPlugin {

    private PlayerProgressStore progressStore;
    private ValyrDialogueManager dialogueManager;
    private IntroCinematicManager introCinematic;
    private CryptTutorialManager cryptManager;
    private RefugeGuideManager refugeGuide;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.progressStore = new PlayerProgressStore(this);
        this.dialogueManager = new ValyrDialogueManager(this);
        this.introCinematic = new IntroCinematicManager(this);
        this.cryptManager = new CryptTutorialManager(this);
        this.refugeGuide = new RefugeGuideManager(this);

        getServer().getPluginManager().registerEvents(new TutorialListeners(this), this);

        var cmd = getCommand("tutorial");
        if (cmd != null) {
            TutorialCommand executor = new TutorialCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("ThunderTutorial habilitado correctamente (Paper 1.21.11).");
    }

    @Override
    public void onDisable() {
        if (introCinematic != null) introCinematic.shutdownAll();
        if (dialogueManager != null) dialogueManager.shutdownAll();
        if (refugeGuide != null) refugeGuide.shutdownAll();
        if (progressStore != null) progressStore.saveSync();
    }

    public PlayerProgressStore getProgressStore() {
        return progressStore;
    }

    public ValyrDialogueManager getDialogueManager() {
        return dialogueManager;
    }

    public IntroCinematicManager getIntroCinematic() {
        return introCinematic;
    }

    public CryptTutorialManager getCryptManager() {
        return cryptManager;
    }

    public RefugeGuideManager getRefugeGuide() {
        return refugeGuide;
    }

    public void saveLocation(String path, Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        getConfig().set(path + ".world", loc.getWorld().getName());
        getConfig().set(path + ".x", Math.round(loc.getX() * 100.0) / 100.0);
        getConfig().set(path + ".y", Math.round(loc.getY() * 100.0) / 100.0);
        getConfig().set(path + ".z", Math.round(loc.getZ() * 100.0) / 100.0);
        getConfig().set(path + ".yaw", Math.round(loc.getYaw() * 10.0f) / 10.0f);
        getConfig().set(path + ".pitch", Math.round(loc.getPitch() * 10.0f) / 10.0f);
        saveConfig();
    }

    public Location loadLocation(String path, Location fallback) {
        if (!getConfig().contains(path + ".x")) return fallback;
        String worldName = getConfig().getString(path + ".world", "");
        World w = Bukkit.getWorld(worldName);
        if (w == null) {
            if (fallback != null) w = fallback.getWorld();
            else return null;
        }
        return new Location(
                w,
                getConfig().getDouble(path + ".x"),
                getConfig().getDouble(path + ".y"),
                getConfig().getDouble(path + ".z"),
                (float) getConfig().getDouble(path + ".yaw", 0.0),
                (float) getConfig().getDouble(path + ".pitch", 0.0)
        );
    }
}
