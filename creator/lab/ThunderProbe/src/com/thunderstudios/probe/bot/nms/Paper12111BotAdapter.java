package com.thunderstudios.probe.bot.nms;

import com.mojang.authlib.GameProfile;
import io.papermc.paper.util.KeepAlive;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

/**
 * Native Paper 1.21.11 Mojang-mapped NMS ServerPlayer adapter.
 * Registers real ServerPlayers via PlayerList.placeNewPlayer so all Bukkit/Paper plugins
 * and real players see and interact with synthetic players identically to humans.
 */
public final class Paper12111BotAdapter implements NmsBotAdapter {

    private final Logger logger;
    private final AtomicLong totalPacketsSuppressed = new AtomicLong(0);

    public Paper12111BotAdapter(Logger logger) {
        this.logger = logger;
    }

    @Override
    public SyntheticBot spawnBot(String name, UUID uuid, Location anchor, int viewDistance) {
        DedicatedServer mcServer = ((CraftServer) Bukkit.getServer()).getServer();
        ServerLevel level = ((CraftWorld) anchor.getWorld()).getHandle();

        GameProfile profile = new GameProfile(uuid, name);
        ClientInformation clientInfo = new ClientInformation(
                "es_es",
                viewDistance,
                ChatVisiblity.FULL,
                true,
                0x7F,
                HumanoidArm.RIGHT,
                false,
                true,
                ParticleStatus.MINIMAL
        );

        ServerPlayer nmsPlayer = new ServerPlayer(mcServer, level, profile, clientInfo);
        nmsPlayer.snapTo(anchor.getX(), anchor.getY(), anchor.getZ(), anchor.getYaw(), anchor.getPitch());

        FakeConnection fakeConn = new FakeConnection(totalPacketsSuppressed);
        CommonListenerCookie cookie = new CommonListenerCookie(
                profile,
                1,
                clientInfo,
                false,
                "thunderprobe-1.21.11",
                Set.of(),
                new KeepAlive()
        );

        mcServer.getPlayerList().placeNewPlayer(fakeConn, nmsPlayer, cookie);

        Player bukkitPlayer = nmsPlayer.getBukkitEntity();
        bukkitPlayer.setOp(false);
        nmsPlayer.setGameMode(GameType.SURVIVAL);

        // Keep bot anchored in the designated shared-chunk arena even if a spawn plugin moved it
        if (!bukkitPlayer.getWorld().equals(anchor.getWorld())
                || bukkitPlayer.getLocation().distanceSquared(anchor) > 100.0) {
            bukkitPlayer.teleport(anchor);
        }

        if (nmsPlayer.connection != null) {
            nmsPlayer.connection.resetPosition();
        }

        double heading = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2.0);
        return new SyntheticBot(uuid, name, bukkitPlayer, nmsPlayer, fakeConn, anchor, heading);
    }

    @Override
    public void despawnBot(SyntheticBot bot, boolean cleanupPlayerdata) {
        if (bot == null) return;
        ServerPlayer nmsPlayer = (ServerPlayer) bot.getNmsHandle();
        DedicatedServer mcServer = ((CraftServer) Bukkit.getServer()).getServer();

        try {
            if (bot.getBukkitPlayer().isOnline()) {
                bot.getBukkitPlayer().closeInventory();
            }
        } catch (Throwable ignored) {}

        try {
            mcServer.getPlayerList().remove(nmsPlayer);
        } catch (Throwable t) {
            logger.warning("[ThunderProbe] Error al remover bot " + bot.getName() + ": " + t.getMessage());
        }

        bot.getConnection().closeChannelCleanly();

        if (cleanupPlayerdata) {
            deletePlayerdataFiles(bot.getUuid());
        }
    }

    @Override
    public void tickBot(SyntheticBot bot) {
        ServerPlayer nms = (ServerPlayer) bot.getNmsHandle();
        if (nms == null || !bot.getBukkitPlayer().isOnline()) return;

        try {
            if (nms.isDeadOrDying()) {
                // Auto-respawn inside arena so stress tests stay continuous
                bot.getBukkitPlayer().spigot().respawn();
                bot.getBukkitPlayer().teleport(bot.getAnchor());
                return;
            }
            nms.doTick();
            if (nms.connection != null) {
                nms.connection.resetPosition();
            }
        } catch (Throwable t) {
            logger.warning("[ThunderProbe] Excepcion en tickBot(" + bot.getName() + "): " + t.getMessage());
        }
    }

    @Override
    public void moveBotStep(SyntheticBot bot, double dx, double dy, double dz, float yaw, float pitch, boolean sprinting, int arenaRadius) {
        ServerPlayer nms = (ServerPlayer) bot.getNmsHandle();
        Player bukkit = bot.getBukkitPlayer();
        if (nms == null || !bukkit.isOnline()) return;

        Location from = bukkit.getLocation();
        Location anchor = bot.getAnchor();

        // Clamp target displacement inside shared-chunk arena around anchor
        double nextX = from.getX() + dx;
        double nextZ = from.getZ() + dz;
        double offX = nextX - anchor.getX();
        double offZ = nextZ - anchor.getZ();
        double distSq = offX * offX + offZ * offZ;
        double maxR = Math.max(3.0, arenaRadius);
        if (distSq > maxR * maxR) {
            // Turn back toward anchor
            double toAnchor = Math.atan2(anchor.getZ() - from.getZ(), anchor.getX() - from.getX());
            bot.setHeadingRad(toAnchor);
            dx = Math.cos(toAnchor) * 0.28;
            dz = Math.sin(toAnchor) * 0.28;
            yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        }

        // Apply light gravity when airborne
        double finalDy = dy;
        if (!nms.onGround() && finalDy <= 0.0) {
            finalDy = -0.35;
        }

        Location proposedTo = from.clone().add(dx, finalDy, dz);
        proposedTo.setYaw(yaw);
        proposedTo.setPitch(pitch);

        // Fire genuine PlayerMoveEvent so WorldGuard, regions, movement listeners & anticheat hooks execute
        PlayerMoveEvent moveEvent = new PlayerMoveEvent(bukkit, from, proposedTo);
        Bukkit.getPluginManager().callEvent(moveEvent);
        if (moveEvent.isCancelled()) {
            // Bounce heading when blocked by a region/plugin
            bot.setHeadingRad(bot.getHeadingRad() + Math.PI * 0.75);
            return;
        }

        nms.setYRot(yaw);
        nms.setYHeadRot(yaw);
        nms.setXRot(pitch);
        nms.setSprinting(sprinting);
        nms.move(MoverType.PLAYER, new Vec3(dx, finalDy, dz));

        // Guard against falling into void
        if (nms.getY() < anchor.getWorld().getMinHeight() + 4) {
            bukkit.teleport(anchor);
        }
    }

    @Override
    public void swingAndAttack(SyntheticBot bot, Entity target) {
        ServerPlayer nms = (ServerPlayer) bot.getNmsHandle();
        if (nms == null || !bot.getBukkitPlayer().isOnline() || target == null || !target.isValid()) return;

        nms.swing(InteractionHand.MAIN_HAND);
        if (target instanceof CraftEntity craftTarget) {
            nms.attack(craftTarget.getHandle());
        }
    }

    @Override
    public long getTotalPacketsSuppressed() {
        return totalPacketsSuppressed.get();
    }

    @Override
    public int purgeOrphanedPlayerdata(String botNamePrefix) {
        int deleted = 0;
        for (int i = 1; i <= 200; i++) {
            String name = botNamePrefix + String.format("%02d", i);
            UUID uuid = deterministicBotUuid(name);
            deleted += deletePlayerdataFiles(uuid);
        }
        return deleted;
    }

    public static UUID deterministicBotUuid(String botName) {
        return UUID.nameUUIDFromBytes(("ThunderProbeBot:" + botName).getBytes(StandardCharsets.UTF_8));
    }

    private int deletePlayerdataFiles(UUID uuid) {
        int removed = 0;
        String id = uuid.toString();
        for (World world : Bukkit.getWorlds()) {
            File folder = world.getWorldFolder();
            File[] candidates = new File[]{
                    new File(folder, "playerdata/" + id + ".dat"),
                    new File(folder, "playerdata/" + id + ".dat_old"),
                    new File(folder, "stats/" + id + ".json"),
                    new File(folder, "advancements/" + id + ".json")
            };
            for (File f : candidates) {
                if (f.exists() && f.delete()) {
                    removed++;
                }
            }
        }
        return removed;
    }
}
