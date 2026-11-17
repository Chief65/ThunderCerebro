package com.thunderstudios.halloweencore.gui;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
import com.thunderstudios.halloweencore.manager.NightMarketManager;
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
        DONATE_SOULS
    }

    public static class HalloweenMenuHolder implements InventoryHolder {
        private final MenuType type;
        private final int page;
        private Inventory inventory;

        public HalloweenMenuHolder(MenuType type) {
            this(type, 0);
        }

        public HalloweenMenuHolder(MenuType type, int page) {
            this.type = type;
            this.page = page;
        }

        public MenuType getType() {
            return type;
        }

        public int getPage() {
            return page;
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

    public HalloweenGuiManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        startShopClockUpdater();
    }

    private void startShopClockUpdater() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Inventory top = p.getOpenInventory().getTopInventory();
                if (top.getHolder() instanceof HalloweenMenuHolder h && h.getType() == MenuType.SHOP) {
                    top.setItem(27, buildNightMarketClockIcon(p));
                }
            }
        }, 20L, 20L);
    }

    // =========================================================================
    // 1. MENU PRINCIPAL (Basado en panel_2.yml - 4 Filas / 36 Slots)
    // =========================================================================
    public void openMainMenu(Player player) {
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

        // --- SLOT 13: SOBRE EL EVENTO (LIBRO) ---
        long secsToBoss = plugin.getGameplayManager().getSecondsUntilNextBoss();
        String bossTimerStr = plugin.getGameplayManager().isBossActiveNow()
                ? "&c&l¡EN COMBATE AHORA!"
                : "&e" + (secsToBoss / 60) + "m " + (secsToBoss % 60) + "s";

        List<String> rawBookLore = plugin.getConfig().getStringList("menus.main.about-event.lore");
        List<String> bookLore = new ArrayList<>();
        for (String line : rawBookLore) {
            bookLore.add(line.replace("%boss_timer%", bossTimerStr));
        }

        inv.setItem(13, buildItem(
                Material.KNOWLEDGE_BOOK,
                plugin.getConfig().getString("menus.main.about-event.name", "&6📖 &lSobre el Evento"),
                bookLore,
                true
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

        // --- FILA INFERIOR (Slots 27..35 exactos de panel_2.yml) ---
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);

        inv.setItem(27, orangePane);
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
        List<NightMarketManager.MarketOffer> offers = nm.getActiveOffers();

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
        String title = ColorUtil.color("&8🎃 Night Market ▶ Catálogo");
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
            lore.add(" &8▪ &7Dinero Donado: &a$" + ColorUtil.formatMoney(ps.moneyDonated));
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
                case 13 -> { // Sobre el Evento
                    if (clickType.isRightClick()) {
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
                List<NightMarketManager.MarketOffer> offers = nm.getActiveOffers();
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
                if (!bridge.takeServerItem(player, essenceId, effEss)) return;
                if (effMoney > 0 && !bridge.takeMoney(player, effMoney)) {
                    bridge.giveServerItem(player, essenceId, effEss);
                    return;
                }
                if (effSouls > 0 && !bridge.takeSouls(player, effSouls)) {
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
        }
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
        double treatChance = plugin.getConfig().getDouble("trick-or-treat.treat-chance", 0.45);

        if (ThreadLocalRandom.current().nextDouble() < treatChance) {
            // TRATO: 1x Esencia de Boss
            String rewardId = plugin.getConfig().getString("trick-or-treat.reward-serveritem-id", "esenciadeboss");
            int amount = plugin.getConfig().getInt("trick-or-treat.reward-amount", 1);
            int pts = plugin.getConfig().getInt("trick-or-treat.points-reward", 15);

            bridge.giveServerItem(player, rewardId, amount);
            stats.points += pts;
            db.savePlayerAsync(stats);

            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.25f);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.4f);
            player.sendMessage(ColorUtil.color(prefix + "&a&l¡TRATO! &fValeria te ha regalado &6" + amount + "x 🎃 Esencia de Boss &8(&e+" + pts + " pts&8)&a."));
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

            player.showTitle(net.kyori.adventure.title.Title.title(
                    ColorUtil.component("&4&l¡TRUCO! 👻"),
                    ColorUtil.component("&c¡Jack Calabaza te ha asustado! Vuelve mañana..."),
                    net.kyori.adventure.title.Title.Times.times(
                            java.time.Duration.ofMillis(100),
                            java.time.Duration.ofMillis(2200),
                            java.time.Duration.ofMillis(400)
                    )
            ));
            player.sendMessage(ColorUtil.color(prefix + "&4&l¡TRUCO! &c¡La bolsa estaba maldita y te has llevado un buen susto! Inténtalo mañana."));
        }
    }

    private static String formatDuration(long totalSecs) {
        long h = totalSecs / 3600L;
        long m = (totalSecs % 3600L) / 60L;
        long s = totalSecs % 60L;
        return String.format("%02dh %02dm %02ds", h, m, s);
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
