package com.thunderstudios.cosmetics.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

public class CosmeticsMenuHolder implements InventoryHolder {

    private Inventory inventory;
    private final MenuCategory category;
    private boolean showAll;
    private int page = 0;
    private int totalPages = 1;
    private final Map<Integer, String> slotToId = new HashMap<>();
    private long lastClickMs = 0L;
    private String tagCategoryFilter = "Todas";

    public CosmeticsMenuHolder(MenuCategory category, boolean showAll) {
        this(category, showAll, 0);
    }

    public CosmeticsMenuHolder(MenuCategory category, boolean showAll, int page) {
        this.category = category;
        this.showAll = showAll;
        this.page = Math.max(0, page);
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public MenuCategory getCategory() {
        return category;
    }

    public boolean isShowAll() {
        return showAll;
    }

    public void setShowAll(boolean showAll) {
        this.showAll = showAll;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = Math.max(0, page);
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = Math.max(1, totalPages);
    }

    public void clearSlots() {
        slotToId.clear();
    }

    public void mapSlot(int slot, String id) {
        slotToId.put(slot, id);
    }

    public String getMappedId(int slot) {
        return slotToId.get(slot);
    }

    public boolean checkAndUpdateCooldown(long nowMs, long cooldownMs) {
        if (nowMs - lastClickMs < cooldownMs) {
            return false;
        }
        lastClickMs = nowMs;
        return true;
    }

    public String getTagCategoryFilter() {
        return tagCategoryFilter;
    }

    public void setTagCategoryFilter(String tagCategoryFilter) {
        this.tagCategoryFilter = (tagCategoryFilter != null && !tagCategoryFilter.isBlank()) ? tagCategoryFilter : "Todas";
    }
}
