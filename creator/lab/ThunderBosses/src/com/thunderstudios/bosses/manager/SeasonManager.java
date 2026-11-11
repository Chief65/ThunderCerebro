package com.thunderstudios.bosses.manager;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.BossDefinition;
import com.thunderstudios.bosses.model.WeeklyPlayerStats;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

public class SeasonManager {

    private final ThunderBossesPlugin plugin;
    private int currentSeasonId = 1;
    private long seasonEndTime = 0;
    private BukkitTask seasonCheckTask;

    public SeasonManager(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        long seasonDuration = plugin.getConfigManager().getWeeklySeasonDays() * 24L * 3600L * 1000L;
        currentSeasonId = plugin.getDatabaseManager().getOrCreateCurrentSeason(seasonDuration);
        seasonEndTime = plugin.getDatabaseManager().getSeasonEndTime(currentSeasonId);

        // Comprobacion periodica cada 60 segundos
        seasonCheckTask = new BukkitRunnable() {
            @Override
            public void run() {
                checkSeasonCycle();
            }
        }.runTaskTimer(plugin, 100L, 1200L);
    }

    public void stop() {
        if (seasonCheckTask != null) {
            seasonCheckTask.cancel();
            seasonCheckTask = null;
        }
    }

    public synchronized void checkSeasonCycle() {
        long now = System.currentTimeMillis();
        if (now >= seasonEndTime) {
            plugin.getLogger().info("¡Fin de la Temporada #" + currentSeasonId + "! Repartiendo premios semanales...");
            distributeWeeklyRewards(currentSeasonId);

            long seasonDuration = plugin.getConfigManager().getWeeklySeasonDays() * 24L * 3600L * 1000L;
            currentSeasonId = plugin.getDatabaseManager().getOrCreateCurrentSeason(seasonDuration);
            seasonEndTime = plugin.getDatabaseManager().getSeasonEndTime(currentSeasonId);

            Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(
                    "§6§l[!] §a¡Ha iniciado una nueva Temporada Semanal de Jefes (#" + currentSeasonId + ")! §eLos premios han sido depositados en los buzones de los campeones."
            ));
        }
    }

    public void distributeWeeklyRewards(int seasonId) {
        for (BossDefinition boss : plugin.getConfigManager().getAllBosses()) {
            // Reparto por Kills
            List<WeeklyPlayerStats> topKills = plugin.getDatabaseManager().getTopKills(seasonId, boss.getId(), 10);
            for (int i = 0; i < topKills.size(); i++) {
                WeeklyPlayerStats stat = topKills.get(i);
                int rank = i + 1;
                String tier = resolveTier(rank);
                List<String> cmds = boss.getWeeklyRewardCommands(tier);
                String title = boss.getWeeklyRewardTitle(tier) + " (Kills #" + rank + ")";
                plugin.getMailboxManager().depositReward(stat.getPlayerUuid(), title, cmds);
            }

            // Reparto por Daño
            List<WeeklyPlayerStats> topDamage = plugin.getDatabaseManager().getTopDamage(seasonId, boss.getId(), 10);
            for (int i = 0; i < topDamage.size(); i++) {
                WeeklyPlayerStats stat = topDamage.get(i);
                int rank = i + 1;
                String tier = resolveTier(rank);
                List<String> cmds = boss.getWeeklyRewardCommands(tier);
                String title = boss.getWeeklyRewardTitle(tier) + " (DMG #" + rank + ")";
                plugin.getMailboxManager().depositReward(stat.getPlayerUuid(), title, cmds);
            }
        }
    }

    private String resolveTier(int rank) {
        if (rank == 1) return "top1";
        if (rank == 2) return "top2";
        if (rank == 3) return "top3";
        return "top10";
    }

    public int getCurrentSeasonId() {
        return currentSeasonId;
    }

    public long getSeasonEndTime() {
        return seasonEndTime;
    }

    public long getRemainingSeconds() {
        return Math.max(0, (seasonEndTime - System.currentTimeMillis()) / 1000L);
    }
}
