package com.thunderstudios.koth.bossbar;

import com.thunderstudios.koth.util.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public class KothBossBar {

    private BossBar bossBar;
    private boolean active = false;

    public void show() {
        if (bossBar == null) {
            Component title = TextUtil.parseComponent("&a&l⚔ KOTH ACTIVO &8| &7Esperando contendientes...");
            bossBar = BossBar.bossBar(title, 0.0f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bossBar);
        }
        active = true;
    }

    public void update(String kothName, int remainingTotalSeconds, Player capper, int capturedSeconds, int requiredSeconds, boolean contested) {
        if (!active || bossBar == null) return;

        int mins = remainingTotalSeconds / 60;
        int secs = remainingTotalSeconds % 60;
        String timeStr = String.format("%02d:%02d", mins, secs);

        String title;
        float progress;
        BossBar.Color barColor;

        if (capper != null) {
            progress = Math.min(1.0f, (float) capturedSeconds / (float) requiredSeconds);
            if (contested) {
                barColor = BossBar.Color.YELLOW;
                title = "&#FF8B2D⚔ &lKOTH: ¡DISPUTADO! &8| &f&l" + capper.getName() + " &8[" + capturedSeconds + "/" + requiredSeconds + "s] &8| &f⏳ " + timeStr;
            } else {
                barColor = BossBar.Color.RED;
                title = "&#FF1B1B⚔ &lKOTH: &f&l" + capper.getName().toUpperCase() + " &7dominando &8[&#59E91F" + capturedSeconds + "&8/&#59E91F" + requiredSeconds + "s&8] &8| &f⏳ " + timeStr;
            }
        } else {
            progress = 0.0f;
            barColor = BossBar.Color.GREEN;
            title = "&a&l⚔ KOTH: &f&l" + kothName + " &8| &aSin Capturar &8| &f⏳ " + timeStr;
        }

        bossBar.name(TextUtil.parseComponent(title));
        bossBar.progress(progress);
        bossBar.color(barColor);

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bossBar);
        }
    }

    public void hide() {
        if (bossBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(bossBar);
            }
            bossBar = null;
        }
        active = false;
    }

    public boolean isActive() {
        return active;
    }
}
