package com.thunderstudios.tutorial.progression;

import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.DialogueLine;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.PigMood;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.ValyrExpression;
import com.thunderstudios.tutorial.storage.PlayerProgressStore.Stage;
import com.thunderstudios.tutorial.util.ColorUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guía Early-Game en el Refugio Thunder:
 * Valyr se comunica con Oinks expresivos y el jugador traduce/responde.
 */
public class RefugeGuideManager {

    private final ThunderTutorialPlugin plugin;
    private final Map<UUID, BossBar> activeBars = new ConcurrentHashMap<>();

    public RefugeGuideManager(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
    }

    public void arriveAtRefuge(Player player) {
        if (player == null || !player.isOnline()) return;

        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.REFUGE_ARRIVAL);
        com.thunderstudios.tutorial.util.ScoreboardCompat.setVisible(player, true);
        Location refugeSpawn = plugin.loadLocation("locations.refuge.spawn", player.getLocation());
        player.teleport(refugeSpawn);
        player.playSound(refugeSpawn, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.0f);

        List<DialogueLine> arrival = List.of(
                DialogueLine.valyr("Oink... oink.", ValyrExpression.SCARED, PigMood.SAD_CRY, 24),
                DialogueLine.player("¿El mal arrasó con casi todo? ¿Solo quedan pocos campamentos?", 42),
                DialogueLine.valyr("¡Oink, oink! ¡OINK!", ValyrExpression.EPIC, PigMood.PROUD_CHAT, 26),
                DialogueLine.player("Tienes razón, Valyr. Es hora de convertirme en una Leyenda real.", 44)
        );

        plugin.getDialogueManager().playSequence(player, arrival, () -> {
            if (player.isOnline()) advanceToMine(player);
        });
    }

    public void advanceToMine(Player player) {
        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.REFUGE_MINE);
        showGuideBar(player, "&#FEEB00Misión &8» &fVe a la &eMina &fy consigue tus primeros minerales");
        plugin.getDialogueManager().playValyrAndPlayer(
                player,
                "¡Oink, oink!", ValyrExpression.NORMAL, PigMood.HAPPY,
                "Primero a la mina a por materiales y luego a la forja. ¡Entendido!"
        );
    }

    public void triggerForgeNoMoney(Player player) {
        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.REFUGE_FORGE_MONEY);
        showGuideBar(player, "&#FEEB00Misión &8» &fConsigue un &eTrabajo &fo haz &eMisiones &fpara ganar monedas");
        plugin.getDialogueManager().playValyrAndPlayer(
                player,
                "Oink, oink...", ValyrExpression.SARCASTIC, PigMood.PROUD_CHAT,
                "Cierto, estoy sin monedas... tocará conseguir un trabajo o hacer misiones."
        );
    }

    public void triggerForgeLevel2Done(Player player) {
        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.REFUGE_PORTAL);
        showGuideBar(player, "&#FEEB00Misión &8» &fAcércate al &ePortal de Incursiones &fcon Valyr");
        plugin.getDialogueManager().playValyrAndPlayer(
                player,
                "¡Oink, oink! ¡OINK!", ValyrExpression.EPIC, PigMood.HAPPY,
                "¡Equipo Nivel 2 forjado! Vamos hacia el Portal de Incursiones."
        );
    }

    public void triggerPortalBriefing(Player player) {
        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.COMPLETED);
        clearGuideBar(player);
        plugin.getDialogueManager().playSequence(player, List.of(
                DialogueLine.valyr("Oink, oink.", ValyrExpression.NORMAL, PigMood.PROUD_CHAT, 22),
                DialogueLine.player("Así que aquí puedo mejorar hasta equipo Épico...", 38),
                DialogueLine.valyr("¡Oink, oink, OINK!", ValyrExpression.EPIC, PigMood.HAPPY, 26),
                DialogueLine.player("Y con suficiente Honor de Héroe... ¡a la Incursión de Temporada por equipo Divino!", 48)
        ), () -> {
            if (player.isOnline()) {
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
            }
        });
    }

    public void showGuideBar(Player player, String text) {
        BossBar bar = activeBars.computeIfAbsent(player.getUniqueId(), id ->
                BossBar.bossBar(ColorUtil.component(text), 1.0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS)
        );
        bar.name(ColorUtil.component(text));
        player.showBossBar(bar);
    }

    public void clearGuideBar(Player player) {
        BossBar bar = activeBars.remove(player.getUniqueId());
        if (bar != null && player.isOnline()) player.hideBossBar(bar);
    }

    public void shutdownAll() {
        for (UUID id : activeBars.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) clearGuideBar(p);
        }
        activeBars.clear();
    }
}
