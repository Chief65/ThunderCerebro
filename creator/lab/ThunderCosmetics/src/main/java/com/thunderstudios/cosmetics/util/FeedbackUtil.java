package com.thunderstudios.cosmetics.util;

import net.kyori.adventure.text.Component;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * Feedback unificado (Chat + ActionBar + Sonido) sin tildes para compatibilidad de fuente.
 */
public final class FeedbackUtil {

    private static final String PREFIX = "&#FEEB00&lCOSMETICOS &8» ";

    private FeedbackUtil() {}

    public static void sendEquip(Player player, String categoryName, String cosmeticDisplay) {
        Component chatMsg = ColorUtil.parseComponent(PREFIX + "&aHas equipado " + categoryName + ": &f" + cosmeticDisplay);
        Component actionBar = ColorUtil.parseComponent("&#00FC00✔ &f" + cosmeticDisplay + " &7equipado");
        player.sendMessage(chatMsg);
        player.sendActionBar(actionBar);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.35f);
    }

    public static void sendUnequip(Player player, String categoryName) {
        Component chatMsg = ColorUtil.parseComponent(PREFIX + "&eHas limpiado tu cosmetico de &f" + categoryName + "&e.");
        Component actionBar = ColorUtil.parseComponent("&e✖ Cosmetico de &f" + categoryName + " &eretirado");
        player.sendMessage(chatMsg);
        player.sendActionBar(actionBar);
        player.playSound(player.getLocation(), Sound.ITEM_BRUSH_BRUSHING_GENERIC, 0.8f, 1.15f);
    }

    public static void sendUnequipAll(Player player) {
        Component chatMsg = ColorUtil.parseComponent(PREFIX + "&eHas limpiado &ftodos &etus cosmeticos equipados.");
        Component actionBar = ColorUtil.parseComponent("&e✖ Todos los cosmeticos retirados");
        player.sendMessage(chatMsg);
        player.sendActionBar(actionBar);
        player.playSound(player.getLocation(), Sound.ITEM_BRUSH_BRUSHING_GENERIC, 0.9f, 1.0f);
    }

    public static void sendToggleFormat(Player player, String formatName, boolean enabled) {
        String state = enabled ? "&#00FC00activado" : "&c✖ desactivado";
        Component chatMsg = ColorUtil.parseComponent(PREFIX + "&7Formato &f" + formatName + " " + state + "&7.");
        Component actionBar = ColorUtil.parseComponent("&7Formato &f" + formatName + " " + state);
        player.sendMessage(chatMsg);
        player.sendActionBar(actionBar);
        player.playSound(player.getLocation(), enabled ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.UI_BUTTON_CLICK, 0.7f, enabled ? 1.4f : 0.9f);
    }

    public static void sendLocked(Player player, String cosmeticDisplay) {
        player.sendMessage(ColorUtil.parseComponent(PREFIX + "&cNo tienes desbloqueado &f" + cosmeticDisplay + "&c. Consiguelo en &e&ntienda.thundermc.es"));
        player.sendActionBar(ColorUtil.parseComponent("&c🔒 Cosmetico bloqueado"));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }
}
