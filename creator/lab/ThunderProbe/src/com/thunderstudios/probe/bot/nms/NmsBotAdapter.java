package com.thunderstudios.probe.bot.nms;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.UUID;

/**
 * Version-isolated NMS adapter interface for synthetic players.
 * Keeps all Paper 1.21.11 internals decoupled behind a clean boundary.
 */
public interface NmsBotAdapter {

    SyntheticBot spawnBot(String name, UUID uuid, Location anchor, int viewDistance);

    void despawnBot(SyntheticBot bot, boolean cleanupPlayerdata);

    void tickBot(SyntheticBot bot);

    void moveBotStep(SyntheticBot bot, double dx, double dy, double dz, float yaw, float pitch, boolean sprinting, int arenaRadius);

    void swingAndAttack(SyntheticBot bot, Entity target);

    long getTotalPacketsSuppressed();

    int purgeOrphanedPlayerdata(String botNamePrefix);
}
