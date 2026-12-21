package com.thundermc.menu.util;

import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MenuUiUtil {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private static volatile boolean floodgateChecked = false;
    private static volatile Method floodgateGetInstance;
    private static volatile Method floodgateIsPlayer;
    private static final Map<UUID, Boolean> BEDROCK_CACHE = new ConcurrentHashMap<>();

    private static volatile boolean iaChecked = false;
    private static volatile Method iaGetInstance;
    private static volatile Method iaGetItemStack;
    private static final Map<String, Optional<ItemStack>> IA_CACHE = new ConcurrentHashMap<>();

    private static volatile boolean itemModelChecked = false;
    private static volatile Method setItemModelMethod;

    private MenuUiUtil() {}

    public static void clearCaches() {
        IA_CACHE.clear();
        iaChecked = false;
    }

    public static void clearBedrockCache(UUID uuid) {
        if (uuid != null) BEDROCK_CACHE.remove(uuid);
    }

    public static Component legacy(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input);
    }

    public static Component legacyNoItalic(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return LEGACY.deserialize(input).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static String papi(Player player, String text) {
        if (text == null || text.isEmpty()) return "";
        if (player != null && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                return PlaceholderAPI.setPlaceholders(player, text);
            } catch (Throwable ignored) {
            }
        }
        return text;
    }

    private static final Key ROW4_FONT = Key.key("thunder_menu", "row4");
    // En menu_p1_bg/p2_bg/perfil_bg (176x176), el área opaca termina en x=168 -> actualWidth=169 -> advance=170px
    private static final int BG_GLYPH_ADVANCE = 170;

    public static Component centerGuiTitle(String bgGlyph, String text) {
        return centerGuiTitle(bgGlyph, text, NamedTextColor.BLACK);
    }

    public static Component centerGuiTitle(String bgGlyph, String text, NamedTextColor titleColor) {
        return centerGuiTitle(bgGlyph, text, titleColor, false);
    }

    public static Component centerGuiTitle(String bgGlyph, String text, NamedTextColor titleColor, boolean bold) {
        int textAdvance = estimateMcTextWidth(text, bold);
        int visualW = Math.max(0, textAdvance - 1);
        int targetStartX = Math.max(8, 88 - (visualW / 2));
        int backShift = Math.max(0, BG_GLYPH_ADVANCE - targetStartX);
        Component titleComp = bold
                ? Component.text(text, titleColor != null ? titleColor : NamedTextColor.BLACK, TextDecoration.BOLD)
                : Component.text(text, titleColor != null ? titleColor : NamedTextColor.BLACK);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(titleComp);
    }

    /**
     * Construye el título principal en &0&l (negrita) arriba + 3 etiquetas en fuente REAL de Minecraft
     * (thunder_menu:row4, height=7, ascent=-81) sin negrita en &8 centradas en Fila 4 bajo cada tarjeta.
     */
    /**
     * Dashboard con cabeceras estilo Lootbox: píldora del color de la categoría + texto blanco en negrita.
     */
    public static Component buildDashboardPillTitle(String bgGlyph, String topTitle,
                                                    String[] labels, String[] hexColors) {
        int topAdvance = estimateMcTextWidth(topTitle, true);
        int topVisual = Math.max(0, topAdvance - 1);
        int topStartX = Math.max(8, 88 - (topVisual / 2));
        int backShift = Math.max(0, BG_GLYPH_ADVANCE - topStartX);

        TextComponent.Builder builder = Component.text()
                .append(Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE))
                .append(Component.text(topTitle, NamedTextColor.BLACK, TextDecoration.BOLD));

        int curX = topStartX + topAdvance;
        net.kyori.adventure.text.format.TextColor[] colors = new net.kyori.adventure.text.format.TextColor[labels.length];
        for (int i = 0; i < labels.length; i++) {
            colors[i] = TitlePills.hex(hexColors != null && i < hexColors.length ? hexColors[i] : null, null);
        }
        TitlePills.append(builder, curX, new int[]{33, 87, 141}, labels, colors);
        return builder.build();
    }

    public static Component buildDashboardTitle(String bgGlyph, String topTitle,
                                                String leftLabel, String centerLabel, String rightLabel) {
        int topAdvance = estimateMcTextWidth(topTitle, true);
        int topVisual = Math.max(0, topAdvance - 1);
        int topStartX = Math.max(8, 88 - (topVisual / 2));
        int backShift = Math.max(0, BG_GLYPH_ADVANCE - topStartX);

        TextComponent.Builder builder = Component.text()
                .append(Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE))
                .append(Component.text(topTitle, NamedTextColor.BLACK, TextDecoration.BOLD));

        int curX = topStartX + topAdvance;

        // Centros horizontales exactos de las 3 tarjetas (x=7..59 -> 33, x=61..113 -> 87, x=115..167 -> 141)
        int[] centers = {33, 87, 141};
        String[] labels = {leftLabel, centerLabel, rightLabel};

        for (int i = 0; i < 3; i++) {
            String lbl = labels[i];
            int advW = estimateRow4Advance(lbl);
            int visualW = Math.max(0, advW - 1);
            int targetX = centers[i] - (visualW / 2);
            int delta = targetX - curX;
            if (delta != 0) {
                builder.append(Component.text(row4Shift(delta)).font(ROW4_FONT));
            }
            builder.append(Component.text(lbl, NamedTextColor.DARK_GRAY).font(ROW4_FONT));
            curX = targetX + advW;
        }

        return builder.build();
    }

    private static String row4Shift(int delta) {
        if (delta == 0) return "";
        boolean neg = delta < 0;
        int rem = Math.abs(delta);
        int[] vals = {128, 64, 32, 16, 8, 4, 2, 1};
        char[] posGlyphs = {'\uE080', '\uE040', '\uE020', '\uE010', '\uE008', '\uE004', '\uE002', '\uE001'};
        char[] negGlyphs = {'\uE180', '\uE140', '\uE120', '\uE110', '\uE108', '\uE104', '\uE102', '\uE101'};
        char[] table = neg ? negGlyphs : posGlyphs;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(table[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    private static int estimateRow4Advance(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case ' ' -> 3;
                case 'I', 't', '[', ']' -> 4; // actualWidth=3 -> (int)(0.5 + 3*0.875)=3 + 1 = 4px
                case 'l', '\'' -> 3;          // actualWidth=2 -> (int)(0.5 + 2*0.875)=2 + 1 = 3px
                case 'i', '!', '.', ',', ':', ';', '|' -> 2; // actualWidth=1 -> 1 + 1 = 2px
                default -> 5; // actualWidth=4..5 -> 4 + 1 = 5px (sin bold)
            };
        }
        return w;
    }

    private static String negSpace(int pixels) {
        StringBuilder sb = new StringBuilder();
        int[] vals = {64, 32, 16, 8, 4, 2, 1};
        char[] glyphs = {'\uED26', '\uED25', '\uED24', '\uED23', '\uED22', '\uED21', '\uED20'};
        int rem = pixels;
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(glyphs[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    private static int estimateMcTextWidth(String s, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int base = switch (ch) {
                case 'i', 'í', 'l', '!', '|', '.', ',', ':', ';', '\'', '·' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
            w += (bold && ch != ' ') ? (base + 1) : base;
        }
        return w;
    }

    public static boolean isBedrockPlayer(OfflinePlayer player) {
        if (player == null) return false;
        UUID uuid = player.getUniqueId();
        Boolean cached = BEDROCK_CACHE.get(uuid);
        if (cached != null) return cached;

        boolean bedrock = false;
        if (!floodgateChecked) {
            floodgateChecked = true;
            try {
                Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                floodgateGetInstance = apiClass.getMethod("getInstance");
                floodgateIsPlayer = apiClass.getMethod("isFloodgatePlayer", UUID.class);
            } catch (Throwable ignored) {
                floodgateGetInstance = null;
                floodgateIsPlayer = null;
            }
        }
        if (floodgateGetInstance != null && floodgateIsPlayer != null) {
            try {
                Object api = floodgateGetInstance.invoke(null);
                if (api != null) {
                    Object res = floodgateIsPlayer.invoke(api, uuid);
                    if (res instanceof Boolean b && b) bedrock = true;
                }
            } catch (Throwable ignored) {
            }
        }
        String name = player.getName();
        if (!bedrock && name != null && name.startsWith(".")) {
            bedrock = true;
        }
        if (BEDROCK_CACHE.size() > 4096) BEDROCK_CACHE.clear();
        BEDROCK_CACHE.put(uuid, bedrock);
        return bedrock;
    }

    public static ItemStack resolveIaItem(String iaId) {
        if (iaId == null || iaId.isEmpty()) return null;
        Optional<ItemStack> cached = IA_CACHE.get(iaId);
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
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    ItemStack copy = stack.clone();
                    IA_CACHE.put(iaId, Optional.of(copy));
                    return copy.clone();
                }
            }
        } catch (Throwable ignored) {
        }
        IA_CACHE.put(iaId, Optional.empty());
        return null;
    }

    public static void applyItemModel(ItemMeta meta, String itemModelKey) {
        if (meta == null || itemModelKey == null || itemModelKey.isBlank()) return;
        if (!itemModelChecked) {
            itemModelChecked = true;
            try {
                setItemModelMethod = ItemMeta.class.getMethod("setItemModel", NamespacedKey.class);
            } catch (Throwable ignored) {
                setItemModelMethod = null;
            }
        }
        if (setItemModelMethod == null) return;
        try {
            NamespacedKey key = NamespacedKey.fromString(itemModelKey.trim());
            if (key != null) {
                setItemModelMethod.invoke(meta, key);
            }
        } catch (Throwable ignored) {
        }
    }

    public static ItemStack makeItem(Player player, String iaId, Material fallback, String name, List<String> loreLines, boolean glow) {
        return makeItem(player, iaId, fallback, name, loreLines, 1, glow);
    }

    public static ItemStack makeItem(Player player, String iaId, Material fallback, String name, List<String> loreLines, int amount, boolean glow) {
        ItemStack item = resolveIaItem(iaId);
        if (item == null) {
            item = new ItemStack(fallback != null ? fallback : Material.PAPER);
        }
        applyMeta(player, item, name, loreLines, amount, glow);
        return item;
    }

    public static ItemStack makeItemModel(Player player, String itemModelKey, Material fallback, boolean bedrock,
                                          String name, List<String> loreLines, boolean glow) {
        ItemStack item = new ItemStack(bedrock ? fallback : Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null && !bedrock) {
            applyItemModel(meta, itemModelKey);
            item.setItemMeta(meta);
        }
        applyMeta(player, item, name, loreLines, 1, glow);
        return item;
    }

    public static ItemStack makePlayerHead(Player player, String name, List<String> loreLines) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta rawMeta = head.getItemMeta();
        if (rawMeta instanceof SkullMeta skullMeta && player != null) {
            skullMeta.setOwningPlayer(player);
            head.setItemMeta(skullMeta);
        }
        applyMeta(player, head, name, loreLines, 1, false);
        return head;
    }

    public static ItemStack makeTrimmedChestplate(Player player, String name, List<String> loreLines) {
        ItemStack item = new ItemStack(Material.NETHERITE_CHESTPLATE);
        ItemMeta raw = item.getItemMeta();
        if (raw instanceof ArmorMeta armorMeta) {
            armorMeta.setTrim(new ArmorTrim(TrimMaterial.AMETHYST, TrimPattern.EYE));
            item.setItemMeta(armorMeta);
        }
        applyMeta(player, item, name, loreLines, 1, true);
        return item;
    }

    private static void applyMeta(Player player, ItemStack item, String name, List<String> loreLines, int amount, boolean glow) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.displayName(legacyNoItalic(papi(player, name)));
        if (loreLines != null && !loreLines.isEmpty()) {
            List<Component> colored = new ArrayList<>(loreLines.size());
            for (String line : loreLines) {
                colored.add(legacyNoItalic(papi(player, line)));
            }
            meta.lore(colored);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        if (glow) {
            meta.setEnchantmentGlintOverride(true);
        }
        int clamped = Math.max(1, Math.min(64, amount));
        if (clamped > 1) {
            meta.setMaxStackSize(64);
        }
        item.setItemMeta(meta);
        item.setAmount(clamped);
    }
}
