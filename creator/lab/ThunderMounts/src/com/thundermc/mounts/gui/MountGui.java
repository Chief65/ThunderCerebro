package com.thundermc.mounts.gui;

import com.thundermc.mounts.ThunderMounts;
import com.thundermc.mounts.manager.MountManager;
import com.thundermc.mounts.model.ActiveMount;
import com.thundermc.mounts.model.MountData;
import com.thundermc.mounts.model.MountSkin;
import com.thundermc.mounts.model.MountTier;
import com.thundermc.mounts.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class MountGui {

    public static final int GUI_SIZE = 54;

    public enum ViewType {
        MAIN_STABLE,
        SKINS_WARDROBE
    }

    public static class MountGuiHolder implements InventoryHolder {
        private final ViewType viewType;
        private final Map<Integer, String> slotActions = new HashMap<>();
        private Inventory inventory;

        public MountGuiHolder(ViewType viewType) {
            this.viewType = viewType;
        }

        public ViewType getViewType() { return viewType; }
        public void bindAction(int slot, String action) { slotActions.put(slot, action); }
        public String getAction(int slot) { return slotActions.get(slot); }
        public void setInventory(Inventory inv) { this.inventory = inv; }

        @Override
        public @NotNull Inventory getInventory() { return inventory; }
    }

    public static void openMain(Player player, ThunderMounts plugin) {
        Component title = TextUtil.centerGuiTitle("\uEF30", "Establo de Monturas");
        MountGuiHolder holder = new MountGuiHolder(ViewType.MAIN_STABLE);
        Inventory inv = Bukkit.createInventory(holder, GUI_SIZE, title);
        holder.setInventory(inv);

        MountManager mm = plugin.getMountManager();
        MountData data = mm.getMountData(player);
        ActiveMount active = mm.getActiveMount(player);
        int level = data.getLevel();
        MountTier tier = data.getTier();
        MountSkin skin = data.getSelectedSkin();
        int maxStamina = mm.getMaxStaminaSeconds();

        // ===== BLOQUE 1 (3x3 Izquierda: cols 0..2, rows 0..2, centro slot 10) -> TU CORCEL =====
        List<String> corcelLore = new ArrayList<>();
        corcelLore.add("&8Corcel Principal · Tier " + tier.getTitle());
        corcelLore.add("");
        corcelLore.add(" &8| &7Nivel: &" + tier.getHexColor() + "&l" + level + " &8/ &f" + MountTier.MAX_LEVEL);
        corcelLore.add(" &8| &7Armadura: " + tier.getArmorLabel());
        corcelLore.add(" &8| &7Skin: &" + skin.getRarity().getHex() + skin.getDisplayName());
        corcelLore.add(" &8| &7Estela: &b" + skin.getTrace().getDisplayName());
        corcelLore.add("");
        corcelLore.add(" &8| &eVelocidad: &f" + MountTier.formatBlocksPerSecond(MountTier.speedForLevel(level)));
        corcelLore.add(" &8| &cVida Máx: &f" + (int) MountTier.healthForLevel(level) + " HP &8(" + ((int) MountTier.healthForLevel(level) / 2) + " ❤)");
        corcelLore.add(" &8| &aSalto: &f" + String.format(Locale.US, "%.2f", MountTier.jumpForLevel(level)));
        corcelLore.add("");
        corcelLore.add(active != null ? "&c▶ Click: &fGuardar Corcel Activo" : "&a▶ Click: &fInvocar Corcel Ahora");

        place3x3Card(inv, holder, 0, "thunder_mounts:card_corcel", Material.SADDLE,
                active != null ? "&a&l✔ Tu Corcel (Activo)" : "&#FEEB00&l✦ Tu Corcel (Nv." + level + ")",
                corcelLore, "TOGGLE_SUMMON");

        // ===== BLOQUE 2 (3x3 Centro: cols 3..5, rows 0..2, centro slot 13) -> MEJORAR NIVEL =====
        List<String> upgLore = new ArrayList<>();
        if (level >= MountTier.MAX_LEVEL) {
            upgLore.add("&8Progresión Completada");
            upgLore.add("");
            upgLore.add("&a✔ Tu corcel ha alcanzado el");
            upgLore.add("&anivel máximo (&eNv. 30 Leyenda&a).");
            upgLore.add("");
            upgLore.add(" &8| &eVelocidad: &f" + MountTier.formatBlocksPerSecond(MountTier.speedForLevel(level)));
            upgLore.add(" &8| &cVida Máx: &f" + (int) MountTier.healthForLevel(level) + " HP");
        } else {
            double cost = mm.getUpgradeCost(level);
            double bal = plugin.getEconomyBridge().getVaultBalance(player);
            boolean canAfford = bal >= cost;
            int nextLvl = level + 1;
            MountTier nextTier = MountTier.forLevel(nextLvl);

            upgLore.add("&8Mejora de Atributos (1 → 30)");
            upgLore.add("");
            upgLore.add(" &8| &7Nivel: &f" + level + " &e▶ &a&l" + nextLvl);
            upgLore.add(" &8| &eVelocidad: &7" + MountTier.formatBlocksPerSecond(MountTier.speedForLevel(level))
                    + " &e▶ &a" + MountTier.formatBlocksPerSecond(MountTier.speedForLevel(nextLvl)));
            upgLore.add(" &8| &cVida: &7" + (int) MountTier.healthForLevel(level) + " HP &e▶ &a" + (int) MountTier.healthForLevel(nextLvl) + " HP");
            if (nextTier != tier) {
                upgLore.add(" &8| &6★ DESBLOQUEA: " + nextTier.getArmorLabel());
            }
            upgLore.add("");
            upgLore.add(" &8| &7Coste: " + (canAfford ? "&a$" : "&c$") + TextUtil.formatMoney(cost));
            upgLore.add(" &8| &7Tu saldo: &f$" + TextUtil.formatMoney(bal));
            upgLore.add("");
            upgLore.add(canAfford ? "&e▶ Click para subir a Nivel " + nextLvl : "&c✖ Monedas insuficientes");
        }
        place3x3Card(inv, holder, 3, "thunder_mounts:card_upgrade", Material.ANVIL,
                level >= MountTier.MAX_LEVEL ? "&#FEEB00&l★ Nivel Máximo (30)" : "&#FEEB00&l⬆ Mejorar Corcel",
                upgLore, "UPGRADE_LEVEL");

        // ===== BLOQUE 3 (3x3 Derecha: cols 6..8, rows 0..2, centro slot 16) -> SHOWROOM 3D =====
        int unlockedCount = data.getUnlockedSkins().size();
        int totalSkins = MountSkin.values().length;
        int zafiros = plugin.getEconomyBridge().getZafiros(player.getUniqueId());
        List<String> showLore = new ArrayList<>();
        showLore.add("&8Concesionario Interactivo 3D");
        showLore.add("");
        showLore.add("&7Entra al visor 3D privado donde");
        showLore.add("&7cada skin gira en plataforma con");
        showLore.add("&7ficha técnica, estela de partículas");
        showLore.add("&7y pruebas de entrada y salida.");
        showLore.add("");
        showLore.add(" &8| &7Desbloqueadas: &#FEEB00" + unlockedCount + "&8/&f" + totalSkins);
        showLore.add(" &8| &7Tus Zafiros: &b💎 " + zafiros);
        showLore.add("");
        showLore.add("&b▶ Click Izq: &fEntrar al Showroom 3D");
        showLore.add("&e▶ Click Der: &fAbrir Armario Rápido");

        place3x3Card(inv, holder, 6, "thunder_mounts:card_showroom", Material.DIAMOND,
                "&#4DB2FF&l✦ Showroom 3D de Skins",
                showLore, "OPEN_SHOWROOM");

        // ===== FILA 3 (Slots 28..34): CAMINO DE ARMADURAS SIMETRICO (6 hitos + progreso al centro) =====
        int[] tierSlots = {28, 29, 30, 32, 33, 34};
        MountTier[] tiers = MountTier.values();
        for (int i = 0; i < tiers.length; i++) {
            MountTier t = tiers[i];
            boolean unlocked = level >= t.getMinLevel();
            boolean current = tier == t;
            List<String> tLore = new ArrayList<>();
            tLore.add("&8Hito de Armadura · Nivel " + t.getMinLevel() + (t.getMaxLevel() > t.getMinLevel() ? "–" + t.getMaxLevel() : ""));
            tLore.add("");
            tLore.add(" &8| &7Armadura: " + t.getArmorLabel());
            tLore.add(" &8| &eVel. base: &f" + MountTier.formatBlocksPerSecond(MountTier.speedForLevel(t.getMinLevel())));
            tLore.add(" &8| &cVida base: &f" + (int) MountTier.healthForLevel(t.getMinLevel()) + " HP");
            tLore.add("");
            tLore.add(current ? "&e★ Tier Actual" : (unlocked ? "&a✔ Desbloqueado" : "&c🔒 Requiere Nivel " + t.getMinLevel()));

            ItemStack icon = t.createArmorStack();
            if (icon == null) icon = new ItemStack(Material.SADDLE);
            applyMeta(icon, "&" + t.getHexColor() + "&lTier " + (i + 1) + ": " + t.getTitle(), tLore, current || t.isEnchantedGlow());
            inv.setItem(tierSlots[i], icon);
        }

        // Centro de fila 3 (slot 31): Indicador visual de progreso hacia Nivel 30
        int pct = (int) Math.round((level * 100.0) / MountTier.MAX_LEVEL);
        int filled = (int) Math.round((level * 10.0) / MountTier.MAX_LEVEL);
        String bar = "&a" + "■".repeat(filled) + "&7" + "■".repeat(10 - filled);
        inv.setItem(31, buildSimple(Material.EXPERIENCE_BOTTLE, "&#FEEB00&lProgreso: Nv. " + level + "/30",
                List.of(
                        "&8Maestría de Montura",
                        "",
                        " &8[" + bar + "&8] &f" + pct + "%",
                        "",
                        " &8| &7Estamina: &f" + (data.isInCooldown(maxStamina)
                                ? "&cDescansando (" + MountManager.formatTime(data.getRemainingCooldownSeconds(maxStamina)) + ")"
                                : "&a" + MountManager.formatTime(data.getRemainingStaminaSeconds(maxStamina)))
                ), false));

        // ===== FILA 5 (Navbar: 45, 47, 49, 51, 53) =====
        inv.setItem(45, buildSimple(Material.COMPASS, "&#FEEB00&lInfo & Estamina",
                List.of(
                        "&7• Al bajar del corcel se guarda solo.",
                        "&7• Nadie puede robar ni abrir tu caballo.",
                        "&7• Subir de nivel mejora velocidad, vida",
                        "&7  y desbloquea mejores armaduras."
                ), false));

        inv.setItem(47, buildSimple(Material.CHEST, "&#FEEB00&lArmario de Skins",
                List.of("&7Cambia rápidamente entre las skins", "&7que ya tienes desbloqueadas.", "", "&e▶ Click para abrir"), false));
        holder.bindAction(47, "OPEN_WARDROBE");

        inv.setItem(49, buildSimple(active != null ? Material.BARRIER : Material.SADDLE,
                active != null ? "&c&lGuardar Montura" : "&a&lInvocar Montura",
                List.of(active != null ? "&7Guarda tu corcel activo." : "&7Invoca tu corcel Nv." + level + " ahora."),
                active != null));
        holder.bindAction(49, "TOGGLE_SUMMON");

        inv.setItem(51, buildSimple(Material.SPYGLASS, "&#4DB2FF&lVisor Showroom 3D",
                List.of("&7Inspecciona en 3D todas las skins,", "&7sus estelas y animaciones antes", "&7de comprar con &b💎 Zafiros&7.", "", "&b▶ Click para entrar"), true));
        holder.bindAction(51, "OPEN_SHOWROOM");

        inv.setItem(53, buildSimple(Material.DARK_OAK_DOOR, "&c&lCerrar", List.of("&7Salir del menú"), false));
        holder.bindAction(53, "CLOSE");

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
        player.openInventory(inv);
    }

    public static void openSkins(Player player, ThunderMounts plugin) {
        Component title = TextUtil.centerGuiTitle("\uEF31", "Armario de Skins");
        MountGuiHolder holder = new MountGuiHolder(ViewType.SKINS_WARDROBE);
        Inventory inv = Bukkit.createInventory(holder, GUI_SIZE, title);
        holder.setInventory(inv);

        MountData data = plugin.getMountManager().getMountData(player);
        int zafiros = plugin.getEconomyBridge().getZafiros(player.getUniqueId());

        // Grilla 7x4 (cols 1..7, rows 0..3 -> 28 slots para las 23 skins)
        MountSkin[] skins = MountSkin.values();
        for (int i = 0; i < skins.length && i < 28; i++) {
            MountSkin s = skins[i];
            int row = i / 7;
            int col = 1 + (i % 7);
            int slot = row * 9 + col;

            boolean unlocked = data.hasUnlockedSkin(s);
            boolean equipped = data.getSelectedSkin() == s;

            List<String> lore = new ArrayList<>();
            lore.add("&8[" + "&" + s.getRarity().getHex() + s.getRarity().getLabel() + "&8]");
            lore.add("&7" + s.getDescription());
            lore.add("");
            lore.add(" &8| &eEstela: &f" + s.getTrace().getDisplayName());
            lore.add(" &8| &aEntrada: &f" + s.getEnterAnim().getDisplayName());
            lore.add(" &8| &bSalida: &f" + s.getExitAnim().getDisplayName());
            lore.add("");
            if (equipped) {
                lore.add("&a&l★ SKIN EQUIPADA");
                lore.add("&b▶ Click Der: &fVer en Showroom 3D");
            } else if (unlocked) {
                lore.add("&a✔ DESBLOQUEADA");
                lore.add("&e▶ Click Izq: &fEquipar ahora");
                lore.add("&b▶ Click Der: &fVer en Showroom 3D");
            } else {
                lore.add("&c🔒 BLOQUEADA &8| &b💎 " + s.getZafiroPrice() + " Zafiros");
                lore.add("&7Tus Zafiros: &b💎 " + zafiros);
                lore.add("&b▶ Click: &fVer y comprar en Showroom 3D");
            }

            ItemStack item = buildSimple(s.getIcon(), "&" + s.getRarity().getHex() + "&l" + s.getDisplayName(), lore, equipped);
            inv.setItem(slot, item);
            holder.bindAction(slot, "SKIN:" + s.getId());
        }

        // Navbar (slots 45, 49, 53)
        inv.setItem(45, buildSimple(Material.ARROW, "&#FEEB00&l← Volver al Establo", List.of("&7Regresar al menú principal"), false));
        holder.bindAction(45, "OPEN_MAIN");

        inv.setItem(49, buildSimple(Material.SPYGLASS, "&#4DB2FF&lEntrar al Showroom 3D",
                List.of("&7Ve todos los corceles girando en vivo", "&7y prueba sus efectos y animaciones.", "", "&b▶ Click para ir al Showroom"), true));
        holder.bindAction(49, "OPEN_SHOWROOM");

        inv.setItem(53, buildSimple(Material.DARK_OAK_DOOR, "&c&lCerrar", List.of("&7Salir del armario"), false));
        holder.bindAction(53, "CLOSE");

        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.15f);
        player.openInventory(inv);
    }

    private static void place3x3Card(Inventory inv, MountGuiHolder holder, int baseCol, String iaCardId, Material fallback,
                                     String title, List<String> lore, String action) {
        int centerSlot = 9 + (baseCol + 1); // Fila 1, columna central -> 10, 13, 16
        ItemStack cardItem = createIaOrFallback(iaCardId, fallback, title, lore, false);
        ItemStack hitbox = createIaOrFallback("thunder_atlas:invisible_hitbox", Material.LIGHT_GRAY_STAINED_GLASS_PANE, title, lore, false);

        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                int s = r * 9 + (baseCol + c);
                inv.setItem(s, s == centerSlot ? cardItem : hitbox.clone());
                holder.bindAction(s, action);
            }
        }
    }

    private static ItemStack createIaOrFallback(String iaId, Material fallback, String name, List<String> lore, boolean glow) {
        ItemStack stack = null;
        if (iaId != null && !iaId.isEmpty()) {
            try {
                Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
                Object custom = cs.getMethod("getInstance", String.class).invoke(null, iaId);
                if (custom != null) {
                    Object raw = cs.getMethod("getItemStack").invoke(custom);
                    if (raw instanceof ItemStack is && !is.getType().isAir()) {
                        stack = is.clone();
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (stack == null) stack = new ItemStack(fallback);
        applyMeta(stack, name, lore, glow);
        return stack;
    }

    private static ItemStack buildSimple(Material mat, String name, List<String> lore, boolean glow) {
        ItemStack item = new ItemStack(mat);
        applyMeta(item, name, lore, glow);
        return item;
    }

    private static void applyMeta(ItemStack item, String name, List<String> loreLines, boolean glow) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.displayName(TextUtil.component(name));
        List<Component> comps = new ArrayList<>(loreLines.size());
        for (String line : loreLines) {
            comps.add(TextUtil.component(line));
        }
        meta.lore(comps);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (glow) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
    }
}
