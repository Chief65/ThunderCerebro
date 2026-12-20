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

    private final ThunderAtlasPlugin plugin;

    public AtlasGuiManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    public void openInteractiveMap(Player player) {
        Component title = TextUtil.centerGuiTitle("\uEF20", "Mapa 2D - ThunderMC");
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
            lore.add("&a▶ Click Izq: &fViaje Rápido");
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

    public void openWarpsMenu(Player player) {
        openWarpsMenu(player, 0);
    }

    public void openWarpsMenu(Player player, int requestedPage) {
        List<AtlasZone> allZones = plugin.getZoneManager().getZoneList();
        int totalZones = allZones.size();
        int totalPages = Math.max(1, (int) Math.ceil(totalZones / 3.0));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        String headerTitle = totalPages > 1
                ? "Warps (" + (page + 1) + "/" + totalPages + ")"
                : "Warps - Zonas del Mapa";
        Component title = TextUtil.centerGuiTitle("\uEF21", headerTitle);
        AtlasHolder holder = new AtlasHolder(ViewType.WARPS_LIST, null, page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        int discovered = plugin.getPlayerDataManager().getDiscoveredCount(player.getUniqueId());
        AtlasZone nearest = plugin.getZoneManager().findNearestZone(player.getLocation());

        // 3 tarjetas grandes pixel art de 3x4 slots por pagina (filas 0..3, cols 0..2, 3..5, 6..8)
        int startIdx = page * 3;
        for (int card = 0; card < 3; card++) {
            int zoneIdx = startIdx + card;
            if (zoneIdx >= totalZones) break;

            AtlasZone z = allZones.get(zoneIdx);
            boolean isHere = nearest != null && nearest.getId().equals(z.getId()) && isInAtlasWorld(player);
            boolean isDiscovered = plugin.getPlayerDataManager().hasDiscovered(player.getUniqueId(), z.getId());
            String distText = formatDistance(player, z);

            String displayTitle = "&" + z.getHexColor() + "&l✦ " + z.getName();
            List<String> lore = new ArrayList<>();
            lore.add("&8" + z.getSubtitle());
            lore.add("");
            lore.addAll(z.getDescription());
            lore.add("");
            lore.add(" &8| &7Estado: " + (isHere ? "&e★ Estás aquí" : (isDiscovered ? "&a✔ Descubierta" : "&7✖ Sin explorar")));
            lore.add(" &8| &7Distancia: &f" + distText);
            lore.add("");
            lore.add("&a▶ Click Izq: &fViaje Rápido");
            lore.add("&b▶ Click Der: &fVer Cinemática");

            int baseCol = card * 3;
            int centerSlot = 9 + (baseCol + 1); // Fila 1, columna central -> slots 10, 13, 16

            // Sprite 3x4 pixel art centrado en la tarjeta (sin glow para mantener nitidez del arte)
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

            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < 3; c++) {
                    int s = r * 9 + (baseCol + c);
                    inv.setItem(s, s == centerSlot ? artCard : hitbox.clone());
                    holder.bindSlotZone(s, z.getId());
                }
            }

            // Fila 4: Botón SPYGLASS centrado debajo de la tarjeta 3x4 (slots 37, 40, 43)
            // Activa/desactiva guía GPS con flechas luminosas hacia esa zona (Click Der = cinemática preview)
            int spyglassSlot = 36 + (baseCol + 1);
            boolean guidingHere = plugin.getNavigationManager().isNavigatingTo(player.getUniqueId(), z.getId());
            List<String> spyLore = new ArrayList<>();
            spyLore.add("&8Guía GPS & Preview de Ruta");
            spyLore.add("");
            spyLore.add("&7Activa flechas luminosas animadas");
            spyLore.add("&7que te indican el camino hasta");
            spyLore.add("&" + z.getHexColor() + z.getName() + " &7paso a paso.");
            spyLore.add("");
            spyLore.add(" &8| &7Distancia: &f" + distText);
            spyLore.add(" &8| &7Estado GPS: " + (guidingHere ? "&a✔ Activo" : "&7Inactivo"));
            spyLore.add("");
            spyLore.add(guidingHere ? "&c▶ Click Izq: &fDetener flechas guía" : "&e▶ Click Izq: &fActivar flechas hacia aquí");
            spyLore.add("&b▶ Click Der: &fPreview cinemática aérea");

            ItemStack spyglass = new ItemStack(Material.SPYGLASS);
            applyMeta(
                    spyglass,
                    guidingHere
                            ? "&a&l✔ Guía Activa &8| &" + z.getHexColor() + "&l" + z.getName()
                            : "&#FEEB00&lCómo Llegar &8| &" + z.getHexColor() + "&l" + z.getName(),
                    spyLore,
                    guidingHere
            );
            inv.setItem(spyglassSlot, spyglass);
            holder.bindSpyglassZone(spyglassSlot, z.getId());
        }

        // Navbar inferior (Fila 5: slots 45, 47, 49, 51, 53)
        inv.setItem(45, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_scroll_open",
                Material.MAP,
                "&#4DB2FF&l← Ver Mapa 2D",
                List.of("&7Volver a la vista aérea 2D", "&7de SpawnBrutal."),
                false
        ));

        if (page > 0) {
            inv.setItem(47, createModelItem(
                    "ommited_diseno_20261205:hmccosmetics/item/ia_auto/arrow_back",
                    Material.ARROW,
                    "&#FEEB00&l◀ Página Anterior",
                    List.of("&7Ir a la página &f" + page + "&7/&f" + totalPages),
                    false
            ));
        }

        inv.setItem(49, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_compass",
                Material.COMPASS,
                "&#FEEB00&lTour Introductorio",
                List.of(
                        "&7Cinemática completa recorriendo",
                        "&7las " + totalZones + " zonas con narración.",
                        "",
                        " &8| &7Descubiertas: &#FEEB00" + discovered + "&8/&f" + totalZones,
                        " &8| &7Página: &f" + (page + 1) + "&8/&f" + totalPages,
                        "",
                        "&e▶ Click para iniciar"
                ),
                true
        ));

        if (page + 1 < totalPages) {
            inv.setItem(51, createModelItem(
                    "ommited_diseno_20261205:hmccosmetics/item/ia_auto/arrow_next",
                    Material.ARROW,
                    "&#FEEB00&lPágina Siguiente ▶",
                    List.of("&7Ir a la página &f" + (page + 2) + "&7/&f" + totalPages),
                    false
            ));
        }

        inv.setItem(53, createModelItem(
                "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_cross",
                Material.BARRIER,
                "&c&lCerrar",
                List.of("&7Salir del menú de warps"),
                false
        ));

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
        player.openInventory(inv);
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
        MAP_2D,
        WARPS_LIST,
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
