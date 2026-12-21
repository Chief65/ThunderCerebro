package com.thunderstudios.halloweencore.cinematic;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.BedrockCompat;
import com.thunderstudios.halloweencore.util.ColorUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class DragonNpcManager {

    private static final List<String> INTRO_LINES = List.of(
            "&#FEEB00&lDragonmil65 &8▶ &f¡Ayuda, por favor rescátame!",
            "&#FEEB00&lDragonmil65 &8▶ &fEstaba en una cita con una pelinegra 10/10...",
            "&#FEEB00&lDragonmil65 &8▶ &f...y de repente aparecí encerrado aquí.",
            "&#FEEB00&lDragonmil65 &8▶ &fEra verdad: ¡todas las Valerias son malas!",
            "&#FEEB00&lDragonmil65 &8▶ &fSe me han caído los caramelos de Halloween.",
            "&#FEEB00&lDragonmil65 &8▶ &e¡Recógelos todos y te recompensaré a lo grande!"
    );

    private static final List<String> IDLE_COMPLAINTS = List.of(
            "&#FEEB00&lDragonmil65 &8▶ &fLlevo horas mirando estos barrotes... sácame ya.",
            "&#FEEB00&lDragonmil65 &8▶ &fTengo la espalda destrozada de este suelo frío.",
            "&#FEEB00&lDragonmil65 &8▶ &fQué incómodo es esto, ni una almohada me dejaron.",
            "&#FEEB00&lDragonmil65 &8▶ &fMe muero de hambre... y perdí todos mis caramelos.",
            "&#FEEB00&lDragonmil65 &8▶ &fCada ruido pienso que vuelve Valeria. Qué miedo.",
            "&#FEEB00&lDragonmil65 &8▶ &fEstoy agotado y sin energía... qué cansancio.",
            "&#FEEB00&lDragonmil65 &8▶ &fTenía planes hoy y mírame aquí, encerrado.",
            "&#FEEB00&lDragonmil65 &8▶ &fMis piernas ni me responden... necesito salir.",
            "&#FEEB00&lDragonmil65 &8▶ &fSin esos caramelos me va a dar algo aquí dentro.",
            "&#FEEB00&lDragonmil65 &8▶ &fDe una cita 10/10 a esta celda húmeda...",
            "&#FEEB00&lDragonmil65 &8▶ &fQué mentirosas son... te sonríen y te encierran.",
            "&#FEEB00&lDragonmil65 &8▶ &fPrometen el cielo y te acaban rompiendo en mil.",
            "&#FEEB00&lDragonmil65 &8▶ &fNo te fíes de ninguna, hacen más daño que un Boss.",
            "&#FEEB00&lDragonmil65 &8▶ &fMe mintió en toda la cara... así acabé aquí.",
            "&#FEEB00&lDragonmil65 &8▶ &fSu traición duele más que dormir en estas piedras."
    );

    private final ThunderHalloweenCorePlugin plugin;
    private final Map<UUID, BukkitTask> activeTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> lastComplaintIdx = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final NamespacedKey toastKey;
    private Component headPrefixCache;

    public DragonNpcManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.toastKey = new NamespacedKey(plugin, "hansel_y_gretell_toast");
        registerToastAdvancement();
    }

    @SuppressWarnings("deprecation")
    private void registerToastAdvancement() {
        try {
            if (Bukkit.getAdvancement(toastKey) != null) {
                return;
            }
            String json = """
                    {
                      "display": {
                        "icon": {
                          "id": "minecraft:pumpkin_pie"
                        },
                        "title": {
                          "text": "Hansel y Gretell",
                          "color": "gold",
                          "bold": true
                        },
                        "description": {
                          "text": "Encuentra todos los caramelos",
                          "color": "yellow"
                        },
                        "frame": "task",
                        "show_toast": true,
                        "announce_to_chat": false,
                        "hidden": true
                      },
                      "criteria": {
                        "trigger": {
                          "trigger": "minecraft:impossible"
                        }
                      }
                    }
                    """;
            Bukkit.getUnsafe().loadAdvancement(toastKey, json);
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo registrar el toast Hansel y Gretell: " + t.getMessage());
        }
    }

    public void handleInteract(Player player) {
        if (player == null || !player.isOnline()) return;

        UUID uuid = player.getUniqueId();
        if (activeTasks.containsKey(uuid)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < cooldownUntil.getOrDefault(uuid, 0L)) {
            return;
        }
        cooldownUntil.put(uuid, now + 5000L);

        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());

        if (!stats.dragonIntroSeen) {
            stats.dragonIntroSeen = true;
            db.savePlayerAsync(stats);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_HURT, 0.7f, 0.8f);
            playDialogueSequence(player, INTRO_LINES, true);
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.78f);
            int lastIdx = lastComplaintIdx.getOrDefault(player.getUniqueId(), -1);
            int nextIdx = ThreadLocalRandom.current().nextInt(IDLE_COMPLAINTS.size());
            if (IDLE_COMPLAINTS.size() > 1 && nextIdx == lastIdx) {
                nextIdx = (nextIdx + 1) % IDLE_COMPLAINTS.size();
            }
            lastComplaintIdx.put(player.getUniqueId(), nextIdx);
            playDialogueSequence(player, List.of(IDLE_COMPLAINTS.get(nextIdx)), false);
        }
    }

    public void playCompletionDialogue(Player player) {
        if (player == null || !player.isOnline()) return;
        UUID uuid = player.getUniqueId();
        BukkitTask prev = activeTasks.remove(uuid);
        if (prev != null) {
            prev.cancel();
        }
        playDialogueSequence(player, List.of(
                "&#FEEB00&lDragonmil65 &8▶ &a¡Gracias por encontrar mis caramelos!",
                "&#FEEB00&lDragonmil65 &8▶ &eToma este regalo por tu ayuda."
        ), false);
    }

    private void playDialogueSequence(Player player, List<String> lines, boolean sendToastAtEnd) {
        boolean isBedrock = BedrockCompat.isBedrock(player);
        Component headPrefix = isBedrock ? Component.empty() : getHeadPrefix();
        UUID uuid = player.getUniqueId();

        BukkitTask task = new BukkitRunnable() {
            int lineIdx = 0;
            int tickInLine = 0;
            String coloredLine = ColorUtil.color(BedrockCompat.adaptFor(player, lines.get(0)));
            int visibleLen = ColorUtil.countVisibleChars(coloredLine);

            @Override
            public void run() {
                if (!player.isOnline()) {
                    activeTasks.remove(uuid);
                    cancel();
                    return;
                }

                int typeTicks = Math.max(12, (int) Math.ceil(visibleLen / 2.0));
                int holdTicks = 40; // 2 segundos completos tras terminar la frase

                if (tickInLine < typeTicks) {
                    int revealed = Math.min(visibleLen, (int) Math.ceil(((double) (tickInLine + 1) / typeTicks) * visibleLen));
                    String slice = ColorUtil.typewriterSlice(coloredLine, revealed);
                    String cursorChar = isBedrock ? "|" : "▌";
                    String cursor = (tickInLine % 4 < 2) ? " &7" + cursorChar : " &8" + cursorChar;
                    player.sendActionBar(headPrefix.append(ColorUtil.component(slice + cursor)));
                    if (tickInLine % 2 == 0) {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.35f, 1.3f);
                    }
                } else {
                    player.sendActionBar(headPrefix.append(ColorUtil.component(coloredLine)));
                }

                tickInLine++;
                if (tickInLine >= typeTicks + holdTicks) {
                    lineIdx++;
                    if (lineIdx >= lines.size()) {
                        activeTasks.remove(uuid);
                        cooldownUntil.put(uuid, System.currentTimeMillis() + 5000L);
                        if (sendToastAtEnd) {
                            showCandyToast(player);
                        }
                        cancel();
                        return;
                    }
                    tickInLine = 0;
                    coloredLine = ColorUtil.color(BedrockCompat.adaptFor(player, lines.get(lineIdx)));
                    visibleLen = ColorUtil.countVisibleChars(coloredLine);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);

        activeTasks.put(uuid, task);
    }

    private void showCandyToast(Player player) {
        if (BedrockCompat.isBedrock(player)) {
            BedrockCompat.sendTitle(player, "&6&lHansel y Gretell", "&eEncuentra todos los caramelos!", 200, 2600, 400);
            BedrockCompat.sendMessage(player, "&6&l[Mision] &eHansel y Gretell: &fEncuentra todos los caramelos.");
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
            return;
        }
        try {
            Advancement adv = Bukkit.getAdvancement(toastKey);
            if (adv == null) {
                registerToastAdvancement();
                adv = Bukkit.getAdvancement(toastKey);
            }
            if (adv != null) {
                AdvancementProgress prog = player.getAdvancementProgress(adv);
                prog.awardCriteria("trigger");
                Advancement finalAdv = adv;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        player.getAdvancementProgress(finalAdv).revokeCriteria("trigger");
                    }
                }, 5L);
            }
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.85f, 1.15f);
        } catch (Throwable t) {
            plugin.getLogger().warning("Error mostrando toast Hansel y Gretell: " + t.getMessage());
        }
    }

    private Component getHeadPrefix() {
        if (headPrefixCache != null) {
            return headPrefixCache;
        }
        try {
            Class<?> objContentsCls = Class.forName("net.kyori.adventure.text.object.ObjectContents");
            Object builder = objContentsCls.getMethod("playerHead").invoke(null);
            Class<?> builderCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$Builder");
            builderCls.getMethod("name", String.class).invoke(builder, "Dragonmil65");
            Object headContents = builderCls.getMethod("build").invoke(builder);
            Class<?> ocInterface = Class.forName("net.kyori.adventure.text.object.ObjectContents");
            Component headComp = (Component) Component.class.getMethod("object", ocInterface).invoke(null, headContents);
            headPrefixCache = headComp.append(Component.text(" "));
            return headPrefixCache;
        } catch (Throwable ignored) {
            headPrefixCache = Component.empty();
            return headPrefixCache;
        }
    }
}
