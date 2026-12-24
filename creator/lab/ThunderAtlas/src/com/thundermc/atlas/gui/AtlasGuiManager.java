package com.thundermc.atlas.gui;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AtlasGuiManager {

    private static final String GLYPH_MAP_2D = "\uEF20";
    private static final String GLYPH_WARPS_MID = "\uEF21";
    private static final String GLYPH_WARPS_FIRST = "\uEF22";
    private static final String GLYPH_WARPS_LAST = "\uEF23";
    private static final String GLYPH_WARP_OPTIONS = "\uEF24";
    private static final String GLYPH_WARPS_HUB = "\uEF25";

    private static final int[] WARP_TITLE_CENTERS = {33, 87, 141};
    private static final int[] HUB_TITLE_CENTERS = {52, 124};

    private final ThunderAtlasPlugin plugin;

    public AtlasGuiManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    public void openInteractiveMap(Player player) {
        Component title = TextUtil.centerGuiTitle(GLYPH_MAP_2D, "MAPA 2D");
        AtlasHolder holder = new AtlasHolder(ViewType.MAP_2D);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        int totalZones = plugin.getZoneManager().getZones().size();
        int discovered = plugin.getPlayerDataManager().getDiscoveredCount(player.getUniqueId());
        AtlasZone nearest = plugin.getZoneManager().findNearestZone(player.getLocation());

        // Pines custom de cada zona en su posición real sobre el mapa 2D
        for (AtlasZone z : plugin.getZoneManager().getZones()) {
            int slot = z.getMapSlot();
            if (slot < 0 || slot >= 45) continue;

            boolean isHere = nearest != null && nearest.getId().equals(z.getId()) && isInAtlasWorld(player);
            boolean isDiscovered = plugin.getPlayerDataManager().hasDiscovered(player.getUniqueId(), z.getId());
            String distText = formatDistance(player, z);

            List<String> lore = new ArrayList<>();
            lore.add("&8" + z.getSubtitle());
            lore.add("");
            lore.addAll(z.getDescription());
            lore.add("");
            lore.add(" &8| &7Estado: " + (isHere ? "&e★ Estás aquí" : (isDiscovered ? "&a✔ Descubierta" : "&7✖ Sin explorar")));
            lore.add(" &8| &7Distancia: &f" + distText);
            lore.add(" &8| &7Coords: &8" + (int) z.getWarpX() + ", " + (int) z.getWarpY() + ", " + (int) z.getWarpZ());
            lore.add("");
            lore.add("&e▶ Click Izq: &fOpciones de Viaje");
            lore.add("&b▶ Click Der: &fCinemática de Zona");

            ItemStack pin = createIaItem(
                    z.getPinIaId(),
                    z.getFallbackMaterial(),
                    "&" + z.getHexColor() + "&l✦ " + z.getName(),
                    lore,
                    isHere
            );
            inv.setItem(slot, pin);
        }

        // Navbar inferior (Fila 5: slots 45, 47, 49, 51, 53)
        inv.setItem(45, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_compass",
                Material.COMPASS,
                "&#FEEB00&lTour Cinemático",
                List.of(
                        "&8Presentación Completa",
                        "",
                        "&7Sobrevuela todas las zonas del",
                        "&7mapa con cámara fluida, narración",
                        "&7en vivo y sonidos temáticos.",
                        "",
                        "&e▶ Click para iniciar el Tour"
                ),
                true
        ));

        inv.setItem(47, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_scroll_open",
                Material.FILLED_MAP,
                "&#4DB2FF&lMapa 2D en Mano",
                List.of(
                        "&8Cartografía en Vivo",
                        "",
                        "&7Recibe el mapa físico 2D de la",
                        "&7ciudad con tu flecha en tiempo",
                        "&7real y pines de cada zona.",
                        "",
                        "&e▶ Click para obtener el Mapa"
                ),
                false
        ));

        inv.setItem(49, createPlayerLocationHead(player, nearest, discovered, totalZones));

        inv.setItem(51, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book_open",
                Material.ENDER_PEARL,
                "&#59E94F&lMenú de Warps",
                List.of(
                        "&8Vista de Lista",
                        "",
                        "&7Ver todas las zonas organizadas",
                        "&7en tarjetas con iconos grandes.",
                        "",
                        "&e▶ Click para abrir Warps"
                ),
                false
        ));

        inv.setItem(53, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_cross",
                Material.BARRIER,
                "&c&lCerrar Mapa",
                List.of("&7Salir del Atlas 2D"),
                false
        ));

        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.15f);
        player.openInventory(inv);
    }

    public void openMapEditor(Player player, String selectedZoneId) {
        Component title = TextUtil.centerGuiTitle("\uEF20", "Editor de Mapa 2D");
        AtlasHolder holder = new AtlasHolder(ViewType.MAP_EDITOR, selectedZoneId);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Indicador de la casilla actual del admin si esa casilla está vacía
        if (isInAtlasWorld(player)) {
            int mySlot = plugin.getZoneManager().projectWorldToRawMapSlot(
                    player.getLocation().getX(), player.getLocation().getZ()
            );
            if (mySlot >= 0 && mySlot < 45 && plugin.getZoneManager().getZoneByMapSlot(mySlot) == null) {
                inv.setItem(mySlot, createModelItem(
                        "",
                        Material.LIME_STAINED_GLASS_PANE,
                        "&a&l◎ Tu posición actual &8(Slot " + mySlot + ")",
                        List.of(
                                "&7Coords: &f" + player.getLocation().getBlockX() + ", "
                                        + player.getLocation().getBlockY() + ", " + player.getLocation().getBlockZ(),
                                "",
                                selectedZoneId != null
                                        ? "&e▶ Click para mover el pin seleccionado aquí"
                                        : "&7Usa &e/mapa marcar <nombre> &7para crear punto aquí"
                        ),
                        true
                ));
            }
        }

        // Pines editables
        for (AtlasZone z : plugin.getZoneManager().getZones()) {
            int slot = z.getMapSlot();
            if (slot < 0 || slot >= 45) continue;

            boolean selected = selectedZoneId != null && selectedZoneId.equalsIgnoreCase(z.getId());
            List<String> lore = new ArrayList<>();
            lore.add("&8ID: &f" + z.getId() + " &8| Slot 2D: &e" + z.getMapSlot() + " &8| WarpSlot: &f" + z.getWarpSlot());
            lore.add("&8Coords: &f" + (int) z.getWarpX() + ", " + (int) z.getWarpY() + ", " + (int) z.getWarpZ());
            lore.add("");
            if (selected) {
                lore.add("&#FEEB00★ SELECCIONADO: haz Click en cualquier");
                lore.add("&#FEEB00casilla del mapa para recolocar este pin.");
                lore.add("");
            } else {
                lore.add("&e▶ Click Izq: &fSeleccionar / Mover pin en el mapa");
            }
            lore.add("&a▶ Shift + Click Izq: &fTraer warp a TU posición");
            lore.add("&b▶ Click Der: &fIr ahí al instante (inspeccionar)");
            lore.add("&c▶ Shift + Click Der: &fBorrar este punto");

            ItemStack pin = createIaItem(
                    z.getPinIaId(),
                    z.getFallbackMaterial(),
                    (selected ? "&e&l[SEL] " : "") + "&" + z.getHexColor() + "&l✦ " + z.getName(),
                    lore,
                    selected
            );
            inv.setItem(slot, pin);
        }

        // Navbar del editor (Fila 5)
        inv.setItem(45, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_scroll_open",
                Material.MAP,
                "&#4DB2FF&l← Volver al Mapa",
                List.of("&7Salir del modo edición y volver", "&7a la vista normal del mapa."),
                false
        ));

        AtlasZone sel = selectedZoneId != null ? plugin.getZoneManager().getZone(selectedZoneId) : null;
        inv.setItem(47, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_compass",
                sel != null ? Material.GOLD_BLOCK : Material.GRAY_DYE,
                sel != null ? "&#FEEB00&lMoviendo: " + sel.getName() : "&7Sin pin seleccionado",
                sel != null
                        ? List.of(
                                "&7Haz click en cualquier casilla del",
                                "&7mapa (filas 1-5) para recolocarlo.",
                                "",
                                "&e▶ Click aquí para cancelar selección"
                        )
                        : List.of(
                                "&7Haz Click Izq en un pin del mapa",
                                "&7para recolocarlo visualmente."
                        ),
                sel != null
        ));

        inv.setItem(49, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book_open",
                Material.WRITABLE_BOOK,
                "&#FEEB00&lComandos de Edición",
                List.of(
                        "&e/mapa marcar <nombre>",
                        " &7Crea un punto nuevo donde estás parado",
                        "&e/mapa mover <id>",
                        " &7Actualiza el punto a tu posición exacta",
                        "&e/mapa renombrar <id> <nombre>",
                        " &7Cambia el nombre visible del punto",
                        "&e/mapa color <id> <color>",
                        " &7gold, red, cyan, blue, green, purple, ice, gray",
                        "&e/mapa borrar <id>",
                        " &7Elimina un punto mal puesto"
                ),
                false
        ));

        inv.setItem(51, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_star",
                Material.ENDER_PEARL,
                "&#59E94F&lVer Menú de Warps",
                List.of("&7Comprueba cómo quedan tus puntos", "&7en la lista de warps."),
                false
        ));

        inv.setItem(53, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_cross",
                Material.BARRIER,
                "&c&lCerrar Editor",
                List.of("&7Los cambios ya se guardan solos."),
                false
        ));

        player.openInventory(inv);
    }

    public void openWarpsHubMenu(Player player) {
        Component title = TextUtil.buildRow0PillTitle(
                GLYPH_WARPS_HUB,
                "WARPS",
                HUB_TITLE_CENTERS,
                new String[]{"Servidor", "Jugadores"},
                new String[]{"#18A6F0", "#59E94F"}
        );
        AtlasHolder holder = new AtlasHolder(ViewType.WARPS_HUB);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Tarjeta Izquierda (Cols 1..3, Filas 1..4, ancla slot 20): Warps del Servidor
        List<String> serverLore = List.of(
                "&8ᴢᴏɴᴀꜱ ᴏꜰɪᴄɪᴀʟᴇꜱ · ꜱᴘᴀᴡɴʙʀᴜᴛᴀʟ",
                "",
                " &fExplora todas las ubicaciones",
                " &foficiales del servidor con viaje",
                " &frápido y guía GPS en el suelo.",
                "",
                " &8| &fZonas disponibles: &#FEEB00" + plugin.getZoneManager().getZones().size(),
                "",
                "&#18A6F0▶ Click para abrir Warps del Servidor"
        );
        ItemStack serverArt = createIaItemWithFallback(
                "thunder_atlas:warp_spawn",
                "thunder_atlas:warp_default",
                Material.NETHER_STAR,
                "&#18A6F0&lWarps del Servidor",
                serverLore,
                false
        );
        ItemStack serverHitbox = createIaItem(
                "thunder_atlas:invisible_hitbox",
                Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                "&#18A6F0&lWarps del Servidor",
                serverLore,
                false
        );
        for (int r = 1; r <= 4; r++) {
            for (int c = 1; c <= 3; c++) {
                int s = r * 9 + c;
                inv.setItem(s, s == 20 ? serverArt : serverHitbox.clone());
            }
        }

        // Tarjeta Derecha (Cols 5..7, Filas 1..4, ancla slot 24): Warps de Jugadores
        List<String> playerLore = List.of(
                "&8ᴘᴡᴀʀᴘꜱ · ᴄᴏᴍᴜɴɪᴅᴀᴅ",
                "",
                " &fVisita tiendas, granjas,",
                " &farenas y bases creadas por",
                " &fotros jugadores de ThunderMC.",
                "",
                " &8| &fComando directo: &e/pwarp",
                "",
                "&#59E94F▶ Click para abrir Warps de Jugadores"
        );
        ItemStack playerArt = createIaItemWithFallback(
                "thunder_atlas:warp_granja",
                "thunder_atlas:warp_default",
                Material.CAMPFIRE,
                "&#59E94F&lWarps de Jugadores",
                playerLore,
                false
        );
        ItemStack playerHitbox = createIaItem(
                "thunder_atlas:invisible_hitbox",
                Material.LIME_STAINED_GLASS_PANE,
                "&#59E94F&lWarps de Jugadores",
                playerLore,
                false
        );
        for (int r = 1; r <= 4; r++) {
            for (int c = 5; c <= 7; c++) {
                int s = r * 9 + c;
                inv.setItem(s, s == 24 ? playerArt : playerHitbox.clone());
            }
        }

        // Navbar inferior (49 Cerrar, 53 Dashboard)
        ItemStack closeBtn = new ItemStack(Material.DARK_OAK_DOOR);
        applyMeta(closeBtn, "&cCerrar Menú", List.of("&7Salir del menú de warps"), false);
        inv.setItem(49, closeBtn);

        inv.setItem(53, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book",
                Material.BOOK,
                "&#FEEB00&l← Dashboard",
                List.of("&7Volver al Menú General (/menu)"),
                false
        ));

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
        player.openInventory(inv);
    }

    public void openWarpsMenu(Player player) {
        openWarpsMenu(player, 0);
    }

    public void openWarpsMenu(Player player, int requestedPage) {
        List<AtlasZone> allZones = plugin.getZoneManager().getZoneList();
        int totalZones = allZones.size();
        int totalPages = Math.max(1, (int) Math.ceil(totalZones / 3.0));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        // Títulos en Fila 0 (arriba de cada tarjeta pixelart, mismo estilo limpio que el Dashboard)
        String[] cardLabels = new String[3];
        String[] cardColors = new String[3];
        int startIdx = page * 3;
        for (int card = 0; card < 3; card++) {
            int zoneIdx = startIdx + card;
            cardLabels[card] = (zoneIdx < totalZones) ? allZones.get(zoneIdx).getName() : "";
            cardColors[card] = (zoneIdx < totalZones) ? allZones.get(zoneIdx).getHexColor() : null;
        }

        String bgGlyph;
        if (totalPages <= 1 || page == 0) {
            bgGlyph = GLYPH_WARPS_FIRST;
        } else if (page + 1 >= totalPages) {
            bgGlyph = GLYPH_WARPS_LAST;
        } else {
            bgGlyph = GLYPH_WARPS_MID;
        }

        Component title = TextUtil.buildRow0PillTitle(bgGlyph, "WARPS", WARP_TITLE_CENTERS, cardLabels, cardColors);
        AtlasHolder holder = new AtlasHolder(ViewType.WARPS_LIST, null, page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        AtlasZone nearest = plugin.getZoneManager().findNearestZone(player.getLocation());

        // 3 tarjetas grandes pixel art de 3x4 slots por pagina en Filas 1..4 (Fila 0 limpia para los títulos arriba)
        for (int card = 0; card < 3; card++) {
            int zoneIdx = startIdx + card;
            if (zoneIdx >= totalZones) break;

            AtlasZone z = allZones.get(zoneIdx);
            boolean isHere = nearest != null && nearest.getId().equals(z.getId()) && isInAtlasWorld(player);
            boolean isDiscovered = plugin.getPlayerDataManager().hasDiscovered(player.getUniqueId(), z.getId());
            String distText = formatDistance(player, z);

            String displayTitle = "&" + z.getHexColor() + "&l" + z.getName();
            List<String> lore = new ArrayList<>();
            lore.add("&8" + z.getSubtitle());
            lore.add("");
            lore.addAll(z.getDescription());
            lore.add("");
            lore.add(" &8| &7Estado: " + (isHere ? "&e★ Estás aquí" : (isDiscovered ? "&a✔ Descubierta" : "&7✖ Sin explorar")));
            lore.add(" &8| &7Distancia: &f" + distText);
            lore.add("");
            lore.add("&7▶ Click para abrir opciones");

            int baseCol = card * 3;
            int centerSlot = 18 + (baseCol + 1); // Fila 2, columna central -> slots 19, 22, 25

            ItemStack artCard = createIaItemWithFallback(
                    z.getWarpCardIaId(),
                    "thunder_atlas:warp_default",
                    z.getFallbackMaterial(),
                    displayTitle,
                    lore,
                    false
            );
            ItemStack hitbox = createIaItem(
                    "thunder_atlas:invisible_hitbox",
                    Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    displayTitle,
                    lore,
                    false
            );

            for (int r = 1; r <= 4; r++) {
                for (int c = 0; c < 3; c++) {
                    int s = r * 9 + (baseCol + c);
                    inv.setItem(s, s == centerSlot ? artCard : hitbox.clone());
                    holder.bindSlotZone(s, z.getId());
                }
            }
        }

        // Navbar inferior limpia (Fila 5: 45 Volver al Hub, 48 Pág. Anterior, 49 Cerrar, 50 Pág. Siguiente, 53 Dashboard)
        inv.setItem(45, createIaItem(
                "thunder_levels:arrow_back",
                Material.ARROW,
                "&e← Volver",
                List.of("&7Regresar a Servidor / Jugadores"),
                false
        ));

        int displayPageNum = page + 1;
        if (page > 0) {
            ItemStack prev = createIaItem(
                    "thunder_levels:arrow_back",
                    Material.ARROW,
                    "&e← Página Anterior &8(" + displayPageNum + "/" + totalPages + ")",
                    List.of("&7Ir a la página &f" + page + "&7/&f" + totalPages),
                    false
            );
            setStackAmount(prev, displayPageNum);
            inv.setItem(48, prev);
        }

        ItemStack closeBtn = new ItemStack(Material.DARK_OAK_DOOR);
        applyMeta(closeBtn, "&cCerrar Menú", List.of("&7Salir del menú de warps"), false);
        inv.setItem(49, closeBtn);

        if (page + 1 < totalPages) {
            ItemStack next = createIaItem(
                    "thunder_levels:arrow_next",
                    Material.ARROW,
                    "&ePágina Siguiente → &8(" + displayPageNum + "/" + totalPages + ")",
                    List.of("&7Ir a la página &f" + (page + 2) + "&7/&f" + totalPages),
                    false
            );
            setStackAmount(next, displayPageNum);
            inv.setItem(50, next);
        }

        inv.setItem(53, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book",
                Material.BOOK,
                "&#FEEB00&l← Dashboard",
                List.of("&7Volver al Menú General (/menu)"),
                false
        ));

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
        player.openInventory(inv);
    }

    /**
     * Submenú de opciones del Warp (54 slots) manteniendo el pixelart 3x4 en el centro:
     * - Fila 0: Títulos arriba (TP Directo | <Zona> | Como llegar)
     * - Centro (Filas 1..4, cols 3..5, ancla slot 22): Pixelart 3x4 del destino
     * - Izquierda (slot 19): Teletransporte Directo (nivel + compra de permiso + cooldown + prioridad de rangos)
     * - Derecha (slot 25): Cómo Llegar (flechas GPS luminosas en el suelo, gratis y sin cooldown)
     * - Fila 5 (Navbar): 45 Volver a Warps | 49 Cerrar | 53 Mapa 2D
     */
    public void openWarpOptionsMenu(Player player, AtlasZone zone, int returnPage) {
        if (zone == null) return;

        Component title = TextUtil.buildRow0PillTitle(
                GLYPH_WARP_OPTIONS,
                "WARPS",
                WARP_TITLE_CENTERS,
                new String[]{"Teleport", zone.getName(), "Ruta GPS"},
                new String[]{"#FEC800", zone.getHexColor(), "#18A6F0"}
        );
        AtlasHolder holder = new AtlasHolder(ViewType.WARP_OPTIONS, zone.getId(), Math.max(0, returnPage));
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        String distText = formatDistance(player, zone);
        AtlasZone nearest = plugin.getZoneManager().findNearestZone(player.getLocation());
        boolean isHere = nearest != null && nearest.getId().equals(zone.getId()) && isInAtlasWorld(player);
        boolean isDiscovered = plugin.getPlayerDataManager().hasDiscovered(player.getUniqueId(), zone.getId());
        var tp = plugin.getTeleportEffectManager().evaluateDirectTp(player);

        // Centro (Filas 1..4, cols 3..5, ancla slot 22): Pixelart 3x4 de la zona
        String zoneTitle = "&" + zone.getHexColor() + "&l" + zone.getName();
        List<String> zoneLore = new ArrayList<>();
        zoneLore.add("&8" + zone.getSubtitle());
        zoneLore.add("");
        zoneLore.addAll(zone.getDescription());
        zoneLore.add("");
        zoneLore.add(" &8| &7Estado: " + (isHere ? "&e★ Estás aquí" : (isDiscovered ? "&a✔ Descubierta" : "&7✖ Sin explorar")));
        zoneLore.add(" &8| &7Distancia: &f" + distText);

        ItemStack artCard = createIaItemWithFallback(
                zone.getWarpCardIaId(),
                "thunder_atlas:warp_default",
                zone.getFallbackMaterial(),
                zoneTitle,
                zoneLore,
                false
        );
        ItemStack hitbox = createIaItem(
                "thunder_atlas:invisible_hitbox",
                Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                zoneTitle,
                zoneLore,
                false
        );
        for (int r = 1; r <= 4; r++) {
            for (int c = 3; c <= 5; c++) {
                int s = r * 9 + c;
                inv.setItem(s, s == 22 ? artCard : hitbox.clone());
            }
        }

        // Izquierda (Slot 19): Teletransporte Directo
        ItemStack tpItem;
        List<String> tpLore = new ArrayList<>();
        tpLore.add("&8ᴠɪᴀᴊᴇ ɪɴꜱᴛᴀɴᴛᴀɴᴇᴏ · &" + zone.getHexColor() + zone.getName());
        tpLore.add("");

        if (tp.hasAccess()) {
            if (tp.cooldownRemainingSec() > 0L) {
                tpLore.add(" &7Tu viaje rápido está recargando.");
                tpLore.add("");
                tpLore.add(" &8| &fCooldown restante: &c" + com.thundermc.atlas.manager.TeleportEffectManager.formatDuration(tp.cooldownRemainingSec()));
                if (tp.rankDisplay() != null) {
                    tpLore.add(" &8| &fPrioridad activa: " + tp.rankDisplay());
                } else {
                    tpLore.add(" &8| &7Los &eRangos &7tienen cooldown reducido");
                    tpLore.add(" &8| &7y canalización prioritaria.");
                }
                tpLore.add("");
                tpLore.add("&c✖ Espera antes de teletransportarte");

                tpItem = new ItemStack(Material.CLOCK);
                applyMeta(tpItem, "&c&l⏳ En Cooldown", tpLore, false);
            } else {
                tpLore.add(" &fViaja al instante hacia &" + zone.getHexColor() + zone.getName() + "&f.");
                tpLore.add("");
                tpLore.add(" &8| &fDistancia: &e" + distText);
                tpLore.add(" &8| &fCooldown: &e" + com.thundermc.atlas.manager.TeleportEffectManager.formatDuration(tp.effectiveCooldownSec()));
                if (tp.rankDisplay() != null) {
                    tpLore.add(" &8| &fPrioridad: " + tp.rankDisplay() + " &a✔");
                } else {
                    tpLore.add(" &8| &fEstado: &a✔ Permiso desbloqueado");
                }
                tpLore.add("");
                tpLore.add("&a▶ Click para teletransportarte");

                tpItem = new ItemStack(Material.ENDER_PEARL);
                applyMeta(tpItem, "&a&l⚡ Teletransporte Directo", tpLore, true);
            }
        } else if (tp.meetsLevel()) {
            tpLore.add(" &fHas alcanzado el nivel requerido.");
            tpLore.add(" &fDesbloquea el permiso permanente");
            tpLore.add(" &fde Teletransporte Directo.");
            tpLore.add("");
            tpLore.add(" &8| &fNivel: &a✔ " + tp.currentLevel() + "&8/&7" + tp.requiredLevel());
            if (tp.discountPercent() > 0) {
                tpLore.add(" &8| &fPrecio: &#59E91F$" + com.thundermc.atlas.manager.TeleportEffectManager.formatMoney(tp.finalPrice())
                        + " &8(&e-" + tp.discountPercent() + "% " + tp.rankDisplay() + "&8)");
            } else {
                tpLore.add(" &8| &fPrecio: &#59E91F$" + com.thundermc.atlas.manager.TeleportEffectManager.formatMoney(tp.finalPrice()));
            }
            tpLore.add(" &8| &fCooldown al desbloquear: &e" + com.thundermc.atlas.manager.TeleportEffectManager.formatDuration(tp.effectiveCooldownSec()));
            tpLore.add("");
            tpLore.add("&e▶ Click para comprar permiso");

            tpItem = new ItemStack(Material.GOLD_INGOT);
            applyMeta(tpItem, "&#FEEB00&lDesbloquear Teletransporte", tpLore, true);
        } else {
            tpLore.add(" &7Necesitas subir de nivel y comprar");
            tpLore.add(" &7el permiso para viajar al instante.");
            tpLore.add("");
            tpLore.add(" &8| &fNivel requerido: &c" + tp.currentLevel() + "&8/&e" + tp.requiredLevel());
            tpLore.add(" &8| &fPrecio del permiso: &#59E91F$" + com.thundermc.atlas.manager.TeleportEffectManager.formatMoney(tp.finalPrice()));
            tpLore.add(" &8| &fCooldown base: &e" + com.thundermc.atlas.manager.TeleportEffectManager.formatDuration(tp.effectiveCooldownSec()));
            tpLore.add("");
            tpLore.add(" &e★ &7Los jugadores con &eRango &7tienen");
            tpLore.add("   &7prioridad y menos espera.");
            tpLore.add("");
            tpLore.add("&c✖ Bloqueado hasta Nivel " + tp.requiredLevel());

            tpItem = new ItemStack(Material.BARRIER);
            applyMeta(tpItem, "&c&lTeletransporte Bloqueado", tpLore, false);
        }
        inv.setItem(19, tpItem);

        // Derecha (Slot 25): Cómo Llegar (Flechas GPS luminosas en el suelo)
        boolean guidingHere = plugin.getNavigationManager().isNavigatingTo(player.getUniqueId(), zone.getId());
        List<String> gpsLore = new ArrayList<>();
        gpsLore.add("&8ɢᴜɪᴀ ɢᴘꜱ · ꜰʟᴇᴄʜᴀꜱ ᴇɴ ᴇʟ ꜱᴜᴇʟᴏ");
        gpsLore.add("");
        gpsLore.add(" &fActiva flechas verdes luminosas");
        gpsLore.add(" &fque te guiarán paso a paso hasta");
        gpsLore.add(" &" + zone.getHexColor() + zone.getName() + "&f.");
        gpsLore.add("");
        gpsLore.add(" &8| &fDistancia: &e" + distText);
        gpsLore.add(" &8| &fCosto: &aGratis &8· &fSin cooldown");
        gpsLore.add(" &8| &fEstado: " + (guidingHere ? "&a✔ Guía Activa" : "&7Inactivo"));
        gpsLore.add("");
        gpsLore.add(guidingHere ? "&c▶ Click para detener las flechas" : "&e▶ Click para activar flechas guía");

        ItemStack gpsItem = new ItemStack(Material.SPYGLASS);
        applyMeta(
                gpsItem,
                guidingHere ? "&a&l✔ Guía Activa" : "&#FEEB00&lCómo Llegar",
                gpsLore,
                guidingHere
        );
        inv.setItem(25, gpsItem);

        // Navbar inferior (Fila 5: 45 Volver a Warps, 49 Cerrar, 53 Dashboard)
        inv.setItem(45, createIaItem(
                "thunder_levels:arrow_back",
                Material.ARROW,
                "&e← Volver a Warps",
                List.of("&7Regresar a la lista de destinos"),
                false
        ));

        ItemStack closeBtn = new ItemStack(Material.DARK_OAK_DOOR);
        applyMeta(closeBtn, "&cCerrar Menú", List.of("&7Salir del menú"), false);
        inv.setItem(49, closeBtn);

        inv.setItem(53, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_book",
                Material.BOOK,
                "&#FEEB00&l← Dashboard",
                List.of("&7Volver al Menú General (/menu)"),
                false
        ));

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
        player.openInventory(inv);
    }

    private void setStackAmount(ItemStack item, int amount) {
        if (item == null) return;
        int clamped = Math.max(1, Math.min(64, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null && clamped > 1) {
            meta.setMaxStackSize(64);
            item.setItemMeta(meta);
        }
        item.setAmount(clamped);
    }

    private ItemStack createPlayerLocationHead(Player player, AtlasZone nearest, int discovered, int totalZones) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(player);
            meta.displayName(TextUtil.component("&#FEEB00&lTu Exploración"));
            String locZone = (nearest != null && isInAtlasWorld(player))
                    ? "&" + nearest.getHexColor() + nearest.getName()
                    : "&7Fuera del mapa principal";
            int pct = totalZones == 0 ? 100 : (int) Math.round((discovered * 100.0) / totalZones);
            List<Component> lore = new ArrayList<>();
            lore.add(TextUtil.component("&8Registro de Cartografía"));
            lore.add(TextUtil.component(""));
            lore.add(TextUtil.component(" &8| &7Zona cercana: " + locZone));
            lore.add(TextUtil.component(" &8| &7Descubiertas: &#FEEB00" + discovered + "&8/&f" + totalZones + " &8(" + pct + "%)"));
            lore.add(TextUtil.component(" &8| &7Posición: &f" + player.getLocation().getBlockX() + ", " + player.getLocation().getBlockZ()));
            if (player.hasPermission("thunderatlas.admin")) {
                lore.add(TextUtil.component(""));
                lore.add(TextUtil.component("&#FEEB00▶ Click: &fAbrir Editor de Puntos (Admin)"));
            }
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            head.setItemMeta(meta);
        }
        return head;
    }

    private boolean isInAtlasWorld(Player p) {
        return p.getWorld().getName().equalsIgnoreCase(plugin.getZoneManager().getDefaultWorldName());
    }

    private String formatDistance(Player p, AtlasZone z) {
        Location loc = p.getLocation();
        if (loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(z.getWorldName())) {
            return "Otro mundo";
        }
        double dx = loc.getX() - z.getWarpX();
        double dz = loc.getZ() - z.getWarpZ();
        return Math.round(Math.sqrt(dx * dx + dz * dz)) + " bloques";
    }

    private ItemStack createIaItemWithFallback(String primaryIaId, String fallbackIaId, Material fallback, String name, List<String> loreLines, boolean glow) {
        ItemStack item = tryResolveIaItem(primaryIaId);
        if (item == null && fallbackIaId != null && !fallbackIaId.isEmpty()) {
            item = tryResolveIaItem(fallbackIaId);
        }
        if (item == null) {
            item = new ItemStack(fallback);
        }
        applyMeta(item, name, loreLines, glow);
        return item;
    }

    private ItemStack tryResolveIaItem(String iaId) {
        if (iaId == null || iaId.isEmpty()) return null;
        try {
            Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Object custom = cs.getMethod("getInstance", String.class).invoke(null, iaId);
            if (custom != null) {
                Object raw = cs.getMethod("getItemStack").invoke(custom);
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    return stack.clone();
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private ItemStack createIaItem(String iaId, Material fallback, String name, List<String> loreLines, boolean glow) {
        ItemStack item = tryResolveIaItem(iaId);
        if (item == null) {
            item = new ItemStack(fallback);
        }
        applyMeta(item, name, loreLines, glow);
        return item;
    }

    private ItemStack createModelItem(String modelId, Material fallback, String name, List<String> loreLines, boolean glow) {
        ItemStack item = new ItemStack(Material.PAPER);
        boolean applied = false;
        if (modelId != null && !modelId.isEmpty()) {
            ItemMeta meta = item.getItemMeta();
            NamespacedKey key = NamespacedKey.fromString(modelId);
            if (meta != null && key != null) {
                try {
                    ItemMeta.class.getMethod("setItemModel", NamespacedKey.class).invoke(meta, key);
                    item.setItemMeta(meta);
                    applied = true;
                } catch (Exception ignored) {}
            }
        }
        if (!applied) {
            item = new ItemStack(fallback);
        }
        applyMeta(item, name, loreLines, glow);
        return item;
    }

    private void applyMeta(ItemStack item, String name, List<String> loreLines, boolean glow) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.displayName(TextUtil.component(name));
        List<Component> lore = new ArrayList<>(loreLines.size());
        for (String line : loreLines) {
            lore.add(TextUtil.component(line));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (glow) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
    }

    public enum ViewType {
        WARPS_HUB,
        MAP_2D,
        WARPS_LIST,
        WARP_OPTIONS,
        MAP_EDITOR
    }

    public static class AtlasHolder implements InventoryHolder {
        private final ViewType viewType;
        private final String selectedZoneId;
        private final int page;
        private final Map<Integer, String> slotToZone = new HashMap<>();
        private final Map<Integer, String> spyglassToZone = new HashMap<>();
        private Inventory inventory;

        public AtlasHolder(ViewType viewType) {
            this(viewType, null, 0);
        }

        public AtlasHolder(ViewType viewType, String selectedZoneId) {
            this(viewType, selectedZoneId, 0);
        }

        public AtlasHolder(ViewType viewType, String selectedZoneId, int page) {
            this.viewType = viewType;
            this.selectedZoneId = selectedZoneId;
            this.page = page;
        }

        public ViewType getViewType() {
            return viewType;
        }

        public String getSelectedZoneId() {
            return selectedZoneId;
        }

        public int getPage() {
            return page;
        }

        public void bindSlotZone(int slot, String zoneId) {
            slotToZone.put(slot, zoneId);
        }

        public String getZoneIdAtSlot(int slot) {
            return slotToZone.get(slot);
        }

        public void bindSpyglassZone(int slot, String zoneId) {
            spyglassToZone.put(slot, zoneId);
        }

        public String getSpyglassZoneIdAtSlot(int slot) {
            return spyglassToZone.get(slot);
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
}
