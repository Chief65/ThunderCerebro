package com.thunderstudios.probe.bot;

import com.thunderstudios.probe.db.TelemetryDatabase;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerKickEvent;

import java.util.function.LongSupplier;

/**
 * Prevents synthetic in-memory bots from being kicked by channel-injection guards
 * (e.g. PacketEvents) while recording genuine gameplay/anticheat kicks as QA findings.
 */
public final class BotProtectionListener implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final BotManager botManager;
    private final TelemetryDatabase db;
    private final LongSupplier runIdSupplier;

    public BotProtectionListener(BotManager botManager, TelemetryDatabase db, LongSupplier runIdSupplier) {
        this.botManager = botManager;
        this.db = db;
        this.runIdSupplier = runIdSupplier;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotKick(PlayerKickEvent event) {
        if (!botManager.isBot(event.getPlayer().getUniqueId()) && !botManager.isBotName(event.getPlayer().getName())) return;

        String reason = LEGACY.serialize(event.reason());
        String lower = reason.toLowerCase();

        // Cancel synthetic-channel injection kicks so bots stay alive for full RPG/GUI/command testing
        if (lower.contains("packetevents") || lower.contains("failed to inject")) {
            event.setCancelled(true);
            return;
        }

        // Record any other plugin kick (e.g., Anticheat false positive, spam filter, crash guard)
        long runId = runIdSupplier.getAsLong();
        if (runId > 0) {
            db.insertFinding(runId, "BOT_LIFECYCLE", "WARN", "Server/Plugin",
                    "Bot expulsado durante prueba: " + event.getPlayer().getName(),
                    "{\"bot\":\"" + event.getPlayer().getName() + "\",\"cause\":\"" + event.getCause().name()
                            + "\",\"reason\":\"" + reason.replace("\"", "'").replace("\n", " ") + "\"}");
        }
    }
}
