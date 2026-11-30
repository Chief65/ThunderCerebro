package com.thundermc.thunderlink.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.geysermc.floodgate.api.FloodgateApi;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Plugin principal de ThunderLink en el Proxy Velocity.
 */
public final class ThunderLinkVelocity {

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    private ConfigManager config;
    private DatabaseManager database;
    private boolean databaseReady;
    private boolean floodgatePresent;

    @Inject
    public ThunderLinkVelocity(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        this.config = new ConfigManager(dataDirectory);
        try {
            config.load();
        } catch (IOException e) {
            logger.error("No se pudo cargar config.properties de ThunderLink.", e);
            return;
        }

        this.floodgatePresent = server.getPluginManager().getPlugin("floodgate").isPresent();
        this.database = new DatabaseManager(config, logger);
        this.databaseReady = database.initialize();

        registerCommands();
        logger.info("ThunderLink Velocity v1.0.0 inicializado (DB={}, Floodgate={}).", databaseReady, floodgatePresent);
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (database != null) {
            database.shutdown();
        }
    }

    private void registerCommands() {
        CommandManager cm = server.getCommandManager();

        CommandMeta linkMeta = cm.metaBuilder("discordlink")
                .aliases("vincular", "link")
                .plugin(this)
                .build();
        cm.register(linkMeta, new DiscordLinkCommand(this, DiscordLinkCommand.Mode.LINK));

        CommandMeta unlinkMeta = cm.metaBuilder("desvincular")
                .aliases("unlink", "discordunlink")
                .plugin(this)
                .build();
        cm.register(unlinkMeta, new DiscordLinkCommand(this, DiscordLinkCommand.Mode.UNLINK));

        CommandMeta accountMeta = cm.metaBuilder("cuenta")
                .aliases("discordaccount")
                .plugin(this)
                .build();
        cm.register(accountMeta, new DiscordLinkCommand(this, DiscordLinkCommand.Mode.ACCOUNT));
    }

    public boolean isBedrockPlayer(UUID uuid) {
        if (!floodgatePresent) return false;
        try {
            return FloodgateApi.getInstance().isFloodgatePlayer(uuid);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public ConfigManager getConfig() {
        return config;
    }

    public DatabaseManager getDatabase() {
        return database;
    }

    public boolean isDatabaseReady() {
        return databaseReady;
    }
}
