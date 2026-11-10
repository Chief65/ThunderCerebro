package com.thundermc.nophysics;

import com.thundermc.nophysics.command.NoPhysicsCommand;
import com.thundermc.nophysics.listener.PhysicsListener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ThunderNoPhysics extends JavaPlugin {

    private final Set<String> disabledWorlds = Collections.synchronizedSet(new HashSet<>());
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private PhysicsListener physicsListener;

    private boolean blockPhysicsEnabled = true;
    private boolean fallingBlocksEnabled = true;
    private boolean leafDecayEnabled = true;
    private boolean blockFadeEnabled = true;
    private boolean blockBurnEnabled = true;
    private boolean blockSpreadEnabled = false;
    private boolean blockFormEnabled = true;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadConfiguration();

        this.physicsListener = new PhysicsListener(this);
        getServer().getPluginManager().registerEvents(physicsListener, this);

        PluginCommand cmd = getCommand("nophysics");
        if (cmd != null) {
            NoPhysicsCommand executor = new NoPhysicsCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("ThunderNoPhysics v1.0.0 inicializado con exito.");
        getLogger().info("Mundos con fisicas desactivadas: " + disabledWorlds);
    }

    @Override
    public void onDisable() {
        disabledWorlds.clear();
        getLogger().info("ThunderNoPhysics desactivado.");
    }

    public void loadConfiguration() {
        reloadConfig();
        disabledWorlds.clear();

        List<String> worlds = getConfig().getStringList("disabled-worlds");
        for (String w : worlds) {
            if (w != null && !w.trim().isEmpty()) {
                disabledWorlds.add(w.trim().toLowerCase(Locale.ROOT));
            }
        }

        this.blockPhysicsEnabled = getConfig().getBoolean("features.block-physics", true);
        this.fallingBlocksEnabled = getConfig().getBoolean("features.cancel-falling-blocks", true);
        this.leafDecayEnabled = getConfig().getBoolean("features.cancel-leaf-decay", true);
        this.blockFadeEnabled = getConfig().getBoolean("features.cancel-block-fade", true);
        this.blockBurnEnabled = getConfig().getBoolean("features.cancel-block-burn", true);
        this.blockSpreadEnabled = getConfig().getBoolean("features.cancel-block-spread", false);
        this.blockFormEnabled = getConfig().getBoolean("features.cancel-block-form", true);
    }

    public boolean isWorldDisabled(String worldName) {
        if (worldName == null || disabledWorlds.isEmpty()) {
            return false;
        }
        return disabledWorlds.contains(worldName.toLowerCase(Locale.ROOT));
    }

    public boolean toggleWorld(String worldName) {
        String lower = worldName.toLowerCase(Locale.ROOT);
        boolean added;
        if (disabledWorlds.contains(lower)) {
            disabledWorlds.remove(lower);
            added = false;
        } else {
            disabledWorlds.add(lower);
            added = true;
        }

        getConfig().set("disabled-worlds", disabledWorlds.stream().toList());
        saveConfig();
        return added;
    }

    public Set<String> getDisabledWorlds() {
        return Collections.unmodifiableSet(disabledWorlds);
    }

    public Component parseMessage(String path, String... placeholders) {
        String prefix = getConfig().getString("messages.prefix", "<dark_gray>[<gold>ThunderNoPhysics</gold>]</dark_gray> ");
        String msg = getConfig().getString(path, path);
        for (int i = 0; i < placeholders.length - 1; i += 2) {
            msg = msg.replace(placeholders[i], placeholders[i + 1]);
        }
        return miniMessage.deserialize(prefix + msg);
    }

    public boolean isBlockPhysicsEnabled() { return blockPhysicsEnabled; }
    public boolean isFallingBlocksEnabled() { return fallingBlocksEnabled; }
    public boolean isLeafDecayEnabled() { return leafDecayEnabled; }
    public boolean isBlockFadeEnabled() { return blockFadeEnabled; }
    public boolean isBlockBurnEnabled() { return blockBurnEnabled; }
    public boolean isBlockSpreadEnabled() { return blockSpreadEnabled; }
    public boolean isBlockFormEnabled() { return blockFormEnabled; }
}
