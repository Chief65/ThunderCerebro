package com.thunderstudios.halloweencore.harvest;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.util.ColorUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public enum HarvestPlantType {
    RED_SHRUB("red_shrub", "CRIMSON_ROOTS", "&#FF6A00🥀 &#FF6A00&lEspino Sangriento", List.of(
            "&8ᴘʟᴀɴᴛᴀ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026",
            "",
            " &7Arbusto carmesí maldito",
            " &7que brota en los campos",
            " &7de la cosecha otoñal.",
            "",
            " &7Cámbialo en el &#FF6A00Espantapájaros",
            "",
            " &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐"
    )),
    FIRE_CORAL("fire_coral", "FIRE_CORAL", "&#FF6A00🔥 &#FF6A00&lFlor de Ámbar Ígneo", List.of(
            "&8ᴘʟᴀɴᴛᴀ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026",
            "",
            " &7Brote incandescente que",
            " &7absorbe el fuego espectral",
            " &7de las calabazas.",
            "",
            " &7Cámbialo en el &#FF6A00Espantapájaros",
            "",
            " &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐"
    )),
    CRIMSON_FUNGUS("crimson_fungus", "CRIMSON_FUNGUS", "&#FF6A00🍄 &#FF6A00&lHongo del Inframundo", List.of(
            "&8ᴘʟᴀɴᴛᴀ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026",
            "",
            " &7Hongo abisal muy escaso",
            " &7codiciado en los rituales",
            " &7oscuros de Valeria.",
            "",
            " &7Cámbialo en el &#FF6A00Espantapájaros",
            "",
            " &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐"
    ));

    private final String id;
    private final String defaultMaterial;
    private final String defaultName;
    private final List<String> defaultLore;

    HarvestPlantType(String id, String defaultMaterial, String defaultName, List<String> defaultLore) {
        this.id = id;
        this.defaultMaterial = defaultMaterial;
        this.defaultName = defaultName;
        this.defaultLore = defaultLore;
    }

    public String getId() {
        return id;
    }

    public static NamespacedKey getKey(ThunderHalloweenCorePlugin plugin) {
        return new NamespacedKey(plugin, "halloween_plant_id");
    }

    public static HarvestPlantType fromId(String raw) {
        if (raw == null) return null;
        String lower = raw.toLowerCase(Locale.ROOT);
        for (HarvestPlantType t : values()) {
            if (t.id.equals(lower)) return t;
        }
        return null;
    }

    public static HarvestPlantType identify(ThunderHalloweenCorePlugin plugin, ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        String val = meta.getPersistentDataContainer().get(getKey(plugin), PersistentDataType.STRING);
        return fromId(val);
    }

    public static boolean isCustomPlant(ThunderHalloweenCorePlugin plugin, ItemStack item) {
        return identify(plugin, item) != null;
    }

    public ItemStack buildItem(ThunderHalloweenCorePlugin plugin, int amount) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("harvest-fields.items." + id);
        String matName = (sec != null) ? sec.getString("material", defaultMaterial) : defaultMaterial;
        Material mat = Material.matchMaterial(matName);
        if (mat == null || mat.isAir()) {
            mat = Material.matchMaterial(defaultMaterial);
            if (mat == null) mat = Material.CRIMSON_ROOTS;
        }

        ItemStack stack = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            String name = (sec != null) ? sec.getString("name", defaultName) : defaultName;
            meta.displayName(ColorUtil.component(name).decoration(TextDecoration.ITALIC, false));

            List<String> rawLore = (sec != null && sec.isList("lore")) ? sec.getStringList("lore") : defaultLore;
            List<Component> lore = new ArrayList<>(rawLore.size());
            for (String line : rawLore) {
                lore.add(ColorUtil.component(line).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);

            boolean glow = (sec != null) ? sec.getBoolean("glow", this != RED_SHRUB) : (this != RED_SHRUB);
            if (glow) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);

            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(getKey(plugin), PersistentDataType.STRING, id);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public String getDisplayName(ThunderHalloweenCorePlugin plugin) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("harvest-fields.items." + id);
        return (sec != null) ? sec.getString("name", defaultName) : defaultName;
    }

    public int countInInventory(ThunderHalloweenCorePlugin plugin, Player player) {
        if (player == null) return 0;
        int total = 0;
        PlayerInventory inv = player.getInventory();
        for (ItemStack item : inv.getStorageContents()) {
            if (identify(plugin, item) == this) {
                total += item.getAmount();
            }
        }
        return total;
    }

    public boolean consumeFromInventory(ThunderHalloweenCorePlugin plugin, Player player, int amount) {
        if (amount <= 0) return true;
        if (countInInventory(plugin, player) < amount) return false;

        int remaining = amount;
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (identify(plugin, item) != this) continue;

            int stackAmt = item.getAmount();
            if (stackAmt <= remaining) {
                remaining -= stackAmt;
                inv.setItem(i, null);
            } else {
                item.setAmount(stackAmt - remaining);
                inv.setItem(i, item);
                remaining = 0;
            }
        }
        return remaining == 0;
    }
}
