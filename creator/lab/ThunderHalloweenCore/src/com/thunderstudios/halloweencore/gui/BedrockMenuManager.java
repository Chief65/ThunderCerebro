package com.thunderstudios.halloweencore.gui;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.manager.MissionManager;
import com.thunderstudios.halloweencore.manager.NightMarketManager;
import com.thunderstudios.halloweencore.util.BedrockCompat;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;

/**
 * Menús nativos de Bedrock (Cumulus SimpleForm vía Floodgate) equivalentes a todos los menús Java.
 */
public class BedrockMenuManager {

    private final ThunderHalloweenCorePlugin plugin;
    private final HalloweenGuiManager gui;

    public BedrockMenuManager(ThunderHalloweenCorePlugin plugin, HalloweenGuiManager gui) {
        this.plugin = plugin;
        this.gui = gui;
    }

    private void sendForm(Player player, SimpleForm form) {
        try {
            FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo abrir formulario Bedrock para " + player.getName() + ": " + t.getMessage());
        }
    }

    private static String c(String s) {
        return ColorUtil.color(BedrockCompat.sanitize(s));
    }

    private static String formatDuration(long totalSecs) {
        long h = totalSecs / 3600L;
        long m = (totalSecs % 3600L) / 60L;
        long s = totalSecs % 60L;
        return String.format("%02dh %02dm %02ds", h, m, s);
    }

    // =========================================================================
    // 1. MENÚ PRINCIPAL
    // =========================================================================
    public void openMainMenu(Player player) {
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        IntegrationBridge bridge = plugin.getBridge();

        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
        String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        int frags = bridge.countServerItem(player, fragId);
        int essences = bridge.countServerItem(player, essId);
        int souls = bridge.getSouls(player);
        int rank = db.getPlayerRank(player.getUniqueId());

        long bossSecs = plugin.getGameplayManager().getSecondsUntilNextBoss();
        String bossTimer = plugin.getGameplayManager().isBossActiveNow()
                ? "&cACTIVO AHORA"
                : "&e" + formatDuration(bossSecs);

        long cdSecs = plugin.getConfig().getLong("trick-or-treat.cooldown-seconds", 86400L);
        long elapsed = Math.max(0L, (System.currentTimeMillis() - stats.lastTrickOrTreatMillis) / 1000L);
        String trickStatus = (elapsed >= cdSecs)
                ? "&aDISPONIBLE"
                : "&cEn " + formatDuration(cdSecs - elapsed);

        String content = c(
                "&6&lEVENTO HALLOWEEN - VALERIA\n"
                + "&7Puntos: &e" + ColorUtil.formatNum(stats.points) + " &8(#" + rank + ")\n"
                + "&7Fragmentos: &6" + frags + " &8| &7Esencias: &6" + essences + " &8| &7Almas: &3" + souls + "\n"
                + "&7Proximo Jefe (Jack Calabaza): " + bossTimer
        );

        SimpleForm form = SimpleForm.builder()
                .title(c("&8Evento Halloween - Valeria"))
                .content(content)
                .button(c("&6Tienda y Night Market\n&7Craftear Esencias y Ofertas"), FormImage.Type.PATH, "textures/items/emerald.png")
                .button(c("&dTruco o Trato Diario\n" + trickStatus), FormImage.Type.PATH, "textures/items/pumpkin_pie.png")
                .button(c("&eMisiones de Halloween\n&75 Categorias x 27 Niveles"), FormImage.Type.PATH, "textures/items/book_writable.png")
                .button(c("&bTops del Evento\n&7Ranking y Premios"), FormImage.Type.PATH, "textures/items/gold_ingot.png")
                .button(c("&cEl Rescate de Boss\n&7Nivel " + db.getUnlockedCommunityTier() + "/7 y Donaciones"), FormImage.Type.PATH, "textures/items/nether_star.png")
                .button(c("&aIr al Evento (/warp halloween)"), FormImage.Type.PATH, "textures/items/ender_pearl.png")
                .button(c("&7Ver Cinematica del Evento"), FormImage.Type.PATH, "textures/items/spyglass.png")
                .validResultHandler(resp -> {
                    int id = resp.clickedButtonId();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        switch (id) {
                            case 0 -> openShopMenu(player);
                            case 1 -> gui.executeTrickOrTreat(player);
                            case 2 -> openMissionsCategoriesMenu(player);
                            case 3 -> openTopsMenu(player);
                            case 4 -> openRescueMenu(player);
                            case 5 -> player.performCommand(plugin.getConfig().getString("settings.warp-command", "warp halloween"));
                            case 6 -> plugin.getCinematicManager().startCinematic(player, true);
                        }
                    });
                })
                .build();

        sendForm(player, form);
    }

    // =========================================================================
    // 2. TIENDA Y NIGHT MARKET
    // =========================================================================
    public void openShopMenu(Player player) {
        IntegrationBridge bridge = plugin.getBridge();
        NightMarketManager nm = plugin.getNightMarketManager();
        nm.ensureValidCycle();

        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
        String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        int frags = bridge.countServerItem(player, fragId);
        int ess = bridge.countServerItem(player, essId);
        double money = bridge.getMoney(player);
        int souls = bridge.getSouls(player);

        int reqAmt = plugin.getConfig().getInt("trades.craft-essence.required-item-amount", 64);
        double reqMoney = plugin.getConfig().getDouble("trades.craft-essence.required-money", 10000.0);
        int reqSouls = plugin.getConfig().getInt("trades.craft-essence.required-souls", 100);

        List<NightMarketManager.MarketOffer> offers = nm.getActiveOffers(player.getUniqueId());
        double rerollCost = nm.getNextRerollCost(player.getUniqueId());

        String content = c(
                "&7Fragmentos: &6" + frags + " &8| &7Esencias: &6" + ess + "\n"
                + "&7Dinero: &a$" + ColorUtil.formatMoney(money) + " &8| &7Almas: &3" + souls + "\n"
                + "&7Rotacion Night Market: &e" + nm.getFormattedRemainingTime()
        );

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(c("&8Tienda y Night Market"))
                .content(content)
                .button(c("&6Fabricar 1x Esencia de Boss\n&7Coste: " + reqAmt + " Frag + $" + ColorUtil.formatMoney(reqMoney) + " + " + reqSouls + " Almas"),
                        FormImage.Type.PATH, "textures/items/magma_cream.png");

        for (int i = 0; i < offers.size(); i++) {
            NightMarketManager.MarketOffer offer = offers.get(i);
            boolean revealed = nm.isRevealed(player.getUniqueId(), i);
            if (!revealed) {
                builder.button(c("&dOferta Misteriosa #" + (i + 1) + "\n&7Pulsa para revelar"),
                        FormImage.Type.PATH, "textures/items/ender_eye.png");
            } else {
                int bought = nm.getPurchasedCount(player.getUniqueId(), offer.id);
                int effEss = nm.getEffectiveEssences(offer, i);
                double effMon = nm.getEffectiveMoney(offer, i);
                int effSou = nm.getEffectiveSouls(offer, i);
                int effXp = nm.getEffectiveXp(offer, i);
                StringBuilder price = new StringBuilder("&6" + effEss + " Es.");
                if (effMon > 0) price.append(" &a$").append(ColorUtil.formatMoney(effMon));
                if (effSou > 0) price.append(" &3").append(effSou).append(" Almas");
                if (effXp > 0) price.append(" &e").append(effXp).append(" XP");
                String stockTxt = bought >= offer.maxStock ? "&cAGOTADO" : "&8(" + bought + "/" + offer.maxStock + ")";
                builder.button(c(offer.displayName + "\n" + price + " " + stockTxt),
                        FormImage.Type.PATH, "textures/items/nether_star.png");
            }
        }

        builder.button(c("&eRenovar Ofertas (Reroll)\n&7Coste: &a$" + ColorUtil.formatMoney(rerollCost)),
                FormImage.Type.PATH, "textures/items/compass_item.png");
        builder.button(c("&cVolver al Menu Principal"));

        final int offerCount = offers.size();
        builder.validResultHandler(resp -> {
            int idx = resp.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (idx == 0) {
                    gui.executeCraftEssence(player);
                } else if (idx >= 1 && idx <= offerCount) {
                    gui.executeNightMarketOffer(player, idx - 1);
                } else if (idx == offerCount + 1) {
                    gui.executeNightMarketReroll(player);
                } else {
                    openMainMenu(player);
                }
            });
        });

        sendForm(player, builder.build());
    }

    // =========================================================================
    // 3. MISIONES (CATEGORÍAS Y NIVELES 1..27)
    // =========================================================================
    public void openMissionsCategoriesMenu(Player player) {
        HalloweenDatabase.PlayerStats stats = plugin.getDatabase().getOrCreateStats(player.getUniqueId(), player.getName());
        MissionManager mm = plugin.getMissionManager();

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(c("&8Misiones de Halloween"))
                .content(c("&7Elige una categoria para ver sus 27 misiones y reclamar recompensas."));

        MissionManager.Category[] cats = MissionManager.Category.values();
        for (MissionManager.Category cat : cats) {
            int done = 0;
            for (MissionManager.MissionDef m : mm.getMissions(cat)) {
                if (stats.claimedMissions.contains(m.id)) done++;
            }
            int claimable = mm.countClaimableInCategory(stats, cat);
            String badge = claimable > 0 ? "&a" + claimable + " por reclamar" : "&7" + done + "/27 completadas";
            builder.button(c(cat.shortTitle + "\n" + badge), FormImage.Type.PATH, "textures/items/book_enchanted.png");
        }
        builder.button(c("&cVolver al Menu Principal"));

        builder.validResultHandler(resp -> {
            int idx = resp.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (idx >= 0 && idx < cats.length) {
                    openMissionsCategoryMenu(player, cats[idx]);
                } else {
                    openMainMenu(player);
                }
            });
        });

        sendForm(player, builder.build());
    }

    public void openMissionsCategoryMenu(Player player, MissionManager.Category cat) {
        HalloweenDatabase.PlayerStats stats = plugin.getDatabase().getOrCreateStats(player.getUniqueId(), player.getName());
        MissionManager mm = plugin.getMissionManager();
        List<MissionManager.MissionDef> list = mm.getMissions(cat);
        int progress = mm.getProgress(stats, cat.metric);

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(c("&8Misiones - " + cat.shortTitle))
                .content(c(cat.subtitle + "\n&7Progreso actual: &e" + ColorUtil.formatNum(progress)));

        for (MissionManager.MissionDef m : list) {
            boolean claimed = stats.claimedMissions.contains(m.id);
            boolean unlocked = mm.isUnlocked(stats, m);
            boolean ready = !claimed && unlocked && progress >= m.target;
            String status;
            if (claimed) {
                status = "&a[COMPLETADA]";
            } else if (!unlocked) {
                status = "&c[BLOQUEADA]";
            } else if (ready) {
                status = "&e[PULSA PARA RECLAMAR]";
            } else {
                status = "&7(" + ColorUtil.formatNum(Math.min(progress, m.target)) + "/" + ColorUtil.formatNum(m.target) + ")";
            }
            builder.button(c("#" + (m.index + 1) + " " + m.title + "\n" + status));
        }
        builder.button(c("&cVolver a Categorias"));

        builder.validResultHandler(resp -> {
            int idx = resp.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (idx >= 0 && idx < list.size()) {
                    gui.executeClaimMission(player, cat, list.get(idx).index);
                } else {
                    openMissionsCategoriesMenu(player);
                }
            });
        });

        sendForm(player, builder.build());
    }

    // =========================================================================
    // 4. TOPS DEL EVENTO
    // =========================================================================
    public void openTopsMenu(Player player) {
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats me = db.getOrCreateStats(player.getUniqueId(), player.getName());
        List<HalloweenDatabase.PlayerStats> top = db.getTopContributors(10);
        int myRank = db.getPlayerRank(player.getUniqueId());
        long remSecs = Math.max(0L, (db.getTopsEndMillis() - System.currentTimeMillis()) / 1000L);
        long days = remSecs / 86400L;
        long hrs = (remSecs % 86400L) / 3600L;

        StringBuilder sb = new StringBuilder();
        sb.append("&7Cierre de Tops en: &e").append(days).append("d ").append(hrs).append("h\n");
        sb.append("&7Tu puesto: &6#").append(myRank).append(" &8(&e").append(ColorUtil.formatNum(me.points)).append(" pts&8)\n\n");

        for (int i = 0; i < top.size(); i++) {
            HalloweenDatabase.PlayerStats st = top.get(i);
            String color = switch (i) {
                case 0 -> "&6";
                case 1 -> "&f";
                case 2 -> "&c";
                default -> "&7";
            };
            sb.append(color).append("#").append(i + 1).append(" &f").append(st.name)
                    .append(" &8- &e").append(ColorUtil.formatNum(st.points)).append(" pts\n");
        }

        SimpleForm form = SimpleForm.builder()
                .title(c("&8Tops del Evento Halloween"))
                .content(c(sb.toString()))
                .button(c("&cVolver al Menu Principal"))
                .validResultHandler(resp -> Bukkit.getScheduler().runTask(plugin, () -> openMainMenu(player)))
                .build();

        sendForm(player, form);
    }

    // =========================================================================
    // 5. EL RESCATE DE BOSS + DONAR ALMAS
    // =========================================================================
    public void openRescueMenu(Player player) {
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        plugin.getGameplayManager().recalculateCommunityTiers();
        int unlocked = db.getUnlockedCommunityTier();

        String content = c(
                "&7Nivel Comunitario Actual: &6" + unlocked + "/7\n"
                + "&7Mobs Globales: &e" + ColorUtil.formatNum(db.getGlobalMobsKilled()) + "\n"
                + "&7Jefes Globales: &c" + ColorUtil.formatNum(db.getGlobalBossKills()) + "\n"
                + "&7Almas Donadas: &3" + ColorUtil.formatNum(db.getGlobalSoulsDonated())
        );

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(c("&8El Rescate de Boss"))
                .content(content);

        for (int lvl = 1; lvl <= 7; lvl++) {
            boolean isUnlocked = unlocked >= lvl;
            boolean claimed = stats.claimedTiers.contains(lvl);
            String st = claimed ? "&a[RECLAMADO]" : (isUnlocked ? "&e[RECLAMAR RECOMPENSA]" : "&c[BLOQUEADO]");
            builder.button(c("&6Nivel Comunitario #" + lvl + "\n" + st));
        }

        builder.button(c("&3Donar Almas al Rescate\n&7Tus Almas: &3" + plugin.getBridge().getSouls(player)),
                FormImage.Type.PATH, "textures/items/soul_lantern.png");
        builder.button(c("&cVolver al Menu Principal"));

        builder.validResultHandler(resp -> {
            int idx = resp.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (idx >= 0 && idx < 7) {
                    gui.executeClaimRescueTier(player, idx + 1);
                } else if (idx == 7) {
                    openDonateSoulsMenu(player);
                } else {
                    openMainMenu(player);
                }
            });
        });

        sendForm(player, builder.build());
    }

    public void openDonateSoulsMenu(Player player) {
        int souls = plugin.getBridge().getSouls(player);
        int[] amounts = {1, 8, 16, 32, 64};

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(c("&8Donar Almas - Rescate"))
                .content(c("&7Tus Almas disponibles: &3" + souls + "\n&7Elige cuantas Almas quieres donar al progreso global:"));

        for (int amt : amounts) {
            builder.button(c("&3Donar " + amt + " Almas"));
        }
        builder.button(c("&cVolver al Rescate de Boss"));

        builder.validResultHandler(resp -> {
            int idx = resp.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (idx >= 0 && idx < amounts.length) {
                    gui.executeDonateSouls(player, amounts[idx]);
                } else {
                    openRescueMenu(player);
                }
            });
        });

        sendForm(player, builder.build());
    }
}
