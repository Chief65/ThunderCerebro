package com.thundermc.homes.gui;

import com.thundermc.homes.ThunderHomes;
import com.thundermc.homes.model.HomeSlotConfig;
import com.thundermc.homes.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.*;

public class HomesGui implements InventoryHolder {

    private final ThunderHomes plugin;
    private final Player player;
    private final Inventory inventory;
    private final Map<Integer, String> slotHomeNames = new HashMap<>();
    private final Map<Integer, HomeSlotConfig> slotConfigurations = new HashMap<>();
    private final Set<Integer> availableSlots = new HashSet<>();
    private final Set<Integer> lockedSlots = new HashSet<>();
    private final Map<Integer, ItemStack> computedHomeItems = new HashMap<>();

    public HomesGui(ThunderHomes plugin, Player player) {
        this.plugin = plugin;
        this.player = player;

        int used = plugin.getHomeManager().getPlayerHomes(player).size();
        int unlocked = plugin.getHomeManager().getUnlockedHomesCount(player);

        String titleTemplate = plugin.getConfig().getString("menu.title", "&0&l|&r &0Casas &8[&#00FFAA{used}&8/&#FFAA00{unlocked}&8] ▶ &8Menu");
        String title = ColorUtil.color(titleTemplate
                .replace("{used}", String.valueOf(used))
                .replace("{unlocked}", String.valueOf(unlocked)));

        int size = plugin.getConfig().getInt("menu.size", 54);
        if (size < 54 || size % 9 != 0) {
            size = 54;
        }
        this.inventory = Bukkit.createInventory(this, size, title);

        buildBaseItems();
        computeHomes();
    }

    public void setItemSafe(int slot, ItemStack item) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, item);
        }
    }

    public void buildBaseItems() {
        String borderMatName = plugin.getConfig().getString("materials.border", "GRAY_STAINED_GLASS_PANE");
        Material borderMat = Material.matchMaterial(borderMatName);
        if (borderMat == null) borderMat = Material.GRAY_STAINED_GLASS_PANE;

        ItemStack border = createItem(borderMat, " ", null);

        // Fila 0: Margen superior (Slots 0 al 8)
        for (int s = 0; s <= 8; s++) {
            setItemSafe(s, border);
        }

        // Bordes laterales derechos de las filas de homes
        setItemSafe(17, border);
        setItemSafe(26, border);
        setItemSafe(35, border);
        setItemSafe(44, border);

        // Fila 5: Margen inferior (Slots 45 al 53 excepto el 49)
        int[] footerBorders = {45, 46, 47, 48, 50, 51, 52, 53};
        for (int s : footerBorders) {
            setItemSafe(s, border);
        }

        // Indicadores de gorros de cuero tintados a la izquierda (Slots 9, 18, 27, 36)
        ConfigurationSection rows = plugin.getConfig().getConfigurationSection("rows");
        if (rows != null) {
            buildIndicator(rows.getConfigurationSection("progression.indicator"), "#8A8A8A");
            buildIndicator(rows.getConfigurationSection("vip.indicator"), "#FFEE00");
            buildIndicator(rows.getConfigurationSection("vip_plus.indicator"), "#FF9900");
            buildIndicator(rows.getConfigurationSection("mvp.indicator"), "#FFD700");
        }

        // Botón salir (Slot 49 por defecto)
        ConfigurationSection footer = plugin.getConfig().getConfigurationSection("footer.close-button");
        if (footer != null) {
            int slot = footer.getInt("slot", 49);
            String matName = footer.getString("material", "DARK_OAK_DOOR");
            Material mat = Material.matchMaterial(matName);
            if (mat == null) mat = Material.DARK_OAK_DOOR;
            String name = footer.getString("name", "&cSalir");
            List<String> lore = footer.getStringList("lore");
            setItemSafe(slot, createItem(mat, name, lore));
        }
    }

    private void buildIndicator(ConfigurationSection sec, String fallbackColor) {
        if (sec == null) return;
        int slot = sec.getInt("slot");
        String matName = sec.getString("material", "LEATHER_HELMET");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.LEATHER_HELMET;
        String name = sec.getString("name", "&eCategoría");
        List<String> lore = sec.getStringList("lore");
        String colorHex = sec.getString("color", fallbackColor);
        boolean enchanted = sec.getBoolean("enchanted", false);

        setItemSafe(slot, createItem(mat, name, lore, colorHex, enchanted));
    }

    public void computeHomes() {
        slotHomeNames.clear();
        slotConfigurations.clear();
        availableSlots.clear();
        lockedSlots.clear();
        computedHomeItems.clear();

        List<HomeSlotConfig> ordered = plugin.getHomeManager().getOrderedSlots();
        List<HomeSlotConfig> unlockedList = new ArrayList<>();

        for (HomeSlotConfig config : ordered) {
            slotConfigurations.put(config.getSlot(), config);
            if (plugin.getHomeManager().isSlotUnlocked(player, config)) {
                unlockedList.add(config);
            } else {
                lockedSlots.add(config.getSlot());
                computedHomeItems.put(config.getSlot(), createLockedItem(config));
            }
        }

        List<String> homes = plugin.getHomeManager().getPlayerHomes(player);
        int totalHomes = homes.size();

        for (int i = 0; i < unlockedList.size(); i++) {
            HomeSlotConfig config = unlockedList.get(i);
            int slot = config.getSlot();

            if (i < totalHomes) {
                String homeName = homes.get(i);
                slotHomeNames.put(slot, homeName);
                computedHomeItems.put(slot, createEstablishedItem(homeName));
            } else {
                availableSlots.add(slot);
                computedHomeItems.put(slot, createAvailableItem(config));
            }
        }
    }

    public void applyAllHomesToInventory() {
        for (Map.Entry<Integer, ItemStack> entry : computedHomeItems.entrySet()) {
            setItemSafe(entry.getKey(), entry.getValue());
        }
    }

    private ItemStack createEstablishedItem(String homeName) {
        Location loc = plugin.getHomeManager().getHomeLocation(player, homeName);
        String matName = plugin.getConfig().getString("materials.established", "LIME_BED");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.LIME_BED;

        String name = "&a⌂ Hogar &8▶ &f" + homeName;
        List<String> lore = new ArrayList<>();
        lore.add("&8ᴇꜱᴛᴀʙʟᴇᴄɪᴅᴏ");
        lore.add("");
        lore.add("&7 Para eliminar este");
        lore.add("&7 hogar escribe:");
        lore.add("&c /delhome " + homeName);
        lore.add("");
        lore.add("&8 ᴜʙɪᴄᴀᴄɪᴏɴ");
        lore.add("&8 ● &fMundo: &7" + (loc != null && loc.getWorld() != null ? loc.getWorld().getName() : "world"));
        lore.add("&8 ● &fX: &7" + (loc != null ? (int) loc.getX() : 0));
        lore.add("&8 ● &fY: &7" + (loc != null ? (int) loc.getY() : 0));
        lore.add("&8 ● &fZ: &7" + (loc != null ? (int) loc.getZ() : 0));
        lore.add("");
        lore.add("&a▶ Click izq. para ir");
        lore.add("&e▶ Click der. para eliminar");

        return createItem(mat, name, lore);
    }

    private ItemStack createAvailableItem(HomeSlotConfig config) {
        String matName = plugin.getConfig().getString("materials.available", "LIGHT_GRAY_BED");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.LIGHT_GRAY_BED;

        String name = "&e⌂ Hogar &8▶ &7Disponible";
        List<String> lore = new ArrayList<>();
        lore.add("&8ᴘᴏʀ ᴅᴇꜰɪɴɪʀ");
        lore.add("");
        lore.add("&7 Para establecer este");
        lore.add("&7 hogar escribe:");
        lore.add("&e /sethome <nombre>");
        lore.add("");
        lore.add("&a▶ Click establecer");

        return createItem(mat, name, lore);
    }

    private ItemStack createLockedItem(HomeSlotConfig config) {
        String matName = plugin.getConfig().getString("materials.locked", "IRON_BARS");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.IRON_BARS;

        String name = "&c🔒 Hogar &8▶ " + config.getRankDisplayName();
        List<String> lore = new ArrayList<>();
        lore.add("&8ʙʟᴏqᴜᴇᴀᴅᴏ");
        lore.add("");
        lore.add("&7 Necesitas rango " + config.getRankDisplayName());
        lore.add("&7 para poder desbloquear");
        lore.add("&7 este hogar.");
        lore.add("");

        return createItem(mat, name, lore);
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        return createItem(material, name, lore, null, false);
    }

    private ItemStack createItem(Material material, String name, List<String> lore, String hexColor, boolean enchanted) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name));
            if (lore != null) {
                meta.setLore(ColorUtil.colorList(lore));
            }
            if (meta instanceof LeatherArmorMeta leatherMeta && hexColor != null && !hexColor.isEmpty()) {
                try {
                    String cleanHex = hexColor.replace("#", "").replace("&", "").trim();
                    int rgb = Integer.parseInt(cleanHex, 16);
                    leatherMeta.setColor(Color.fromRGB(rgb));
                } catch (Exception ignored) {}
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_DYE);
            if (enchanted) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public Map<Integer, ItemStack> getComputedHomeItems() {
        return computedHomeItems;
    }

    public String getHomeAtSlot(int slot) {
        return slotHomeNames.get(slot);
    }

    public boolean isAvailableSlot(int slot) {
        return availableSlots.contains(slot);
    }

    public boolean isLockedSlot(int slot) {
        return lockedSlots.contains(slot);
    }

    public HomeSlotConfig getSlotConfig(int slot) {
        return slotConfigurations.get(slot);
    }

    public Player getPlayer() {
        return player;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
