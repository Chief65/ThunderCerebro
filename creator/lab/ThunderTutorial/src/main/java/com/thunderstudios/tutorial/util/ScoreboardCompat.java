package com.thunderstudios.tutorial.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Oculta y restaura la Scoreboard de TAB v5.x mediante reflexión sin dependencia en compile-time.
 */
public final class ScoreboardCompat {

    private ScoreboardCompat() {}

    public static void setVisible(Player player, boolean visible) {
        if (player == null || !player.isOnline()) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("TAB")) return;
        try {
            Class<?> apiCls = Class.forName("me.neznamy.tab.api.TabAPI");
            Object api = apiCls.getMethod("getInstance").invoke(null);
            if (api == null) return;
            Object tabPlayer = apiCls.getMethod("getPlayer", java.util.UUID.class).invoke(api, player.getUniqueId());
            Object sbMgr = apiCls.getMethod("getScoreboardManager").invoke(api);
            if (tabPlayer != null && sbMgr != null) {
                Class<?> tabPlayerCls = Class.forName("me.neznamy.tab.api.TabPlayer");
                sbMgr.getClass().getMethod("setScoreboardVisible", tabPlayerCls, boolean.class, boolean.class)
                        .invoke(sbMgr, tabPlayer, visible, false);
            }
        } catch (Throwable ignored) {
        }
    }
}
