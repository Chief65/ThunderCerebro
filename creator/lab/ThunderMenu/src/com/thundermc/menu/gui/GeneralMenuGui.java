package com.thundermc.menu.gui;

import com.thundermc.menu.ThunderMenuPlugin;
import com.thundermc.menu.util.MenuUiUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Dashboard Core de ThunderMC (54 slots):
 * - Apertura instantánea sin animación de cascada + sonido dedicado al abrir /menu y por cada clic.
 * - Página 1: Trabajos | Temporada (/bp) | Warps & Mapa 2D
 * - Página 2: Subastas | Tienda de Objetos | Cosméticos
 * - Barra fija inferior: Mi Perfil (45), ThunderDrops (46), Flechas con stack=página (48/50),
 *   Cerrar (49), Tienda Oficial (52), Guía del Servidor (53).
 * - Submenú Mi Perfil alineado exactamente a Fila 3 (slots 29..33).
 */
public class GeneralMenuGui implements Listener {

    private static final String GLYPH_PAGE_1 = "\uEF50";
    private static final String GLYPH_PAGE_2 = "\uEF51";
    private static final String GLYPH_PROFILE = "\uEF52";

    // Tarjetas 3x4 (filas 1..4, dejando Fila 0 limpia arriba para los títulos en fuente real de Minecraft)
    private static final int[] CARD_LEFT_SLOTS = {9, 10, 11, 18, 19, 20, 27, 28, 29, 36, 37, 38};
    private static final int[] CARD_CENTER_SLOTS = {12, 13, 14, 21, 22, 23, 30, 31, 32, 39, 40, 41};
    private static final int[] CARD_RIGHT_SLOTS = {15, 16, 17, 24, 25, 26, 33, 34, 35, 42, 43, 44};

    // Anclas de los modelos 3x4 (Fila 2, col central de cada tarjeta: translation_y = -9 -> centra en Filas 1..4)
    private static final int CARD_LEFT_ANCHOR = 19;
    private static final int CARD_CENTER_ANCHOR = 22;
    private static final int CARD_RIGHT_ANCHOR = 25;

    // Slots exactos de Fila 3 en Mi Perfil (alineados a menu_perfil_bg.png)
    private static final int PROF_NIVELES = 29;
    private static final int PROF_HOGARES = 30;
    private static final int PROF_PROTECCIONES = 31;
    private static final int PROF_MONTURAS = 32;
    private static final int PROF_DISCORD = 33;

    private final ThunderMenuPlugin plugin;

    public GeneralMenuGui(ThunderMenuPlugin plugin) {
        this.plugin = plugin;
    }

    public void shutdown() {
        // Sin tareas periódicas activas
    }

    public void openMainPage(Player player, int page) {
        openMainPage(player, page, true);
    }

    private void openMainPage(Player player, int page, boolean playOpenSound) {
        int clamped = (page == 2) ? 2 : 1;
        boolean bedrock = MenuUiUtil.isBedrockPlayer(player);

        Component title;
        if (bedrock) {
            title = MenuUiUtil.legacy("&0&l|&r &0&lDASHBOARD &8(" + clamped + "/2)");
        } else if (clamped == 1) {
            title = MenuUiUtil.buildDashboardPillTitle(GLYPH_PAGE_1, "DASHBOARD",
                    new String[]{"Trabajos", "Temporada", "Warps"},
                    new String[]{"#FF8A10", "#FEC800", "#18A6F0"});
        } else {
            title = MenuUiUtil.buildDashboardPillTitle(GLYPH_PAGE_2, "DASHBOARD",
                    new String[]{"Subastas", "Tienda", "Cosmeticos"},
                    new String[]{"#F06A14", "#3CC416", "#9838F0"});
        }

        MenuHolder holder = new MenuHolder(ViewType.MAIN, clamped);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Renderizado instantáneo de las 3 tarjetas + barra inferior completa
        placeCard(player, inv, clamped, 0, bedrock);
        placeCard(player, inv, clamped, 1, bedrock);
        placeCard(player, inv, clamped, 2, bedrock);

        placeProfileButton(player, inv);
        placeDropsButton(player, inv, bedrock);
        placePaginationArrow(player, inv, clamped, bedrock);
        placeCloseButton(player, inv);
        placeStoreButton(player, inv, bedrock);
        placeGuideButton(player, inv, bedrock);

        player.openInventory(inv);
        if (playOpenSound) {
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.65f, 1.15f);
        }
    }

    public void openProfile(Player player, int returnPage) {
        openProfile(player, returnPage, true);
    }

    private void openProfile(Player player, int returnPage, boolean playOpenSound) {
        boolean bedrock = MenuUiUtil.isBedrockPlayer(player);

        Component title = bedrock
                ? MenuUiUtil.legacy("&0&l|&r &0&lDASHBOARD ▶ &8Mi Perfil")
                : MenuUiUtil.centerGuiTitle(GLYPH_PROFILE, "DASHBOARD", NamedTextColor.BLACK, true);

        MenuHolder holder = new MenuHolder(ViewType.PROFILE, returnPage == 2 ? 2 : 1);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Cabeza destacada en slot 13
        inv.setItem(13, MenuUiUtil.makePlayerHead(
                player,
                "&#FEEB00&l%player_name%",
                List.of(
                        "&8ᴘᴇʀꜰɪʟ ᴅᴇʟ ᴊᴜɢᴀᴅᴏʀ",
                        "",
                        " &8| &fNivel: &e%thunderlevels_level%&8/&7%thunderlevels_max_level% &8(%thunderlevels_xp_percent%)",
                        " &8| &fFranja: %thunderlevels_tier_colored%",
                        " &8| &fThunderDrops: &#3CDB10%thunderdrops_count% disponibles",
                        "",
                        " &8| &fDinero: &#59E91F&l$&r&#59E91F%vault_eco_balance_formatted%",
                        " &8| &fAlmas: &#34B0F3%thundercurrencys_almas% 🔥",
                        " &8| &fZafiros: &#1E6BFF%thundercurrencys_zafiros% 💎"
                )
        ));

        // Fila 3 (slots 29..33) instantáneos
        placeProfileNiveles(player, inv);
        placeProfileHogares(player, inv);
        placeProfileProtecciones(player, inv);
        placeProfileMonturas(player, inv);
        placeProfileDiscord(player, inv);

        // Barra inferior (45, 49, 53)
        String arrowBackId = plugin.getConfig().getString("models.arrow-back", "thunder_levels:arrow_back");
        inv.setItem(45, MenuUiUtil.makeItem(
                player, bedrock ? null : arrowBackId, Material.ARROW,
                "&e← Volver al Dashboard",
                List.of("&7Regresar al Menú General"),
                1, false
        ));

        placeCloseButton(player, inv);

        inv.setItem(53, MenuUiUtil.makePlayerHead(
                player,
                "&#FFF275Tu Economía",
                List.of(
                        "&8ᴛᴜ ᴇᴄᴏɴᴏᴍɪᴀ",
                        "",
                        " &8| &fDinero: &#59E91F&l$&r&#59E91F%vault_eco_balance_formatted%",
                        " &8| &fAlmas: &#34B0F3%thundercurrencys_almas% 🔥",
                        " &8| &fZafiros: &#1E6BFF%thundercurrencys_zafiros% 💎",
                        " &8| &fXP: &#D48BFF%player_level% LVL",
                        "",
                        "&7▶ Click para ver detalle"
                )
        ));

        player.openInventory(inv);
        if (playOpenSound) {
            player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, 0.6f, 1.2f);
        }
    }

    private void placeCard(Player player, Inventory inv, int page, int index, boolean bedrock) {
        if (page == 1) {
            if (index == 0) {
                fillCard(player, inv, CARD_LEFT_SLOTS, CARD_LEFT_ANCHOR, bedrock,
                        "thunder_menu:card_trabajos", Material.ORANGE_STAINED_GLASS_PANE, Material.GOLDEN_PICKAXE,
                        "&#FFAA00&lTrabajos",
                        List.of(
                                "&8ᴘʀᴏɢʀᴇꜱɪᴏɴ · ᴏꜰɪᴄɪᴏꜱ",
                                "",
                                " &fElige tu trabajo diario,",
                                " &fmantén tu racha activa y",
                                " &fgenera ingresos constantes.",
                                "",
                                " &8| &fComando: &e/trabajos",
                                "",
                                "&7▶ Click para abrir"
                        ), false);
            } else if (index == 1) {
                fillCard(player, inv, CARD_CENTER_SLOTS, CARD_CENTER_ANCHOR, bedrock,
                        "thunder_menu:card_pase", Material.YELLOW_STAINED_GLASS_PANE, Material.GOLDEN_HELMET,
                        "&#FEEB00&lTemporada",
                        List.of(
                                "&8ᴘᴀꜱᴇ ᴅᴇ ᴛᴇᴍᴘᴏʀᴀᴅᴀ · ᴍɪꜱɪᴏɴᴇꜱ",
                                "",
                                " &fCompleta desafíos diarios",
                                " &fy semanales para reclamar",
                                " &fpremios exclusivos.",
                                "",
                                " &8| &fComando: &e/bp",
                                "",
                                "&7▶ Click para abrir"
                        ), true);
            } else {
                fillCard(player, inv, CARD_RIGHT_SLOTS, CARD_RIGHT_ANCHOR, bedrock,
                        "thunder_menu:card_warps", Material.LIGHT_BLUE_STAINED_GLASS_PANE, Material.FILLED_MAP,
                        "&#34B0F3&lWarps & Mapa 2D",
                        List.of(
                                "&8ᴇxᴘʟᴏʀᴀᴄɪᴏɴ · ᴜʙɪᴄᴀᴄɪᴏɴᴇꜱ",
                                "",
                                " &fViaja rápido por el Spawn,",
                                " &fMinas, Dungeons, RTP y",
                                " &fel Mapa Interactivo 2D.",
                                "",
                                " &7▶ Click Izq: &#34B0F3Warps (/warps)",
                                " &7▶ Click Der: &#FEEB00Mapa 2D (/mapa)"
                        ), true);
            }
        } else {
            if (index == 0) {
                fillCard(player, inv, CARD_LEFT_SLOTS, CARD_LEFT_ANCHOR, bedrock,
                        "thunder_menu:card_subastas", Material.ORANGE_STAINED_GLASS_PANE, Material.BELL,
                        "&#FFAA00&lSubastas",
                        List.of(
                                "&8ᴇᴄᴏɴᴏᴍɪᴀ · ᴄᴏᴍᴜɴɪᴅᴀᴅ",
                                "",
                                " &fCompra y vende objetos",
                                " &fdirectamente con otros",
                                " &fjugadores del servidor.",
                                "",
                                " &8| &fComando: &e/ah",
                                "",
                                "&7▶ Click para abrir"
                        ), false);
            } else if (index == 1) {
                fillCard(player, inv, CARD_CENTER_SLOTS, CARD_CENTER_ANCHOR, bedrock,
                        "thunder_menu:card_tienda", Material.LIME_STAINED_GLASS_PANE, Material.EMERALD,
                        "&#59E91F&lTienda de Objetos",
                        List.of(
                                "&8ᴍᴇʀᴄᴀᴅᴏ · 4 ᴅɪᴠɪꜱᴀꜱ",
                                "",
                                " &fAccede al Mercado Principal,",
                                " &fLonja Diaria, Spawners,",
                                " &fLlaves, Trims y Zafiros.",
                                "",
                                " &8| &fDivisas: &#59E91F$&7 · &#34B0F3🔥&7 · &#1E6BFF💎&7 · &#D48BFF⭐",
                                "",
                                "&7▶ Click para abrir"
                        ), true);
            } else {
                fillCard(player, inv, CARD_RIGHT_SLOTS, CARD_RIGHT_ANCHOR, bedrock,
                        "thunder_menu:card_cosmeticos", Material.PURPLE_STAINED_GLASS_PANE, Material.NETHERITE_CHESTPLATE,
                        "&#A84EDE&lCosméticos",
                        List.of(
                                "&8ᴇꜱᴛɪʟᴏ · ᴘᴇʀꜱᴏɴᴀʟɪᴢᴀᴄɪᴏɴ",
                                "",
                                " &fEquipa etiquetas, colores",
                                " &fde chat y nick, auras,",
                                " &fglows, miniaturas y estelas.",
                                "",
                                " &8| &fComando: &e/cosmeticos",
                                "",
                                "&7▶ Click para abrir"
                        ), true);
            }
        }
    }

    private void fillCard(Player player, Inventory inv, int[] slots, int anchorSlot, boolean bedrock,
                          String iaCardId, Material bedrockGlass, Material bedrockIcon,
                          String title, List<String> lore, boolean bedrockGlow) {
        if (!bedrock) {
            String transparentId = plugin.getConfig().getString("models.transparent-slot", "thunder_menu:transparent_slot");
            ItemStack cardArt = MenuUiUtil.makeItem(player, iaCardId, bedrockIcon, title, lore, 1, false);
            ItemStack hitbox = MenuUiUtil.makeItem(player, transparentId, Material.LIGHT_GRAY_STAINED_GLASS_PANE, title, lore, 1, false);
            for (int slot : slots) {
                inv.setItem(slot, slot == anchorSlot ? cardArt : hitbox);
            }
        } else {
            ItemStack frame = MenuUiUtil.makeItem(player, null, bedrockGlass, title, lore, 1, false);
            ItemStack center = (bedrockIcon == Material.NETHERITE_CHESTPLATE)
                    ? MenuUiUtil.makeTrimmedChestplate(player, title, lore)
                    : MenuUiUtil.makeItem(player, null, bedrockIcon, title, lore, 1, bedrockGlow);
            for (int slot : slots) {
                inv.setItem(slot, slot == anchorSlot ? center : frame);
            }
        }
    }

    private void placeProfileButton(Player player, Inventory inv) {
        inv.setItem(45, MenuUiUtil.makePlayerHead(
                player,
                "&#FEEB00&l%player_name%",
                List.of(
                        "&8ᴍɪ ᴘᴇʀꜰɪʟ · ʙᴏᴛᴏɴ ɪɴᴛᴇʀᴀᴄᴛɪᴠᴏ",
                        "",
                        " &8Encontrarás:",
                        "  &8• &fNiveles &8(&e%thunderlevels_level%&8/%thunderlevels_max_level%)",
                        "  &8• &fMis Hogares &8(/homes)",
                        "  &8• &fMis Protecciones &8(/prote)",
                        "  &8• &fEstablo de Monturas &8(/mount)",
                        "  &8• &fLink con Discord &8(/vincular)",
                        "",
                        "&7▶ Click para abrir tu perfil"
                )
        ));
    }

    private void placeDropsButton(Player player, Inventory inv, boolean bedrock) {
        String chestModel = plugin.getConfig().getString(
                "models.drops-chest-item-model",
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_chest_block"
        );
        inv.setItem(46, MenuUiUtil.makeItemModel(
                player, chestModel, Material.CHEST, bedrock,
                "&#3CDB10&lThunderDrops",
                List.of(
                        "&8ᴏʀʙᴇꜱ · 4 ᴛᴏǫᴜᴇꜱ",
                        "",
                        " &fAbre tus orbes interactivos",
                        " &fcon posibilidad de mejorar",
                        " &fhasta calidad &#EFFF00Divina&f.",
                        "",
                        " &8| &fDisponibles: &#3CDB10%thunderdrops_count%",
                        " &8| &fAbiertos: &f%thunderdrops_opened%",
                        "",
                        "&7▶ Click para abrir"
                ),
                false
        ));
    }

    private void placePaginationArrow(Player player, Inventory inv, int page, boolean bedrock) {
        if (page == 2) {
            String arrowBack = plugin.getConfig().getString("models.arrow-back", "thunder_levels:arrow_back");
            inv.setItem(48, MenuUiUtil.makeItem(
                    player, bedrock ? null : arrowBack, Material.ARROW,
                    "&e← Página Anterior &8(Pág. 2/2)",
                    List.of(
                            "&8ᴇꜱᴛᴀꜱ ᴇɴ ᴘᴀɢɪɴᴀ 2",
                            "",
                            " &7Volver a: Trabajos · Temporada · Warps",
                            "",
                            "&7▶ Click para volver a Página 1"
                    ),
                    page, false
            ));
        } else {
            String arrowNext = plugin.getConfig().getString("models.arrow-next", "thunder_levels:arrow_next");
            inv.setItem(50, MenuUiUtil.makeItem(
                    player, bedrock ? null : arrowNext, Material.ARROW,
                    "&ePágina Siguiente → &8(Pág. 1/2)",
                    List.of(
                            "&8ᴇꜱᴛᴀꜱ ᴇɴ ᴘᴀɢɪɴᴀ 1",
                            "",
                            " &7Ir a: Subastas · Tienda · Cosméticos",
                            "",
                            "&7▶ Click para avanzar a Página 2"
                    ),
                    page, false
            ));
        }
    }

    private void placeCloseButton(Player player, Inventory inv) {
        inv.setItem(49, MenuUiUtil.makeItem(
                player, null, Material.DARK_OAK_DOOR,
                "&cCerrar Menú",
                List.of("&7Salir del Dashboard"),
                1, false
        ));
    }

    private void placeStoreButton(Player player, Inventory inv, boolean bedrock) {
        String cartModel = plugin.getConfig().getString(
                "models.shopping-cart-item-model",
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_shopping_cart"
        );
        inv.setItem(52, MenuUiUtil.makeItemModel(
                player, cartModel, Material.EMERALD, bedrock,
                "&#59E91F&lTienda Oficial",
                List.of(
                        "&8ᴛɪᴇɴᴅᴀ ᴡᴇʙ · ᴛʜᴜɴᴅᴇʀᴍᴄ",
                        "",
                        " &fConsigue rangos, Zafiros,",
                        " &fllaves y beneficios únicos",
                        " &fapoyando al servidor.",
                        "",
                        "&7▶ Click para obtener el enlace"
                ),
                false
        ));
    }

    private void placeGuideButton(Player player, Inventory inv, boolean bedrock) {
        String bookModel = plugin.getConfig().getString(
                "models.guide-book-item-model",
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book"
        );
        inv.setItem(53, MenuUiUtil.makeItemModel(
                player, bookModel, Material.BOOK, bedrock,
                "&#FEEB00&lGuía del Servidor",
                List.of(
                        "&8ᴀʏᴜᴅᴀ ɪɴᴛᴇʀᴀᴄᴛɪᴠᴀ",
                        "",
                        " &fConsulta mecánicas, reglas,",
                        " &fcomandos y tutoriales",
                        " &foficiales de ThunderMC.",
                        "",
                        " &8| &fComando: &e/guia",
                        "",
                        "&7▶ Click para abrir"
                ),
                false
        ));
    }

    private void placeProfileNiveles(Player player, Inventory inv) {
        inv.setItem(PROF_NIVELES, MenuUiUtil.makeItem(
                player, null, Material.NETHER_STAR,
                "&#FFD700Camino de Niveles",
                List.of(
                        "&8ᴘʀᴏɢʀᴇꜱɪᴏɴ · 100 ɴɪᴠᴇʟᴇꜱ",
                        "",
                        " &fSube de nivel a través de",
                        " &f5 franjas y desbloquea",
                        " &frecompensas permanentes.",
                        "",
                        " &8| &fNivel actual: &e%thunderlevels_level%&8/&7%thunderlevels_max_level%",
                        " &8| &fFranja: %thunderlevels_tier_colored%",
                        "",
                        "&7▶ Click para abrir"
                ),
                1, true
        ));
    }

    private void placeProfileHogares(Player player, Inventory inv) {
        inv.setItem(PROF_HOGARES, MenuUiUtil.makeItem(
                player, null, Material.RED_BED,
                "&#FF6B6BMis Hogares",
                List.of(
                        "&8ᴜʙɪᴄᴀᴄɪᴏɴᴇꜱ ᴘᴇʀꜱᴏɴᴀʟᴇꜱ",
                        "",
                        " &fGestiona tus casas y",
                        " &fteletranspórtate al instante.",
                        "",
                        " &8| &fComando: &e/homes",
                        "",
                        "&7▶ Click para abrir"
                ),
                1, false
        ));
    }

    private void placeProfileProtecciones(Player player, Inventory inv) {
        inv.setItem(PROF_PROTECCIONES, MenuUiUtil.makeItem(
                player, null, Material.SHIELD,
                "&#34B0F3Mis Protecciones",
                List.of(
                        "&8ᴛᴇʀʀᴇɴᴏꜱ ʏ ꜱᴇɢᴜʀɪᴅᴀᴅ",
                        "",
                        " &fAdministra tus piedras de",
                        " &fprotección, miembros y",
                        " &fpermisos de tu base.",
                        "",
                        " &8| &fComando: &e/prote",
                        "",
                        "&7▶ Click para abrir"
                ),
                1, false
        ));
    }

    private void placeProfileMonturas(Player player, Inventory inv) {
        inv.setItem(PROF_MONTURAS, MenuUiUtil.makeItem(
                player, null, Material.SADDLE,
                "&#1DC8FFEstablo de Monturas",
                List.of(
                        "&8ᴍᴏɴᴛᴜʀᴀꜱ · ꜱʜᴏᴡʀᴏᴏᴍ 3ᴅ",
                        "",
                        " &fMejora tu corcel del nivel",
                        " &f1 al 30, equipa 23 skins",
                        " &fy estelas exclusivas.",
                        "",
                        " &8| &fComando: &e/mount",
                        "",
                        "&7▶ Click para abrir"
                ),
                1, true
        ));
    }

    private void placeProfileDiscord(Player player, Inventory inv) {
        inv.setItem(PROF_DISCORD, MenuUiUtil.makeItem(
                player, null, Material.RECOVERY_COMPASS,
                "&#5865F2Link con Discord",
                List.of(
                        "&8ᴄᴏᴍᴜɴɪᴅᴀᴅ · ᴛʜᴜɴᴅᴇʀʟɪɴᴋ",
                        "",
                        " &fVincula tu cuenta de",
                        " &fMinecraft con Discord y",
                        " &fprotege tu progreso.",
                        "",
                        " &8| &fComando: &e/vincular",
                        "",
                        "&7▶ Click para vincular"
                ),
                1, false
        ));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;

        if (holder.type == ViewType.MAIN) {
            handleMainClick(player, holder.page, slot, e.getClick());
        } else {
            handleProfileClick(player, holder.page, slot);
        }
    }

    private void handleMainClick(Player player, int page, int slot, ClickType click) {
        if (contains(CARD_LEFT_SLOTS, slot)) {
            if (page == 1) {
                runPlayerCommand(player, plugin.getConfig().getString("commands.trabajos", "trabajos"),
                        Sound.BLOCK_ANVIL_USE, 0.5f, 1.35f);
            } else {
                runPlayerCommand(player, plugin.getConfig().getString("commands.subastas", "ah"),
                        Sound.BLOCK_BELL_USE, 0.75f, 1.15f);
            }
            return;
        }
        if (contains(CARD_CENTER_SLOTS, slot)) {
            if (page == 1) {
                runPlayerCommand(player, plugin.getConfig().getString("commands.pase", "bp"),
                        Sound.ENTITY_PLAYER_LEVELUP, 0.55f, 1.35f);
            } else {
                runPlayerCommand(player, plugin.getConfig().getString("commands.tienda-objetos", "mercado"),
                        Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.75f, 1.25f);
            }
            return;
        }
        if (contains(CARD_RIGHT_SLOTS, slot)) {
            if (page == 1) {
                if (click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT) {
                    runPlayerCommand(player, plugin.getConfig().getString("commands.mapa", "mapa"),
                            Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.1f);
                } else {
                    runPlayerCommand(player, plugin.getConfig().getString("commands.warps", "warps"),
                            Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
                }
            } else {
                runPlayerCommand(player, plugin.getConfig().getString("commands.cosmeticos", "cosmeticos"),
                        Sound.BLOCK_AMETHYST_CLUSTER_HIT, 0.8f, 1.35f);
            }
            return;
        }

        switch (slot) {
            case 45 -> openProfile(player, page, true);
            case 46 -> runPlayerCommand(player, plugin.getConfig().getString("commands.drops", "drops"),
                    Sound.BLOCK_CHEST_OPEN, 0.65f, 1.25f);
            case 48 -> {
                if (page == 2) {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.0f);
                    openMainPage(player, 1, false);
                }
            }
            case 49 -> {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.65f, 1.1f);
            }
            case 50 -> {
                if (page == 1) {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.2f);
                    openMainPage(player, 2, false);
                }
            }
            case 52 -> sendOfficialStoreLink(player);
            case 53 -> runPlayerCommand(player, plugin.getConfig().getString("commands.guia", "guia"),
                    Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.15f);
            default -> {}
        }
    }

    private void handleProfileClick(Player player, int returnPage, int slot) {
        switch (slot) {
            case PROF_NIVELES -> runPlayerCommand(player, plugin.getConfig().getString("commands.niveles", "nivel"),
                    Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
            case PROF_HOGARES -> runPlayerCommand(player, plugin.getConfig().getString("commands.hogares", "homes"),
                    Sound.BLOCK_WOODEN_DOOR_OPEN, 0.7f, 1.15f);
            case PROF_PROTECCIONES -> runPlayerCommand(player, plugin.getConfig().getString("commands.protecciones", "prote"),
                    Sound.ITEM_SHIELD_BLOCK, 0.75f, 1.1f);
            case PROF_MONTURAS -> runPlayerCommand(player, plugin.getConfig().getString("commands.monturas", "mount"),
                    Sound.ENTITY_HORSE_SADDLE, 0.75f, 1.15f);
            case PROF_DISCORD -> runPlayerCommand(player, plugin.getConfig().getString("commands.discord", "vincular"),
                    Sound.BLOCK_BEACON_POWER_SELECT, 0.65f, 1.35f);
            case 45 -> {
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 0.95f);
                openMainPage(player, returnPage, false);
            }
            case 49 -> {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.65f, 1.1f);
            }
            case 53 -> {
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
                String consoleCmd = plugin.getConfig().getString("commands.economia-console", "dm open info_economia %player%");
                if (consoleCmd != null && !consoleCmd.isBlank() && Bukkit.getPluginManager().isPluginEnabled("DeluxeMenus")) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), consoleCmd.replace("%player%", player.getName()));
                } else {
                    runPlayerCommand(player, plugin.getConfig().getString("commands.tienda-objetos", "mercado"),
                            Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.75f, 1.25f);
                }
            }
            default -> {}
        }
    }

    private void runPlayerCommand(Player player, String cmd, Sound sound, float vol, float pitch) {
        if (cmd == null || cmd.isBlank()) return;
        String clean = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        player.playSound(player.getLocation(), sound, vol, pitch);
        player.closeInventory();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.performCommand(clean);
            }
        });
    }

    private void sendOfficialStoreLink(Player player) {
        String url = plugin.getConfig().getString("store.url", "https://tienda.thundermc.net");
        String title = plugin.getConfig().getString("store.title", "&#59E91F&lTIENDA OFICIAL DE THUNDERMC");
        String subtitle = plugin.getConfig().getString("store.subtitle", "&7Apoya al servidor y desbloquea rangos y beneficios.");

        player.closeInventory();
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.45f);
        player.sendMessage(Component.empty());
        player.sendMessage(MenuUiUtil.legacy(" " + title));
        player.sendMessage(MenuUiUtil.legacy(" " + subtitle));
        player.sendMessage(MenuUiUtil.legacy(" &e▶ &n" + url)
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(MenuUiUtil.legacy("&aClick para abrir la Tienda Oficial en tu navegador"))));
        player.sendMessage(Component.empty());
    }

    private boolean contains(int[] arr, int val) {
        for (int x : arr) {
            if (x == val) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        MenuUiUtil.clearBedrockCache(e.getPlayer().getUniqueId());
    }

    private enum ViewType {
        MAIN,
        PROFILE
    }

    private static final class MenuHolder implements InventoryHolder {
        final ViewType type;
        final int page;
        private Inventory inv;

        MenuHolder(ViewType type, int page) {
            this.type = type;
            this.page = page;
        }

        void setInventory(Inventory inv) { this.inv = inv; }

        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }
}
