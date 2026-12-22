package com.thundermc.rtp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class RtpMenuGui implements Listener {

    private static final String MENU_GLYPH = "\uEF60";
    // 3 tarjetas grandes de 9 slots cada una (idéntico a Drops):
    // Izquierda: WARPS (centro 19) | Centro: MUNDO/RTP (centro 22) | Derecha: PROTES (centro 25)
    private static final int[] WARPS_GRID = {
            9, 10, 11,
            18, 19, 20,
            27, 28, 29
    };
    private static final int[] OVERWORLD_GRID = {
            12, 13, 14,
            21, 22, 23,
            30, 31, 32
    };
    private static final int[] PROTE_GRID = {
            15, 16, 17,
            24, 25, 26,
            33, 34, 35
    };
    private static final int CLOSE_SLOT = 49;

    private final ThunderRTPPlugin plugin;
    private volatile boolean iaChecked = false;
    private volatile Method iaGetInstance;
    private volatile Method iaGetItemStack;
    private final Map<String, Optional<ItemStack>> iaCache = new ConcurrentHashMap<>();

    public RtpMenuGui(ThunderRTPPlugin plugin) {
        this.plugin = plugin;
    }

    public void clearCache() {
        iaCache.clear();
        iaChecked = false;
    }

    public void open(Player player) {
        boolean bedrock = TextUtil.isBedrockPlayer(player);
        String label = "Exploración · Mundo";
        Component title = bedrock
                ? Component.text(label, NamedTextColor.DARK_GRAY)
                : TextUtil.centerGuiTitle(MENU_GLYPH, label);

        RtpHolder holder = new RtpHolder();
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Tarjeta Izquierda 3x3 (9 slots, centro 19): Iconic Compass -> /warps
        List<String> warpsLore = List.of(
                "&7Viaja rápidamente a las zonas",
                "&7principales del servidor.",
                "",
                "&e▶ Click para abrir /warps"
        );
        ItemStack bigWarps = makeItem("thunder_rtp:iconic_compass_big", Material.COMPASS,
                "&#FEEB00&lMenu de Warps", warpsLore);
        ItemStack warpsHover = makeItem("thunder_rtp:transparent_slot", Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                "&#FEEB00&lMenu de Warps", warpsLore);
        for (int s : WARPS_GRID) {
            inv.setItem(s, s == 19 ? bigWarps : warpsHover);
        }

        // Tarjeta Centro 3x3 (9 slots, centro 22): Iconic Overworld -> /rtp
        List<String> rtpLore = List.of(
                "&7Teletransportate a una zona aleatoria",
                "&7y segura dentro del mundo &fSurvival&7.",
                "",
                "&8• &7Radio: &f" + plugin.getConfig().getInt("rtp.min-radius", 500)
                        + " - " + plugin.getConfig().getInt("rtp.max-radius", 4500) + " bloques",
                "&8• &7Mundo: &#3CDB10" + plugin.getConfig().getString("rtp.world", "world"),
                "",
                "&b▶ Click para iniciar RTP"
        );
        ItemStack bigOverworld = makeItem("thunder_rtp:iconic_overworld_big", Material.GRASS_BLOCK,
                "&#1DC8FF&lTeletransporte Aleatorio (RTP)", rtpLore);
        ItemStack overworldHover = makeItem("thunder_rtp:transparent_slot", Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                "&#1DC8FF&lTeletransporte Aleatorio (RTP)", rtpLore);
        for (int s : OVERWORLD_GRID) {
            inv.setItem(s, s == 22 ? bigOverworld : overworldHover);
        }

        // Tarjeta Derecha 3x3 (9 slots, centro 25): Iconic Pinpoint -> /prote
        List<String> proteLore = List.of(
                "&7Gestiona tus terrenos y piedras",
                "&7de proteccion en Survival.",
                "",
                "&a▶ Click para abrir /prote"
        );
        ItemStack bigProte = makeItem("thunder_rtp:iconic_pinpoint_big", Material.LODESTONE,
                "&#3CDB10&lTus Protecciones", proteLore);
        ItemStack proteHover = makeItem("thunder_rtp:transparent_slot", Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                "&#3CDB10&lTus Protecciones", proteLore);
        for (int s : PROTE_GRID) {
            inv.setItem(s, s == 25 ? bigProte : proteHover);
        }

        // Navbar (slot 49): Cerrar con DARK_OAK_DOOR
        inv.setItem(CLOSE_SLOT, makeItem(
                null,
                Material.DARK_OAK_DOOR,
                "&c✖ Cerrar Menu",
                List.of("&7Click para cerrar")
        ));

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof RtpHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        for (int s : OVERWORLD_GRID) {
            if (slot == s) {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                plugin.getRtpManager().startRtp(player);
                return;
            }
        }
        for (int s : WARPS_GRID) {
            if (slot == s) {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
                String cmd = plugin.getConfig().getString("menu.warps-command", "warps");
                player.performCommand(cmd);
                return;
            }
        }
        for (int s : PROTE_GRID) {
            if (slot == s) {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.1f);
                String cmd = plugin.getConfig().getString("menu.prote-command", "prote");
                player.performCommand(cmd);
                return;
            }
        }
        if (slot == CLOSE_SLOT) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f);
            player.closeInventory();
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof RtpHolder) {
            e.setCancelled(true);
        }
    }

    private ItemStack makeItem(String iaId, Material fallback, String name, List<String> lore) {
        ItemStack item = iaId != null ? resolveIa(iaId) : null;
        if (item == null) {
            item = new ItemStack(fallback);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.legacyNoItalic(name));
            List<Component> colored = new ArrayList<>(lore.size());
            for (String l : lore) colored.add(TextUtil.legacyNoItalic(l));
            meta.lore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack resolveIa(String iaId) {
        Optional<ItemStack> cached = iaCache.get(iaId);
        if (cached != null) return cached.map(ItemStack::clone).orElse(null);

        if (!iaChecked) {
            iaChecked = true;
            try {
                Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
                iaGetInstance = cs.getMethod("getInstance", String.class);
                iaGetItemStack = cs.getMethod("getItemStack");
            } catch (Throwable ignored) {
                iaGetInstance = null;
                iaGetItemStack = null;
            }
        }
        if (iaGetInstance == null || iaGetItemStack == null) return null;
        try {
            Object custom = iaGetInstance.invoke(null, iaId);
            if (custom != null) {
                Object raw = iaGetItemStack.invoke(custom);
                if (raw instanceof ItemStack st && !st.getType().isAir()) {
                    ItemStack copy = st.clone();
                    iaCache.put(iaId, Optional.of(copy));
                    return copy.clone();
                }
            }
        } catch (Throwable ignored) {}
        iaCache.put(iaId, Optional.empty());
        return null;
    }

    public static class RtpHolder implements InventoryHolder {
        private Inventory inv;
        void setInventory(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }
}
