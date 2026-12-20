package com.thunderstudios.cosmetics.modules.glow;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Intercepta paquetes TEAMS (incluidos los de TAB) para aplicar el NamedTextColor del Glow
 * sin romper los prefijos ni scoreboards de TAB.
 */
public class GlowPacketHook extends PacketListenerAbstract {

    private final GlowManager glowManager;
    private final Map<String, String> playerToTeam = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> teamToPlayers = new ConcurrentHashMap<>();
    private final Map<String, TeamSnapshot> teamSnapshots = new ConcurrentHashMap<>();

    public GlowPacketHook(GlowManager glowManager) {
        super(PacketListenerPriority.HIGH);
        this.glowManager = glowManager;
    }

    public void register() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    public void unregister() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
        playerToTeam.clear();
        teamToPlayers.clear();
        teamSnapshots.clear();
    }

    public void removePlayer(String playerName) {
        if (playerName == null) return;
        String oldTeam = playerToTeam.remove(playerName);
        if (oldTeam != null) {
            Set<String> members = teamToPlayers.get(oldTeam);
            if (members != null) {
                members.remove(playerName);
                if (members.isEmpty()) {
                    teamToPlayers.remove(oldTeam, members);
                }
            }
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.TEAMS) {
            return;
        }

        WrapperPlayServerTeams wrapper = new WrapperPlayServerTeams(event);
        String teamName = wrapper.getTeamName();
        // Ignorar teams fallback internos tcg_* para no corromper el mapeo del team real de TAB
        if (teamName != null && teamName.startsWith("tcg_")) {
            return;
        }
        WrapperPlayServerTeams.TeamMode mode = wrapper.getTeamMode();

        if (mode == WrapperPlayServerTeams.TeamMode.REMOVE) {
            teamSnapshots.remove(teamName);
            Set<String> removedMembers = teamToPlayers.remove(teamName);
            if (removedMembers != null) {
                for (String member : removedMembers) {
                    playerToTeam.remove(member, teamName);
                }
            }
            return;
        }

        Collection<String> players = wrapper.getPlayers();
        if (players != null && !players.isEmpty()) {
            if (mode == WrapperPlayServerTeams.TeamMode.CREATE || mode == WrapperPlayServerTeams.TeamMode.ADD_ENTITIES) {
                Set<String> members = teamToPlayers.computeIfAbsent(teamName, k -> ConcurrentHashMap.newKeySet());
                for (String entry : players) {
                    String prevTeam = playerToTeam.put(entry, teamName);
                    if (prevTeam != null && !prevTeam.equals(teamName)) {
                        Set<String> prevMembers = teamToPlayers.get(prevTeam);
                        if (prevMembers != null) prevMembers.remove(entry);
                    }
                    members.add(entry);
                }
            } else if (mode == WrapperPlayServerTeams.TeamMode.REMOVE_ENTITIES) {
                Set<String> members = teamToPlayers.get(teamName);
                for (String entry : players) {
                    playerToTeam.remove(entry, teamName);
                    if (members != null) members.remove(entry);
                }
            }
        }

        if (wrapper.getTeamInfo().isPresent()) {
            WrapperPlayServerTeams.ScoreBoardTeamInfo info = wrapper.getTeamInfo().get();
            // Guardar snapshot original (sin nuestro override) para poder restaurarlo al quitar glow
            teamSnapshots.put(teamName, new TeamSnapshot(
                    info.getDisplayName(),
                    info.getPrefix(),
                    info.getSuffix(),
                    info.getTagVisibility(),
                    info.getCollisionRule(),
                    info.getColor(),
                    info.getOptionData()
            ));

            NamedTextColor glowColor = findGlowColorForTeam(teamName, players);
            if (glowColor != null && info.getColor() != glowColor) {
                info.setColor(glowColor);
                event.markForReEncode(true);
            }
        }
    }

    private NamedTextColor findGlowColorForTeam(String teamName, Collection<String> packetPlayers) {
        if (packetPlayers != null) {
            for (String entry : packetPlayers) {
                NamedTextColor c = getActiveGlowColorByName(entry);
                if (c != null) return c;
            }
        }
        Set<String> members = teamToPlayers.get(teamName);
        if (members != null) {
            for (String entry : members) {
                NamedTextColor c = getActiveGlowColorByName(entry);
                if (c != null) return c;
            }
        }
        return null;
    }

    private NamedTextColor getActiveGlowColorByName(String playerName) {
        if (playerName == null) return null;
        java.util.UUID uuid = glowManager.getUuidByName(playerName);
        if (uuid == null) return null;
        String active = glowManager.getActiveGlow(uuid);
        if (active == null) return null;
        String resolved = glowManager.resolveEffectiveColor(uuid, active);
        return ColorUtil.parseNamedColor(resolved);
    }

    public boolean hasExternalTeam(String playerName) {
        if (playerName == null) return false;
        String teamName = playerToTeam.get(playerName);
        return teamName != null && teamSnapshots.containsKey(teamName);
    }

    /**
     * Envia una actualizacion inmediata del color del Team del jugador a todos los jugadores online
     * usando sendPacketSilently para evitar bucles de re-intercepcion y corrupcion de snapshots.
     */
    public void pushTeamColorUpdate(Player target, NamedTextColor overrideColor) {
        String teamName = playerToTeam.get(target.getName());
        if (teamName == null) return;
        TeamSnapshot snap = teamSnapshots.get(teamName);
        if (snap == null) return;

        NamedTextColor colorToSend = overrideColor != null ? overrideColor : snap.originalColor();
        WrapperPlayServerTeams.ScoreBoardTeamInfo updated = new WrapperPlayServerTeams.ScoreBoardTeamInfo(
                snap.displayName(),
                snap.prefix(),
                snap.suffix(),
                snap.tagVisibility(),
                snap.collisionRule(),
                colorToSend,
                snap.optionData()
        );
        WrapperPlayServerTeams packet = new WrapperPlayServerTeams(
                teamName,
                WrapperPlayServerTeams.TeamMode.UPDATE,
                updated
        );

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(viewer, packet);
        }
    }

    private record TeamSnapshot(
            net.kyori.adventure.text.Component displayName,
            net.kyori.adventure.text.Component prefix,
            net.kyori.adventure.text.Component suffix,
            WrapperPlayServerTeams.NameTagVisibility tagVisibility,
            WrapperPlayServerTeams.CollisionRule collisionRule,
            NamedTextColor originalColor,
            WrapperPlayServerTeams.OptionData optionData
    ) {}
}
