package com.thunderstudios.cosmetics.gui;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.modules.aura.AuraParticleModel;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorFormat;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatFormatOption;
import com.thunderstudios.cosmetics.modules.glow.AuraModel;
import com.thunderstudios.cosmetics.modules.joinmessage.JoinMessageModel;
import com.thunderstudios.cosmetics.modules.pet.PetModel;
import com.thunderstudios.cosmetics.modules.tag.Tag;
import com.thunderstudios.cosmetics.modules.trail.TrailModel;
import com.thunderstudios.cosmetics.util.ColorUtil;
import com.thunderstudios.cosmetics.util.FeedbackUtil;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

public class CosmeticsMenuListener implements Listener {

    private final ThunderCosmeticsPlugin plugin;

    public CosmeticsMenuListener(ThunderCosmeticsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CosmeticsMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CosmeticsMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory topInv = event.getInventory();
        if (event.getClickedInventory() != topInv) {
            return;
        }

        if (!holder.checkAndUpdateCooldown(System.currentTimeMillis(), 150L)) {
            return;
        }

        int slot = event.getRawSlot();
        MenuCategory category = holder.getCategory();

        // Slot 4: Desequipar cosmetico actual de esta categoria
        if (slot == 4 && category != MenuCategory.CHAT_FORMATS) {
            if (hasEquippedInCategory(player, category)) {
                handleClearCategory(player, category, topInv, holder);
            }
            return;
        }

        // Navbar
        if (slot == 45) {
            player.closeInventory();
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            var msg = ColorUtil.parseComponent("&#59E91F&lTIENDA &8» &7Visita nuestra tienda oficial: &#FEEB00&nhttps://tienda.thundermc.es")
                    .clickEvent(ClickEvent.openUrl("https://tienda.thundermc.es"));
            player.sendMessage(msg);
            return;
        }
        if (slot == 46) {
            handleClearAll(player, topInv, holder);
            return;
        }
        if (slot == 48 && holder.getPage() > 0) {
            holder.setPage(holder.getPage() - 1);
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 0.95f);
            plugin.getMenuManager().refreshMenu(player, topInv, holder);
            return;
        }
        if (slot == 49) {
            plugin.getMenuManager().openMenu(player, category.nextCategory(), holder.isShowAll(), true);
            return;
        }
        if (slot == 50 && holder.getPage() < holder.getTotalPages() - 1) {
            holder.setPage(holder.getPage() + 1);
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.15f);
            plugin.getMenuManager().refreshMenu(player, topInv, holder);
            return;
        }
        if (slot == 51) {
            if (category == MenuCategory.CHATCOLOR || category == MenuCategory.CHAT_FORMATS) {
                plugin.getMenuManager().openMenu(player, MenuCategory.CHAT_SHADOWS, holder.isShowAll(), true);
                return;
            }
            if (category == MenuCategory.CHAT_SHADOWS) {
                plugin.getMenuManager().openMenu(player, MenuCategory.CHATCOLOR, holder.isShowAll(), true);
                return;
            }
        }
        if (slot == 52) {
            if (category == MenuCategory.TAGS) {
                var categories = plugin.getTagManager().getAvailableCategories();
                if (!categories.isEmpty()) {
                    int currentIdx = 0;
                    for (int i = 0; i < categories.size(); i++) {
                        if (categories.get(i).equalsIgnoreCase(holder.getTagCategoryFilter())) {
                            currentIdx = i;
                            break;
                        }
                    }
                    int step = event.isRightClick() ? -1 : 1;
                    int nextIdx = Math.floorMod(currentIdx + step, categories.size());
                    holder.setTagCategoryFilter(categories.get(nextIdx));
                    holder.setPage(0);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                }
                return;
            }
            if (category == MenuCategory.CHATCOLOR || category == MenuCategory.CHAT_SHADOWS) {
                plugin.getMenuManager().openMenu(player, MenuCategory.CHAT_FORMATS, holder.isShowAll(), true);
                return;
            }
            if (category == MenuCategory.CHAT_FORMATS) {
                plugin.getMenuManager().openMenu(player, MenuCategory.CHATCOLOR, holder.isShowAll(), true);
                return;
            }
        }
        if (slot == 53) {
            holder.setShowAll(!holder.isShowAll());
            holder.setPage(0);
            player.playSound(player.getLocation(), Sound.ITEM_SPYGLASS_USE, 0.8f, 1.15f);
            plugin.getMenuManager().refreshMenu(player, topInv, holder);
            return;
        }

        // Contenido dinamico
        String mappedId = holder.getMappedId(slot);
        if (mappedId == null) {
            return;
        }

        switch (category) {
            case TAGS -> {
                Tag tag = plugin.getTagManager().getTag(mappedId);
                if (tag == null) return;
                if (plugin.getTagManager().equipTag(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Etiqueta", tag.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, tag.getDisplayName());
                }
            }
            case GLOWS -> {
                AuraModel glow = plugin.getGlowManager().getAura(mappedId);
                if (glow == null) return;
                if (plugin.getGlowManager().applyGlow(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Glow", glow.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else if (plugin.getGlowManager().isWorldDisabled(player.getWorld().getName())) {
                    player.sendMessage(ColorUtil.parseComponent("&cLos glows estan desactivados en este mundo."));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
                } else {
                    FeedbackUtil.sendLocked(player, glow.getDisplayName());
                }
            }
            case AURAS -> {
                AuraParticleModel aura = plugin.getAuraParticleManager().getAura(mappedId);
                if (aura == null) return;
                if (plugin.getAuraParticleManager().equipAura(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Aura", aura.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, aura.getDisplayName());
                }
            }
            case MINIATURES -> {
                PetModel pet = plugin.getPetManager().getPet(mappedId);
                if (pet == null) return;
                if (plugin.getPetManager().summonPet(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Miniatura", pet.getName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, pet.getName());
                }
            }
            case NICKCOLOR -> {
                ChatColorFormat fmt = plugin.getNickColorManager().getFormat(mappedId);
                if (fmt == null) return;
                if (plugin.getNickColorManager().equipColor(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Color de Nick", fmt.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, fmt.getDisplayName());
                }
            }
            case CHATCOLOR -> {
                ChatColorFormat fmt = plugin.getChatColorManager().getFormat(mappedId);
                if (fmt == null) return;
                if (plugin.getChatColorManager().equipColor(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Color de Chat", fmt.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, fmt.getDisplayName());
                }
            }
            case CHAT_SHADOWS -> {
                ChatColorFormat fmt = plugin.getChatColorManager().getFormat(mappedId);
                if (fmt == null) return;
                if (plugin.getChatColorManager().equipShadow(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Sombra de Chat", fmt.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, fmt.getDisplayName());
                }
            }
            case CHAT_FORMATS -> {
                ChatFormatOption opt = ChatFormatOption.valueOf(mappedId);
                if (!plugin.getChatColorManager().hasFormatPermission(player, opt)) {
                    FeedbackUtil.sendLocked(player, opt.getDisplayName());
                    return;
                }
                boolean enabled = plugin.getChatColorManager().toggleTextFormat(player, opt);
                FeedbackUtil.sendToggleFormat(player, opt.getDisplayName(), enabled);
                plugin.getMenuManager().refreshMenu(player, topInv, holder);
            }
            case TRAILS -> {
                TrailModel trail = plugin.getTrailManager().getTrail(mappedId);
                if (trail == null) return;
                if (plugin.getTrailManager().equipTrail(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Trail", trail.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, trail.getDisplayName());
                }
            }
            case JOIN_MESSAGES -> {
                JoinMessageModel msg = plugin.getJoinMessageManager().getMessage(mappedId);
                if (msg == null) return;
                if (plugin.getJoinMessageManager().equipMessage(player, mappedId)) {
                    FeedbackUtil.sendEquip(player, "Mensaje de Entrada", msg.getDisplayName());
                    plugin.getMenuManager().refreshMenu(player, topInv, holder);
                } else {
                    FeedbackUtil.sendLocked(player, msg.getDisplayName());
                }
            }
        }
    }

    private boolean hasEquippedInCategory(Player player, MenuCategory category) {
        var uuid = player.getUniqueId();
        return switch (category) {
            case TAGS -> plugin.getTagManager().getActiveTagId(uuid) != null;
            case GLOWS -> plugin.getGlowManager().getActiveGlow(uuid) != null;
            case AURAS -> plugin.getAuraParticleManager().getActiveAuraId(uuid) != null;
            case MINIATURES -> plugin.getPetManager().getActivePetId(uuid) != null;
            case NICKCOLOR -> plugin.getNickColorManager().getActiveColorKey(uuid) != null;
            case CHATCOLOR -> plugin.getChatColorManager().getActiveColorKey(uuid) != null;
            case CHAT_SHADOWS -> plugin.getChatColorManager().getActiveShadowKey(uuid) != null;
            case TRAILS -> plugin.getTrailManager().getActiveTrailId(uuid) != null;
            case JOIN_MESSAGES -> plugin.getJoinMessageManager().getActiveMessageId(uuid) != null;
            case CHAT_FORMATS -> false;
        };
    }

    private void handleClearCategory(Player player, MenuCategory category, Inventory inv, CosmeticsMenuHolder holder) {
        switch (category) {
            case TAGS -> plugin.getTagManager().clearTag(player);
            case GLOWS -> plugin.getGlowManager().removeGlow(player);
            case AURAS -> plugin.getAuraParticleManager().clearAura(player);
            case MINIATURES -> plugin.getPetManager().despawnAndClear(player);
            case NICKCOLOR -> plugin.getNickColorManager().clearColor(player);
            case CHATCOLOR -> plugin.getChatColorManager().clearColor(player);
            case CHAT_SHADOWS -> plugin.getChatColorManager().clearShadow(player);
            case TRAILS -> plugin.getTrailManager().clearTrail(player);
            case JOIN_MESSAGES -> plugin.getJoinMessageManager().clearMessage(player);
            case CHAT_FORMATS -> plugin.getChatColorManager().clearTextFormats(player);
        }
        FeedbackUtil.sendUnequip(player, category.getTitleName());
        plugin.getMenuManager().refreshMenu(player, inv, holder);
    }

    private void handleClearAll(Player player, Inventory inv, CosmeticsMenuHolder holder) {
        java.util.UUID uuid = player.getUniqueId();
        plugin.getTagManager().removePlayer(uuid);
        plugin.getGlowManager().cleanupOnQuit(player);
        plugin.getGlowManager().registerOnlinePlayer(player);
        plugin.getAuraParticleManager().removePlayer(uuid);
        plugin.getPetManager().despawnPet(uuid);
        plugin.getNickColorManager().removePlayer(uuid);
        plugin.getChatColorManager().removePlayer(uuid);
        plugin.getTrailManager().removePlayer(uuid);
        plugin.getJoinMessageManager().removePlayer(uuid);

        com.thunderstudios.cosmetics.model.PlayerCosmetics profile = plugin.getCosmeticsManager().getProfile(uuid);
        if (profile != null) {
            profile.setActiveTag(null);
            profile.setActiveGlowColor(null);
            profile.setActiveAuraId(null);
            profile.setActivePetId(null);
            profile.setActiveNickColor(null);
            profile.setActiveChatColor(null);
            profile.setActiveChatShadow(null);
            profile.clearChatFormats();
            profile.setActiveTrailId(null);
            profile.setActiveJoinMessageId(null);
            plugin.getDatabaseManager().savePlayerAsync(profile);
        }

        FeedbackUtil.sendUnequipAll(player);
        plugin.getMenuManager().refreshMenu(player, inv, holder);
    }
}
