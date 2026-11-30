package com.thundermc.thunderlink.velocity;

import org.slf4j.Logger;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Capa de persistencia MySQL asincrona con pool ligero y creacion automatica de esquema.
 */
public final class DatabaseManager {

    private static final String OTP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RNG = new SecureRandom();

    private final ConfigManager config;
    private final Logger logger;
    private final ExecutorService executor;
    private final BlockingQueue<Connection> pool;
    private final String jdbcUrl;

    public DatabaseManager(ConfigManager config, Logger logger) {
        this.config = config;
        this.logger = logger;
        this.pool = new ArrayBlockingQueue<>(config.getPoolSize());
        this.executor = Executors.newFixedThreadPool(config.getPoolSize(), r -> {
            Thread t = new Thread(r, "ThunderLink-DB");
            t.setDaemon(true);
            return t;
        });
        this.jdbcUrl = String.format(
                "jdbc:mysql://%s:%d/%s?useSSL=%s&allowPublicKeyRetrieval=true&autoReconnect=true&characterEncoding=UTF-8",
                config.getMysqlHost(),
                config.getMysqlPort(),
                config.getMysqlDatabase(),
                config.isMysqlUseSsl()
        );
    }

    public boolean initialize() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            logger.error("No se encontro el driver MySQL (com.mysql.cj.jdbc.Driver).", e);
            return false;
        }

        if (config.getMysqlUsername().isEmpty() || "CAMBIAR_USUARIO".equals(config.getMysqlUsername())) {
            logger.warn("Configura mysql.username y mysql.password en plugins/thunderlink/config.properties.");
            return false;
        }

        try (Connection conn = borrowConnection()) {
            createSchema(conn);
            returnConnection(conn);
            logger.info("Conexion MySQL verificada y esquema ThunderLink listo.");
            return true;
        } catch (SQLException e) {
            logger.error("Error conectando a MySQL ({}:{}): {}", config.getMysqlHost(), config.getMysqlPort(), e.getMessage());
            return false;
        }
    }

    private Connection borrowConnection() throws SQLException {
        Connection conn = pool.poll();
        if (conn != null) {
            try {
                if (!conn.isClosed() && conn.isValid(2)) {
                    return conn;
                }
            } catch (SQLException ignored) {
                closeQuietly(conn);
            }
        }
        return DriverManager.getConnection(jdbcUrl, config.getMysqlUsername(), config.getMysqlPassword());
    }

    private void returnConnection(Connection conn) {
        if (conn == null) return;
        try {
            if (!conn.isClosed() && pool.offer(conn)) {
                return;
            }
        } catch (SQLException ignored) {
        }
        closeQuietly(conn);
    }

    private void closeQuietly(Connection conn) {
        try {
            if (conn != null) conn.close();
        } catch (SQLException ignored) {
        }
    }

    private void createSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS tl_accounts (
                    mc_uuid VARCHAR(36) PRIMARY KEY,
                    mc_name VARCHAR(32) NOT NULL,
                    discord_id VARCHAR(32) NULL UNIQUE,
                    is_bedrock BOOLEAN NOT NULL DEFAULT FALSE,
                    linked_at TIMESTAMP NULL,
                    unlinked_at TIMESTAMP NULL,
                    cooldown_until TIMESTAMP NULL,
                    INDEX idx_mc_name (mc_name)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS tl_codes (
                    code VARCHAR(16) PRIMARY KEY,
                    mc_uuid VARCHAR(36) NOT NULL,
                    mc_name VARCHAR(32) NOT NULL,
                    is_bedrock BOOLEAN NOT NULL DEFAULT FALSE,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    expires_at TIMESTAMP NOT NULL,
                    attempts INT NOT NULL DEFAULT 0,
                    INDEX idx_codes_uuid (mc_uuid),
                    INDEX idx_codes_expires (expires_at)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS tl_claims (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    claim_key VARCHAR(64) NOT NULL,
                    mc_uuid VARCHAR(36) NOT NULL,
                    discord_id VARCHAR(32) NOT NULL,
                    claimed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE KEY uq_claim_mc (claim_key, mc_uuid),
                    UNIQUE KEY uq_claim_discord (claim_key, discord_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS tl_reward_queue (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    mc_uuid VARCHAR(36) NOT NULL,
                    reward_key VARCHAR(64) NOT NULL,
                    payload TEXT NOT NULL,
                    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    delivered_at TIMESTAMP NULL,
                    INDEX idx_queue_pending (mc_uuid, status)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS tl_audit_log (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    mc_uuid VARCHAR(36) NULL,
                    discord_id VARCHAR(32) NULL,
                    action VARCHAR(32) NOT NULL,
                    details VARCHAR(255) NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    INDEX idx_audit_uuid (mc_uuid),
                    INDEX idx_audit_discord (discord_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        }
    }

    public CompletableFuture<Optional<AccountState>> getAccountState(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> {
            Connection conn = null;
            try {
                conn = borrowConnection();
                String sql = "SELECT discord_id, is_bedrock, linked_at, cooldown_until FROM tl_accounts WHERE mc_uuid = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, uuid.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) return Optional.empty();
                        String discordId = rs.getString("discord_id");
                        boolean isBedrock = rs.getBoolean("is_bedrock");
                        Timestamp linkedTs = rs.getTimestamp("linked_at");
                        Timestamp cooldownTs = rs.getTimestamp("cooldown_until");
                        return Optional.of(new AccountState(
                                discordId,
                                isBedrock,
                                linkedTs != null ? linkedTs.toInstant() : null,
                                cooldownTs != null ? cooldownTs.toInstant() : null
                        ));
                    }
                }
            } catch (SQLException e) {
                logger.error("Error consultando estado de cuenta {}", uuid, e);
                throw new RuntimeException(e);
            } finally {
                returnConnection(conn);
            }
        }, executor);
    }

    public CompletableFuture<OtpResult> getOrCreateOtp(UUID uuid, String mcName, boolean isBedrock) {
        return CompletableFuture.supplyAsync(() -> {
            Connection conn = null;
            try {
                conn = borrowConnection();

                // 1. Limpiar codigos expirados del jugador
                try (PreparedStatement del = conn.prepareStatement(
                        "DELETE FROM tl_codes WHERE mc_uuid = ? AND expires_at <= NOW()")) {
                    del.setString(1, uuid.toString());
                    del.executeUpdate();
                }

                // 2. Reutilizar codigo activo si existe
                try (PreparedStatement find = conn.prepareStatement(
                        "SELECT code, expires_at FROM tl_codes WHERE mc_uuid = ? AND expires_at > NOW() LIMIT 1")) {
                    find.setString(1, uuid.toString());
                    try (ResultSet rs = find.executeQuery()) {
                        if (rs.next()) {
                            return new OtpResult(rs.getString("code"), rs.getTimestamp("expires_at").toInstant(), true);
                        }
                    }
                }

                // 3. Generar nuevo codigo OTP criptografico
                String code = generateOtpCode(config.getOtpLength());
                Instant expiresAt = Instant.now().plus(config.getOtpTtlSeconds(), ChronoUnit.SECONDS);

                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO tl_codes (code, mc_uuid, mc_name, is_bedrock, expires_at) VALUES (?, ?, ?, ?, ?)")) {
                    ins.setString(1, code);
                    ins.setString(2, uuid.toString());
                    ins.setString(3, mcName);
                    ins.setBoolean(4, isBedrock);
                    ins.setTimestamp(5, Timestamp.from(expiresAt));
                    ins.executeUpdate();
                }

                logAudit(conn, uuid.toString(), null, "OTP_GENERATED", "Server link code generated");
                return new OtpResult(code, expiresAt, false);
            } catch (SQLException e) {
                logger.error("Error generando OTP para {}", mcName, e);
                throw new RuntimeException(e);
            } finally {
                returnConnection(conn);
            }
        }, executor);
    }

    public CompletableFuture<Boolean> unlinkAccount(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> {
            Connection conn = null;
            try {
                conn = borrowConnection();
                String discordId = null;
                try (PreparedStatement sel = conn.prepareStatement(
                        "SELECT discord_id FROM tl_accounts WHERE mc_uuid = ? AND discord_id IS NOT NULL")) {
                    sel.setString(1, uuid.toString());
                    try (ResultSet rs = sel.executeQuery()) {
                        if (!rs.next()) return false;
                        discordId = rs.getString("discord_id");
                    }
                }

                Instant cooldownUntil = Instant.now().plus(config.getUnlinkCooldownDays(), ChronoUnit.DAYS);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE tl_accounts SET discord_id = NULL, unlinked_at = NOW(), cooldown_until = ? WHERE mc_uuid = ?")) {
                    upd.setTimestamp(1, Timestamp.from(cooldownUntil));
                    upd.setString(2, uuid.toString());
                    upd.executeUpdate();
                }

                logAudit(conn, uuid.toString(), discordId, "UNLINK", "Unlinked in-game; cooldown " + config.getUnlinkCooldownDays() + "d");
                return true;
            } catch (SQLException e) {
                logger.error("Error desvinculando cuenta {}", uuid, e);
                throw new RuntimeException(e);
            } finally {
                returnConnection(conn);
            }
        }, executor);
    }

    private void logAudit(Connection conn, String mcUuid, String discordId, String action, String details) {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO tl_audit_log (mc_uuid, discord_id, action, details) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, mcUuid);
            ps.setString(2, discordId);
            ps.setString(3, action);
            ps.setString(4, details);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warn("No se pudo registrar auditoria {}: {}", action, e.getMessage());
        }
    }

    private static String generateOtpCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(OTP_ALPHABET.charAt(RNG.nextInt(OTP_ALPHABET.length())));
        }
        return sb.toString();
    }

    public void shutdown() {
        executor.shutdownNow();
        Connection conn;
        while ((conn = pool.poll()) != null) {
            closeQuietly(conn);
        }
    }

    public record AccountState(String discordId, boolean isBedrock, Instant linkedAt, Instant cooldownUntil) {
        public boolean isLinked() {
            return discordId != null && !discordId.isBlank();
        }
    }

    public record OtpResult(String code, Instant expiresAt, boolean reused) {}
}
