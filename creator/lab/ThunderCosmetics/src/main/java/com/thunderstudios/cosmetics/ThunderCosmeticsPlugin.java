package com.thunderstudios.cosmetics;

import com.thunderstudios.cosmetics.command.CosmeticsCommand;
import com.thunderstudios.cosmetics.database.DatabaseManager;
import com.thunderstudios.cosmetics.hook.AlonsoTagsCompatExpansion;
import com.thunderstudios.cosmetics.hook.ThunderPapiExpansion;
import com.thunderstudios.cosmetics.listener.ChatListener;
import com.thunderstudios.cosmetics.listener.PlayerConnectionListener;
import com.thunderstudios.cosmetics.model.CosmeticsManager;
import com.thunderstudios.cosmetics.model.PlayerCosmetics;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorManager;
import com.thunderstudios.cosmetics.modules.glow.GlowManager;
import com.thunderstudios.cosmetics.modules.pet.PetManager;
import com.thunderstudios.cosmetics.modules.tag.TagManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public class ThunderCosmeticsPlugin extends JavaPlugin {

    private DatabaseManager databaseManager;
    private CosmeticsManager cosmeticsManager;
    private TagManager tagManager;
    private ChatColorManager chatColorManager;
    private GlowManager glowManager;
    private PetManager petManager;

    private BukkitTask petTickTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // 1. Inicializar almacenamiento y manager de memoria
        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.initialize();
        this.cosmeticsManager = new CosmeticsManager();

        // 2. Inicializar módulos
        this.tagManager = new TagManager(this);
        this.tagManager.loadTags();

        this.chatColorManager = new ChatColorManager(this);
        this.chatColorManager.loadColors();

        this.glowManager = new GlowManager(this);

        this.petManager = new PetManager(this);
        this.petManager.loadPets();

        // 3. Tarea de mascotas (tick suave cada 1 tick)
        this.petTickTask = getServer().getScheduler().runTaskTimer(this, () -> {
            petManager.tickAll();
        }, 1L, 1L);

        // 4. Registrar Listeners
        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);

        // 5. Registrar Comandos y Aliases
        CosmeticsCommand cmdExecutor = new CosmeticsCommand(this);
        registerCmd("cosmetics", cmdExecutor);
        registerCmd("chatcolor", cmdExecutor);
        registerCmd("glow", cmdExecutor);
        registerCmd("tags", cmdExecutor);
        registerCmd("alonsotags", cmdExecutor);
        registerCmd("pets", cmdExecutor);

        // 6. Integración con PlaceholderAPI
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new ThunderPapiExpansion(this).register();
            new AlonsoTagsCompatExpansion(this).register();
            getLogger().info("PlaceholderAPI conectado exitosamente (Placeholders: %thunder_*, %alonsotags_tag%).");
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
        chatColorManager.loadColors();
        petManager.loadPets();
        getLogger().info("Configuraciones de ThunderCosmetics recargadas.");
    }

    @Override
    public void onDisable() {
        if (petTickTask != null) {
            petTickTask.cancel();
            petTickTask = null;
        }

        if (petManager != null) {
            petManager.despawnAll();
        }

        if (glowManager != null) {
            glowManager.cleanupTeams();
        }

        // Guardado sincrónico final de perfiles antes de apagar
        if (cosmeticsManager != null && databaseManager != null) {
            for (PlayerCosmetics profile : cosmeticsManager.getAllProfiles()) {
                databaseManager.savePlayerSync(profile);
            }
            databaseManager.close();
        }

        getLogger().info("ThunderCosmetics Core desactivado.");
    }

    public DatabaseManager getDatabaseManager() { return databaseManager; }
    public CosmeticsManager getCosmeticsManager() { return cosmeticsManager; }
    public TagManager getTagManager() { return tagManager; }
    public ChatColorManager getChatColorManager() { return chatColorManager; }
    public GlowManager getGlowManager() { return glowManager; }
    public PetManager getPetManager() { return petManager; }
}
