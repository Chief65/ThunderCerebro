package com.thundermc.thunderlink.velocity;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestiona la configuracion del plugin en formato properties para evitar dependencias externas.
 */
public final class ConfigManager {

    private final Path configPath;
    private final Properties props = new Properties();

    private String mysqlHost;
    private int mysqlPort;
    private String mysqlDatabase;
    private String mysqlUsername;
    private String mysqlPassword;
    private boolean mysqlUseSsl;
    private int poolSize;

    private Set<String> blockedServers;
    private int otpLength;
    private int otpTtlSeconds;
    private int unlinkCooldownDays;

    public ConfigManager(Path dataDirectory) {
        this.configPath = dataDirectory.resolve("config.properties");
    }

    public void load() throws IOException {
        if (Files.notExists(configPath.getParent())) {
            Files.createDirectories(configPath.getParent());
        }
        if (Files.notExists(configPath)) {
            writeDefaultConfig();
        }
        try (InputStream in = Files.newInputStream(configPath)) {
            props.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }

        this.mysqlHost = props.getProperty("mysql.host", "mia-241005.bloom.host").trim();
        this.mysqlPort = parseInt(props.getProperty("mysql.port", "3306"), 3306);
        this.mysqlDatabase = props.getProperty("mysql.database", "s114753_discordlink").trim();
        this.mysqlUsername = props.getProperty("mysql.username", "").trim();
        this.mysqlPassword = props.getProperty("mysql.password", "").trim();
        this.mysqlUseSsl = Boolean.parseBoolean(props.getProperty("mysql.use-ssl", "false").trim());
        this.poolSize = Math.max(2, parseInt(props.getProperty("mysql.pool-size", "4"), 4));

        String blockedRaw = props.getProperty("security.blocked-servers", "auth").trim();
        if (blockedRaw.isEmpty()) {
            this.blockedServers = Collections.emptySet();
        } else {
            this.blockedServers = Arrays.stream(blockedRaw.split(","))
                    .map(String::trim)
                    .map(String::toLowerCase)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toCollection(HashSet::new));
        }

        this.otpLength = Math.max(6, Math.min(12, parseInt(props.getProperty("otp.length", "8"), 8)));
        this.otpTtlSeconds = Math.max(60, parseInt(props.getProperty("otp.ttl-seconds", "300"), 300));
        this.unlinkCooldownDays = Math.max(1, parseInt(props.getProperty("security.unlink-cooldown-days", "7"), 7));
    }

    private void writeDefaultConfig() throws IOException {
        String template = String.join("\n",
                "# ThunderLink - Configuracion Velocity",
                "mysql.host=mia-241005.bloom.host",
                "mysql.port=3306",
                "mysql.database=s114753_discordlink",
                "mysql.username=CAMBIAR_USUARIO",
                "mysql.password=CAMBIAR_PASSWORD",
                "mysql.use-ssl=false",
                "mysql.pool-size=4",
                "",
                "# Servidores donde /discordlink esta bloqueado (separados por coma, ej. auth)",
                "security.blocked-servers=auth",
                "security.unlink-cooldown-days=7",
                "",
                "# Configuracion de codigos OTP",
                "otp.length=8",
                "otp.ttl-seconds=300",
                ""
        );
        try (OutputStream out = Files.newOutputStream(configPath)) {
            out.write(template.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public String getMysqlHost() { return mysqlHost; }
    public int getMysqlPort() { return mysqlPort; }
    public String getMysqlDatabase() { return mysqlDatabase; }
    public String getMysqlUsername() { return mysqlUsername; }
    public String getMysqlPassword() { return mysqlPassword; }
    public boolean isMysqlUseSsl() { return mysqlUseSsl; }
    public int getPoolSize() { return poolSize; }
    public Set<String> getBlockedServers() { return blockedServers; }
    public int getOtpLength() { return otpLength; }
    public int getOtpTtlSeconds() { return otpTtlSeconds; }
    public int getUnlinkCooldownDays() { return unlinkCooldownDays; }
}
