package com.thunderstudios.halloweencore.gui;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.harvest.DeliveryManager;
import com.thunderstudios.halloweencore.harvest.HarvestPlantType;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.manager.BoosterManager;
import com.thunderstudios.halloweencore.manager.MissionManager;
import com.thunderstudios.halloweencore.manager.CandyHuntManager;
import com.thunderstudios.halloweencore.manager.NightMarketManager;
import com.thunderstudios.halloweencore.util.BedrockCompat;
import com.thunderstudios.halloweencore.util.ColorUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class HalloweenGuiManager {

    public enum MenuType {
        MAIN,
        SHOP,
        NIGHT_MARKET_PREVIEW,
        TOPS,
        RESCUE,
        DONATE_SOULS,
        MISSIONS_CATEGORIES,
        MISSIONS_LIST,
        CANDY_GUIDE,
        DELIVERIES
    }

    public static class HalloweenMenuHolder implements InventoryHolder {
        private final MenuType type;
        private final int page;
        private final MissionManager.Category missionCategory;
        private Inventory inventory;

        public HalloweenMenuHolder(MenuType type) {
            this(type, 0, null);
        }

        public HalloweenMenuHolder(MenuType type, int page) {
            this(type, page, null);
        }

        public HalloweenMenuHolder(MenuType type, MissionManager.Category missionCategory) {
            this(type, 0, missionCategory);
        }

        public HalloweenMenuHolder(MenuType type, int page, MissionManager.Category missionCategory) {
            this.type = type;
            this.page = page;
            this.missionCategory = missionCategory;
        }

        public MenuType getType() {
            return type;
        }

        public int getPage() {
            return page;
        }

        public MissionManager.Category getMissionCategory() {
            return missionCategory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final ThunderHalloweenCorePlugin plugin;
    private final BedrockMenuManager bedrockMenus;

    public HalloweenGuiManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.bedrockMenus = new BedrockMenuManager(plugin, this);
        startShopClockUpdater();
    }

    private void startShopClockUpdater() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Inventory top = p.getOpenInventory().getTopInventory();
                if (top.getHolder() instanceof HalloweenMenuHolder h && h.getType() == MenuType.SHOP) {
                    top.setItem(27, buildNightMarketClockIcon(p));
                } else if (top.getHolder() instanceof HalloweenMenuHolder h2 && h2.getType() == MenuType.TOPS) {
                    top.setItem(22, buildTopsTimerClock());
                } else if (top.getHolder() instanceof HalloweenMenuHolder h3 && h3.getType() == MenuType.DELIVERIES) {
                    populateDeliveriesSlots(p, top);
                }
            }
        }, 20L, 20L);
    }

    // =========================================================================
    // 1. MENU PRINCIPAL (Basado en panel_2.yml - 4 Filas / 36 Slots)
    // =========================================================================
    public void openMainMenu(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openMainMenu(player);
            return;
        }
        String title = ColorUtil.color(plugin.getConfig().getString("settings.main-menu-title", "&8🎃 Evento Halloween ▶ Valeria"));
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.MAIN);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        IntegrationBridge bridge = plugin.getBridge();
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());

        // --- SLOT 10: TIENDA DE HALLOWEEN (ORANGE_BUNDLE) ---
        String fragId = plugin.getConfig().getString("items.fragment-serveritem-id", "fragmentoboss");
        String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        int haveFragments = bridge.countServerItem(player, fragId);
        int haveEssences = bridge.countServerItem(player, essId);

        List<String> rawShopLore = plugin.getConfig().getStringList("menus.main.shop-button.lore");
        List<String> shopLore = new ArrayList<>();
        for (String line : rawShopLore) {
            shopLore.add(line
                    .replace("%have_fragments%", String.valueOf(haveFragments))
                    .replace("%have_essences%", String.valueOf(haveEssences)));
        }

        Material shopMat = Material.matchMaterial("ORANGE_BUNDLE");
        if (shopMat == null) shopMat = Material.BUNDLE;
        inv.setItem(10, buildItem(
                shopMat,
                plugin.getConfig().getString("menus.main.shop-button.name", "&#FF6A00🎃 &6&lTienda de Halloween"),
                shopLore,
                true
        ));

        // --- SLOT 11: TRUCO O TRATO DIARIO ---
        long cdSecs = plugin.getConfig().getLong("trick-or-treat.cooldown-seconds", 86400L);
        long nowMs = System.currentTimeMillis();
        long elapsedSecs = Math.max(0L, (nowMs - stats.lastTrickOrTreatMillis) / 1000L);
        long remSecs = Math.max(0L, cdSecs - elapsedSecs);
        boolean totReady = remSecs == 0L;

        String cdFormatted = formatDuration(remSecs);
        String totStatus = totReady
                ? plugin.getConfig().getString("menus.main.trick-or-treat.status-ready", "&a▶ ¡ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴘʀᴏʙᴀʀ ꜱᴜᴇʀᴛᴇ!")
                : plugin.getConfig().getString("menus.main.trick-or-treat.status-cooldown", "&c⏳ ᴅɪꜱᴘᴏɴɪʙʟᴇ ᴇɴ &e%cooldown%")
                        .replace("%cooldown%", cdFormatted);

        List<String> rawTotLore = plugin.getConfig().getStringList("menus.main.trick-or-treat.lore");
        List<String> totLore = new ArrayList<>();
        for (String line : rawTotLore) {
            totLore.add(line
                    .replace("%cooldown%", cdFormatted)
                    .replace("%status_line%", totStatus));
        }

        inv.setItem(11, buildItem(
                Material.CARVED_PUMPKIN,
                plugin.getConfig().getString("menus.main.trick-or-treat.name", "&#FF6A00🍬 &e&lTruco o Trato &8(&7Diario&8)"),
                totLore,
                totReady
        ));

        // --- SLOT 13: MISIONES DE HALLOWEEN (LIBRO CON PLUMA) ---
        MissionManager missionMgr = plugin.getMissionManager();
        int totalMissions = missionMgr.getTotalMissionsCount();
        int claimedMissions = stats.claimedMissions.size();
        int readyMissions = missionMgr.countAllClaimable(stats);
        List<String> missionsLore = new ArrayList<>();
        missionsLore.add("&8ᴍɪꜱɪᴏɴᴇꜱ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026");
        missionsLore.add("");
        missionsLore.add(" &7ᴄᴀᴛᴇɢᴏʀɪᴀꜱ");
        missionsLore.add("  &8● &75 categorías &8(&e27 misiones c/u&8)");
        missionsLore.add("  &8● &a9 Fácil &8· &e9 Media &8· &66 Difícil &8· &53 Extrema");
        missionsLore.add("");
        missionsLore.add(" &7ᴘʀᴏɢʀᴇꜱᴏ");
        missionsLore.add("  &8● &fReclamadas: &e" + claimedMissions + "&7/&e" + totalMissions);
        if (readyMissions > 0) {
            missionsLore.add("  &8● &a¡Tienes &l" + readyMissions + " &alista(s) para reclamar!");
        }
        missionsLore.add("");
        missionsLore.add("&e▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴀʙʀɪʀ ᴍɪꜱɪᴏɴᴇꜱ");

        inv.setItem(13, buildItem(
                Material.WRITABLE_BOOK,
                "&#FF6A00✍ &6&lMisiones de Halloween",
                missionsLore,
                readyMissions > 0
        ));

        // --- SLOT 15: TOPS (CAMPANA) ---
        List<HalloweenDatabase.PlayerStats> top3 = db.getTopContributors(3);
        int myRank = db.getPlayerRank(player.getUniqueId());
        String top1Name = top3.size() >= 1 ? top3.get(0).name : "Vacío";
        String top1Pts = top3.size() >= 1 ? ColorUtil.formatNum(top3.get(0).points) : "0";
        String top2Name = top3.size() >= 2 ? top3.get(1).name : "Vacío";
        String top2Pts = top3.size() >= 2 ? ColorUtil.formatNum(top3.get(1).points) : "0";
        String top3Name = top3.size() >= 3 ? top3.get(2).name : "Vacío";
        String top3Pts = top3.size() >= 3 ? ColorUtil.formatNum(top3.get(2).points) : "0";

        List<String> rawTopLore = plugin.getConfig().getStringList("menus.main.tops-button.lore");
        List<String> topLore = new ArrayList<>();
        for (String line : rawTopLore) {
            topLore.add(line
                    .replace("%top1_name%", top1Name)
                    .replace("%top1_points%", top1Pts)
                    .replace("%top2_name%", top2Name)
                    .replace("%top2_points%", top2Pts)
                    .replace("%top3_name%", top3Name)
                    .replace("%top3_points%", top3Pts)
                    .replace("%my_rank%", String.valueOf(myRank))
                    .replace("%my_points%", ColorUtil.formatNum(stats.points)));
        }

        inv.setItem(15, buildItem(
                Material.BELL,
                plugin.getConfig().getString("menus.main.tops-button.name", "&e🔔 &lTops del Evento"),
                topLore,
                true
        ));

        // --- SLOT 16: EL RESCATE DE BOSS (EVENTO COMUNITARIO 7 NIVELES) ---
        plugin.getGameplayManager().recalculateCommunityTiers();
        int unlockedTier = db.getUnlockedCommunityTier();
        int claimableCount = 0;
        for (int t = 1; t <= unlockedTier; t++) {
            if (!stats.claimedTiers.contains(t)) {
                claimableCount++;
            }
        }

        List<String> rawRescueLore = plugin.getConfig().getStringList("menus.main.rescue-button.lore");
        List<String> rescueLore = new ArrayList<>();
        for (String line : rawRescueLore) {
            rescueLore.add(line
                    .replace("%unlocked_tiers%", String.valueOf(unlockedTier))
                    .replace("%global_mobs%", ColorUtil.formatNum(db.getGlobalMobsKilled()))
                    .replace("%global_bosses%", ColorUtil.formatNum(db.getGlobalBossKills()))
                    .replace("%global_money%", ColorUtil.formatMoney(db.getGlobalMoneyDonated()))
                    .replace("%global_souls%", ColorUtil.formatNum(db.getGlobalSoulsDonated())));
        }

        String rescueName = plugin.getConfig().getString("menus.main.rescue-button.name", "&e⛓ &lRescate de Boss &8(&6%unlocked_tiers%/7&8)")
                .replace("%unlocked_tiers%", String.valueOf(unlockedTier));

        inv.setItem(16, buildItem(
                Material.IRON_BARS,
                rescueName,
                rescueLore,
                claimableCount > 0
        ));

        // --- FILA INFERIOR (Slots 27..35 exactos de panel_2.yml; Slot 27 = Libro Tutorial) ---
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);

        long secsToBoss = plugin.getGameplayManager().getSecondsUntilNextBoss();
        String bossTimerStr = plugin.getGameplayManager().isBossActiveNow()
                ? "&c&l¡EN COMBATE AHORA!"
                : "&e" + (secsToBoss / 60) + "m " + (secsToBoss % 60) + "s";
        List<String> rawBookLore = plugin.getConfig().getStringList("menus.main.about-event.lore");
        List<String> bookLore = new ArrayList<>();
        for (String line : rawBookLore) {
            bookLore.add(line.replace("%boss_timer%", bossTimerStr));
        }
        inv.setItem(27, buildItem(
                Material.KNOWLEDGE_BOOK,
                plugin.getConfig().getString("menus.main.about-event.name", "&6📖 &lSobre el Evento"),
                bookLore,
                true
        ));
        inv.setItem(28, orangePane);
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                plugin.getConfig().getString("menus.main.close-button.name", "&c🚪 Cerrar Menú"),
                plugin.getConfig().getStringList("menus.main.close-button.lore"),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);

        String storeUrl = plugin.getConfig().getString("settings.store-url", "https://tienda.thundermc.es");
        List<String> storeLore = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("menus.main.store-button.lore")) {
            storeLore.add(line.replace("%store_url%", storeUrl));
        }
        inv.setItem(35, buildItem(
                Material.EMERALD,
                plugin.getConfig().getString("menus.main.store-button.name", "&a💎 &lTienda Oficial"),
                storeLore,
                true
        ));

        player.openInventory(inv);
    }

    // =========================================================================
    // 1B. SUBMENU TIENDA DE HALLOWEEN (36 Slots - Fragmentos -> Esencia -> Llave)
    // =========================================================================
    public void openShopMenu(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openShopMenu(player);
            return;
        }
        String title = ColorUtil.color(plugin.getConfig().getString("settings.shop-menu-title", "&8🎃 Evento ▶ Tienda de Halloween"));
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.SHOP);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        IntegrationBridge bridge = plugin.getBridge();
        double playerMoney = bridge.getMoney(player);
        int playerSouls = bridge.getSouls(player);

        // --- SLOT 10 (Fijo): FABRICAR ESENCIA DE BOSS ---
        String essReqId = plugin.getConfig().getString("trades.craft-essence.required-serveritem-id", "fragmentoboss");
        int essReqAmt = plugin.getConfig().getInt("trades.craft-essence.required-item-amount", 64);
        double essReqMoney = plugin.getConfig().getDouble("trades.craft-essence.required-money", 10000.0);
        int essReqSouls = plugin.getConfig().getInt("trades.craft-essence.required-souls", 100);
        int essPts = plugin.getConfig().getInt("trades.craft-essence.points-reward", 25);

        int playerFragments = bridge.countServerItem(player, essReqId);
        boolean hasEssItems = playerFragments >= essReqAmt;
        boolean hasEssMoney = playerMoney >= essReqMoney;
        boolean hasEssSouls = playerSouls >= essReqSouls;
        boolean canCraftEss = hasEssItems && hasEssMoney && hasEssSouls;

        String essStatus = canCraftEss
                ? plugin.getConfig().getString("menus.shop.craft-essence.status-ready", "&a▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ꜰᴀʙʀɪᴄᴀʀ ᴇꜱᴇɴᴄɪᴀ")
                : plugin.getConfig().getString("menus.shop.craft-essence.status-missing", "&c✘ ᴛᴇ ꜰᴀʟᴛᴀɴ ʀᴇǫᴜɪꜱɪᴛᴏꜱ");
        List<String> rawEssLore = plugin.getConfig().getStringList("menus.shop.craft-essence.lore");
        List<String> essLore = new ArrayList<>();
        for (String line : rawEssLore) {
            essLore.add(line
                    .replace("%check_items%", hasEssItems ? "&a✔" : "&c✘")
                    .replace("%have_items%", String.valueOf(playerFragments))
                    .replace("%req_items%", String.valueOf(essReqAmt))
                    .replace("%check_money%", hasEssMoney ? "&a✔" : "&c✘")
                    .replace("%have_money%", ColorUtil.formatMoney(playerMoney))
                    .replace("%req_money%", ColorUtil.formatMoney(essReqMoney))
                    .replace("%check_souls%", hasEssSouls ? "&a✔" : "&c✘")
                    .replace("%have_souls%", String.valueOf(playerSouls))
                    .replace("%req_souls%", String.valueOf(essReqSouls))
                    .replace("%points%", String.valueOf(essPts))
                    .replace("%status_line%", essStatus));
        }

        inv.setItem(10, buildItem(
                Material.OMINOUS_BOTTLE,
                plugin.getConfig().getString("menus.shop.craft-essence.name", "&#FF6A00🎃 &e&lFabricar Esencia de Boss"),
                essLore,
                true
        ));

        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);

        // Slot 11 queda vacio sin cristal entre medias

        // --- SLOTS 12..16: NIGHT MARKET (5 Ofertas cada 12h; Slot 12 = Slot de la Suerte) ---
        NightMarketManager nm = plugin.getNightMarketManager();
        String essenceId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        int playerEssences = bridge.countServerItem(player, essenceId);
        int playerXp = player.getLevel();
        List<NightMarketManager.MarketOffer> offers = nm.getActiveOffers(player.getUniqueId());

        for (int i = 0; i < 5; i++) {
            int slot = 12 + i;
            int indicatorSlot = 3 + i; // Cristal indicador justo encima (fila 1)
            if (i < offers.size()) {
                NightMarketManager.MarketOffer offer = offers.get(i);
                inv.setItem(indicatorSlot, nm.buildStatusGlassPane(offer, i, player, playerEssences, playerMoney, playerSouls, playerXp));
                if (nm.isRevealed(player.getUniqueId(), i)) {
                    inv.setItem(slot, nm.buildOfferIcon(offer, i, player, playerEssences, playerMoney, playerSouls, playerXp));
                } else {
                    inv.setItem(slot, nm.buildMysteryIcon(i));
                }
            }
        }

        // --- FILA INFERIOR (Slots 27..35) ---
        inv.setItem(27, buildNightMarketClockIcon(player));
        inv.setItem(28, buildNightMarketRerollIcon(player, playerMoney));
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver al Menú Principal",
                List.of("&7Regresa al panel de Valeria."),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);
        inv.setItem(35, buildItem(
                Material.SPYGLASS,
                "&#FF6A00🔭 Catálogo del Night Market",
                List.of(
                        "&8ᴘʀᴇᴠɪᴇᴡ ᴅᴇ ᴘʀᴇᴍɪᴏꜱ",
                        "",
                        " &7Consulta todos los objetos que",
                        " &7pueden salir en cada rotación,",
                        " &7sus costes y su rareza.",
                        "",
                        "&7▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴠᴇʀ"
                ),
                true
        ));

        player.openInventory(inv);
    }

    private ItemStack buildNightMarketRerollIcon(Player player, double playerMoney) {
        NightMarketManager nm = plugin.getNightMarketManager();
        int used = nm.getPlayerRerollsUsed(player.getUniqueId());
        double nextCost = nm.getNextRerollCost(player.getUniqueId());
        boolean canAfford = playerMoney >= nextCost;

        List<String> lore = new ArrayList<>();
        lore.add("&8ʀᴇʀᴏʟʟ • ɴɪɢʜᴛ ᴍᴀʀᴋᴇᴛ");
        lore.add("");
        lore.add(" &7ʀᴇʀᴏʟʟꜱ ᴇɴ ᴇꜱᴛᴀ ʀᴏᴛᴀᴄɪóɴ");
        lore.add("  &8● &e" + used);
        lore.add("");
        lore.add(" &7ᴄᴏꜱᴛᴇ ᴅᴇʟ ꜱɪɢᴜɪᴇɴᴛᴇ ʀᴇʀᴏʟʟ");
        lore.add("  &8● " + (canAfford ? "&a✔" : "&c✘") + " &a$" + ColorUtil.formatMoney(nextCost) + " &8(&7x2 por tirada&8)");
        lore.add("");
        lore.add(canAfford ? "&e▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ʀᴇʀᴏʟʟᴇᴀʀ" : "&c✘ ɴᴏ ᴛɪᴇɴᴇꜱ ꜱᴜꜰɪᴄɪᴇɴᴛᴇ ᴅɪɴᴇʀᴏ");
        return buildItem(
                Material.SUNFLOWER,
                "&#FF6A00🎲 &6&lReroll del Night Market",
                lore,
                canAfford
        );
    }

    private ItemStack buildNightMarketClockIcon(Player player) {
        NightMarketManager nm = plugin.getNightMarketManager();
        String essenceId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        int playerEssences = plugin.getBridge().countServerItem(player, essenceId);
        return buildItem(
                Material.CLOCK,
                "&#FF6A00🌙 Night Market &8(&f12h&8)",
                List.of(
                        "&8ʀᴏᴛᴀᴄɪᴏɴ ᴀᴜᴛᴏᴍᴀᴛɪᴄᴀ",
                        "",
                        " &7Cada &e12 horas &7se descubren",
                        " &75 ofertas aleatorias de Halloween.",
                        " &7El primer slot tiene &#FEEB00🍀 25% DTO&7.",
                        "",
                        " &7ᴛᴜꜱ ᴇꜱᴇɴᴄɪᴀꜱ",
                        " &#FF6A00♦ &fTienes: &#FF6A00" + playerEssences + " Esencias",
                        "",
                        " &7ᴘʀᴏxɪᴍᴀ ʀᴏᴛᴀᴄɪᴏɴ",
                        " &e⌛ " + nm.getFormattedRemainingTime()
                ),
                false
        );
    }

    public void openNightMarketPreview(Player player, int page) {
        String title = ColorUtil.color(BedrockCompat.adaptFor(player, "&8🎃 Night Market ▶ Catálogo"));
        List<NightMarketManager.MarketOffer> all = plugin.getNightMarketManager().getAllCatalogOffers();
        int perPage = 45; // 5 filas completas (slots 0..44) sin huecos
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / perPage));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.NIGHT_MARKET_PREVIEW, safePage);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        int start = safePage * perPage;
        for (int slot = 0; slot < 45; slot++) {
            int idx = start + slot;
            if (idx >= all.size()) break;
            inv.setItem(slot, plugin.getNightMarketManager().buildPreviewIcon(all.get(idx)));
        }

        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(45, orangePane);
        inv.setItem(46, orangePane);
        inv.setItem(47, safePage > 0
                ? buildItem(Material.ARROW, "&e◀ Página Anterior", List.of("&7Página " + safePage + "/" + totalPages), false)
                : blackPane);
        inv.setItem(48, blackPane);
        inv.setItem(49, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver a la Tienda",
                List.of("&7Regresa al Night Market."),
                false
        ));
        inv.setItem(50, blackPane);
        inv.setItem(51, (safePage + 1 < totalPages)
                ? buildItem(Material.ARROW, "&ePágina Siguiente ▶", List.of("&7Página " + (safePage + 2) + "/" + totalPages), false)
                : blackPane);
        inv.setItem(52, orangePane);
        inv.setItem(53, orangePane);

        player.openInventory(inv);
    }

    // =========================================================================
    // 2. SUBMENU DE TOPS DE CONTRIBUCION (54 Slots)
    // =========================================================================
    private static final String UNCLAIMED_TOP_TEXTURE = Base64.getEncoder().encodeToString(
            "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/46ba63344f49dd1c4f5488e926bf3d9e2b29916a6c50d610bb40a5273dc8c82\"}}}"
                    .getBytes(StandardCharsets.UTF_8)
    );

    public void openTopsMenu(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openTopsMenu(player);
            return;
        }
        String title = ColorUtil.color(plugin.getConfig().getString("settings.tops-menu-title", "&8🎃 Evento ▶ Top Contribuidores"));
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.TOPS);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        HalloweenDatabase db = plugin.getDatabase();
        List<HalloweenDatabase.PlayerStats> top10 = db.getTopContributors(10);
        HalloweenDatabase.PlayerStats myStats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        int myRank = db.getPlayerRank(player.getUniqueId());

        // Top 1 centrado en la primera fila (slot 4) y Top 2..10 en la segunda fila de izquierda a derecha (slots 9..17)
        int[] rankSlots = {4, 9, 10, 11, 12, 13, 14, 15, 16, 17};
        for (int i = 0; i < rankSlots.length; i++) {
            int rank = i + 1;
            int slot = rankSlots[i];
            if (i < top10.size()) {
                HalloweenDatabase.PlayerStats ps = top10.get(i);
                inv.setItem(slot, buildLeaderboardSkull(rank, ps));
            } else {
                inv.setItem(slot, buildTexturedSkull(
                        UNCLAIMED_TOP_TEXTURE,
                        "&7#" + rank + " ▶ Sin Clasificar",
                        List.of(
                                "&8ᴘᴜᴇꜱᴛᴏ ᴅɪꜱᴘᴏɴɪʙʟᴇ",
                                "",
                                " &7Participa en el evento para",
                                " &7reclamar esta posición."
                        )
                ));
            }
        }

        // Slot 22 (centro fila 3): Cronometro de 2 semanas de los Tops
        inv.setItem(22, buildTopsTimerClock());

        // Slot 27 (abajo izquierda, fila 4): Perfil del jugador
        inv.setItem(27, buildLeaderboardSkull(myRank, myStats));

        // Slot 35 (abajo derecha, fila 4): Beacon con info de puntos y recompensas del Top
        List<String> infoLore = new ArrayList<>();
        infoLore.add("&8ꜱɪꜱᴛᴇᴍᴀ ᴅᴇ ᴘᴜɴᴛᴏꜱ ʏ ᴘʀᴇᴍɪᴏꜱ");
        infoLore.add("");
        infoLore.add(" &6¿Cómo sumar Puntos de Evento?");
        infoLore.add("  &8▪ &fMatar Mob de Halloween: &e+" + plugin.getConfig().getInt("points.mob-kill", 2) + " pts");
        infoLore.add("  &8▪ &fAbrir Cofre de Halloween: &e+" + plugin.getConfig().getInt("points.chest-open", 5) + " pts");
        infoLore.add("  &8▪ &fFabricar Esencia de Boss: &e+" + plugin.getConfig().getInt("points.craft-essence", 25) + " pts");
        infoLore.add("  &8▪ &fCanjear Llave Halloween: &e+" + plugin.getConfig().getInt("points.craft-key", 100) + " pts");
        infoLore.add("  &8▪ &fDerrotar al Jefe: &e+" + plugin.getConfig().getInt("points.boss-participation", 40) + " a +" + plugin.getConfig().getInt("points.boss-top1", 150) + " pts");
        infoLore.add("  &8▪ &fDonar al Rescate de Boss: &e+" + plugin.getConfig().getInt("points.donate-money-points", 10) + " / +" + plugin.getConfig().getInt("points.donate-souls-points", 15) + " pts");
        infoLore.add("");
        infoLore.addAll(plugin.getConfig().getStringList("top-rewards-lore.top1"));
        infoLore.addAll(plugin.getConfig().getStringList("top-rewards-lore.top2"));
        infoLore.addAll(plugin.getConfig().getStringList("top-rewards-lore.top3"));
        infoLore.addAll(plugin.getConfig().getStringList("top-rewards-lore.top10"));
        infoLore.addAll(plugin.getConfig().getStringList("top-rewards-lore.participants"));

        inv.setItem(35, buildItem(Material.BEACON, "&#FF6A00🏆 &lRecompensas y Puntuación del Top", infoLore, true));

        // Bordes inferiores (28..34)
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(28, orangePane);
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver al Menú Principal",
                List.of("&7Regresa al panel de Valeria."),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);

        player.openInventory(inv);
    }

    private ItemStack buildTexturedSkull(String base64Texture, String name, List<String> lore) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        if (meta != null) {
            try {
                PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), "TopEmpty");
                profile.setProperty(new ProfileProperty("textures", base64Texture));
                meta.setPlayerProfile(profile);
            } catch (Throwable ignored) {}
            meta.setDisplayName(ColorUtil.color(name));
            meta.setLore(ColorUtil.colorList(lore));
            skull.setItemMeta(meta);
        }
        return skull;
    }

    private ItemStack buildTopsTimerClock() {
        long remMs = Math.max(0L, plugin.getDatabase().getTopsEndMillis() - System.currentTimeMillis());
        long totalSecs = remMs / 1000L;
        long days = totalSecs / 86400L;
        long hours = (totalSecs % 86400L) / 3600L;
        long mins = (totalSecs % 3600L) / 60L;
        long secs = totalSecs % 60L;
        String timeStr = remMs <= 0L
                ? "&c&l¡FINALIZADO!"
                : "&e" + days + "d " + hours + "h " + mins + "m " + secs + "s";

        return buildItem(
                Material.CLOCK,
                "&#FF6A00⏳ &6&lCierre del Top de Evento",
                List.of(
                        "&8ᴄʀᴏɴóᴍᴇᴛʀᴏ • 2 ꜱᴇᴍᴀɴᴀꜱ",
                        "",
                        " &7ᴛɪᴇᴍᴘᴏ ʀᴇꜱᴛᴀɴᴛᴇ",
                        "  &8● " + timeStr,
                        "",
                        " &7Al finalizar el contador se entregan",
                        " &7las recompensas del Top 1–10 y participantes."
                ),
                true
        );
    }

    private ItemStack buildLeaderboardSkull(int rank, HalloweenDatabase.PlayerStats ps) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        if (meta != null) {
            try {
                OfflinePlayer off = Bukkit.getOfflinePlayer(ps.uuid);
                meta.setOwningPlayer(off);
            } catch (Throwable ignored) {}

            String prefix = switch (rank) {
                case 1 -> "&6🏆 #1 ";
                case 2 -> "&f🥈 #2 ";
                case 3 -> "&c🥉 #3 ";
                default -> "&e🎖 #" + rank + " ";
            };
            meta.setDisplayName(ColorUtil.color(prefix + "&f" + ps.name));

            List<String> lore = new ArrayList<>();
            lore.add("&8ᴇꜱᴛᴀᴅɪꜱᴛɪᴄᴀꜱ ᴅᴇʟ ᴇᴠᴇɴᴛᴏ");
            lore.add("");
            lore.add(" &8● &fPuntos Totales: &6&l" + ColorUtil.formatNum(ps.points) + " pts");
            lore.add("");
            lore.add(" &8▪ &7Mobs Eliminados: &a" + ColorUtil.formatNum(ps.mobsKilled));
            lore.add(" &8▪ &7Jefes Derrotados: &c" + ColorUtil.formatNum(ps.bossKills));
            lore.add(" &8▪ &7Daño al Jefe: &4" + ColorUtil.formatMoney(ps.bossDamage) + " ❤");
            lore.add(" &8▪ &7Cofres Abiertos: &e" + ColorUtil.formatNum(ps.chestsOpened));
            lore.add(" &8▪ &7Esencias Forjadas: &6" + ColorUtil.formatNum(ps.essencesCrafted));
            lore.add(" &8▪ &7Llaves Canjeadas: &6" + ColorUtil.formatNum(ps.keysCrafted));
            lore.add(" &8▪ &7Almas Donadas: &3" + ColorUtil.formatNum(ps.soulsDonated));

            meta.setLore(ColorUtil.colorList(lore));
            skull.setItemMeta(meta);
        }
        return skull;
    }

    // =========================================================================
    // 3. SUBMENU "EL RESCATE DE BOSS" — 7 NIVELES COMUNITARIOS (54 Slots)
    // =========================================================================
    public void openRescueMenu(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openRescueMenu(player);
            return;
        }
        String title = ColorUtil.color(plugin.getConfig().getString("settings.rescue-menu-title", "&8🎃 Evento ▶ El Rescate de Boss"));
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.RESCUE);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        plugin.getGameplayManager().recalculateCommunityTiers();
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        IntegrationBridge bridge = plugin.getBridge();

        long gMobs = db.getGlobalMobsKilled();
        long gBosses = db.getGlobalBossKills();
        long gSouls = db.getGlobalSoulsDonated();
        int unlockedTier = db.getUnlockedCommunityTier();

        // Slots 10..16: Los 7 Niveles Comunitarios (panel_3.yml)
        for (int level = 1; level <= 7; level++) {
            int slot = 9 + level; // 10, 11, 12, 13, 14, 15, 16
            ConfigurationSection sec = plugin.getConfig().getConfigurationSection("community-rescue.levels." + level);
            if (sec == null) continue;

            String lvlName = sec.getString("name", "&#FF6A00Nivel " + level);
            long reqMobs = sec.getLong("req-mobs", 100L * level);
            long reqBosses = sec.getLong("req-bosses", level);
            long reqSouls = sec.getLong("req-souls", 250L * level);
            List<String> rewardDesc = sec.getStringList("reward-description");

            boolean isUnlocked = unlockedTier >= level;
            boolean isClaimed = stats.claimedTiers.contains(level);

            Material iconMat;
            if (isClaimed) {
                iconMat = Material.LIME_STAINED_GLASS_PANE;
            } else if (isUnlocked) {
                iconMat = (level == 7) ? Material.ORANGE_CANDLE : Material.CHEST_MINECART;
            } else {
                iconMat = Material.IRON_BARS;
            }

            String checkMobs = gMobs >= reqMobs ? "&a✔" : "&c✘";
            String checkBosses = gBosses >= reqBosses ? "&a✔" : "&c✘";
            String checkSouls = gSouls >= reqSouls ? "&a✔" : "&c✘";
            double avgRatio = (
                    Math.min(1.0, (double) gMobs / Math.max(1, reqMobs)) +
                    Math.min(1.0, (double) gBosses / Math.max(1, reqBosses)) +
                    Math.min(1.0, (double) gSouls / Math.max(1, reqSouls))
            ) / 3.0;
            String progressBar = ColorUtil.progressBar(avgRatio, 1.0, 10);

            String statusLine;
            if (isClaimed) {
                statusLine = plugin.getConfig().getString("menus.rescue-level.status-claimed", "&a✔ ʏᴀ ʀᴇᴄʟᴀᴍᴀᴅᴏ");
            } else if (isUnlocked) {
                statusLine = plugin.getConfig().getString("menus.rescue-level.status-unlocked", "&6&l▶ ¡ᴄʟɪᴄᴋ ᴘᴀʀᴀ ʀᴇᴄʟᴀᴍᴀʀ!");
            } else {
                statusLine = plugin.getConfig().getString("menus.rescue-level.status-locked", "&c🔒 ᴇɴ ᴘʀᴏɢʀᴇꜱᴏ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴏ");
            }

            List<String> template = sec.getStringList("lore");
            if (template.isEmpty()) {
                template = plugin.getConfig().getStringList("menus.rescue-level.lore");
            }
            if (template.isEmpty()) {
                template = List.of(
                        "&8ᴍᴇᴛᴀ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴀ #%level%",
                        "",
                        " &7ᴏʙᴊᴇᴛɪᴠᴏꜱ ᴅᴇʟ ꜱᴇʀᴠɪᴅᴏʀ",
                        "  %mobs_check% &7Mobs: &f%have_mobs%&7/&e%req_mobs%",
                        "  %bosses_check% &7Jefes: &f%have_bosses%&7/&e%req_bosses%",
                        "  %souls_check% &7Almas: &3%have_souls%&7/&3%req_souls%",
                        "",
                        " &7ᴘʀᴏɢʀᴇꜱᴏ",
                        "  %progress_bar%",
                        "",
                        " &7ʀᴇᴄᴏᴍᴘᴇɴꜱᴀ",
                        "%reward_description%",
                        "",
                        "%status_line%"
                );
            }

            List<String> lore = new ArrayList<>();
            for (String line : template) {
                if (line.contains("%reward_description%")) {
                    lore.addAll(rewardDesc);
                    continue;
                }
                lore.add(line
                        .replace("%level%", String.valueOf(level))
                        .replace("%mobs_check%", checkMobs)
                        .replace("%bosses_check%", checkBosses)
                        .replace("%souls_check%", checkSouls)
                        .replace("%have_mobs%", ColorUtil.formatNum(Math.min(gMobs, reqMobs)))
                        .replace("%req_mobs%", ColorUtil.formatNum(reqMobs))
                        .replace("%have_bosses%", ColorUtil.formatNum(Math.min(gBosses, reqBosses)))
                        .replace("%req_bosses%", ColorUtil.formatNum(reqBosses))
                        .replace("%have_souls%", ColorUtil.formatNum(Math.min(gSouls, reqSouls)))
                        .replace("%req_souls%", ColorUtil.formatNum(reqSouls))
                        .replace("%progress_bar%", progressBar)
                        .replace("%status_line%", statusLine));
            }

            inv.setItem(slot, buildItem(iconMat, lvlName, lore, isUnlocked && !isClaimed));
        }

        // Slot 27 (abajo izquierda): Libro con explicación del evento y progreso global
        List<String> bookLore = new ArrayList<>();
        bookLore.add("&8ᴍɪꜱɪᴏɴ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴀ");
        bookLore.add("");
        bookLore.add(" &7Toda la comunidad une fuerzas para");
        bookLore.add(" &7desbloquear los &67 Niveles del Rescate&7.");
        bookLore.add(" &7Elimina mobs, derrota al Jinete Calabaza");
        bookLore.add(" &7y dona Almas usando la tolva.");
        bookLore.add("");
        bookLore.add(" &7ᴘʀᴏɢʀᴇꜱᴏ ɢʟᴏʙᴀʟ");
        bookLore.add(" &#FF6A00♦ &fNiveles: &#FF6A00" + unlockedTier + "&8/&77");
        bookLore.add(" &8▪ &fMobs: &#FF6A00" + ColorUtil.formatNum(gMobs));
        bookLore.add(" &8▪ &fJefes: &#FF6A00" + ColorUtil.formatNum(gBosses));
        bookLore.add(" &8▪ &fAlmas: &#FF6A00" + ColorUtil.formatNum(gSouls));
        inv.setItem(27, buildItem(Material.KNOWLEDGE_BOOK, "&#FF6A00📖 Sobre el Rescate de Boss", bookLore, false));

        // Cristales fila inferior (28..30, 32..34) y Puerta Volver (31)
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(28, orangePane);
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver al Menú Principal",
                List.of("&7Regresa al panel de Valeria."),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);

        // Slot 35 (abajo derecha): Tolva para abrir el selector de donación de Almas
        inv.setItem(35, buildItem(
                Material.HOPPER,
                "&#FF6A00👻 Donar Almas",
                List.of(
                        "&8ᴀᴘᴏʀᴛᴇ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴏ",
                        "",
                        " &7Tus Almas: &3" + ColorUtil.formatNum(bridge.getSouls(player)),
                        " &7Donadas por ti: &3" + ColorUtil.formatNum(stats.soulsDonated),
                        "",
                        "&7▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴇʟᴇɢɪʀ ᴄᴀɴᴛɪᴅᴀᴅ"
                ),
                true
        ));

        player.openInventory(inv);
    }

    public void openDonateSoulsMenu(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openDonateSoulsMenu(player);
            return;
        }
        String title = ColorUtil.color("&8🎃 Evento ▶ Donar Almas");
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.DONATE_SOULS);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        IntegrationBridge bridge = plugin.getBridge();
        long playerSouls = bridge.getSouls(player);
        int baseUnit = Math.max(1, plugin.getConfig().getInt("points.donate-souls-unit", 25));
        int basePts = plugin.getConfig().getInt("points.donate-souls-points", 15);

        int[] amounts = {1, 8, 16, 32, 64};
        int[] slots = {11, 12, 13, 14, 15};

        for (int i = 0; i < amounts.length; i++) {
            int amount = amounts[i];
            int earnedPts = Math.max(1, (int) Math.round(((double) amount / baseUnit) * basePts));
            boolean canAfford = playerSouls >= amount;

            ItemStack pane = buildItem(
                    Material.BLUE_STAINED_GLASS_PANE,
                    "&3👻 Donar &b&l" + amount + " Almas",
                    List.of(
                            "&8ᴅᴏɴᴀᴄɪᴏɴ ᴅɪʀᴇᴄᴛᴀ",
                            "",
                            " &7Tus Almas: &3" + ColorUtil.formatNum(playerSouls),
                            " &7Aporte al Top: &e+" + earnedPts + " pts",
                            "",
                            canAfford ? "&a▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴅᴏɴᴀʀ" : "&c✘ ɴᴏ ᴛɪᴇɴᴇꜱ ꜱᴜꜰɪᴄɪᴇɴᴛᴇꜱ ᴀʟᴍᴀꜱ"
                    ),
                    canAfford
            );
            pane.setAmount(amount);
            inv.setItem(slots[i], pane);
        }

        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(27, orangePane);
        inv.setItem(28, orangePane);
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver a Rescate de Boss",
                List.of("&7Regresa al menú de niveles."),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);
        inv.setItem(35, orangePane);

        player.openInventory(inv);
    }

    // =========================================================================
    // 4. MANEJADOR DE CLICS EN LOS 3 MENUS
    // =========================================================================
    public void handleMenuClick(Player player, HalloweenMenuHolder holder, int slot, ClickType clickType) {
        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
        IntegrationBridge bridge = plugin.getBridge();
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());

        if (holder.getType() == MenuType.MAIN) {
            switch (slot) {
                case 10 -> { // Abrir Tienda de Halloween (Fragmentos -> Esencia -> Llave)
                    player.playSound(player.getLocation(), Sound.ITEM_BUNDLE_DROP_CONTENTS, 0.9f, 1.1f);
                    openShopMenu(player);
                }
                case 11 -> { // Truco o Trato Diario
                    handleTrickOrTreat(player, stats, prefix, bridge, db);
                }
                case 13 -> { // Misiones de Halloween -> Categorías
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.1f);
                    openMissionsCategoriesMenu(player);
                }
                case 27 -> { // Libro de Tutorial / Sobre el Evento (abajo izquierda)
                    if (clickType.isRightClick() || (BedrockCompat.isBedrock(player) && clickType.isShiftClick())) {
                        player.closeInventory();
                        plugin.getCinematicManager().startCinematic(player, true);
                    } else {
                        player.closeInventory();
                        String warpCmd = plugin.getConfig().getString("settings.warp-command", "warp halloween");
                        player.performCommand(warpCmd);
                    }
                }
                case 15 -> { // Submenú Tops
                    player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.8f, 1.2f);
                    openTopsMenu(player);
                }
                case 16 -> { // Submenú Rescate de Boss
                    player.playSound(player.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, 0.8f, 1.0f);
                    openRescueMenu(player);
                }
                case 31 -> { // Cerrar
                    player.closeInventory();
                    player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.8f, 1.0f);
                }
                case 35 -> { // Tienda Oficial
                    player.closeInventory();
                    String url = plugin.getConfig().getString("settings.store-url", "https://tienda.thundermc.es");
                    Component msg = ColorUtil.component(prefix + "&aHaz clic aquí para abrir la &e&lTienda Oficial de ThunderMC &8(&f" + url + "&8)")
                            .clickEvent(ClickEvent.openUrl(url))
                            .hoverEvent(HoverEvent.showText(ColorUtil.component("&aAbrir " + url)));
                    player.sendMessage(msg);
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
                }
            }
            return;
        }

        if (holder.getType() == MenuType.SHOP) {
            if (slot == 10) { // Fabricar Esencia de Boss (único craft fijo)
                String reqId = plugin.getConfig().getString("trades.craft-essence.required-serveritem-id", "fragmentoboss");
                int reqAmt = plugin.getConfig().getInt("trades.craft-essence.required-item-amount", 64);
                double reqMoney = plugin.getConfig().getDouble("trades.craft-essence.required-money", 10000.0);
                int reqSouls = plugin.getConfig().getInt("trades.craft-essence.required-souls", 100);
                String outId = plugin.getConfig().getString("trades.craft-essence.output-serveritem-id", "esenciadeboss");
                int outAmt = plugin.getConfig().getInt("trades.craft-essence.output-amount", 1);
                int pts = plugin.getConfig().getInt("trades.craft-essence.points-reward", 25);

                if (bridge.countServerItem(player, reqId) < reqAmt) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &6" + reqAmt + "x Fragmentos de Boss &cpara fabricar una Esencia de Boss."));
                    return;
                }
                if (bridge.getMoney(player) < reqMoney) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &a$" + ColorUtil.formatMoney(reqMoney) + " &cde dinero."));
                    return;
                }
                if (bridge.getSouls(player) < reqSouls) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &3" + reqSouls + " Almas &cpara fabricar la Esencia."));
                    return;
                }

                if (!bridge.takeServerItem(player, reqId, reqAmt)) return;
                if (!bridge.takeMoney(player, reqMoney)) {
                    bridge.giveServerItem(player, reqId, reqAmt);
                    return;
                }
                if (!bridge.takeSouls(player, reqSouls)) {
                    bridge.giveServerItem(player, reqId, reqAmt);
                    bridge.giveMoney(player, reqMoney);
                    return;
                }

                bridge.giveServerItem(player, outId, outAmt);
                stats.essencesCrafted += outAmt;
                stats.points += pts;
                db.savePlayerAsync(stats);

                player.playSound(player.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 1.0f, 0.9f);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.3f);
                player.sendMessage(ColorUtil.color(prefix + "&a¡Has fabricado &6" + outAmt + "x 🎃 Esencia de Boss&a! &8(&e+" + pts + " Puntos de Evento&8)"));
                openShopMenu(player);
                return;
            }

            if (slot >= 12 && slot <= 16) { // Night Market (5 ofertas)
                int idx = slot - 12;
                NightMarketManager nm = plugin.getNightMarketManager();
                List<NightMarketManager.MarketOffer> offers = nm.getActiveOffers(player.getUniqueId());
                if (idx >= offers.size()) return;

                NightMarketManager.MarketOffer offer = offers.get(idx);

                // Si aun no esta revelado, lanzar animacion estilo Valorant
                if (!nm.isRevealed(player.getUniqueId(), idx)) {
                    if (nm.isRevealing(player.getUniqueId(), idx)) return;
                    Inventory top = player.getOpenInventory().getTopInventory();
                    nm.startRevealAnimation(player, top, slot, idx, offer, () -> {
                        if (player.isOnline() && player.getOpenInventory().getTopInventory().equals(top)) {
                            String essId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
                            int ess = bridge.countServerItem(player, essId);
                            double mon = bridge.getMoney(player);
                            int sou = bridge.getSouls(player);
                            int xp = player.getLevel();
                            top.setItem(3 + idx, nm.buildStatusGlassPane(offer, idx, player, ess, mon, sou, xp));
                            top.setItem(slot, nm.buildOfferIcon(offer, idx, player, ess, mon, sou, xp));
                        }
                    });
                    return;
                }

                int purchased = nm.getPurchasedCount(player.getUniqueId(), offer.id);
                if (purchased >= offer.maxStock) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cYa has agotado tu stock de este objeto en la rotación actual."));
                    return;
                }

                String essenceId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
                int effEss = nm.getEffectiveEssences(offer, idx);
                double effMoney = nm.getEffectiveMoney(offer, idx);
                int effSouls = nm.getEffectiveSouls(offer, idx);
                int effXp = nm.getEffectiveXp(offer, idx);

                if (!offer.requiredServerItemId.isEmpty() && bridge.countServerItem(player, offer.requiredServerItemId) < 1) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas tener &61x " + offer.requiredServerItemLabel + " &c(sin Evo) en tu inventario."));
                    return;
                }
                if (bridge.countServerItem(player, essenceId) < effEss) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &6" + effEss + " Esencias de Boss&c."));
                    return;
                }
                if (effMoney > 0 && bridge.getMoney(player) < effMoney) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &a$" + ColorUtil.formatMoney(effMoney) + "&c."));
                    return;
                }
                if (effSouls > 0 && bridge.getSouls(player) < effSouls) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &3" + effSouls + " Almas&c."));
                    return;
                }
                if (effXp > 0 && player.getLevel() < effXp) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &e" + effXp + " Niveles de XP&c."));
                    return;
                }

                // Cobro atomico con rollback
                if (!offer.requiredServerItemId.isEmpty() && !bridge.takeServerItem(player, offer.requiredServerItemId, 1)) return;
                if (!bridge.takeServerItem(player, essenceId, effEss)) {
                    if (!offer.requiredServerItemId.isEmpty()) bridge.giveServerItem(player, offer.requiredServerItemId, 1);
                    return;
                }
                if (effMoney > 0 && !bridge.takeMoney(player, effMoney)) {
                    if (!offer.requiredServerItemId.isEmpty()) bridge.giveServerItem(player, offer.requiredServerItemId, 1);
                    bridge.giveServerItem(player, essenceId, effEss);
                    return;
                }
                if (effSouls > 0 && !bridge.takeSouls(player, effSouls)) {
                    if (!offer.requiredServerItemId.isEmpty()) bridge.giveServerItem(player, offer.requiredServerItemId, 1);
                    bridge.giveServerItem(player, essenceId, effEss);
                    if (effMoney > 0) bridge.giveMoney(player, effMoney);
                    return;
                }
                if (effXp > 0) {
                    player.setLevel(Math.max(0, player.getLevel() - effXp));
                }

                nm.incrementPurchasedCount(player.getUniqueId(), offer.id);
                nm.deliverOffer(player, offer);

                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
                player.sendMessage(ColorUtil.color(prefix + "&aHas comprado " + offer.displayName + "&a en el Night Market."));
                openShopMenu(player);
                return;
            }

            if (slot == 28) { // Boton Reroll del Night Market
                NightMarketManager nm = plugin.getNightMarketManager();
                double cost = nm.getNextRerollCost(player.getUniqueId());
                if (bridge.getMoney(player) < cost || !bridge.takeMoney(player, cost)) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &a$" + ColorUtil.formatMoney(cost) + " &cpara hacer reroll."));
                    return;
                }
                nm.rerollForPlayer(player.getUniqueId());
                player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.25f);
                player.sendMessage(ColorUtil.color(prefix + "&a¡Night Market renovado! &7(Tirada #"
                        + nm.getPlayerRerollsUsed(player.getUniqueId())
                        + " · Coste: &a$" + ColorUtil.formatMoney(cost) + "&7)."));
                openShopMenu(player);
                return;
            }

            if (slot == 35) { // Boton Preview Catalogo Night Market
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.15f);
                openNightMarketPreview(player, 0);
                return;
            }

            if (slot == 31) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
            }
            return;
        }

        if (holder.getType() == MenuType.NIGHT_MARKET_PREVIEW) {
            if (slot == 49) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openShopMenu(player);
                return;
            }
            if (slot == 47 && holder.getPage() > 0) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
                openNightMarketPreview(player, holder.getPage() - 1);
                return;
            }
            if (slot == 51) {
                int total = plugin.getNightMarketManager().getAllCatalogOffers().size();
                int totalPages = Math.max(1, (int) Math.ceil((double) total / 45));
                if (holder.getPage() + 1 < totalPages) {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
                    openNightMarketPreview(player, holder.getPage() + 1);
                }
            }
            return;
        }

        if (holder.getType() == MenuType.TOPS) {
            if (slot == 31) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
            }
            return;
        }

        if (holder.getType() == MenuType.RESCUE) {
            if (slot == 31) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
                return;
            }

            // Reclamar recompensa de Nivel Comunitario (Slots 10..16 = Niveles 1..7)
            if (slot >= 10 && slot <= 16) {
                int level = slot - 9;
                plugin.getGameplayManager().recalculateCommunityTiers();
                int unlocked = db.getUnlockedCommunityTier();
                if (unlocked < level) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cEl servidor aún no ha completado las metas del &6Nivel " + level + "&c."));
                    return;
                }
                if (stats.claimedTiers.contains(level)) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cYa has reclamado la recompensa del &6Nivel " + level + "&c."));
                    return;
                }

                db.markTierClaimed(player.getUniqueId(), player.getName(), level);
                List<String> cmds = plugin.getConfig().getStringList("community-rescue.levels." + level + ".reward-commands");
                for (String cmd : cmds) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
                }
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.15f);
                player.sendMessage(ColorUtil.color(prefix + "&a¡Has reclamado las recompensas comunitarias del &6Nivel " + level + "&a!"));
                openRescueMenu(player);
                return;
            }

            // Slot 35: Tolva -> abrir menú de donación de Almas (1, 8, 16, 32, 64)
            if (slot == 35) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
                openDonateSoulsMenu(player);
            }
            return;
        }

        if (holder.getType() == MenuType.DONATE_SOULS) {
            if (slot == 31) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openRescueMenu(player);
                return;
            }

            int amount = switch (slot) {
                case 11 -> 1;
                case 12 -> 8;
                case 13 -> 16;
                case 14 -> 32;
                case 15 -> 64;
                default -> 0;
            };
            if (amount <= 0) return;

            int baseUnit = Math.max(1, plugin.getConfig().getInt("points.donate-souls-unit", 25));
            int basePts = plugin.getConfig().getInt("points.donate-souls-points", 15);
            int earnedPts = Math.max(1, (int) Math.round(((double) amount / baseUnit) * basePts));

            if (!bridge.takeSouls(player, amount)) {
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                player.sendMessage(ColorUtil.color(prefix + "&cNo tienes &3" + amount + " Almas &cpara donar."));
                return;
            }

            stats.soulsDonated += amount;
            stats.points += earnedPts;
            db.savePlayerAsync(stats);
            db.addGlobalSoulsDonated(amount);
            plugin.getGameplayManager().recalculateCommunityTiers();

            player.playSound(player.getLocation(), Sound.BLOCK_SOUL_SAND_PLACE, 1.0f, 1.2f);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
            player.sendMessage(ColorUtil.color(prefix + "&aHas donado &3" + amount + " Almas &aal Rescate de Boss &8(&e+" + earnedPts + " Puntos&8)&a."));
            openDonateSoulsMenu(player);
            return;
        }

        if (holder.getType() == MenuType.MISSIONS_CATEGORIES) {
            if (slot == 31) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
                return;
            }
            MissionManager.Category cat = MissionManager.Category.fromMenuSlot(slot);
            if (cat != null) {
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.15f);
                openMissionsCategoryMenu(player, cat);
            }
            return;
        }

        if (holder.getType() == MenuType.CANDY_GUIDE) {
            if (slot == 49) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
            }
            return;
        }

        if (holder.getType() == MenuType.MISSIONS_LIST) {
            if (slot == 31) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMissionsCategoriesMenu(player);
                return;
            }
            MissionManager.Category cat = holder.getMissionCategory();
            if (cat != null) {
                MissionManager.MissionDef mission = plugin.getMissionManager().getMission(cat, slot);
                if (mission != null && plugin.getMissionManager().tryClaim(player, mission)) {
                    openMissionsCategoryMenu(player, cat);
                }
            }
            return;
        }

        if (holder.getType() == MenuType.DELIVERIES) {
            if (slot == 40) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                player.closeInventory();
                return;
            }
            int deliveryIdx = mapSlotToDeliveryIndex(slot);
            if (deliveryIdx >= 0) {
                if (plugin.getDeliveryManager().tryDeliver(player, deliveryIdx)) {
                    populateDeliveriesSlots(player, player.getOpenInventory().getTopInventory());
                }
            }
        }
    }

    // =========================================================================
    // 5. MENU DE CATEGORIAS DE MISIONES (36 Slots, sin cristales de relleno)
    // =========================================================================
    public void openMissionsCategoriesMenu(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openMissionsCategoriesMenu(player);
            return;
        }
        String title = ColorUtil.color("&8🎃 Evento ▶ Misiones");
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.MISSIONS_CATEGORIES);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        HalloweenDatabase.PlayerStats stats = plugin.getDatabase().getOrCreateStats(player.getUniqueId(), player.getName());
        MissionManager mm = plugin.getMissionManager();

        for (MissionManager.Category cat : MissionManager.Category.values()) {
            int claimed = mm.countClaimedInCategory(stats, cat);
            int ready = mm.countClaimableInCategory(stats, cat);
            int curProg = mm.getProgress(stats, cat.metric);

            List<String> lore = new ArrayList<>();
            lore.add("&8ᴄᴀᴛᴇɢᴏʀɪᴀ • 27 ᴍɪꜱɪᴏɴᴇꜱ");
            lore.add("");
            lore.add(" &7ᴅᴇꜱᴄʀɪᴘᴄɪᴏɴ");
            lore.add("  &8● &f" + cat.subtitle);
            lore.add("");
            lore.add(" &7ᴘʀᴏɢʀᴇꜱᴏ");
            lore.add("  &8● &7Tu acumulado: &e" + ColorUtil.formatNum(curProg));
            lore.add("  &8● &7Completadas: &a" + claimed + "&7/&e27");
            if (ready > 0) {
                lore.add("  &8● &a¡&l" + ready + " &alista(s) para reclamar!");
            }
            lore.add("");
            lore.add("&e▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴠᴇʀ ᴍɪꜱɪᴏɴᴇꜱ");

            inv.setItem(cat.menuSlot, buildItem(cat.icon, cat.displayName, lore, ready > 0));
        }

        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(27, orangePane);
        inv.setItem(28, orangePane);
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver al Menú Principal",
                List.of("&7Regresa al menú de Valeria."),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);
        inv.setItem(35, orangePane);

        player.openInventory(inv);
    }

    // =========================================================================
    // 6. MENU DE 27 MISIONES DE UNA CATEGORIA (36 Slots: 0..26 Misiones + 31 Volver)
    // =========================================================================
    public void openMissionsCategoryMenu(Player player, MissionManager.Category category) {
        if (BedrockCompat.isBedrock(player)) {
            bedrockMenus.openMissionsCategoryMenu(player, category);
            return;
        }
        String title = ColorUtil.color("&8🎃 Misiones ▶ " + category.shortTitle);
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.MISSIONS_LIST, category);
        Inventory inv = Bukkit.createInventory(holder, 36, title);
        holder.setInventory(inv);

        HalloweenDatabase.PlayerStats stats = plugin.getDatabase().getOrCreateStats(player.getUniqueId(), player.getName());
        MissionManager mm = plugin.getMissionManager();

        for (MissionManager.MissionDef m : mm.getMissions(category)) {
            boolean isClaimed = stats.claimedMissions.contains(m.id);
            boolean isUnlocked = mm.isUnlocked(stats, m);
            int prog = Math.min(m.target, mm.getProgress(stats, category.metric));
            boolean isComplete = isUnlocked && prog >= m.target;

            Material mat;
            boolean glow = false;
            if (isClaimed) {
                mat = Material.LIME_STAINED_GLASS_PANE;
            } else if (!isUnlocked) {
                mat = Material.RED_STAINED_GLASS_PANE;
            } else if (isComplete) {
                mat = Material.YELLOW_STAINED_GLASS_PANE;
                glow = true;
            } else {
                mat = Material.YELLOW_STAINED_GLASS_PANE;
            }

            List<String> lore = new ArrayList<>();
            lore.add("&8ᴍɪꜱɪᴏɴ • " + m.difficulty.label);
            lore.add("");
            lore.add(" &7ᴏʙᴊᴇᴛɪᴠᴏ");
            lore.add("  &8● &f" + m.description);
            lore.add("");
            lore.add(" &7ᴘʀᴏɢʀᴇꜱᴏ");
            lore.add("  &8● " + m.difficulty.color + ColorUtil.formatNum(prog) + "&7/&e" + ColorUtil.formatNum(m.target));
            lore.add("  " + buildProgressBar(prog, m.target));
            lore.add("");
            lore.add(" &7ʀᴇᴄᴏᴍᴘᴇɴꜱᴀꜱ");
            if (m.moneyReward > 0) {
                lore.add("  &8● &a+$" + ColorUtil.formatMoney(m.moneyReward));
            }
            if (m.fragmentsReward > 0) {
                lore.add("  &8● &#FF8C00" + m.fragmentsReward + "x Fragmento de Boss");
            }
            for (MissionManager.KeyReward kr : m.keyRewards) {
                lore.add("  &8● &6" + kr.amount + "x Llave " + capitalize(kr.keyId));
            }
            if (m.boosterReward != null) {
                lore.add("  &8● " + m.boosterReward.displayName);
            }
            lore.add("");
            if (isClaimed) {
                lore.add("&a✔ ᴍɪꜱɪᴏɴ ʀᴇᴄʟᴀᴍᴀᴅᴀ");
            } else if (!isUnlocked) {
                lore.add("&c🔒 ʙʟᴏǫᴜᴇᴀᴅᴀ &8(&7Completa Misión #" + m.index + "&8)");
            } else if (isComplete) {
                lore.add("&a▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ʀᴇᴄʟᴀᴍᴀʀ");
            } else {
                lore.add("&e⏳ ᴇɴ ᴘʀᴏɢʀᴇꜱᴏ");
            }

            inv.setItem(m.index, buildItem(
                    mat,
                    m.difficulty.color + "&l" + m.title + " &8(" + m.difficulty.label + "&8)",
                    lore,
                    glow
            ));
        }

        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(27, orangePane);
        inv.setItem(28, orangePane);
        inv.setItem(29, orangePane);
        inv.setItem(30, blackPane);
        inv.setItem(31, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver a Categorías",
                List.of("&7Elige otra categoría de misiones."),
                false
        ));
        inv.setItem(32, blackPane);
        inv.setItem(33, orangePane);
        inv.setItem(34, orangePane);
        inv.setItem(35, orangePane);

        player.openInventory(inv);
    }

    private String buildProgressBar(int current, int max) {
        int totalSpaces = 20;
        int filled = max > 0 ? (int) Math.round(((double) Math.min(current, max) / max) * totalSpaces) : 0;
        StringBuilder sb = new StringBuilder();
        if (filled > 0) {
            sb.append("&a&m").append(" ".repeat(filled));
        }
        if (filled < totalSpaces) {
            sb.append("&8&m").append(" ".repeat(totalSpaces - filled));
        }
        return sb.toString();
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
    }

    public void executeTrickOrTreat(Player player) {
        handleMenuClick(player, new HalloweenMenuHolder(MenuType.MAIN), 11, ClickType.LEFT);
    }

    public void executeCraftEssence(Player player) {
        handleMenuClick(player, new HalloweenMenuHolder(MenuType.SHOP), 10, ClickType.LEFT);
    }

    public void executeNightMarketOffer(Player player, int index) {
        NightMarketManager nm = plugin.getNightMarketManager();
        if (!nm.isRevealed(player.getUniqueId(), index)) {
            nm.setRevealed(player.getUniqueId(), index);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.35f);
            openShopMenu(player);
            return;
        }
        handleMenuClick(player, new HalloweenMenuHolder(MenuType.SHOP), 12 + index, ClickType.LEFT);
    }

    public void executeNightMarketReroll(Player player) {
        handleMenuClick(player, new HalloweenMenuHolder(MenuType.SHOP), 28, ClickType.LEFT);
    }

    public void executeClaimRescueTier(Player player, int level) {
        handleMenuClick(player, new HalloweenMenuHolder(MenuType.RESCUE), 9 + level, ClickType.LEFT);
    }

    public void executeDonateSouls(Player player, int amount) {
        int slot = switch (amount) {
            case 1 -> 11;
            case 8 -> 12;
            case 16 -> 13;
            case 32 -> 14;
            case 64 -> 15;
            default -> -1;
        };
        if (slot >= 0) {
            handleMenuClick(player, new HalloweenMenuHolder(MenuType.DONATE_SOULS), slot, ClickType.LEFT);
        }
    }

    public void openCandyGuideMenu(Player player) {
        String title = ColorUtil.color("&8🍬 Guía ▶ Búsqueda de Caramelos");
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.CANDY_GUIDE);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        ItemStack border = new ItemStack(Material.BLACK_STAINED_GLASS_PANE, 1);
        ItemMeta borderMeta = border.getItemMeta();
        if (borderMeta != null) {
            borderMeta.setDisplayName(" ");
            border.setItemMeta(borderMeta);
        }
        for (int i = 0; i < 54; i++) {
            int row = i / 9;
            int col = i % 9;
            if (row == 0 || row == 5 || col == 0 || col == 8) {
                inv.setItem(i, border);
            }
        }

        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        List<HalloweenDatabase.ChestNode> candies = new ArrayList<>(db.getAllCandies());
        candies.sort(Comparator.comparing(c -> c.id));

        int total = candies.size();
        int found = stats.claimedCandies.size();

        ItemStack summary = new ItemStack(Material.BOOK, 1);
        ItemMeta sMeta = summary.getItemMeta();
        if (sMeta != null) {
            sMeta.setDisplayName(ColorUtil.color("&#FF6A00🍬 &6&lBúsqueda de Caramelos"));
            sMeta.setLore(ColorUtil.colorList(List.of(
                    "&8ʜᴀɴꜱᴇʟ ʏ ɢʀᴇᴛᴇʟ • ɢᴜɪᴀ",
                    "",
                    " &7Progreso actual: &e" + found + "&7/&e" + total,
                    " &7Recompensa por caramelo:",
                    "  &8● &a1x Llave Super &7+ &b1x Llave Rara &7+ &61x Esencia",
                    " &7Al completarlos todos: &6&l+16x Esencia de Boss"
            )));
            summary.setItemMeta(sMeta);
        }
        inv.setItem(4, summary);

        CandyHuntManager chm = plugin.getCandyHuntManager();
        int[] innerSlots = {
                10, 11, 12, 13, 14, 15, 16,
                19, 20, 21, 22, 23, 24, 25,
                28, 29, 30, 31, 32, 33, 34,
                37, 38, 39, 40, 41, 42, 43
        };

        for (int i = 0; i < candies.size() && i < innerSlots.length; i++) {
            HalloweenDatabase.ChestNode node = candies.get(i);
            boolean claimed = stats.claimedCandies.contains(node.id);
            ItemStack head = chm.createCandyHeadItem(claimed);
            ItemMeta hm = head.getItemMeta();
            if (hm != null) {
                int num = i + 1;
                if (claimed) {
                    hm.setDisplayName(ColorUtil.color("&a✔ Caramelo #" + num + " &8(&aEncontrado&8)"));
                    hm.setLore(ColorUtil.colorList(List.of(
                            "&8ʀᴇɢɪꜱᴛʀᴀᴅᴏ",
                            "",
                            " &a✔ ¡Ya descubriste este caramelo!",
                            " &7Ubicación: &fX:" + node.x + " Y:" + node.y + " Z:" + node.z
                    )));
                } else {
                    hm.setDisplayName(ColorUtil.color("&#FF6A00🍬 Caramelo #" + num + " &8(&cSin descubrir&8)"));
                    hm.setLore(ColorUtil.colorList(List.of(
                            "&8ᴘɪꜱᴛᴀ ᴅᴇ ʙᴜꜱǫᴜᴇᴅᴀ",
                            "",
                            " " + chm.getHintForCandy(node),
                            "",
                            " &7Acércate para escuchar su sonido mágico."
                    )));
                }
                head.setItemMeta(hm);
            }
            inv.setItem(innerSlots[i], head);
        }

        ItemStack back = new ItemStack(Material.ARROW, 1);
        ItemMeta bMeta = back.getItemMeta();
        if (bMeta != null) {
            bMeta.setDisplayName(ColorUtil.color("&c◀ Volver al Menú Principal"));
            back.setItemMeta(bMeta);
        }
        inv.setItem(49, back);

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.3f);
    }

    public void executeClaimMission(Player player, MissionManager.Category cat, int slot) {
        handleMenuClick(player, new HalloweenMenuHolder(MenuType.MISSIONS_LIST, cat), slot, ClickType.LEFT);
    }

    private void handleTrickOrTreat(Player player, HalloweenDatabase.PlayerStats stats, String prefix, IntegrationBridge bridge, HalloweenDatabase db) {
        long cdSecs = plugin.getConfig().getLong("trick-or-treat.cooldown-seconds", 86400L);
        long nowMs = System.currentTimeMillis();
        long elapsedSecs = Math.max(0L, (nowMs - stats.lastTrickOrTreatMillis) / 1000L);
        if (elapsedSecs < cdSecs) {
            long remSecs = cdSecs - elapsedSecs;
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            player.sendMessage(ColorUtil.color(prefix + "&cYa usaste tu &6Truco o Trato &cdiario. Vuelve en &e" + formatDuration(remSecs) + "&c."));
            return;
        }

        // Registrar uso diario inmediatamente (anti-dupe)
        stats.lastTrickOrTreatMillis = nowMs;
        stats.trickOrTreatCount += 1;
        double treatChance = plugin.getConfig().getDouble("trick-or-treat.treat-chance", 0.45);

        if (ThreadLocalRandom.current().nextDouble() < treatChance) {
            // TRATO: Loot pool variada (esencias, llaves super/rara/mitica y premio mayor llave halloween)
            String essId = plugin.getConfig().getString("trick-or-treat.reward-serveritem-id", "esenciadeboss");
            int pts = plugin.getConfig().getInt("trick-or-treat.points-reward", 15);
            int roll = ThreadLocalRandom.current().nextInt(1000);
            String rewardDisplay;

            if (roll < 15) {
                // 1.5%: PREMIO MAYOR -> 1x Llave Halloween
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " halloween 1");
                rewardDisplay = "&#FF6A00&l1x 🎃 Llave Halloween &7(&6PREMIO MAYOR&7)";
                Bukkit.broadcast(ColorUtil.component(prefix + "&#FF6A00🎃 &6&l¡PREMIO MAYOR! &f" + player.getName() + " &aha conseguido &61x Llave Halloween &aen Truco o Trato."));
                player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1.2f);
            } else if (roll < 90) {
                // 7.5%: 1x Llave Mítica
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " mitica 1");
                rewardDisplay = "&d1x Llave Mítica";
            } else if (roll < 220) {
                // 13%: 1x Llave Rara
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " rara 1");
                rewardDisplay = "&b1x Llave Rara";
            } else if (roll < 400) {
                // 18%: 1x Llave Super
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " super 1");
                rewardDisplay = "&a1x Llave Super";
            } else if (roll < 470) {
                // 7%: 3x Esencia de Boss
                bridge.giveServerItem(player, essId, 3);
                rewardDisplay = "&63x 🎃 Esencia de Boss";
            } else if (roll < 650) {
                // 18%: 2x Esencia de Boss
                bridge.giveServerItem(player, essId, 2);
                rewardDisplay = "&62x 🎃 Esencia de Boss";
            } else {
                // 35%: 1x Esencia de Boss
                bridge.giveServerItem(player, essId, 1);
                rewardDisplay = "&61x 🎃 Esencia de Boss";
            }

            stats.points += pts;
            db.savePlayerAsync(stats);

            BedrockCompat.playRewardSound(player, player.getLocation(), 1.0f, 1.25f);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.4f);
            BedrockCompat.sendMessage(player, prefix + "&a&l¡TRATO! &fValeria te ha regalado " + rewardDisplay + " &8(&e+" + pts + " pts&8)&a.");
            openMainMenu(player);
        } else {
            // TRUCO: Screamer completo
            db.savePlayerAsync(stats);
            player.closeInventory();
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 50, 0, false, false, false));
            player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 70, 0, false, false, false));

            player.spawnParticle(Particle.ELDER_GUARDIAN, player.getEyeLocation().add(player.getLocation().getDirection().multiply(0.8)), 1);
            player.spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1.2, 0), 35, 0.6, 0.6, 0.6, 0.05);

            player.playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 1.0f, 0.85f);
            player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_ROAR, 0.9f, 1.15f);
            player.playSound(player.getLocation(), Sound.ENTITY_GHAST_SCREAM, 1.0f, 0.7f);
            player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 0.8f);

            BedrockCompat.sendTitle(player, "&4&l¡TRUCO! 👻", "&c¡Jack Calabaza te ha asustado! Vuelve mañana...", 100, 2200, 400);
            BedrockCompat.sendMessage(player, prefix + "&4&l¡TRUCO! &c¡La bolsa estaba maldita y te has llevado un buen susto! Inténtalo mañana.");
        }
    }

    private static String formatDuration(long totalSecs) {
        long h = totalSecs / 3600L;
        long m = (totalSecs % 3600L) / 60L;
        long s = totalSecs % 60L;
        return String.format("%02dh %02dm %02ds", h, m, s);
    }

    // =========================================================================
    // 8. MENU DE ENTREGAS DE COSECHA (45 Slots, 7 entregas + estado abajo + navbar)
    // =========================================================================
    private static final int[] DELIVERY_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static final int[] DELIVERY_INDICATOR_SLOTS = {19, 20, 21, 22, 23, 24, 25};

    private static int mapSlotToDeliveryIndex(int slot) {
        for (int i = 0; i < DELIVERY_SLOTS.length; i++) {
            if (DELIVERY_SLOTS[i] == slot) return i;
        }
        return -1;
    }

    public void openDeliveriesMenu(Player player) {
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.DELIVERIES);
        String title = plugin.getConfig().getString("deliveries.menu-title", "&8🎃 Entregas");
        Inventory inv = Bukkit.createInventory(holder, 45, ColorUtil.color(title));
        holder.setInventory(inv);

        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);

        // Fila inferior (navbar: 36..44) sin cristales fuera de la navbar
        inv.setItem(36, buildItem(
                Material.KNOWLEDGE_BOOK,
                "&#FF6A00🌿 &6&lEntregas de Cosecha",
                List.of(
                        "&8ɪɴꜰᴏʀᴍᴀᴄɪᴏɴ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026",
                        "",
                        " &7Recoge plantas en los campos",
                        " &7y entrégalas para conseguir",
                        " &6Esencias de Boss &7y más.",
                        "",
                        " &8▪ &fRecarga: &eCada 5 min &8(&7escalonada&8)",
                        " &8▪ &dEspeciales: &6Hasta 16 Esencias"
                ),
                true
        ));
        inv.setItem(37, orangePane);
        inv.setItem(38, orangePane);
        inv.setItem(39, blackPane);
        inv.setItem(40, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Cerrar Menú",
                List.of("&7Haz clic para salir."),
                false
        ));
        inv.setItem(41, blackPane);
        inv.setItem(42, orangePane);
        inv.setItem(43, orangePane);
        inv.setItem(44, orangePane);

        populateDeliveriesSlots(player, inv);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.75f, 1.15f);
        player.openInventory(inv);
    }

    private void populateDeliveriesSlots(Player player, Inventory inv) {
        if (inv == null || plugin.getDeliveryManager() == null) return;
        DeliveryManager.DeliveryContract[] contracts = plugin.getDeliveryManager().getOrCreateSlots(player);
        for (int i = 0; i < DeliveryManager.SLOT_COUNT && i < DELIVERY_SLOTS.length; i++) {
            DeliveryManager.DeliveryContract c = contracts[i];
            inv.setItem(DELIVERY_SLOTS[i], buildDeliveryContractIcon(player, i, c));
            inv.setItem(DELIVERY_INDICATOR_SLOTS[i], buildDeliveryIndicatorIcon(player, c));
        }
    }

    private ItemStack buildDeliveryIndicatorIcon(Player player, DeliveryManager.DeliveryContract c) {
        if (c == null || c.completed) {
            return buildItem(Material.YELLOW_STAINED_GLASS_PANE, "&e⏳ En Cooldown", List.of(), false);
        }
        int haveShrub = HarvestPlantType.RED_SHRUB.countInInventory(plugin, player);
        int haveFire = HarvestPlantType.FIRE_CORAL.countInInventory(plugin, player);
        int haveFungus = HarvestPlantType.CRIMSON_FUNGUS.countInInventory(plugin, player);
        boolean ready = haveShrub >= c.reqRedShrub
                && haveFire >= c.reqFireCoral
                && haveFungus >= c.reqCrimsonFungus;
        if (ready) {
            return buildItem(Material.LIME_STAINED_GLASS_PANE, "&a✔ Disponible para Entregar", List.of(), false);
        }
        return buildItem(Material.RED_STAINED_GLASS_PANE, "&c✘ Requisitos Insuficientes", List.of(), false);
    }

    private ItemStack buildDeliveryContractIcon(Player player, int index, DeliveryManager.DeliveryContract c) {
        long now = System.currentTimeMillis();
        long remMs = Math.max(0L, c.nextRefreshMs - now);
        String timer = DeliveryManager.formatCountdown(remMs);

        if (c.completed) {
            List<String> cdLore = new ArrayList<>();
            cdLore.add("&8ᴇɴᴛʀᴇɢᴀ ᴄᴏᴍᴘʟᴇᴛᴀᴅᴀ");
            cdLore.add("");
            if (c.completedBy != null && !c.completedBy.isEmpty()) {
                cdLore.add(" &7Completada por: &e" + c.completedBy);
            } else {
                cdLore.add(" &7Este pedido ya fue completado.");
            }
            cdLore.add(" &7Un nuevo vagón llegará pronto.");
            cdLore.add("");
            cdLore.add(" &8● &fPróxima entrega en: &e" + timer);
            return buildItem(
                    Material.FURNACE_MINECART,
                    "&7⏳ &8&lSin Entrega #" + (index + 1) + " &7(En Recarga)",
                    cdLore,
                    false
            );
        }

        int haveShrub = HarvestPlantType.RED_SHRUB.countInInventory(plugin, player);
        int haveFire = HarvestPlantType.FIRE_CORAL.countInInventory(plugin, player);
        int haveFungus = HarvestPlantType.CRIMSON_FUNGUS.countInInventory(plugin, player);

        boolean okShrub = haveShrub >= c.reqRedShrub;
        boolean okFire = haveFire >= c.reqFireCoral;
        boolean okFungus = haveFungus >= c.reqCrimsonFungus;
        boolean ready = okShrub && okFire && okFungus;

        boolean glow = (c.size == DeliveryManager.DeliverySize.SPECIAL || ready);

        List<String> lore = new ArrayList<>();
        lore.add("&8ᴘᴇᴅɪᴅᴏ #" + (index + 1) + " • " + c.size.getLabel().toUpperCase());
        lore.add("");
        lore.add(" &8● &fPlantas Requeridas:");
        if (c.reqRedShrub > 0) {
            lore.add("  " + (okShrub ? "&a✔" : "&c✘") + " &#FF6A00Espino Sangriento: &f" + haveShrub + "&7/&e" + c.reqRedShrub);
        }
        if (c.reqFireCoral > 0) {
            lore.add("  " + (okFire ? "&a✔" : "&c✘") + " &#FF6A00Flor de Ámbar Ígneo: &f" + haveFire + "&7/&e" + c.reqFireCoral);
        }
        if (c.reqCrimsonFungus > 0) {
            lore.add("  " + (okFungus ? "&a✔" : "&c✘") + " &#FF6A00Hongo del Inframundo: &f" + haveFungus + "&7/&e" + c.reqCrimsonFungus);
        }
        lore.add("");
        lore.add(" &8● &fRecompensas:");
        if (c.rewardEssences > 0) {
            lore.add("  &8▪ &6" + c.rewardEssences + "x 🎃 Esencia de Boss");
        }
        if (c.rewardFragments > 0) {
            lore.add("  &8▪ &e" + c.rewardFragments + "x 🎃 Fragmento de Boss");
        }
        if (c.rewardMoney > 0) {
            lore.add("  &8▪ &a$" + String.format("%,.0f", c.rewardMoney) + " Dinero");
        }
        if (c.rewardSouls > 0) {
            lore.add("  &8▪ &3" + c.rewardSouls + " Almas");
        }
        if (c.rewardPoints > 0) {
            lore.add("  &8▪ &e+" + c.rewardPoints + " Puntos de Evento");
        }
        lore.add("");
        lore.add(" &8● &fRotación automática: &e" + timer);
        lore.add("");
        lore.add(ready ? "&a▶ ¡ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴇɴᴛʀᴇɢᴀʀ!" : "&c✘ ᴛᴇ ꜰᴀʟᴛᴀɴ ᴘʟᴀɴᴛᴀꜱ");

        return buildItem(Material.CHEST_MINECART, c.size.getStyledTitle() + " &8(#" + (index + 1) + ")", lore, glow);
    }

    private ItemStack buildItem(Material material, String name, List<String> lore, boolean glow) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name));
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(ColorUtil.colorList(lore));
            }
            if (glow) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            }
            meta.addItemFlags(
                    ItemFlag.HIDE_ENCHANTS,
                    ItemFlag.HIDE_ATTRIBUTES,
                    ItemFlag.HIDE_ADDITIONAL_TOOLTIP,
                    ItemFlag.HIDE_UNBREAKABLE
            );
            item.setItemMeta(meta);
        }
        return item;
    }
}
