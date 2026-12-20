package com.thundermc.drops.model;

import org.bukkit.Material;

import java.util.List;

public record DropReward(
        String id,
        DropRarity rarity,
        double weight,
        RewardType type,
        String displayName,
        Material iconMaterial,
        String iaIconId,
        double moneyAmount,
        long xpAmount,
        int zafirosAmount,
        Material itemMaterial,
        int itemAmount,
        String command,
        String permissionCheck,
        double duplicateCompensationMoney,
        boolean broadcast,
        List<String> lore
) {
    public enum RewardType {
        MONEY,
        XP,
        ZAFIROS,
        ITEM,
        COMMAND
    }
}
