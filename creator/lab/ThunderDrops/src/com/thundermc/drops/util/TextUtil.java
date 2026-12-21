package com.thundermc.drops.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TextUtil {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private static final ThreadLocal<DecimalFormat> MONEY_FMT = ThreadLocal.withInitial(() -> {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        return new DecimalFormat("#,##0", sym);
    });

    // Cached Floodgate & ItemsAdder reflection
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

    private TextUtil() {}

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

    public static Component mm(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return MM.deserialize(input);
    }

    public static String formatMoney(double amount) {
        return MONEY_FMT.get().format(Math.round(amount));
    }

    public static String progressBar(double ratio, int length, String filledCol) {
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        int filled = (int) Math.round(ratio * length);
        StringBuilder sb = new StringBuilder(filledCol);
        for (int i = 0; i < length; i++) {
            if (i == filled) sb.append("&8");
            sb.append("|");
        }
        return sb.toString();
    }

    public static Component centerGuiTitle(String bgGlyph, String text) {
        int textWidth = estimateMcTextWidth(text);
        int targetStartX = Math.max(8, 88 - (textWidth / 2));
        int backShift = Math.max(0, 177 - targetStartX);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(Component.text(text, NamedTextColor.DARK_GRAY));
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

    private static int estimateMcTextWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case 'i', 'í', 'l', '!', '|', '.', ',', ':', ';', '\'', '·' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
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

    public static ItemStack makeItem(String iaId, Material fallback, String name, List<String> loreLines, int amount, boolean glow) {
        ItemStack item = resolveIaItem(iaId);
        if (item == null) {
            item = new ItemStack(fallback != null ? fallback : Material.PAPER);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(legacyNoItalic(name));
            if (loreLines != null && !loreLines.isEmpty()) {
                List<Component> colored = new ArrayList<>(loreLines.size());
                for (String line : loreLines) colored.add(legacyNoItalic(line));
                meta.lore(colored);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            int clamped = Math.max(1, Math.min(99, amount));
            if (clamped > 1) meta.setMaxStackSize(99);
            item.setItemMeta(meta);
            item.setAmount(clamped);
        }
        return item;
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

    public static ItemStack makeItemModel(String itemModelKey, Material fallback, boolean bedrock,
                                          String name, List<String> loreLines, boolean glow) {
        ItemStack item = new ItemStack(bedrock ? (fallback != null ? fallback : Material.BOOK) : Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (!bedrock) {
                applyItemModel(meta, itemModelKey);
            }
            meta.displayName(legacyNoItalic(name));
            if (loreLines != null && !loreLines.isEmpty()) {
                List<Component> colored = new ArrayList<>(loreLines.size());
                for (String line : loreLines) colored.add(legacyNoItalic(line));
                meta.lore(colored);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
