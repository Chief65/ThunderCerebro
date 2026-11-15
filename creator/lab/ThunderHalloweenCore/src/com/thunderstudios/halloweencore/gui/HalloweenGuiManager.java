package com.thunderstudios.halloweencore.gui;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.integration.IntegrationBridge;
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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class HalloweenGuiManager {

    public enum MenuType {
        MAIN,
        SHOP,
        TOPS,
        RESCUE
    }

    public static class HalloweenMenuHolder implements InventoryHolder {
        private final MenuType type;
        private Inventory inventory;

        public HalloweenMenuHolder(MenuType type) {
            this.type = type;
        }

        public MenuType getType() {
            return type;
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

        // --- SLOT 11: FABRICAR ESENCIA DE BOSS ---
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

        inv.setItem(11, buildItem(
                Material.OMINOUS_BOTTLE,
                plugin.getConfig().getString("menus.shop.craft-essence.name", "&#FF6A00🎃 &e&lFabricar Esencia de Boss"),
                essLore,
                true
        ));

        // --- SLOT 15: CANJEAR LLAVE HALLOWEEN ---
        String keyReqId = plugin.getConfig().getString("trades.craft-key.required-serveritem-id", "esenciadeboss");
        int keyReqAmt = plugin.getConfig().getInt("trades.craft-key.required-item-amount", 3);
        double keyReqMoney = plugin.getConfig().getDouble("trades.craft-key.required-money", 25000.0);
        int keyReqSouls = plugin.getConfig().getInt("trades.craft-key.required-souls", 250);
        int keyPts = plugin.getConfig().getInt("trades.craft-key.points-reward", 100);

        int playerEssences = bridge.countServerItem(player, keyReqId);
        boolean hasKeyItems = playerEssences >= keyReqAmt;
        boolean hasKeyMoney = playerMoney >= keyReqMoney;
        boolean hasKeySouls = playerSouls >= keyReqSouls;
        boolean canCraftKey = hasKeyItems && hasKeyMoney && hasKeySouls;

        String keyStatus = canCraftKey
                ? plugin.getConfig().getString("menus.shop.craft-key.status-ready", "&a▶ ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴄᴀɴᴊᴇᴀʀ ʟʟᴀᴠᴇ")
                : plugin.getConfig().getString("menus.shop.craft-key.status-missing", "&c✘ ᴛᴇ ꜰᴀʟᴛᴀɴ ʀᴇǫᴜɪꜱɪᴛᴏꜱ");
        List<String> rawKeyLore = plugin.getConfig().getStringList("menus.shop.craft-key.lore");
        List<String> keyLore = new ArrayList<>();
        for (String line : rawKeyLore) {
            keyLore.add(line
                    .replace("%check_items%", hasKeyItems ? "&a✔" : "&c✘")
                    .replace("%have_items%", String.valueOf(playerEssences))
                    .replace("%req_items%", String.valueOf(keyReqAmt))
                    .replace("%check_money%", hasKeyMoney ? "&a✔" : "&c✘")
                    .replace("%have_money%", ColorUtil.formatMoney(playerMoney))
                    .replace("%req_money%", ColorUtil.formatMoney(keyReqMoney))
                    .replace("%check_souls%", hasKeySouls ? "&a✔" : "&c✘")
                    .replace("%have_souls%", String.valueOf(playerSouls))
                    .replace("%req_souls%", String.valueOf(keyReqSouls))
                    .replace("%points%", String.valueOf(keyPts))
                    .replace("%status_line%", keyStatus));
        }

        inv.setItem(15, buildItem(
                Material.ORANGE_CANDLE,
                plugin.getConfig().getString("menus.shop.craft-key.name", "&#FF6A00🎃 &6&lLlave Halloween 🎃"),
                keyLore,
                true
        ));

        // --- FILA INFERIOR (Slots 27..35) ---
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);

        inv.setItem(27, orangePane);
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
        inv.setItem(35, orangePane);

        player.openInventory(inv);
    }

    // =========================================================================
    // 2. SUBMENU DE TOPS DE CONTRIBUCION (54 Slots)
    // =========================================================================
    public void openTopsMenu(Player player) {
        String title = ColorUtil.color(plugin.getConfig().getString("settings.tops-menu-title", "&8🎃 Evento ▶ Top Contribuidores"));
        HalloweenMenuHolder holder = new HalloweenMenuHolder(MenuType.TOPS);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        HalloweenDatabase db = plugin.getDatabase();
        List<HalloweenDatabase.PlayerStats> top10 = db.getTopContributors(10);
        HalloweenDatabase.PlayerStats myStats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        int myRank = db.getPlayerRank(player.getUniqueId());

        // Slot 4: Explicación de cómo ganar puntos y premios del Top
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

        inv.setItem(4, buildItem(Material.BEACON, "&#FF6A00🏆 &lRecompensas y Puntuación del Top", infoLore, true));

        // Posiciones de la pirámide Top 10:
        // Top 1: slot 13
        // Top 2 y 3: slots 21, 23
        // Top 4..10: slots 28, 29, 30, 31, 32, 33, 34
        int[] rankSlots = {13, 21, 23, 28, 29, 30, 31, 32, 33, 34};
        for (int i = 0; i < rankSlots.length; i++) {
            int rank = i + 1;
            int slot = rankSlots[i];
            if (i < top10.size()) {
                HalloweenDatabase.PlayerStats ps = top10.get(i);
                inv.setItem(slot, buildLeaderboardSkull(rank, ps));
            } else {
                inv.setItem(slot, buildItem(
                        Material.SKELETON_SKULL,
                        "&7#" + rank + " ▶ Sin Clasificar",
                        List.of(
                                "&8ᴘᴜᴇꜱᴛᴏ ᴅɪꜱᴘᴏɴɪʙʟᴇ",
                                "",
                                " &7Participa en el evento para",
                                " &7reclamar esta posición."
                        ),
                        false
                ));
            }
        }

        // Slot 48: Estadísticas del propio jugador
        inv.setItem(48, buildLeaderboardSkull(myRank, myStats));

        // Bordes inferiores (45..53)
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(45, orangePane);
        inv.setItem(46, orangePane);
        inv.setItem(47, blackPane);
        inv.setItem(49, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver al Menú Principal",
                List.of("&7Regresa al panel de Valeria."),
                false
        ));
        inv.setItem(50, blackPane);
        inv.setItem(51, orangePane);
        inv.setItem(52, orangePane);
        inv.setItem(53, orangePane);

        player.openInventory(inv);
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
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        plugin.getGameplayManager().recalculateCommunityTiers();
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        IntegrationBridge bridge = plugin.getBridge();

        long gMobs = db.getGlobalMobsKilled();
        long gBosses = db.getGlobalBossKills();
        double gMoney = db.getGlobalMoneyDonated();
        long gSouls = db.getGlobalSoulsDonated();
        int unlockedTier = db.getUnlockedCommunityTier();

        // Slot 4: Resumen Global Comunitario
        List<String> overviewLore = new ArrayList<>();
        overviewLore.add("&8ᴘʀᴏɢʀᴇꜱᴏ ɢʟᴏʙᴀʟ ᴅᴇʟ ꜱᴇʀᴠɪᴅᴏʀ");
        overviewLore.add("");
        overviewLore.add(" &7Toda la comunidad une fuerzas para");
        overviewLore.add(" &7desbloquear los &67 Niveles del Rescate&7.");
        overviewLore.add(" &7Cada nivel superado desbloquea una");
        overviewLore.add(" &7recompensa reclamable por todos.");
        overviewLore.add("");
        overviewLore.add(" &8● &fMobs de MythicMobs Eliminados: &a" + ColorUtil.formatNum(gMobs));
        overviewLore.add(" &8● &fJefes de Halloween Derrotados: &c" + ColorUtil.formatNum(gBosses));
        overviewLore.add(" &8● &fDinero Total Donado: &a$" + ColorUtil.formatMoney(gMoney));
        overviewLore.add(" &8● &fAlmas Totales Donadas: &3" + ColorUtil.formatNum(gSouls));
        overviewLore.add("");
        overviewLore.add(" &8● &fNivel Actual de la Comunidad: &6" + unlockedTier + "&7/&e7");

        inv.setItem(4, buildItem(Material.NETHER_STAR, "&#FF6A00🎃 &lEl Rescate de Boss &8(&6Nivel " + unlockedTier + "/7&8)", overviewLore, true));

        // Slots 19..25: Los 7 Niveles Comunitarios
        for (int level = 1; level <= 7; level++) {
            int slot = 18 + level; // 19, 20, 21, 22, 23, 24, 25
            ConfigurationSection sec = plugin.getConfig().getConfigurationSection("community-rescue.levels." + level);
            if (sec == null) continue;

            String lvlName = sec.getString("name", "&#FF6A00Nivel " + level);
            long reqMobs = sec.getLong("req-mobs", 100L * level);
            long reqBosses = sec.getLong("req-bosses", level);
            double reqMoney = sec.getDouble("req-money", 50000.0 * level);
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

            List<String> lore = new ArrayList<>();
            lore.add("&8ᴍᴇᴛᴀ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴀ #" + level);
            lore.add("");
            lore.add(" &8● &fObjetivos del Servidor:");
            lore.add("  " + (gMobs >= reqMobs ? "&a✔" : "&c✘") + " &7Eliminar Mobs: &f" + ColorUtil.formatNum(Math.min(gMobs, reqMobs)) + "&7/&e" + ColorUtil.formatNum(reqMobs));
            lore.add("  " + (gBosses >= reqBosses ? "&a✔" : "&c✘") + " &7Derrotar al Jefe: &f" + ColorUtil.formatNum(Math.min(gBosses, reqBosses)) + "&7/&e" + ColorUtil.formatNum(reqBosses));
            lore.add("  " + (gMoney >= reqMoney ? "&a✔" : "&c✘") + " &7Donar Dinero: &a$" + ColorUtil.formatMoney(Math.min(gMoney, reqMoney)) + "&7/&a$" + ColorUtil.formatMoney(reqMoney));
            lore.add("  " + (gSouls >= reqSouls ? "&a✔" : "&c✘") + " &7Donar Almas: &3" + ColorUtil.formatNum(Math.min(gSouls, reqSouls)) + "&7/&3" + ColorUtil.formatNum(reqSouls));
            lore.add("");
            double avgRatio = (
                    Math.min(1.0, (double) gMobs / Math.max(1, reqMobs)) +
                    Math.min(1.0, (double) gBosses / Math.max(1, reqBosses)) +
                    Math.min(1.0, gMoney / Math.max(1.0, reqMoney)) +
                    Math.min(1.0, (double) gSouls / Math.max(1, reqSouls))
            ) / 4.0;
            lore.add(" &8● &fProgreso Total: " + ColorUtil.progressBar(avgRatio, 1.0, 10));
            lore.add("");
            lore.add(" &8● &fRecompensa para cada jugador:");
            lore.addAll(rewardDesc);
            lore.add("");
            if (isClaimed) {
                lore.add("&a✔ ʏᴀ ʜᴀꜱ ʀᴇᴄʟᴀᴍᴀᴅᴏ ᴇꜱᴛᴇ ɴɪᴠᴇʟ");
            } else if (isUnlocked) {
                lore.add("&6&l▶ ¡ᴄʟɪᴄᴋ ᴘᴀʀᴀ ʀᴇᴄʟᴀᴍᴀʀ ᴛᴜ ʀᴇᴄᴏᴍᴘᴇɴꜱᴀ!");
            } else {
                lore.add("&c🔒 ɴɪᴠᴇʟ ᴇɴ ᴘʀᴏɢʀᴇꜱᴏ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴏ");
            }

            inv.setItem(slot, buildItem(iconMat, lvlName, lore, isUnlocked && !isClaimed));
        }

        // Slot 38: Botón para Donar Dinero
        double smallMoney = plugin.getConfig().getDouble("community-rescue.donation.money-small", 5000.0);
        double largeMoney = plugin.getConfig().getDouble("community-rescue.donation.money-large", 25000.0);
        int moneyPts = plugin.getConfig().getInt("points.donate-money-points", 10);

        inv.setItem(38, buildItem(
                Material.GOLD_INGOT,
                "&a💰 &lDonar Dinero al Rescate",
                List.of(
                        "&8ᴀᴘᴏʀᴛᴇ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴏ",
                        "",
                        " &7Tu donación se suma a la meta global",
                        " &7del servidor y te otorga puntos para",
                        " &7escalar en el &eTop del Evento&7.",
                        "",
                        " &8● &fTu Balance: &a$" + ColorUtil.formatMoney(bridge.getMoney(player)),
                        " &8● &fTu Total Donado: &a$" + ColorUtil.formatMoney(stats.moneyDonated),
                        "",
                        "&a▶ ᴄʟɪᴄᴋ ɪᴢǫ - ᴅᴏɴᴀʀ $" + ColorUtil.formatMoney(smallMoney) + " &8(&e+" + moneyPts + " pts&8)",
                        "&e▶ ᴄʟɪᴄᴋ ᴅᴇʀ - ᴅᴏɴᴀʀ $" + ColorUtil.formatMoney(largeMoney) + " &8(&e+" + (moneyPts * 5) + " pts&8)"
                ),
                true
        ));

        // Slot 42: Botón para Donar Almas
        int smallSouls = plugin.getConfig().getInt("community-rescue.donation.souls-small", 25);
        int largeSouls = plugin.getConfig().getInt("community-rescue.donation.souls-large", 100);
        int soulsPts = plugin.getConfig().getInt("points.donate-souls-points", 15);

        inv.setItem(42, buildItem(
                Material.SOUL_LANTERN,
                "&3👻 &lDonar Almas al Rescate",
                List.of(
                        "&8ᴀᴘᴏʀᴛᴇ ᴄᴏᴍᴜɴɪᴛᴀʀɪᴏ",
                        "",
                        " &7Aporta tus Almas al ritual global",
                        " &7para desbloquear los 7 niveles y",
                        " &7ganar puntos en el &eTop del Evento&7.",
                        "",
                        " &8● &fTus Almas: &3" + ColorUtil.formatNum(bridge.getSouls(player)),
                        " &8● &fTu Total Donado: &3" + ColorUtil.formatNum(stats.soulsDonated),
                        "",
                        "&3▶ ᴄʟɪᴄᴋ ɪᴢǫ - ᴅᴏɴᴀʀ " + smallSouls + " ᴀʟᴍᴀꜱ &8(&e+" + soulsPts + " pts&8)",
                        "&b▶ ᴄʟɪᴄᴋ ᴅᴇʀ - ᴅᴏɴᴀʀ " + largeSouls + " ᴀʟᴍᴀꜱ &8(&e+" + (soulsPts * 4) + " pts&8)"
                ),
                true
        ));

        // Bordes inferiores (45..53)
        ItemStack orangePane = buildItem(Material.ORANGE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack blackPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        inv.setItem(45, orangePane);
        inv.setItem(46, orangePane);
        inv.setItem(47, blackPane);
        inv.setItem(48, blackPane);
        inv.setItem(49, buildItem(
                Material.DARK_OAK_DOOR,
                "&c⬅ Volver al Menú Principal",
                List.of("&7Regresa al panel de Valeria."),
                false
        ));
        inv.setItem(50, blackPane);
        inv.setItem(51, blackPane);
        inv.setItem(52, orangePane);
        inv.setItem(53, orangePane);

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
            switch (slot) {
                case 11 -> { // Fabricar Esencia de Boss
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
                }
                case 15 -> { // Canjear Llave Halloween
                    String reqId = plugin.getConfig().getString("trades.craft-key.required-serveritem-id", "esenciadeboss");
                    int reqAmt = plugin.getConfig().getInt("trades.craft-key.required-item-amount", 3);
                    double reqMoney = plugin.getConfig().getDouble("trades.craft-key.required-money", 25000.0);
                    int reqSouls = plugin.getConfig().getInt("trades.craft-key.required-souls", 250);
                    int pts = plugin.getConfig().getInt("trades.craft-key.points-reward", 100);
                    String rewardCmd = plugin.getConfig().getString("trades.craft-key.reward-command", "excellentcrates key give %player% halloween 1");

                    if (bridge.countServerItem(player, reqId) < reqAmt) {
                        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                        player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &6" + reqAmt + "x Esencia de Boss &cpara canjear la Llave Halloween."));
                        return;
                    }
                    if (bridge.getMoney(player) < reqMoney) {
                        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                        player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &a$" + ColorUtil.formatMoney(reqMoney) + " &cde dinero."));
                        return;
                    }
                    if (bridge.getSouls(player) < reqSouls) {
                        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                        player.sendMessage(ColorUtil.color(prefix + "&cNecesitas &3" + reqSouls + " Almas &cpara este canje."));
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

                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), rewardCmd.replace("%player%", player.getName()));
                    stats.keysCrafted += 1;
                    stats.points += pts;
                    db.savePlayerAsync(stats);

                    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.1f);
                    player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.2f);
                    player.sendMessage(ColorUtil.color(prefix + "&a¡Has forjado una &6🎃 Llave Halloween 🎃&a! &8(&e+" + pts + " Puntos de Evento&8)"));
                    openShopMenu(player);
                }
                case 31 -> { // Volver al Menú Principal
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                    openMainMenu(player);
                }
            }
            return;
        }

        if (holder.getType() == MenuType.TOPS) {
            if (slot == 49) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
            }
            return;
        }

        if (holder.getType() == MenuType.RESCUE) {
            if (slot == 49) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
                openMainMenu(player);
                return;
            }

            // Reclamar recompensa de Nivel Comunitario (Slots 19..25 = Niveles 1..7)
            if (slot >= 19 && slot <= 25) {
                int level = slot - 18;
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

            // Slot 38: Donar Dinero
            if (slot == 38) {
                boolean large = clickType.isRightClick();
                double amount = plugin.getConfig().getDouble(
                        large ? "community-rescue.donation.money-large" : "community-rescue.donation.money-small",
                        large ? 25000.0 : 5000.0
                );
                double baseUnit = Math.max(1.0, plugin.getConfig().getDouble("points.donate-money-unit", 5000.0));
                int basePts = plugin.getConfig().getInt("points.donate-money-points", 10);
                int earnedPts = Math.max(1, (int) Math.round((amount / baseUnit) * basePts));

                if (!bridge.takeMoney(player, amount)) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    player.sendMessage(ColorUtil.color(prefix + "&cNo tienes &a$" + ColorUtil.formatMoney(amount) + " &cpara donar."));
                    return;
                }

                stats.moneyDonated += amount;
                stats.points += earnedPts;
                db.savePlayerAsync(stats);
                db.addGlobalMoneyDonated(amount);
                plugin.getGameplayManager().recalculateCommunityTiers();

                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
                player.sendMessage(ColorUtil.color(prefix + "&aHas donado &e$" + ColorUtil.formatMoney(amount) + " &aal Rescate de Boss &8(&e+" + earnedPts + " Puntos&8)&a."));
                openRescueMenu(player);
                return;
            }

            // Slot 42: Donar Almas
            if (slot == 42) {
                boolean large = clickType.isRightClick();
                int amount = plugin.getConfig().getInt(
                        large ? "community-rescue.donation.souls-large" : "community-rescue.donation.souls-small",
                        large ? 100 : 25
                );
                int baseUnit = Math.max(1, plugin.getConfig().getInt("points.donate-souls-unit", 25));
                int basePts = plugin.getConfig().getInt("points.donate-souls-points", 15);
                int earnedPts = Math.max(1, (amount / baseUnit) * basePts);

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
                openRescueMenu(player);
            }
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
