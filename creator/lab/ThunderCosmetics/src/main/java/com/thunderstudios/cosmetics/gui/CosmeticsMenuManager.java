package com.thunderstudios.cosmetics.gui;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.modules.aura.AuraParticleModel;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorFormat;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatFormatOption;
import com.thunderstudios.cosmetics.modules.glow.AuraModel;
import com.thunderstudios.cosmetics.modules.joinmessage.JoinMessageModel;
import com.thunderstudios.cosmetics.modules.pet.PetModel;
import com.thunderstudios.cosmetics.modules.tag.Tag;
import com.thunderstudios.cosmetics.modules.trail.TrailModel;
import com.thunderstudios.cosmetics.util.ColorUtil;
import com.thunderstudios.cosmetics.util.HeadUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CosmeticsMenuManager {

    private final ThunderCosmeticsPlugin plugin;
    private final Map<UUID, BukkitRunnable> activeAnimations = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastIntroAnimationMs = new ConcurrentHashMap<>();
    private static final long INTRO_ANIMATION_COOLDOWN_MS = 12L * 60L * 60L * 1000L; // 12h por sesion/jornada
    private ItemStack cachedGrayPane;
    private ItemStack cachedBlackPane;

    public CosmeticsMenuManager(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    public void cleanupPlayer(UUID uuid) {
        BukkitRunnable anim = activeAnimations.remove(uuid);
        if (anim != null) {
            anim.cancel();
        }
        lastIntroAnimationMs.remove(uuid);
        plugin.clearFpsMode(uuid);
    }

    public void openMenu(Player player, MenuCategory category) {
        openMenu(player, category, false, true);
    }

    public void openMenu(Player player, MenuCategory category, boolean showAll, boolean animate) {
        BukkitRunnable prev = activeAnimations.remove(player.getUniqueId());
        if (prev != null) {
            prev.cancel();
        }

        CosmeticsMenuHolder holder = new CosmeticsMenuHolder(category, showAll);
        String rawTitle = plugin.getMenuConfigManager().getTitle(category);
        Component title = ColorUtil.parseComponent(rawTitle);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        List<SlotEntry> contentEntries = populateStaticAndCollectContent(player, inv, holder);
        player.openInventory(inv);

        boolean playIntro = animate && !contentEntries.isEmpty() && shouldPlayIntroAnimation(player.getUniqueId());
        if (playIntro) {
            BukkitRunnable task = new BukkitRunnable() {
                int idx = 0;

                @Override
                public void run() {
                    if (!player.isOnline() || player.getOpenInventory().getTopInventory() != inv) {
                        activeAnimations.remove(player.getUniqueId());
                        cancel();
                        return;
                    }
                    if (idx < contentEntries.size()) {
                        SlotEntry entry = contentEntries.get(idx);
                        inv.setItem(entry.slot(), entry.item());
                        float pitch = 0.8f + (1.2f * ((float) idx / contentEntries.size()));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.45f, pitch);
                        idx++;
                    } else {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.8f);
                        activeAnimations.remove(player.getUniqueId());
                        cancel();
                    }
                }
            };
            activeAnimations.put(player.getUniqueId(), task);
            task.runTaskTimer(plugin, 1L, 1L);
        } else {
            for (SlotEntry entry : contentEntries) {
                inv.setItem(entry.slot(), entry.item());
            }
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.15f);
        }
    }

    public void refreshMenu(Player player, Inventory inv, CosmeticsMenuHolder holder) {
        BukkitRunnable prev = activeAnimations.remove(player.getUniqueId());
        if (prev != null) {
            prev.cancel();
        }
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, null);
        }
        holder.clearSlots();
        List<SlotEntry> entries = populateStaticAndCollectContent(player, inv, holder);
        for (SlotEntry entry : entries) {
            inv.setItem(entry.slot(), entry.item());
        }
    }

    private List<SlotEntry> populateStaticAndCollectContent(Player player, Inventory inv, CosmeticsMenuHolder holder) {
        MenuCategory category = holder.getCategory();
        boolean showAll = holder.isShowAll();
        MenuConfigManager cfg = plugin.getMenuConfigManager();

        if (cachedGrayPane == null) cachedGrayPane = makePane(Material.GRAY_STAINED_GLASS_PANE);
        if (cachedBlackPane == null) cachedBlackPane = makePane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack grayPane = cachedGrayPane;
        ItemStack blackPane = cachedBlackPane;

        for (int i = 0; i <= 8; i++) {
            if (i == 4 && category != MenuCategory.CHAT_FORMATS) continue;
            inv.setItem(i, grayPane);
        }

        inv.setItem(45, buildStoreButton(category));
        inv.setItem(46, buildBrushButton(category));
        inv.setItem(47, grayPane);
        inv.setItem(48, blackPane);
        inv.setItem(49, buildCompassButton(category));
        inv.setItem(50, blackPane);

        if (category == MenuCategory.CHATCOLOR) {
            String sName = cfg.getString(category, "navbar.to-shadows.name", "&#FEEB00Sombras de Chat");
            List<String> sLore = cfg.getStringList(category, "navbar.to-shadows.lore",
                    List.of("&7Anade sombras de colores", "&7a tus mensajes en el chat.", "", "&#FEEB00▶ Clic para abrir sombras"));
            inv.setItem(51, buildItem(Material.INK_SAC, sName, sLore, false));

            String cName = cfg.getString(category, "navbar.comparator-to-formats.name", "&#FEEB00&lFormatos de Chat");
            List<String> cLore = cfg.getStringList(category, "navbar.comparator-to-formats.lore",
                    List.of("&7Combina negrita, cursiva, subrayado,", "&7tachado o magico en tus mensajes.", "", "&e▶ Clic para abrir formatos"));
            inv.setItem(52, buildItem(Material.COMPARATOR, cName, cLore, false));
        } else if (category == MenuCategory.CHAT_SHADOWS) {
            String sName = cfg.getString(category, "navbar.shadow-to-colors.name", "&#FEEB00Volver a Colores");
            List<String> sLore = cfg.getStringList(category, "navbar.shadow-to-colors.lore",
                    List.of("&7Regresa al selector de", "&7colores y gradientes.", "", "&#FEEB00▶ Clic para volver"));
            inv.setItem(51, buildItem(Material.INK_SAC, sName, sLore, false));

            String cName = cfg.getString(category, "navbar.comparator-to-formats.name", "&#FEEB00&lFormatos de Chat");
            List<String> cLore = cfg.getStringList(category, "navbar.comparator-to-formats.lore",
                    List.of("&7Combina negrita, cursiva, subrayado,", "&7tachado o magico en tus mensajes.", "", "&e▶ Clic para abrir formatos"));
            inv.setItem(52, buildItem(Material.COMPARATOR, cName, cLore, false));
        } else if (category == MenuCategory.CHAT_FORMATS) {
            String sName = cfg.getString(category, "navbar.to-shadows.name", "&#FEEB00Sombras de Chat");
            List<String> sLore = cfg.getStringList(category, "navbar.to-shadows.lore",
                    List.of("&7Anade sombras de colores", "&7a tus mensajes en el chat.", "", "&#FEEB00▶ Clic para abrir sombras"));
            inv.setItem(51, buildItem(Material.INK_SAC, sName, sLore, false));

            String cName = cfg.getString(category, "navbar.comparator-to-colors.name", "&#FEEB00&lVolver a Colores");
            List<String> cLore = cfg.getStringList(category, "navbar.comparator-to-colors.lore",
                    List.of("&7Regresa al selector de colores", "&7y gradientes de chat.", "", "&e▶ Clic para volver"));
            inv.setItem(52, buildItem(Material.COMPARATOR, cName, cLore, false));
        } else {
            inv.setItem(51, grayPane);
            inv.setItem(52, grayPane);
        }
        if (category == MenuCategory.TAGS) {
            inv.setItem(52, buildTagCategoryFilterButton(holder.getTagCategoryFilter()));
        }

        inv.setItem(53, buildSpyglassButton(category, showAll));

        // Contenido dinamico con paginacion (36 slots por pagina: 9..44)
        List<SlotEntry> entries = new ArrayList<>();
        UUID uuid = player.getUniqueId();
        List<CosmeticItemEntry> catalog = new ArrayList<>();

        switch (category) {
            case TAGS -> {
                String activeId = plugin.getTagManager().getActiveTagId(uuid);
                Tag activeTag = activeId != null ? plugin.getTagManager().getTag(activeId) : null;
                inv.setItem(4, activeTag != null ? buildTagItem(activeTag, true, true) : buildNoEquippedBarrier(category));

                String filter = holder.getTagCategoryFilter();
                for (Tag tag : plugin.getTagManager().getAllTags()) {
                    if (activeTag != null && tag.getId().equalsIgnoreCase(activeTag.getId())) continue;
                    if (!"Todas".equalsIgnoreCase(filter) && !tag.getCategory().equalsIgnoreCase(filter)) continue;
                    boolean unlocked = plugin.getTagManager().hasPermission(player, tag);
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(tag.getId(), buildTagItem(tag, unlocked, false)));
                }
            }
            case GLOWS -> {
                String activeId = plugin.getGlowManager().getActiveGlow(uuid);
                AuraModel activeGlow = activeId != null ? plugin.getGlowManager().getAura(activeId) : null;
                inv.setItem(4, activeGlow != null ? buildGlowItem(activeGlow, true, true) : buildNoEquippedBarrier(category));

                for (AuraModel glow : plugin.getGlowManager().getAllAuras()) {
                    if (activeGlow != null && glow.getId().equalsIgnoreCase(activeGlow.getId())) continue;
                    boolean unlocked = plugin.getGlowManager().hasPermission(player, glow.getId());
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(glow.getId(), buildGlowItem(glow, unlocked, false)));
                }
            }
            case AURAS -> {
                String activeId = plugin.getAuraParticleManager().getActiveAuraId(uuid);
                AuraParticleModel activeAura = activeId != null ? plugin.getAuraParticleManager().getAura(activeId) : null;
                inv.setItem(4, activeAura != null ? buildAuraParticleItem(activeAura, true, true) : buildNoEquippedBarrier(category));

                for (AuraParticleModel aura : plugin.getAuraParticleManager().getAllAuras()) {
                    if (activeAura != null && aura.getId().equalsIgnoreCase(activeAura.getId())) continue;
                    boolean unlocked = plugin.getAuraParticleManager().hasPermission(player, aura);
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(aura.getId(), buildAuraParticleItem(aura, unlocked, false)));
                }
            }
            case MINIATURES -> {
                String activeId = plugin.getPetManager().getActivePetId(uuid);
                PetModel activePet = activeId != null ? plugin.getPetManager().getPet(activeId) : null;
                inv.setItem(4, activePet != null ? buildPetItem(player, activePet, true, true) : buildNoEquippedBarrier(category));

                for (PetModel pet : plugin.getPetManager().getAllPets()) {
                    if (activePet != null && pet.getId().equalsIgnoreCase(activePet.getId())) continue;
                    boolean unlocked = plugin.getPetManager().hasPermission(player, pet);
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(pet.getId(), buildPetItem(player, pet, unlocked, false)));
                }
            }
            case NICKCOLOR -> {
                String activeId = plugin.getNickColorManager().getActiveColorKey(uuid);
                ChatColorFormat equippedNick = activeId != null ? plugin.getNickColorManager().getFormat(activeId) : null;
                inv.setItem(4, equippedNick != null ? buildNickColorItem(equippedNick, true, true) : buildNoEquippedBarrier(category));

                for (ChatColorFormat fmt : plugin.getNickColorManager().getAllColors()) {
                    if (equippedNick != null && fmt.getId().equalsIgnoreCase(equippedNick.getId())) continue;
                    boolean unlocked = plugin.getNickColorManager().hasPermission(player, fmt.getId());
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(fmt.getId(), buildNickColorItem(fmt, unlocked, false)));
                }
            }
            case CHATCOLOR -> {
                String activeId = plugin.getChatColorManager().getActiveColorKey(uuid);
                ChatColorFormat activeColor = activeId != null ? plugin.getChatColorManager().getFormat(activeId) : null;
                ChatColorFormat equippedNormal = (activeColor != null && !activeColor.isShadow()) ? activeColor : null;
                inv.setItem(4, equippedNormal != null ? buildChatColorItem(equippedNormal, true, true) : buildNoEquippedBarrier(category));

                for (ChatColorFormat fmt : plugin.getChatColorManager().getAllColors()) {
                    if (fmt.isShadow()) continue;
                    if (equippedNormal != null && fmt.getId().equalsIgnoreCase(equippedNormal.getId())) continue;
                    boolean unlocked = plugin.getChatColorManager().hasPermission(player, fmt.getId());
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(fmt.getId(), buildChatColorItem(fmt, unlocked, false)));
                }
            }
            case CHAT_SHADOWS -> {
                String activeId = plugin.getChatColorManager().getActiveShadowKey(uuid);
                ChatColorFormat activeShadow = activeId != null ? plugin.getChatColorManager().getFormat(activeId) : null;
                ChatColorFormat equippedShadow = (activeShadow != null && activeShadow.isShadow()) ? activeShadow : null;
                inv.setItem(4, equippedShadow != null ? buildChatColorItem(equippedShadow, true, true) : buildNoEquippedBarrier(category));

                for (ChatColorFormat fmt : plugin.getChatColorManager().getAllColors()) {
                    if (!fmt.isShadow()) continue;
                    if (equippedShadow != null && fmt.getId().equalsIgnoreCase(equippedShadow.getId())) continue;
                    boolean unlocked = plugin.getChatColorManager().hasPermission(player, fmt.getId());
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(fmt.getId(), buildChatColorItem(fmt, unlocked, false)));
                }
            }
            case TRAILS -> {
                String activeId = plugin.getTrailManager().getActiveTrailId(uuid);
                TrailModel activeTrail = activeId != null ? plugin.getTrailManager().getTrail(activeId) : null;
                inv.setItem(4, activeTrail != null ? buildTrailItem(activeTrail, true, true) : buildNoEquippedBarrier(category));

                for (TrailModel trail : plugin.getTrailManager().getAllTrails()) {
                    if (activeTrail != null && trail.getId().equalsIgnoreCase(activeTrail.getId())) continue;
                    boolean unlocked = plugin.getTrailManager().hasPermission(player, trail);
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(trail.getId(), buildTrailItem(trail, unlocked, false)));
                }
            }
            case JOIN_MESSAGES -> {
                String activeId = plugin.getJoinMessageManager().getActiveMessageId(uuid);
                JoinMessageModel activeMsg = activeId != null ? plugin.getJoinMessageManager().getMessage(activeId) : null;
                inv.setItem(4, activeMsg != null ? buildJoinMessageItem(player, activeMsg, true, true) : buildNoEquippedBarrier(category));

                for (JoinMessageModel msg : plugin.getJoinMessageManager().getAllMessages()) {
                    if (activeMsg != null && msg.getId().equalsIgnoreCase(activeMsg.getId())) continue;
                    boolean unlocked = plugin.getJoinMessageManager().hasPermission(player, msg);
                    if (!showAll && !unlocked) continue;
                    catalog.add(new CosmeticItemEntry(msg.getId(), buildJoinMessageItem(player, msg, unlocked, false)));
                }
            }
            case CHAT_FORMATS -> {
                for (ChatFormatOption opt : ChatFormatOption.values()) {
                    boolean unlocked = plugin.getChatColorManager().hasFormatPermission(player, opt);
                    boolean active = plugin.getChatColorManager().isTextFormatActive(uuid, opt);

                    Material candleMat = !unlocked ? Material.IRON_BARS : (active ? Material.LIME_CANDLE : Material.RED_CANDLE);
                    Material paneMat = active ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;

                    MenuConfigManager.FormatDisplayOverride fmtCfg = cfg.getFormatOverride(opt);
                    List<String> lore = buildStandardLore(category, fmtCfg.quality(), fmtCfg.description(), unlocked, active, null);
                    ItemStack candleItem = buildItem(candleMat, fmtCfg.name(), lore, active);
                    holder.mapSlot(opt.getCandleSlot(), opt.getId());
                    entries.add(new SlotEntry(opt.getCandleSlot(), candleItem));
                    entries.add(new SlotEntry(opt.getPaneSlot(), makePane(paneMat)));
                }
            }
        }

        if (category != MenuCategory.CHAT_FORMATS) {
            int perPage = 36;
            int totalPages = Math.max(1, (int) Math.ceil(catalog.size() / (double) perPage));
            int page = Math.min(holder.getPage(), totalPages - 1);
            holder.setPage(page);
            holder.setTotalPages(totalPages);

            int start = page * perPage;
            int end = Math.min(start + perPage, catalog.size());
            int slot = 9;
            for (int i = start; i < end; i++) {
                CosmeticItemEntry entry = catalog.get(i);
                holder.mapSlot(slot, entry.id());
                entries.add(new SlotEntry(slot++, entry.item()));
            }

            if (page > 0) {
                ItemStack prevPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, "&#FEEB00Pagina Anterior",
                        List.of("&8ʙᴏᴛᴏɴ ɪɴᴛᴇʀᴀᴄᴛɪᴠᴏ", "", " &7Ir a la pagina &f" + page + "&8/&7" + totalPages, "", "&#FEEB00▶ Clic para retroceder"), false);
                prevPane.setAmount(Math.min(64, page));
                inv.setItem(48, prevPane);
            }
            if (page < totalPages - 1) {
                int nextPageNum = page + 2;
                ItemStack nextPane = buildItem(Material.BLACK_STAINED_GLASS_PANE, "&#FEEB00Pagina Siguiente",
                        List.of("&8ʙᴏᴛᴏɴ ɪɴᴛᴇʀᴀᴄᴛɪᴠᴏ", "", " &7Ir a la pagina &f" + nextPageNum + "&8/&7" + totalPages, "", "&#FEEB00▶ Clic para avanzar"), false);
                nextPane.setAmount(Math.min(64, nextPageNum));
                inv.setItem(50, nextPane);
            }
        }

        if (entries.isEmpty() && category != MenuCategory.CHAT_FORMATS) {
            String emptyName = cfg.getString(category, "empty-catalog.name", "&c✖ Sin cosmeticos");
            List<String> emptyLore = new ArrayList<>(cfg.getStringList(category, "empty-catalog.lore",
                    List.of("&7No tienes cosmeticos disponibles", "&7en esta vista por ahora.", "", "&eConsigue cosmeticos en &f&ntienda.thundermc.es")));
            if (!showAll) {
                String hint = cfg.getString(category, "empty-catalog.hint-show-all", "&8(Usa el Catalejo ↗ para ver todos)");
                if (!hint.isEmpty()) emptyLore.add(hint);
            }
            entries.add(new SlotEntry(22, buildItem(Material.BARRIER, emptyName, emptyLore, false)));
        }

        return entries;
    }

    private ItemStack buildTagItem(Tag tag, boolean unlocked, boolean selected) {
        String preview = tag.getTagFormat().replace("{COLOR}", tag.getDefaultColor());
        String template = plugin.getMenuConfigManager().getString(MenuCategory.TAGS, "lore-states.preview-line", "&7Vista previa: &f{preview} &fJugador");
        String previewLine = template.replace("{preview}", preview);
        List<String> lore = buildStandardLore(MenuCategory.TAGS, tag.getQuality(), tag.getDescription(), unlocked, selected, previewLine);
        String title = "&7✎ &fEtiqueta &8▶ " + tag.getQuality().getNameColor() + ColorUtil.stripAll(tag.getDisplayName());
        return buildItem(unlocked ? Material.NAME_TAG : Material.IRON_BARS, title, lore, selected);
    }

    private ItemStack buildGlowItem(AuraModel aura, boolean unlocked, boolean selected) {
        List<String> lore = buildStandardLore(MenuCategory.GLOWS, aura.getQuality(), aura.getDescription(), unlocked, selected, null);
        String title = "&7✎ &fGlow &8▶ " + aura.getQuality().getNameColor() + ColorUtil.stripAll(aura.getDisplayName());
        if (!unlocked) {
            return buildItem(Material.IRON_BARS, title, lore, false);
        }
        ItemStack potion = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) potion.getItemMeta();
        if (meta != null) {
            meta.setColor(aura.getPotionColor());
            meta.displayName(ColorUtil.parseItemComponent(title));
            meta.lore(toLoreComponents(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            if (selected) {
                meta.setEnchantmentGlintOverride(true);
            }
            potion.setItemMeta(meta);
        }
        return potion;
    }

    private ItemStack buildAuraParticleItem(AuraParticleModel aura, boolean unlocked, boolean selected) {
        List<String> lore = buildStandardLore(MenuCategory.AURAS, aura.getQuality(), aura.getDescription(), unlocked, selected, null);
        String title = "&7✎ &fAura &8▶ " + aura.getQuality().getNameColor() + ColorUtil.stripAll(aura.getDisplayName());
        if (!unlocked) {
            return buildItem(Material.IRON_BARS, title, lore, false);
        }
        ItemStack star = new ItemStack(Material.FIREWORK_STAR);
        if (star.getItemMeta() instanceof FireworkEffectMeta meta) {
            meta.setEffect(FireworkEffect.builder().withColor(aura.getDustColor()).build());
            meta.displayName(ColorUtil.parseItemComponent(title));
            meta.lore(toLoreComponents(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            if (selected) {
                meta.setEnchantmentGlintOverride(true);
            }
            star.setItemMeta(meta);
        }
        return star;
    }

    private ItemStack buildPetItem(Player player, PetModel pet, boolean unlocked, boolean selected) {
        CosmeticQuality quality = CosmeticQuality.fromString(pet.getQuality().name());
        List<String> lore = buildStandardLore(MenuCategory.MINIATURES, quality, pet.getDescription(), unlocked, selected, null);
        String title = "&7✎ &fMiniatura &8▶ " + quality.getNameColor() + ColorUtil.stripAll(pet.getName());
        if (!unlocked) {
            return buildItem(Material.IRON_BARS, title, lore, false);
        }
        ItemStack head = HeadUtil.createCustomHead(pet.getHeadTexture(), player);
        ItemMeta meta = head.getItemMeta();
        if (meta != null) {
            meta.displayName(ColorUtil.parseItemComponent(title));
            meta.lore(toLoreComponents(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            if (selected) {
                meta.setEnchantmentGlintOverride(true);
            }
            head.setItemMeta(meta);
        }
        return head;
    }

    private ItemStack buildNickColorItem(ChatColorFormat fmt, boolean unlocked, boolean selected) {
        String code = fmt.getColorCode();
        String previewSample;
        if (code.startsWith("<gradient:")) {
            previewSample = code + "TuNombre</gradient>";
        } else if (code.startsWith("<rainbow>")) {
            previewSample = "<rainbow>TuNombre</rainbow>";
        } else {
            previewSample = code + "TuNombre";
        }
        String template = plugin.getMenuConfigManager().getString(MenuCategory.NICKCOLOR, "lore-states.preview-line", "&7Vista previa: {preview}");
        String previewLine = template.replace("{preview}", previewSample);
        List<String> lore = buildStandardLore(MenuCategory.NICKCOLOR, fmt.getQuality(), fmt.getDescription(), unlocked, selected, previewLine);
        String title = "&7✎ &fNickcolor &8▶ " + fmt.getQuality().getNameColor() + ColorUtil.stripAll(fmt.getDisplayName());
        return buildItem(unlocked ? fmt.getWoolMaterial() : Material.IRON_BARS, title, lore, selected);
    }

    private ItemStack buildChatColorItem(ChatColorFormat fmt, boolean unlocked, boolean selected) {
        String code = fmt.getColorCode();
        String previewSample;
        if (code.startsWith("<gradient:")) {
            previewSample = code + "Ejemplo de mensaje</gradient>";
        } else if (code.startsWith("<rainbow>")) {
            previewSample = "<rainbow>Ejemplo de mensaje</rainbow>";
        } else if (code.contains("<shadow:")) {
            previewSample = code + "Ejemplo de mensaje</shadow></white>";
        } else {
            previewSample = code + "Ejemplo de mensaje";
        }
        String template = plugin.getMenuConfigManager().getString(MenuCategory.CHATCOLOR, "lore-states.preview-line", "&7Vista previa: {preview}");
        String previewLine = template.replace("{preview}", previewSample);
        List<String> lore = buildStandardLore(MenuCategory.CHATCOLOR, fmt.getQuality(), fmt.getDescription(), unlocked, selected, previewLine);
        String title = "&7✎ &fChatcolor &8▶ " + fmt.getQuality().getNameColor() + ColorUtil.stripAll(fmt.getDisplayName());
        return buildItem(unlocked ? fmt.getWoolMaterial() : Material.IRON_BARS, title, lore, selected);
    }

    private ItemStack buildTrailItem(TrailModel trail, boolean unlocked, boolean selected) {
        List<String> lore = buildStandardLore(MenuCategory.TRAILS, trail.getQuality(), trail.getDescription(), unlocked, selected, null);
        String title = "&7✎ &fTrail &8▶ " + trail.getQuality().getNameColor() + ColorUtil.stripAll(trail.getDisplayName());
        if (!unlocked) {
            return buildItem(Material.IRON_BARS, title, lore, false);
        }
        ItemStack star = new ItemStack(Material.FIREWORK_STAR);
        if (star.getItemMeta() instanceof FireworkEffectMeta meta) {
            meta.setEffect(FireworkEffect.builder().withColor(trail.getDustColor()).build());
            meta.displayName(ColorUtil.parseItemComponent(title));
            meta.lore(toLoreComponents(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            if (selected) {
                meta.setEnchantmentGlintOverride(true);
            }
            star.setItemMeta(meta);
        }
        return star;
    }

    private ItemStack buildJoinMessageItem(Player player, JoinMessageModel msg, boolean unlocked, boolean selected) {
        String preview = msg.getMessageFormat().replace("{player}", player.getName());
        String template = plugin.getMenuConfigManager().getString(MenuCategory.JOIN_MESSAGES, "lore-states.preview-line", "&7Vista previa: {preview}");
        String previewLine = template.replace("{preview}", preview);
        List<String> lore = buildStandardLore(MenuCategory.JOIN_MESSAGES, msg.getQuality(), msg.getDescription(), unlocked, selected, previewLine);
        String title = "&7✎ &fMensaje &8▶ " + msg.getQuality().getNameColor() + ColorUtil.stripAll(msg.getDisplayName());
        return buildItem(unlocked ? Material.PAPER : Material.IRON_BARS, title, lore, selected);
    }

    private List<String> buildStandardLore(MenuCategory category, CosmeticQuality quality, List<String> description,
                                           boolean unlocked, boolean selected, String extraPreviewLine) {
        MenuConfigManager cfg = plugin.getMenuConfigManager();
        List<String> lore = new ArrayList<>();
        lore.add("&8Cosmetico");
        lore.add("");
        int count = 0;
        for (String line : description) {
            if (count >= 2) break;
            if (count == 0) {
                lore.add(" &8&l| " + line);
            } else {
                lore.add(" " + line);
            }
            count++;
        }
        if (extraPreviewLine != null && !extraPreviewLine.isEmpty()) {
            lore.add(" " + extraPreviewLine);
        }
        lore.add("");
        lore.add(quality.getCanonTag());
        lore.add("");
        if (selected) {
            lore.add(" " + cfg.getString(category, "lore-states.selected", "&a✔ Seleccionado"));
        } else if (unlocked) {
            lore.add(" " + cfg.getString(category, "lore-states.unlocked", "&#FEEB00▶ Click: Seleccionar"));
        } else {
            lore.add(" " + cfg.getString(category, "lore-states.locked", "&c🔒 Bloqueado"));
        }
        return lore;
    }

    private ItemStack buildNoEquippedBarrier(MenuCategory category) {
        MenuConfigManager cfg = plugin.getMenuConfigManager();
        String name = cfg.getString(category, "header-empty.name", "&cSin cosmetico equipado");
        List<String> lore = cfg.getStringList(category, "header-empty.lore",
                List.of("&8ɪɴꜰᴏʀᴍᴀᴄɪᴏɴ", "", " &7No tienes ningun", " &7cosmetico activo", ""));
        return buildItem(Material.STRUCTURE_VOID, name, lore, false);
    }

    private boolean shouldPlayIntroAnimation(UUID uuid) {
        long now = System.currentTimeMillis();
        Long last = lastIntroAnimationMs.get(uuid);
        if (last != null && (now - last) < INTRO_ANIMATION_COOLDOWN_MS) {
            return false;
        }
        lastIntroAnimationMs.put(uuid, now);
        return true;
    }

    private ItemStack buildTagCategoryFilterButton(String activeFilter) {
        List<String> categories = plugin.getTagManager().getAvailableCategories();
        List<String> lore = new ArrayList<>();
        lore.add("&8ʙᴏᴛᴏɴ ɪɴᴛᴇʀᴀᴄᴛɪᴠᴏ");
        lore.add("");
        lore.add(" &7Filtra las etiquetas por");
        lore.add(" &7su categoria tematica.");
        lore.add("");
        lore.add(" &8ᴄᴀᴛᴇɢᴏʀɪᴀꜱ");
        for (String cat : categories) {
            if (cat.equalsIgnoreCase(activeFilter)) {
                lore.add(" &#FEEB00● " + cat);
            } else {
                lore.add(" &7● " + cat);
            }
        }
        lore.add("");
        lore.add("&#FEEB00▶ Clic: Siguiente | Der: Anterior");
        return buildItem(Material.COMPARATOR, "&#FEEB00Filtrar Etiquetas", lore, false);
    }

    private ItemStack buildStoreButton(MenuCategory category) {
        MenuConfigManager cfg = plugin.getMenuConfigManager();
        String name = cfg.getString(category, "navbar.store.name", "&#59E91F&lTienda Oficial");
        List<String> lore = cfg.getStringList(category, "navbar.store.lore",
                List.of("&7Desbloquea etiquetas, auras,", "&7miniaturas y colores exclusivos.", "", "&e▶ Clic para ver enlace de tienda"));
        return buildItem(Material.EMERALD, name, lore, false);
    }

    private ItemStack buildBrushButton(MenuCategory category) {
        MenuConfigManager cfg = plugin.getMenuConfigManager();
        String catName = cfg.getCategoryDisplayName(category);
        String name = cfg.getString(category, "navbar.clear.name", "&#FEEB00&lLimpiar Cosmeticos").replace("{category}", catName);
        List<String> rawLore = cfg.getStringList(category, "navbar.clear.lore",
                List.of("&7Retira todos los cosmeticos que", "&7llevas equipados actualmente.", "", "&e▶ Clic para limpiar"));
        List<String> lore = replaceAll(rawLore, "{category}", catName);
        return buildItem(Material.BRUSH, name, lore, false);
    }

    private ItemStack buildCompassButton(MenuCategory category) {
        MenuConfigManager cfg = plugin.getMenuConfigManager();
        MenuCategory next = category.nextCategory();
        String curName = cfg.getCategoryDisplayName(category);
        String nextName = cfg.getCategoryDisplayName(next);
        String name = cfg.getString(category, "navbar.compass.name", "&#1DC8FF&lCambiar Categoria");
        List<String> rawLore = cfg.getStringList(category, "navbar.compass.lore",
                List.of("&7Actual: &f{current}", "&7Siguiente: &#FEEB00{next}", "", "&e▶ Clic para cambiar"));
        List<String> lore = new ArrayList<>(rawLore.size());
        for (String line : rawLore) {
            lore.add(line.replace("{current}", curName).replace("{next}", nextName));
        }
        return buildItem(Material.COMPASS, name, lore, false);
    }

    private ItemStack buildSpyglassButton(MenuCategory category, boolean showAll) {
        MenuConfigManager cfg = plugin.getMenuConfigManager();
        String state = showAll
                ? cfg.getString(category, "navbar.spyglass.state-all", "&#00FC00Mostrando todos")
                : cfg.getString(category, "navbar.spyglass.state-unlocked", "&7Solo desbloqueados");
        String name = cfg.getString(category, "navbar.spyglass.name", "&#34B0F3Catalogo Completo");
        String loreKey = showAll ? "navbar.spyglass.lore-all" : "navbar.spyglass.lore";
        List<String> rawLore = cfg.getStringList(category, loreKey,
                cfg.getStringList(category, "navbar.spyglass.lore",
                        List.of("&8ʙᴏᴛᴏɴ ɪɴᴛᴇʀᴀᴄᴛɪᴠᴏ", "", "&7Alterna entre tu coleccion y", "&7todos los cosmeticos.", "", "&a▶ Clic para alternar")));
        return buildItem(Material.SPYGLASS, name, replaceAll(rawLore, "{state}", state), showAll);
    }

    private List<String> replaceAll(List<String> lines, String token, String value) {
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(line.replace(token, value));
        }
        return out;
    }

    private ItemStack makePane(Material mat) {
        ItemStack pane = new ItemStack(mat);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            meta.setHideTooltip(true);
            pane.setItemMeta(meta);
        }
        return pane;
    }

    private ItemStack buildItem(Material mat, String name, List<String> lore, boolean glint) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(ColorUtil.parseItemComponent(name));
            meta.lore(toLoreComponents(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            if (glint) {
                meta.setEnchantmentGlintOverride(true);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<Component> toLoreComponents(List<String> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(ColorUtil.parseItemComponent(line));
        }
        return out;
    }

    private record SlotEntry(int slot, ItemStack item) {}
    private record CosmeticItemEntry(String id, ItemStack item) {}
}
