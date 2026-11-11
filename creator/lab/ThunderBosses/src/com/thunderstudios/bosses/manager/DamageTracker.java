package com.thunderstudios.bosses.manager;

import com.thunderstudios.bosses.ThunderBossesPlugin;
import com.thunderstudios.bosses.model.ActiveBossFight;
import com.thunderstudios.bosses.model.BossDefinition;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DamageTracker {

    private final ThunderBossesPlugin plugin;
    private final Map<UUID, ActiveBossFight> activeFights = new ConcurrentHashMap<>();

    public DamageTracker(ThunderBossesPlugin plugin) {
        this.plugin = plugin;
    }

    public void registerFight(Entity entity, BossDefinition definition) {
        if (entity == null || definition == null) return;
        ActiveBossFight fight = new ActiveBossFight(definition, entity);
        activeFights.put(entity.getUniqueId(), fight);
    }

    public ActiveBossFight getFight(Entity entity) {
        if (entity == null) return null;
        return activeFights.get(entity.getUniqueId());
    }

    public void unregisterFight(Entity entity) {
        if (entity == null) return;
        ActiveBossFight fight = activeFights.remove(entity.getUniqueId());
        if (fight != null) {
            fight.setFinished(true);
        }
    }

    public void handleDamage(Entity boss, Entity damager, double damage) {
        ActiveBossFight fight = getFight(boss);
        if (fight == null || fight.isFinished()) return;

        Player player = resolvePlayerDamager(damager);
        if (player != null && player.isOnline()) {
            fight.recordDamage(player, damage);
        }
    }

    public void handleBossDefeat(Entity boss, Player killer) {
        ActiveBossFight fight = activeFights.remove(boss.getUniqueId());
        if (fight == null || fight.isFinished()) return;
        fight.setFinished(true);

        BossDefinition def = fight.getDefinition();
        int seasonId = plugin.getSeasonManager().getCurrentSeasonId();

        List<Map.Entry<UUID, Double>> topDealers = fight.getTopDamageDealers();
        double totalDmg = fight.getTotalDamage();

        // 1. Mensaje de derrota
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(
                "§4§l⚔ ¡" + def.getDisplayName() + " §4§lHA SIDO DERROTADO! ⚔"
        ));

        if (!topDealers.isEmpty()) {
            Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize("§6§l🏆 TOP DAÑO DE LA BATALLA:"));
            for (int i = 0; i < Math.min(3, topDealers.size()); i++) {
                Map.Entry<UUID, Double> entry = topDealers.get(i);
                String name = fight.getPlayerName(entry.getKey());
                double dmg = entry.getValue();
                double pct = totalDmg > 0 ? (dmg / totalDmg) * 100.0 : 0.0;
                String medal = (i == 0) ? "§e🥇" : (i == 1) ? "§f🥈" : "§c🥉";
                Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(
                        medal + " §f" + name + " §7- §c" + String.format(Locale.US, "%,.0f", dmg) + " DMG §8(" + String.format(Locale.US, "%.1f%%", pct) + ")"
                ));
            }
        }

        // 2. Actualizar estadisticas en base de datos & repartir premios inmediatos
        for (int rank = 1; rank <= topDealers.size(); rank++) {
            Map.Entry<UUID, Double> entry = topDealers.get(rank - 1);
            UUID pUuid = entry.getKey();
            String pName = fight.getPlayerName(pUuid);
            double dmg = entry.getValue();
            boolean isKiller = (killer != null && killer.getUniqueId().equals(pUuid));

            // Actualizar BD semanal
            plugin.getDatabaseManager().addCombatStats(seasonId, def.getId(), pUuid, pName, isKiller, dmg);

            // Determinar Tier de Recompensa
            String tier;
            if (rank == 1) tier = "top1";
            else if (rank == 2) tier = "top2";
            else if (rank == 3) tier = "top3";
            else if (rank <= 10) tier = "top10";
            else tier = "participation";

            List<String> cmds = def.getFightRewardCommands(tier);
            String title = def.getFightRewardTitle(tier) + " - " + def.getDisplayName();
            plugin.getMailboxManager().depositReward(pUuid, title, cmds);
        }

        // Sonido de victoria global a jugadores cercanos
        for (Player p : boss.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(boss.getLocation()) < 4900.0) {
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1.0f);
            }
        }
    }

    public void handleBossTimeout(Entity boss) {
        ActiveBossFight fight = activeFights.remove(boss.getUniqueId());
        if (fight == null || fight.isFinished()) return;
        fight.setFinished(true);

        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(
                "§c§l[!] §e" + fight.getDefinition().getDisplayName() + " §cha escapado al abismo tras agotarse el tiempo de combate."
        ));

        if (boss.isValid()) {
            boss.remove();
        }
    }

    private Player resolvePlayerDamager(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (damager instanceof Tameable tame && tame.getOwner() instanceof Player p) return p;
        return null;
    }

    public Collection<ActiveBossFight> getActiveFights() {
        return Collections.unmodifiableCollection(activeFights.values());
    }
}
