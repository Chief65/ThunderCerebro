package com.thunderstudios.bosses;

import com.thunderstudios.bosses.command.BossCommand;
import com.thunderstudios.bosses.command.BossManagerCommand;
import com.thunderstudios.bosses.config.BossConfigManager;
import com.thunderstudios.bosses.database.DatabaseManager;
import com.thunderstudios.bosses.gui.BossMenuGUI;
import com.thunderstudios.bosses.gui.MailboxGUI;
import com.thunderstudios.bosses.hologram.BossHologramHook;
import com.thunderstudios.bosses.hologram.LeaderboardHologramManager;
import com.thunderstudios.bosses.listener.BossCombatListener;
import com.thunderstudios.bosses.manager.BossSpawnManager;
import com.thunderstudios.bosses.manager.DamageTracker;
import com.thunderstudios.bosses.manager.MailboxManager;
import com.thunderstudios.bosses.manager.SeasonManager;
import org.bukkit.plugin.java.JavaPlugin;

public class ThunderBossesPlugin extends JavaPlugin {

    private static ThunderBossesPlugin instance;

    private DatabaseManager databaseManager;
    private BossConfigManager configManager;
    private MailboxManager mailboxManager;
    private SeasonManager seasonManager;
    private DamageTracker damageTracker;
    private BossHologramHook bossHologramHook;
    private LeaderboardHologramManager leaderboardHologramManager;
    private BossSpawnManager bossSpawnManager;

    private BossMenuGUI bossMenuGUI;
    private MailboxGUI mailboxGUI;

    @Override
    public void onEnable() {
        instance = this;

        // 1. Configuracion & Base de Datos
        this.configManager = new BossConfigManager(this);
        this.configManager.load();

        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.init();

        // 2. Modulos de negocio
        this.mailboxManager = new MailboxManager(this);
        this.seasonManager = new SeasonManager(this);
        this.damageTracker = new DamageTracker(this);

        this.bossHologramHook = new BossHologramHook(this);
        this.leaderboardHologramManager = new LeaderboardHologramManager(this);
        this.bossSpawnManager = new BossSpawnManager(this);

        this.bossMenuGUI = new BossMenuGUI(this);
        this.mailboxGUI = new MailboxGUI(this);

        // 3. Iniciar tareas
        this.seasonManager.start();
        this.leaderboardHologramManager.start();
        this.bossSpawnManager.start();

        // 4. Registrar Listeners
        getServer().getPluginManager().registerEvents(new BossCombatListener(this), this);
        getServer().getPluginManager().registerEvents(bossMenuGUI, this);
        getServer().getPluginManager().registerEvents(mailboxGUI, this);

        // 4.1 Registrar PlaceholderAPI Expansion
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new com.thunderstudios.bosses.hook.ThunderBossesExpansion(this).register();
            getLogger().info("Expansion de PlaceholderAPI thunderbosses registrada.");
        }

        // 5. Registrar Comandos
        if (getCommand("boss") != null) {
            BossCommand bCmd = new BossCommand(this);
            getCommand("boss").setExecutor(bCmd);
        }

        if (getCommand("bossmanager") != null) {
            BossManagerCommand bmCmd = new BossManagerCommand(this);
            getCommand("bossmanager").setExecutor(bmCmd);
            getCommand("bossmanager").setTabCompleter(bmCmd);
        }

        getLogger().info("ThunderBosses v" + getDescription().getVersion() + " habilitado exitosamente.");
    }

    @Override
    public void onDisable() {
        if (bossSpawnManager != null) {
            bossSpawnManager.stop();
        }
        if (leaderboardHologramManager != null) {
            leaderboardHologramManager.stop();
        }
        if (bossHologramHook != null) {
            bossHologramHook.cleanup();
        }
        if (seasonManager != null) {
            seasonManager.stop();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("ThunderBosses deshabilitado.");
    }

    public static ThunderBossesPlugin getInstance() {
        return instance;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public BossConfigManager getConfigManager() {
        return configManager;
    }

    public MailboxManager getMailboxManager() {
        return mailboxManager;
    }

    public SeasonManager getSeasonManager() {
        return seasonManager;
    }

    public DamageTracker getDamageTracker() {
        return damageTracker;
    }

    public BossHologramHook getBossHologramHook() {
        return bossHologramHook;
    }

    public LeaderboardHologramManager getLeaderboardHologramManager() {
        return leaderboardHologramManager;
    }

    public BossSpawnManager getBossSpawnManager() {
        return bossSpawnManager;
    }

    public BossMenuGUI getBossMenuGUI() {
        return bossMenuGUI;
    }

    public MailboxGUI getMailboxGUI() {
        return mailboxGUI;
    }
}
