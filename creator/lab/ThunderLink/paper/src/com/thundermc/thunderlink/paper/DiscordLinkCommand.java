package com.thundermc.thunderlink.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Ejecutor de /discordlink, /desvincular y /cuenta en Paper 1.21.11.
 */
public final class DiscordLinkCommand implements CommandExecutor {

    private static final TextColor THUNDER_YELLOW = TextColor.color(0xFEEB00);
    private static final TextColor SOFT_GRAY = TextColor.color(0xB8B8C2);

    public enum Mode {
        LINK,
        UNLINK,
        ACCOUNT
    }

    private final ThunderLinkPaper plugin;
    private final Mode mode;

    public DiscordLinkCommand(ThunderLinkPaper plugin, Mode mode) {
        this.plugin = plugin;
        this.mode = mode;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Este comando solo puede usarse dentro del juego.", NamedTextColor.RED));
            return true;
        }

        if (!plugin.isDatabaseReady()) {
            player.sendMessage(Component.text("El sistema de vinculacion esta temporalmente en mantenimiento.", NamedTextColor.RED));
            return true;
        }

        UUID uuid = player.getUniqueId();
        boolean isBedrock = plugin.isBedrockPlayer(uuid);

        switch (mode) {
            case LINK -> handleLink(player, uuid, isBedrock);
            case UNLINK -> handleUnlink(player, uuid, args);
            case ACCOUNT -> handleAccount(player, uuid, isBedrock);
        }
        return true;
    }

    private void handleLink(Player player, UUID uuid, boolean isBedrock) {
        plugin.getDatabase().getAccountState(uuid).thenAccept(optState -> {
            if (optState.isPresent()) {
                DatabaseManager.AccountState state = optState.get();
                if (state.isLinked()) {
                    sendSync(player, Component.text()
                            .append(prefix())
                            .append(Component.text("Tu cuenta ya esta vinculada al Discord ID ", NamedTextColor.GREEN))
                            .append(Component.text(state.discordId(), THUNDER_YELLOW, TextDecoration.BOLD))
                            .append(Component.text(". Usa ", SOFT_GRAY))
                            .append(Component.text("/cuenta", NamedTextColor.WHITE))
                            .append(Component.text(" para ver detalles.", SOFT_GRAY))
                            .build());
                    return;
                }
                if (state.cooldownUntil() != null && state.cooldownUntil().isAfter(Instant.now())) {
                    String remaining = formatDuration(Duration.between(Instant.now(), state.cooldownUntil()));
                    sendSync(player, Component.text()
                            .append(prefix())
                            .append(Component.text("Debes esperar ", NamedTextColor.RED))
                            .append(Component.text(remaining, THUNDER_YELLOW, TextDecoration.BOLD))
                            .append(Component.text(" antes de volver a vincular una cuenta.", NamedTextColor.RED))
                            .build());
                    return;
                }
            }

            plugin.getDatabase().getOrCreateOtp(uuid, player.getName(), isBedrock).thenAccept(otp -> {
                long secondsLeft = Math.max(1, Duration.between(Instant.now(), otp.expiresAt()).getSeconds());
                String mins = (secondsLeft / 60) + "m " + (secondsLeft % 60) + "s";

                Component copyBtn = Component.text(" [COPIAR CODIGO]", NamedTextColor.GREEN, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.copyToClipboard(otp.code()))
                        .hoverEvent(HoverEvent.showText(Component.text("Haz clic para copiar: " + otp.code(), THUNDER_YELLOW)));

                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    player.sendMessage(Component.empty());
                    player.sendMessage(Component.text("⚡ VINCULACION THUNDERMC ↔ DISCORD", THUNDER_YELLOW, TextDecoration.BOLD));
                    player.sendMessage(Component.text()
                            .append(Component.text("  Tu codigo: ", SOFT_GRAY))
                            .append(Component.text(otp.code(), THUNDER_YELLOW, TextDecoration.BOLD)
                                    .clickEvent(ClickEvent.copyToClipboard(otp.code())))
                            .append(copyBtn)
                            .build());
                    player.sendMessage(Component.text("  1. Entra al Discord oficial de ThunderMC.", SOFT_GRAY));
                    player.sendMessage(Component.text("  2. Pulsa 'Vincular Cuenta' e introduce este codigo.", SOFT_GRAY));
                    player.sendMessage(Component.text("  Expira en: " + mins + " | Requisito: cuenta Discord >= 14 dias.", NamedTextColor.DARK_GRAY));
                    player.sendMessage(Component.empty());
                });
            }).exceptionally(ex -> {
                sendSync(player, Component.text("Error al generar tu codigo. Intentalo de nuevo.", NamedTextColor.RED));
                return null;
            });
        }).exceptionally(ex -> {
            sendSync(player, Component.text("Error consultando tu estado de vinculacion.", NamedTextColor.RED));
            return null;
        });
    }

    private void handleUnlink(Player player, UUID uuid, String[] args) {
        if (args.length == 0 || !args[0].equalsIgnoreCase("confirmar")) {
            player.sendMessage(Component.text()
                    .append(prefix())
                    .append(Component.text("Atencion: desvincular aplicara un cooldown de ", NamedTextColor.YELLOW))
                    .append(Component.text(plugin.getDatabase().getUnlinkCooldownDays() + " dias", THUNDER_YELLOW, TextDecoration.BOLD))
                    .append(Component.text(". Ejecuta ", NamedTextColor.YELLOW))
                    .append(Component.text("/desvincular confirmar", NamedTextColor.WHITE, TextDecoration.BOLD)
                            .clickEvent(ClickEvent.suggestCommand("/desvincular confirmar")))
                    .append(Component.text(" para continuar.", NamedTextColor.YELLOW))
                    .build());
            return;
        }

        plugin.getDatabase().unlinkAccount(uuid).thenAccept(unlinked -> {
            if (!unlinked) {
                sendSync(player, Component.text()
                        .append(prefix())
                        .append(Component.text("No tienes ninguna cuenta de Discord vinculada.", NamedTextColor.RED))
                        .build());
                return;
            }
            sendSync(player, Component.text()
                    .append(prefix())
                    .append(Component.text("Cuenta desvinculada correctamente. Podras volver a vincular en ", NamedTextColor.GREEN))
                    .append(Component.text(plugin.getDatabase().getUnlinkCooldownDays() + " dias.", THUNDER_YELLOW))
                    .build());
        }).exceptionally(ex -> {
            sendSync(player, Component.text("Error al desvincular la cuenta.", NamedTextColor.RED));
            return null;
        });
    }

    private void handleAccount(Player player, UUID uuid, boolean isBedrock) {
        plugin.getDatabase().getAccountState(uuid).thenAccept(optState ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    player.sendMessage(Component.empty());
                    player.sendMessage(Component.text("⚡ ESTADO DE CUENTA THUNDERLINK", THUNDER_YELLOW, TextDecoration.BOLD));
                    player.sendMessage(Component.text("  Jugador: " + player.getName() + (isBedrock ? " (Bedrock)" : " (Java)"), SOFT_GRAY));

                    if (optState.isPresent() && optState.get().isLinked()) {
                        player.sendMessage(Component.text()
                                .append(Component.text("  Estado: ", SOFT_GRAY))
                                .append(Component.text("VINCULADA", NamedTextColor.GREEN, TextDecoration.BOLD))
                                .build());
                        player.sendMessage(Component.text("  Discord ID: " + optState.get().discordId(), SOFT_GRAY));
                    } else {
                        player.sendMessage(Component.text()
                                .append(Component.text("  Estado: ", SOFT_GRAY))
                                .append(Component.text("NO VINCULADA", NamedTextColor.RED, TextDecoration.BOLD))
                                .append(Component.text(" (usa /discordlink)", SOFT_GRAY))
                                .build());
                    }
                    player.sendMessage(Component.empty());
                })
        );
    }

    private void sendSync(Player player, Component msg) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.sendMessage(msg);
            }
        });
    }

    private static Component prefix() {
        return Component.text("[ThunderLink] ", THUNDER_YELLOW, TextDecoration.BOLD);
    }

    private static String formatDuration(Duration d) {
        long days = d.toDays();
        long hours = d.toHoursPart();
        long mins = d.toMinutesPart();
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + mins + "m";
        return Math.max(1, mins) + "m";
    }
}
