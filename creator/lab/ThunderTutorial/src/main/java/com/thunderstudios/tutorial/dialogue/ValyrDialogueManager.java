package com.thunderstudios.tutorial.dialogue;

import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import com.thunderstudios.tutorial.util.BedrockCompat;
import com.thunderstudios.tutorial.util.ColorUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Motor de diálogos ActionBar dual:
 * - VALYR: Sprite 2D por expresión (\uE201-\uE204) + Oinks de Minecraft modificados (tono, ritmo, susto, regaño).
 * - PLAYER: Cabeza real del jugador + traducción/respuesta sarcástica con typewriter.
 */
public class ValyrDialogueManager {

    public enum Speaker {
        VALYR,
        PLAYER
    }

    public enum ValyrExpression {
        NORMAL,
        SARCASTIC,
        SCARED,
        EPIC
    }

    public enum PigMood {
        HAPPY,
        SAD_CRY,
        SCARED_JUMP,
        PROUD_CHAT,
        ANGRY_SCOLD,
        PANIC_ALERT
    }

    public static class DialogueLine {
        public final Speaker speaker;
        public final String text;
        public final ValyrExpression expression;
        public final PigMood pigMood;
        public final int holdTicks;

        public static DialogueLine valyr(String oinkText, ValyrExpression expr, PigMood mood, int holdTicks) {
            return new DialogueLine(Speaker.VALYR, oinkText, expr, mood, holdTicks);
        }

        public static DialogueLine player(String text, int holdTicks) {
            return new DialogueLine(Speaker.PLAYER, text, ValyrExpression.NORMAL, null, holdTicks);
        }

        private DialogueLine(Speaker speaker, String text, ValyrExpression expression, PigMood pigMood, int holdTicks) {
            this.speaker = speaker;
            this.text = text;
            this.expression = expression != null ? expression : ValyrExpression.NORMAL;
            this.pigMood = pigMood != null ? pigMood : PigMood.HAPPY;
            this.holdTicks = Math.max(22, holdTicks);
        }
    }

    private final ThunderTutorialPlugin plugin;
    private final Map<UUID, BukkitTask> activeTasks = new ConcurrentHashMap<>();
    private final Map<ValyrExpression, String> spriteGlyphs = new EnumMap<>(ValyrExpression.class);

    public ValyrDialogueManager(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
        reloadSprites();
    }

    public void reloadSprites() {
        spriteGlyphs.clear();
        spriteGlyphs.put(ValyrExpression.NORMAL, plugin.getConfig().getString("sprites.normal", "\uE201"));
        spriteGlyphs.put(ValyrExpression.SARCASTIC, plugin.getConfig().getString("sprites.sarcastic", "\uE202"));
        spriteGlyphs.put(ValyrExpression.SCARED, plugin.getConfig().getString("sprites.scared", "\uE203"));
        spriteGlyphs.put(ValyrExpression.EPIC, plugin.getConfig().getString("sprites.epic", "\uE204"));
    }

    public void playSequence(Player player, List<DialogueLine> lines, Runnable onComplete) {
        if (player == null || !player.isOnline()) return;
        stopDialogue(player, false);

        if (lines == null || lines.isEmpty()) {
            if (onComplete != null) onComplete.run();
            return;
        }

        final boolean isBedrock = BedrockCompat.isBedrock(player);
        final boolean useCustomSprite = plugin.getConfig().getBoolean("sprites.enabled", true) && !isBedrock;
        final int charsPerTick = Math.max(1, plugin.getConfig().getInt("dialogue.chars-per-tick", 1));
        final Component playerHead = isBedrock ? Component.empty() : buildPlayerHeadPrefix(player);

        BukkitTask task = new BukkitRunnable() {
            int index = 0;
            int tickInPart = 0;
            String coloredMessage = "";
            int visibleLen = 0;
            Component fixedHeader = Component.empty();

            @Override
            public void run() {
                if (!player.isOnline()) {
                    activeTasks.remove(player.getUniqueId());
                    cancel();
                    return;
                }

                if (index >= lines.size()) {
                    activeTasks.remove(player.getUniqueId());
                    player.sendActionBar(Component.empty());
                    cancel();
                    if (onComplete != null) onComplete.run();
                    return;
                }

                DialogueLine line = lines.get(index);

                if (tickInPart == 0) {
                    if (line.speaker == Speaker.VALYR) {
                        Component sprite = useCustomSprite
                                ? Component.text(spriteGlyphs.getOrDefault(line.expression, "\uE201") + " ")
                                : Component.empty();
                        fixedHeader = sprite.append(ColorUtil.component("&#FEEB00&lValyr &8» "));
                        coloredMessage = ColorUtil.color("&f" + line.text);
                        playPigMood(player, line.pigMood);
                    } else {
                        fixedHeader = playerHead.append(ColorUtil.component("&#55FFFF&l" + player.getName() + " &8» "));
                        coloredMessage = ColorUtil.color("&f" + line.text.replace("%player%", player.getName()));
                        playVillagerNod(player);
                    }
                    visibleLen = ColorUtil.countVisibleChars(coloredMessage);
                }

                int typingTicks = (int) Math.ceil((double) visibleLen / (double) charsPerTick);
                int revealed = Math.min(visibleLen, (tickInPart + 1) * charsPerTick);
                boolean stillTyping = revealed < visibleLen;

                String slice = ColorUtil.typewriterSlice(coloredMessage, revealed);
                String cursor = stillTyping ? ColorUtil.color(isBedrock ? "&7|" : "&7▌") : "";
                player.sendActionBar(fixedHeader.append(ColorUtil.component(slice + cursor)));

                if (line.speaker == Speaker.PLAYER && stillTyping && tickInPart % 2 == 0) {
                    playTickSound(player);
                }

                tickInPart++;
                if (tickInPart >= typingTicks + line.holdTicks) {
                    index++;
                    tickInPart = 0;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);

        activeTasks.put(player.getUniqueId(), task);
    }

    public void playValyrAndPlayer(Player player, String oink, ValyrExpression expr, PigMood mood, String playerReply) {
        playSequence(player, List.of(
                DialogueLine.valyr(oink, expr, mood, 24),
                DialogueLine.player(playerReply, 38)
        ), null);
    }

    public void playPigMood(Player player, PigMood mood) {
        if (player == null || !player.isOnline()) return;
        switch (mood) {
            case SCARED_JUMP -> {
                player.playSound(player.getLocation(), Sound.ENTITY_PIG_DEATH, 1.0f, 1.55f);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_HURT, 0.9f, 1.65f);
                }, 6L);
            }
            case HAPPY -> {
                player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 1.0f, 1.38f);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 1.0f, 1.55f);
                }, 6L);
            }
            case SAD_CRY -> {
                player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 0.9f, 0.62f);
            }
            case PROUD_CHAT -> {
                player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 0.95f, 1.18f);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 0.95f, 1.32f);
                }, 5L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 1.0f, 1.45f);
                }, 10L);
            }
            case ANGRY_SCOLD -> {
                player.playSound(player.getLocation(), Sound.ENTITY_PIG_HURT, 1.0f, 0.85f);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 1.0f, 0.92f);
                }, 5L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_HURT, 0.95f, 0.78f);
                }, 11L);
            }
            case PANIC_ALERT -> {
                player.playSound(player.getLocation(), Sound.ENTITY_PIG_HURT, 1.0f, 1.42f);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.ENTITY_PIG_HURT, 1.0f, 1.58f);
                }, 4L);
            }
        }
    }

    public void stopDialogue(Player player, boolean clearActionBar) {
        if (player == null) return;
        BukkitTask prev = activeTasks.remove(player.getUniqueId());
        if (prev != null) prev.cancel();
        if (player.isOnline()) {
            player.stopSound(SoundCategory.VOICE);
            if (clearActionBar) player.sendActionBar(Component.empty());
        }
    }

    public void shutdownAll() {
        for (UUID uuid : new ArrayList<>(activeTasks.keySet())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) stopDialogue(p, true);
            else {
                BukkitTask t = activeTasks.remove(uuid);
                if (t != null) t.cancel();
            }
        }
    }

    private Component buildPlayerHeadPrefix(Player player) {
        try {
            Class<?> objContentsCls = Class.forName("net.kyori.adventure.text.object.ObjectContents");
            Class<?> builderCls = Class.forName("net.kyori.adventure.text.object.PlayerHeadObjectContents$Builder");
            Object builder = objContentsCls.getMethod("playerHead").invoke(null);
            builderCls.getMethod("name", String.class).invoke(builder, player.getName());
            builderCls.getMethod("hat", boolean.class).invoke(builder, true);
            Object built = builderCls.getMethod("build").invoke(builder);
            Component head = (Component) Component.class.getMethod("object", objContentsCls).invoke(null, built);
            return head.append(Component.text(" "));
        } catch (Throwable ignored) {
            return Component.empty();
        }
    }

    private void playVillagerNod(Player player) {
        float pitch = 0.96f + ThreadLocalRandom.current().nextFloat() * 0.14f;
        try {
            player.playSound(
                    net.kyori.adventure.sound.Sound.sound(
                            Key.key("minecraft:entity.villager.yes"),
                            net.kyori.adventure.sound.Sound.Source.MASTER,
                            0.85f, pitch
                    ),
                    net.kyori.adventure.sound.Sound.Emitter.self()
            );
        } catch (Throwable ignored) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.85f, pitch);
        }
    }

    private void playTickSound(Player player) {
        float jitter = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.14f;
        player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.35f, 1.75f + jitter);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.20f, 1.90f + jitter);
    }
}
