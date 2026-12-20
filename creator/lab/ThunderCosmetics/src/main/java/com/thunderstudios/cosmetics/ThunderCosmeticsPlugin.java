package com.thunderstudios.cosmetics;

import com.thunderstudios.cosmetics.command.CosmeticsCommand;
import com.thunderstudios.cosmetics.database.DatabaseManager;
import com.thunderstudios.cosmetics.gui.CosmeticsMenuListener;
import com.thunderstudios.cosmetics.gui.CosmeticsMenuManager;
import com.thunderstudios.cosmetics.gui.MenuConfigManager;
import com.thunderstudios.cosmetics.hook.AlonsoTagsCompatExpansion;
import com.thunderstudios.cosmetics.hook.BedrockChatHeadHook;
import com.thunderstudios.cosmetics.hook.ChatColorCompatExpansion;
import com.thunderstudios.cosmetics.hook.FancyGlowCompatExpansion;
import com.thunderstudios.cosmetics.hook.ThunderPapiExpansion;
import com.thunderstudios.cosmetics.listener.ChatListener;
import com.thunderstudios.cosmetics.listener.PlayerConnectionListener;
import com.thunderstudios.cosmetics.model.CosmeticsManager;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.modules.aura.AuraParticleManager;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorManager;
import com.thunderstudios.cosmetics.modules.glow.GlowManager;
import com.thunderstudios.cosmetics.modules.glow.GlowPacketHook;
import com.thunderstudios.cosmetics.modules.joinmessage.JoinMessageManager;
import com.thunderstudios.cosmetics.modules.nickcolor.NickColorManager;
import com.thunderstudios.cosmetics.modules.pet.PetManager;
import com.thunderstudios.cosmetics.modules.tag.TagManager;
import com.thunderstudios.cosmetics.modules.trail.TrailManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public class ThunderCosmeticsPlugin extends JavaPlugin {

    private DatabaseManager databaseManager;
    private CosmeticsManager cosmeticsManager;
    private TagManager tagManager;
    private NickColorManager nickColorManager;
    private ChatColorManager chatColorManager;
    private GlowManager glowManager;
    private GlowPacketHook glowPacketHook;
    private BedrockChatHeadHook bedrockChatHeadHook;
    private AuraParticleManager auraParticleManager;
    private PetManager petManager;
    private TrailManager trailManager;
    private JoinMessageManager joinMessageManager;
    private MenuConfigManager menuConfigManager;
    private CosmeticsMenuManager menuManager;

    private BukkitTask petTickTask;
    private BukkitTask autoSaveTask;
    private final java.util.Set<java.util.UUID> hiddenOtherParticles = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.List<me.clip.placeholderapi.expansion.PlaceholderExpansion> papiExpansions = new java.util.ArrayList<>();
    private boolean floodgatePresent = false;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.initialize();
        this.cosmeticsManager = new CosmeticsManager();

        this.tagManager = new TagManager(this);
        this.tagManager.loadTags();

        this.nickColorManager = new NickColorManager(this);
        this.nickColorManager.loadNickColors();

        this.chatColorManager = new ChatColorManager(this);
        this.chatColorManager.loadColors();

        this.glowManager = new GlowManager(this);
        this.glowManager.loadAuras();

        this.floodgatePresent = Bukkit.getPluginManager().getPlugin("floodgate") != null;
        if (Bukkit.getPluginManager().getPlugin("packetevents") != null) {
            this.glowPacketHook = new GlowPacketHook(this.glowManager);
            this.glowPacketHook.register();
            this.glowManager.setPacketHook(this.glowPacketHook);
            getLogger().info("PacketEvents conectado para compatibilidad de Glow con TAB.");
            if (this.floodgatePresent) {
                this.bedrockChatHeadHook = new BedrockChatHeadHook();
                this.bedrockChatHeadHook.register();
            }
        }

        this.auraParticleManager = new AuraParticleManager(this);
        this.auraParticleManager.loadAuras();

        this.petManager = new PetManager(this);
        this.petManager.loadPets();

        this.trailManager = new TrailManager(this);
        this.trailManager.loadTrails();

        this.joinMessageManager = new JoinMessageManager(this);
        this.joinMessageManager.loadMessages();

        this.menuConfigManager = new MenuConfigManager(this);
        this.menuConfigManager.loadAll();

        this.menuManager = new CosmeticsMenuManager(this);

        long petInterval = Math.max(1L, petManager.getTickInterval());
        this.petTickTask = getServer().getScheduler().runTaskTimer(this, () -> petManager.tickAll(), petInterval, petInterval);

        long saveMins = Math.max(1L, getConfig().getLong("settings.database.save-interval-minutes", 5L));
        long saveTicks = saveMins * 60L * 20L;
        this.autoSaveTask = getServer().getScheduler().runTaskTimer(this, () -> {
            for (PlayerCosmetics profile : cosmeticsManager.getAllProfiles()) {
                if (profile.isDirty()) {
                    databaseManager.savePlayerAsync(profile);
                }
            }
        }, saveTicks, saveTicks);

        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new CosmeticsMenuListener(this), this);

        CosmeticsCommand cmdExecutor = new CosmeticsCommand(this);
        registerCmd("cosmeticos", cmdExecutor);
        registerCmd("nickcolor", cmdExecutor);
        registerCmd("chatcolor", cmdExecutor);
        registerCmd("auras", cmdExecutor);
        registerCmd("glow", cmdExecutor);
        registerCmd("etiquetas", cmdExecutor);
        registerCmd("miniaturas", cmdExecutor);
        registerCmd("trails", cmdExecutor);
        registerCmd("mensajes", cmdExecutor);
        registerCmd("alonsotags", cmdExecutor);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            papiExpansions.add(new ThunderPapiExpansion(this));
            papiExpansions.add(new AlonsoTagsCompatExpansion(this));
            papiExpansions.add(new ChatColorCompatExpansion(this));
            papiExpansions.add(new FancyGlowCompatExpansion(this));
            for (var exp : papiExpansions) {
                exp.register();
            }
            getLogger().info("PlaceholderAPI conectado exitosamente (Placeholders: %thunder_*, %alonsotags_*, %cc_*, %fancyglow_*).");
        }

        getLogger().info("ThunderCosmetics Core v" + getDescription().getVersion() + " iniciado exitosamente.");
    }

    private void registerCmd(String name, CosmeticsCommand executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    public void reloadAll() {
        reloadConfig();
        tagManager.loadTags();
        nickColorManager.loadNickColors();
        chatColorManager.loadColors();
        glowManager.loadAuras();
        auraParticleManager.loadAuras();
        petManager.loadPets();
        trailManager.loadTrails();
        joinMessageManager.loadMessages();
        menuConfigManager.loadAll();
        getLogger().info("Configuraciones de ThunderCosmetics recargadas.");
    }

    @Override
    public void onDisable() {
        if (petTickTask != null) {
            petTickTask.cancel();
            petTickTask = null;
        }
        if (autoSaveTask != null) {
            autoSaveTask.cancel();
            autoSaveTask = null;
        }
        for (var exp : papiExpansions) {
            try { exp.unregister(); } catch (Throwable ignored) {}
        }
        papiExpansions.clear();
        hiddenOtherParticles.clear();
        com.thunderstudios.cosmetics.util.HeadUtil.clearCache();
        if (petManager != null) {
            petManager.despawnAll();
        }
        if (bedrockChatHeadHook != null) {
            bedrockChatHeadHook.unregister();
        }
        if (glowPacketHook != null) {
            glowPacketHook.unregister();
        }
        if (glowManager != null) {
            glowManager.shutdown();
        }
        if (auraParticleManager != null) {
            auraParticleManager.shutdown();
        }
        if (trailManager != null) {
            trailManager.shutdown();
        }
        if (cosmeticsManager != null && databaseManager != null) {
            for (PlayerCosmetics profile : cosmeticsManager.getAllProfiles()) {
                databaseManager.savePlayerSync(profile);
            }
            databaseManager.close();
        }
        getLogger().info("ThunderCosmetics Core desactivado.");
    }

    public boolean toggleHideOtherParticles(java.util.UUID uuid) {
        if (hiddenOtherParticles.contains(uuid)) {
            hiddenOtherParticles.remove(uuid);
            return false;
        }
        hiddenOtherParticles.add(uuid);
        return true;
    }

    public boolean isHidingOtherParticles(java.util.UUID uuid) {
        return hiddenOtherParticles.contains(uuid);
    }

    public void clearFpsMode(java.util.UUID uuid) {
        hiddenOtherParticles.remove(uuid);
    }

    public boolean isBedrockPlayer(java.util.UUID uuid) {
        if (!floodgatePresent || uuid == null) return false;
        try {
            return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(uuid);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public DatabaseManager getDatabaseManager() { return databaseManager; }
    public CosmeticsManager getCosmeticsManager() { return cosmeticsManager; }
    public TagManager getTagManager() { return tagManager; }
    public NickColorManager getNickColorManager() { return nickColorManager; }
    public ChatColorManager getChatColorManager() { return chatColorManager; }
    public GlowManager getGlowManager() { return glowManager; }
    public AuraParticleManager getAuraParticleManager() { return auraParticleManager; }
    public PetManager getPetManager() { return petManager; }
    public TrailManager getTrailManager() { return trailManager; }
    public JoinMessageManager getJoinMessageManager() { return joinMessageManager; }
    public MenuConfigManager getMenuConfigManager() { return menuConfigManager; }
    public CosmeticsMenuManager getMenuManager() { return menuManager; }
}
