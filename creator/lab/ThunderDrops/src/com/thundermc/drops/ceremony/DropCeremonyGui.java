package com.thundermc.drops.ceremony;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
import com.thundermc.drops.model.DropTier;
import com.thundermc.drops.model.PendingDrop;
import com.thundermc.drops.model.PlayerDropData;
import com.thundermc.drops.util.TextUtil;
import com.thundermc.drops.util.TotemEffectUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ceremonia 100% 2D animada en inventario de 54 slots (6x9) para Java y Bedrock.
 * - Soporta Lootboxes Estándar (4 toques) y Lootbox de Jefes (3 niveles de mejora).
 * - Cofre Lootbox gigante 3x3 (Iconic Chest con glow cromático animado) centrado en slot 22.
 * - Al toque final cambia a Iconic Chest Open con explosión radial y revelación del premio.
 * - En premios MÍTICA, DIVINA y JEFES NIVEL III dispara animación de Tótem con Iconic Chest Open
 *   + marco celebratorio dinámico en el propio menú.
 */
public class DropCeremonyGui implements Listener {

    private static final int ORB_CENTER = 22;
    private static final int[] STAGE_SURROUND = {12, 13, 14, 21, 23, 30, 31, 32};
    private static final int[] STAGE_CORNERS = {12, 14, 30, 32};
    private static final int[] STAGE_SIDES = {13, 21, 23, 31};

    private static final int[] INNER_RING = {
            2, 3, 4, 5, 6,
            15, 24, 33,
            42, 41, 40, 39, 38,
            29, 20, 11
    };
    private static final int[] INNER_CORNERS = {2, 6, 42, 38};

    private static final int[] WAVE_LAYER_2 = {1, 10, 19, 28, 37, 7, 16, 25, 34, 43};
    private static final int[] WAVE_LAYER_3 = {0, 9, 18, 27, 36, 8, 17, 26, 35, 44};

    // Nodos inferiores de progreso (4 nodos para normal, 3 nodos para Jefes)
    private static final int[] TAP_NODES_4 = {47, 48, 50, 51};
    private static final int[] TAP_NODES_3 = {47, 48, 50};
    private static final int SLOT_INFO_LEFT = 45;
    private static final int SLOT_BACK = 47;
    private static final int SLOT_CENTER_BADGE = 49;
    private static final int SLOT_OPEN_NEXT = 51;
    private static final int SLOT_VAULT_COUNTER = 53;

    private static final long TAP_DEBOUNCE_MS = 180L;

    private enum Phase {
        IDLE,
        TAP_IMPACT,
        UPGRADE_FLASH,
        EXPLODING,
        REVEALED
    }

    private enum OrbPose {
        NORMAL,
        HIT,
        POP,
        BURST,
        BURST_PEAK
    }

    private final ThunderDropsPlugin plugin;
    private final Map<UUID, CeremonyHolder> activeSessions = new ConcurrentHashMap<>();
    private final Map<Material, ItemStack> paneCache = new ConcurrentHashMap<>();

    private final ItemStack darkPane = TextUtil.makeItem(null, Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), 1, false);
    private final ItemStack dimPane = TextUtil.makeItem(null, Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), 1, false);
    private final ItemStack whiteFlashPane = TextUtil.makeItem(null, Material.WHITE_STAINED_GLASS_PANE, " ", List.of(), 1, false);
    private final ItemStack yellowFlashPane = TextUtil.makeItem(null, Material.YELLOW_STAINED_GLASS_PANE, " ", List.of(), 1, false);

    public DropCeremonyGui(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isInCeremony(UUID uuid) {
        return activeSessions.containsKey(uuid);
    }

    public void openCeremony(Player player, PendingDrop pending) {
        if (player == null || !player.isOnline() || pending == null) return;

        CeremonyHolder prev = activeSessions.remove(player.getUniqueId());
        if (prev != null) {
            prev.setTransitioning(true);
            prev.cancelTask();
        }

        boolean bedrock = TextUtil.isBedrockPlayer(player);
        CeremonyHolder holder = new CeremonyHolder(player.getUniqueId(), pending, bedrock);
        String rawTitle = pending.sourceTier().isBoss()
                ? "&0&l|&r &0Lootbox Jefes » &83 Niveles"
                : "&0&l|&r &0Lootbox » &8" + pending.totalTaps() + " Toques";
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.legacy(rawTitle));
        holder.setInventory(inv);

        activeSessions.put(player.getUniqueId(), holder);
        renderFullBase(inv, holder, player);

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.65f,
                pending.sourceTier().isBoss() ? 0.95f : 1.35f);

        startSessionTicker(player, holder);
    }

    private int[] tapNodesFor(PendingDrop pending) {
        return pending.totalTaps() == 3 ? TAP_NODES_3 : TAP_NODES_4;
    }

    private void startSessionTicker(Player player, CeremonyHolder holder) {
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || activeSessions.get(holder.getUuid()) != holder) {
                holder.cancelTask();
                return;
            }
            tickAnimation(player, holder);
        }, 2L, 2L);
        holder.setTask(task);
    }

    private void tickAnimation(Player player, CeremonyHolder holder) {
        Inventory inv = holder.getInventory();
        holder.incrementGlobalFrame();

        switch (holder.getPhase()) {
            case IDLE -> tickIdleOrbit(inv, holder);
            case TAP_IMPACT -> tickTapImpact(inv, holder, player);
            case UPGRADE_FLASH -> tickUpgradeFlash(inv, holder, player);
            case EXPLODING -> tickExploding(inv, holder, player);
            case REVEALED -> tickRevealedShimmer(inv, holder);
        }
    }

    private void tickIdleOrbit(Inventory inv, CeremonyHolder holder) {
        DropRarity rarity = holder.getVisualRarity();
        int len = INNER_RING.length;
        int prevHead = holder.getOrbitPos();
        int nextHead = (prevHead + 1) % len;
        holder.setOrbitPos(nextHead);

        int prevTail = (prevHead + len / 2) % len;
        int nextTail = (nextHead + len / 2) % len;
        int prevTrail1 = (prevHead + len - 1) % len;
        int prevTrail2 = (prevTail + len - 1) % len;

        inv.setItem(INNER_RING[prevTrail1], darkPane);
        inv.setItem(INNER_RING[prevTrail2], darkPane);

        ItemStack primary = paneFor(rarity.getPrimaryGlass());
        ItemStack secondary = paneFor(rarity.getSecondaryGlass());
        inv.setItem(INNER_RING[prevHead], secondary);
        inv.setItem(INNER_RING[prevTail], secondary);
        inv.setItem(INNER_RING[nextHead], primary);
        inv.setItem(INNER_RING[nextTail], primary);

        int totalTaps = holder.getPending().totalTaps();
        int[] nodes = tapNodesFor(holder.getPending());
        if (holder.getTapCount() == totalTaps - 1 && holder.getGlobalFrame() % 2 == 0) {
            boolean bright = (holder.getGlobalFrame() / 2) % 2 == 0;
            inv.setItem(nodes[totalTaps - 1], TextUtil.makeItem(
                    bright ? rarity.getIaOpenChestId() : null,
                    bright ? Material.CHEST : Material.YELLOW_STAINED_GLASS_PANE,
                    bright ? "&6&l✦ ¡ÚLTIMO TOQUE!" : "&e&l✦ ¡CLICK EN LA LOOTBOX!",
                    List.of("&7Haz click en el cofre central para abrir."),
                    1,
                    false
            ));
        }
    }

    private void tickTapImpact(Inventory inv, CeremonyHolder holder, Player player) {
        int step = holder.advancePhaseStep();
        DropRarity rarity = holder.getVisualRarity();
        ItemStack primary = paneFor(rarity.getPrimaryGlass());
        ItemStack secondary = paneFor(rarity.getSecondaryGlass());

        if (step == 0) {
            renderOrbStage(inv, holder, rarity, OrbPose.HIT);
            fillSlots(inv, INNER_RING, whiteFlashPane);
        } else if (step == 1) {
            renderOrbStage(inv, holder, rarity, OrbPose.POP);
            fillSlots(inv, INNER_RING, primary);
            fillSlots(inv, WAVE_LAYER_2, primary);
        } else if (step == 2) {
            renderOrbStage(inv, holder, rarity, OrbPose.NORMAL);
            fillSlots(inv, INNER_RING, secondary);
            fillSlots(inv, WAVE_LAYER_2, secondary);
            fillSlots(inv, WAVE_LAYER_3, primary);
        } else {
            fillSlots(inv, WAVE_LAYER_2, darkPane);
            fillSlots(inv, WAVE_LAYER_3, darkPane);
            fillSlots(inv, INNER_RING, darkPane);
            renderBottomBarInProgress(inv, holder, player);
            holder.setPhase(Phase.IDLE);
            tickIdleOrbit(inv, holder);
        }
    }

    private void tickUpgradeFlash(Inventory inv, CeremonyHolder holder, Player player) {
        int step = holder.advancePhaseStep();
        DropRarity oldRar = holder.getPrevRarity();
        DropRarity newRar = holder.getVisualRarity();
        ItemStack newPrimary = paneFor(newRar.getPrimaryGlass());
        ItemStack newSecondary = paneFor(newRar.getSecondaryGlass());
        ItemStack spark = TextUtil.makeItem("thunder_drops:drop_burst", Material.GLOWSTONE_DUST,
                newRar.getLegacyColor() + "&l⬆ ¡MEJORA!", List.of(), 1, false);

        if (step == 0) {
            renderOrbStage(inv, holder, oldRar, OrbPose.HIT);
            fillSlots(inv, INNER_RING, whiteFlashPane);
        } else if (step == 1) {
            renderOrbStage(inv, holder, newRar, OrbPose.POP);
            fillSlots(inv, INNER_RING, yellowFlashPane);
            fillSlots(inv, INNER_CORNERS, spark);
            fillSlots(inv, WAVE_LAYER_2, whiteFlashPane);
            playUpgradeSoundAndTitle(player, newRar);
        } else if (step == 2) {
            renderOrbStage(inv, holder, newRar, OrbPose.POP);
            fillSlots(inv, INNER_RING, newPrimary);
            fillSlots(inv, WAVE_LAYER_2, newPrimary);
            fillSlots(inv, WAVE_LAYER_3, yellowFlashPane);
            renderBottomBarInProgress(inv, holder, player);
        } else if (step == 3) {
            renderOrbStage(inv, holder, newRar, OrbPose.NORMAL);
            fillSlots(inv, INNER_RING, newSecondary);
            fillSlots(inv, WAVE_LAYER_2, newSecondary);
            fillSlots(inv, WAVE_LAYER_3, newPrimary);
        } else {
            fillSlots(inv, WAVE_LAYER_2, darkPane);
            fillSlots(inv, WAVE_LAYER_3, darkPane);
            fillSlots(inv, INNER_RING, darkPane);
            renderBottomBarInProgress(inv, holder, player);
            holder.setPhase(Phase.IDLE);
            tickIdleOrbit(inv, holder);
        }
    }

    private void tickExploding(Inventory inv, CeremonyHolder holder, Player player) {
        int step = holder.advancePhaseStep();
        DropRarity finalRar = holder.getPending().finalRarity();
        ItemStack primary = paneFor(finalRar.getPrimaryGlass());
        ItemStack secondary = paneFor(finalRar.getSecondaryGlass());
        ItemStack spark = TextUtil.makeItem("thunder_drops:drop_burst", Material.FIREWORK_STAR,
                finalRar.getLegacyColor() + "&l✦ ¡ABRIENDO!", List.of(), 1, false);

        if (step == 0) {
            renderOrbStage(inv, holder, finalRar, OrbPose.HIT);
            fillSlots(inv, INNER_RING, whiteFlashPane);
            if (holder.isUpgradedOnFinalTap()) {
                playUpgradeSoundAndTitle(player, finalRar);
            }
        } else if (step == 1) {
            renderOrbStage(inv, holder, finalRar, OrbPose.BURST);
            fillSlots(inv, INNER_RING, primary);
            fillSlots(inv, WAVE_LAYER_2, whiteFlashPane);
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.95f, 1.15f);
            player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 0.85f, 1.15f);
        } else if (step == 2) {
            renderOrbStage(inv, holder, finalRar, OrbPose.BURST_PEAK);
            fillSlots(inv, INNER_RING, secondary);
            fillSlots(inv, INNER_CORNERS, spark);
            fillSlots(inv, WAVE_LAYER_2, primary);
            fillSlots(inv, WAVE_LAYER_3, primary);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.85f, 1.28f);
        } else if (step == 3) {
            fillSlots(inv, STAGE_SURROUND, whiteFlashPane);
            inv.setItem(ORB_CENTER, spark);
            fillSlots(inv, INNER_RING, whiteFlashPane);
            fillSlots(inv, WAVE_LAYER_2, secondary);
            fillSlots(inv, WAVE_LAYER_3, darkPane);
        } else {
            deliverOnce(player, holder);
            renderRevealedScreen(inv, holder, player);
            holder.setPhase(Phase.REVEALED);

            DropReward reward = holder.getPending().reward();
            boolean isJackpot = finalRar.isJackpot();

            // En Mítica, Divina y Jefes Nivel III: animación de Tótem con Iconic Chest Open en el menú
            if (isJackpot && plugin.getDropManager().isTotemOnMythicDivineReveal()) {
                TotemEffectUtil.playCustomTotem(plugin, player, finalRar.getTotemOpenIaId());
            }

            if (finalRar == DropRarity.DIVINA || finalRar == DropRarity.BOSS_3) {
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.0f, 1.0f);
                player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.85f, 1.05f);
                player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.9f, 1.35f);
            } else if (finalRar == DropRarity.MITICA || finalRar == DropRarity.BOSS_2) {
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.95f, 1.12f);
                player.playSound(player.getLocation(), Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.65f, 1.25f);
                player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.85f, 1.25f);
            } else {
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9f, 1.35f);
            }

            player.showTitle(Title.title(
                    TextUtil.mm(finalRar.getMiniMessageTag()),
                    TextUtil.legacy("&f" + reward.displayName()),
                    Title.Times.times(Duration.ofMillis(120), Duration.ofMillis(isJackpot ? 2300 : 1800), Duration.ofMillis(380))
            ));
        }
    }

    private void tickRevealedShimmer(Inventory inv, CeremonyHolder holder) {
        if (holder.getGlobalFrame() % 2 != 0) return;
        DropRarity finalRar = holder.getPending().finalRarity();
        int len = INNER_RING.length;
        int prev = holder.getOrbitPos();
        int next = (prev + 1) % len;
        holder.setOrbitPos(next);

        int prevOpp = (prev + len / 2) % len;
        int nextOpp = (next + len / 2) % len;

        ItemStack base = paneFor(finalRar.getSecondaryGlass());
        ItemStack shine = whiteFlashPane;

        inv.setItem(INNER_RING[prev], base);
        inv.setItem(INNER_RING[prevOpp], base);
        inv.setItem(INNER_RING[next], shine);
        inv.setItem(INNER_RING[nextOpp], shine);

        if (finalRar.isJackpot()) {
            boolean alt = (holder.getGlobalFrame() / 2) % 2 == 0;
            ItemStack pulsePane = alt ? paneFor(finalRar.getPrimaryGlass()) : paneFor(finalRar.getSecondaryGlass());
            fillSlots(inv, WAVE_LAYER_2, pulsePane);
            fillSlots(inv, STAGE_SIDES, alt ? whiteFlashPane : paneFor(finalRar.getPrimaryGlass()));
        }
    }

    private void renderFullBase(Inventory inv, CeremonyHolder holder, Player player) {
        fillSlots(inv, WAVE_LAYER_3, darkPane);
        fillSlots(inv, WAVE_LAYER_2, darkPane);
        fillSlots(inv, INNER_RING, darkPane);
        for (int s = 45; s <= 53; s++) {
            inv.setItem(s, dimPane);
        }
        renderOrbStage(inv, holder, holder.getVisualRarity(), OrbPose.NORMAL);
        renderBottomBarInProgress(inv, holder, player);
        tickIdleOrbit(inv, holder);
    }

    private void renderOrbStage(Inventory inv, CeremonyHolder holder, DropRarity rarity, OrbPose pose) {
        int tap = holder.getTapCount();
        int totalTaps = holder.getPending().totalTaps();
        StringBuilder pips = new StringBuilder("&e✦ ");
        for (int i = 0; i < totalTaps; i++) {
            pips.append(i < tap ? rarity.getLegacyColor() + "● " : "&8○ ");
        }

        String chestTitle = rarity.getLegacyColor() + "&lLootbox " + rarity.getDisplayName()
                + " &8(" + tap + "/" + totalTaps + ")";
        List<String> chestLore = List.of(
                " " + rarity.getCanonicalLoreLine(),
                "",
                "&7Progreso: " + pips.toString().trim(),
                "",
                tap >= totalTaps - 1 ? "&6&l▶ ¡ÚLTIMO CLICK PARA ABRIR!" : "&e&l▶ ¡CLICK PARA MEJORAR!"
        );

        String centerIaId;
        Material centerFallback;

        if (holder.isBedrock()) {
            centerIaId = (pose == OrbPose.BURST || pose == OrbPose.BURST_PEAK)
                    ? rarity.getIaOpenChestId()
                    : rarity.getIaChestId();
            centerFallback = (pose == OrbPose.BURST || pose == OrbPose.BURST_PEAK)
                    ? Material.ENDER_CHEST
                    : Material.CHEST;
        } else {
            centerIaId = switch (pose) {
                case NORMAL -> rarity.getBigIaOrbId();
                case HIT -> rarity.getBigIaHitId();
                case POP -> rarity.getBigIaPopId();
                case BURST -> rarity.getBigIaOpenId();
                case BURST_PEAK -> rarity.getBigIaOpenPeakId();
            };
            centerFallback = Material.CHEST;
        }

        ItemStack centerItem = TextUtil.makeItem(centerIaId, centerFallback, chestTitle, chestLore, 1, false);
        inv.setItem(ORB_CENTER, centerItem);

        ItemStack surroundItem = holder.isBedrock()
                ? TextUtil.makeItem(null, rarity.getSecondaryGlass(), chestTitle, chestLore, 1, false)
                : TextUtil.makeItem("thunder_drops:transparent_slot", Material.LIGHT_GRAY_STAINED_GLASS_PANE, chestTitle, chestLore, 1, false);
        for (int slot : STAGE_SURROUND) {
            inv.setItem(slot, surroundItem);
        }
    }

    private void renderBottomBarInProgress(Inventory inv, CeremonyHolder holder, Player player) {
        DropRarity rarity = holder.getVisualRarity();
        int tap = holder.getTapCount();
        int totalTaps = holder.getPending().totalTaps();
        boolean isBoss = holder.getPending().sourceTier().isBoss();
        int[] nodes = tapNodesFor(holder.getPending());

        for (int s = 45; s <= 53; s++) {
            inv.setItem(s, dimPane);
        }

        inv.setItem(SLOT_INFO_LEFT, TextUtil.makeItem(
                null,
                Material.BOOK,
                isBoss ? "&6Lootbox de Jefes" : "&7Apertura Lootbox",
                isBoss
                        ? List.of(
                                "&7Haz click en el cofre central",
                                "&e3 veces &7para subir hasta Nivel III.",
                                "",
                                "&8• &#FF6A1ANv. I &8→ &#E61C5DNv. II &8→ &#FFB800Nv. III"
                        )
                        : List.of(
                                "&7Haz click en la Lootbox central",
                                "&e4 veces &7para revelar tu premio.",
                                "",
                                "&8• Cada toque puede mejorar la calidad."
                        ),
                1,
                false
        ));

        for (int i = 0; i < totalTaps; i++) {
            boolean filled = i < tap;
            boolean isFinalNext = (i == totalTaps - 1 && tap == totalTaps - 1);
            String stepLabel = isBoss ? ("Nivel " + (i + 1) + "/3") : ("Toque " + (i + 1) + "/4");

            if (filled) {
                DropRarity stepRar = holder.getPending().tapSteps()[i + 1];
                inv.setItem(nodes[i], TextUtil.makeItem(
                        null,
                        stepRar.getPrimaryGlass(),
                        stepRar.getLegacyColor() + "&l● " + stepLabel,
                        List.of(" " + stepRar.getCanonicalLoreLine()),
                        1,
                        false
                ));
            } else if (isFinalNext) {
                inv.setItem(nodes[i], TextUtil.makeItem(
                        rarity.getIaOpenChestId(),
                        Material.CHEST,
                        "&6&l✦ ¡ÚLTIMO TOQUE!",
                        List.of("&7Click en el cofre central para abrir."),
                        1,
                        false
                ));
            } else {
                inv.setItem(nodes[i], TextUtil.makeItem(
                        null,
                        Material.GRAY_STAINED_GLASS_PANE,
                        "&8○ " + stepLabel,
                        List.of("&7Pendiente"),
                        1,
                        false
                ));
            }
        }

        inv.setItem(SLOT_CENTER_BADGE, TextUtil.makeItem(
                rarity.getIaChestId(),
                Material.CHEST,
                rarity.getLegacyColor() + "&l" + (isBoss ? "Nivel Actual: " : "Calidad Actual: ") + rarity.getDisplayName(),
                List.of(
                        " " + rarity.getCanonicalLoreLine(),
                        "",
                        "&7Progreso: &f" + tap + "&8/" + totalTaps
                ),
                1,
                false
        ));

        DropTier srcTier = holder.getPending().sourceTier();
        int sameLeft = plugin.getDropManager().getPlayerData(player.getUniqueId()).getCount(srcTier);
        int allLeft = plugin.getDropManager().getPlayerData(player.getUniqueId()).getTotalDrops();
        int queued = plugin.getCeremonyManager().getQueuedCount(player.getUniqueId());
        int rem = sameLeft + queued;
        inv.setItem(SLOT_VAULT_COUNTER, TextUtil.makeItem(
                rem > 0 ? srcTier.getSmallIaId() : "thunder_drops:lootbox_empty",
                Material.CHEST,
                "&e✦ Restantes (" + srcTier.getDisplayName() + "): &f" + rem,
                List.of(
                        "&7De este tipo: &a" + sameLeft,
                        "&7Total en Bóveda: &f" + allLeft,
                        queued > 0 ? "&7En cola inmediata: &e" + queued : "&8Sin cola inmediata"
                ),
                Math.max(1, Math.min(99, rem)),
                false
        ));
    }

    private void renderRevealedScreen(Inventory inv, CeremonyHolder holder, Player player) {
        DropRarity finalRar = holder.getPending().finalRarity();
        DropReward reward = holder.getPending().reward();
        DropTier srcTier = holder.getPending().sourceTier();
        boolean isJackpot = finalRar.isJackpot();

        ItemStack primary = paneFor(finalRar.getPrimaryGlass());
        ItemStack secondary = paneFor(finalRar.getSecondaryGlass());

        ItemStack cornerAccent = isJackpot
                ? TextUtil.makeItem(finalRar.getIaOpenChestId(), Material.CHEST,
                        finalRar.getLegacyColor() + "&l✦ ¡PREMIO " + finalRar.getDisplayName().toUpperCase() + "!",
                        List.of(" " + finalRar.getCanonicalLoreLine()), 1, false)
                : TextUtil.makeItem("thunder_drops:drop_burst", Material.GLOWSTONE_DUST,
                        finalRar.getLegacyColor() + "&l✦ " + finalRar.getDisplayName(), List.of(), 1, false);

        fillSlots(inv, WAVE_LAYER_3, isJackpot ? secondary : darkPane);
        fillSlots(inv, WAVE_LAYER_2, isJackpot ? primary : darkPane);
        fillSlots(inv, INNER_RING, secondary);
        fillSlots(inv, STAGE_SIDES, primary);
        fillSlots(inv, STAGE_CORNERS, cornerAccent);

        List<String> rewardLore = new ArrayList<>();
        rewardLore.add(" " + finalRar.getCanonicalLoreLine());
        rewardLore.add("");
        rewardLore.add("&f" + reward.displayName());
        if (!reward.lore().isEmpty()) {
            rewardLore.add("");
            rewardLore.addAll(reward.lore());
        }
        rewardLore.add("");
        rewardLore.add("&a✔ Entregado directamente a tu cuenta.");

        inv.setItem(ORB_CENTER, TextUtil.makeItem(
                reward.iaIconId(),
                reward.iconMaterial(),
                isJackpot ? (finalRar.getLegacyColor() + "&l✦ ¡PREMIO " + finalRar.getDisplayName().toUpperCase() + "! ✦") : "&a&l¡PREMIO OBTENIDO!",
                rewardLore,
                1,
                true
        ));

        for (int s = 45; s <= 53; s++) {
            inv.setItem(s, dimPane);
        }

        // Botón Volver a la Bóveda en la misma página de origen (slot 47)
        inv.setItem(SLOT_BACK, TextUtil.makeItem(
                "thunder_levels:arrow_back",
                Material.ARROW,
                "&e← Volver a Lootbox",
                List.of("&7Regresa a la Página " + srcTier.getVaultPage() + " de tu Bóveda"),
                1,
                false
        ));

        // Resumen y progreso Pity (slot 49) usando Iconic Chest Open
        PlayerDropData data = plugin.getDropManager().getPlayerData(player.getUniqueId());
        int epicTh = plugin.getDropManager().getEpicPityThreshold();
        int mythicTh = plugin.getDropManager().getMythicPityThreshold();
        inv.setItem(SLOT_CENTER_BADGE, TextUtil.makeItem(
                finalRar.getIaOpenChestId(),
                Material.CHEST,
                finalRar.getLegacyColor() + "&lResumen · " + finalRar.getDisplayName(),
                List.of(
                        " " + finalRar.getCanonicalLoreLine(),
                        "",
                        "&7Total abiertas: &f" + data.getTotalOpened(),
                        "&7Pity Épica+: &f" + data.getPityEpic() + "&8/" + epicTh,
                        "&7Pity Mítica+: &f" + data.getPityMythic() + "&8/" + mythicTh
                ),
                1,
                false
        ));

        // Botón Abrir Siguiente (slot 51): prioriza cola inmediata, luego el mismo tipo, luego cualquiera disponible
        int queued = plugin.getCeremonyManager().getQueuedCount(player.getUniqueId());
        int sameLeft = data.getCount(srcTier);
        int anyLeft = data.getTotalDrops();
        if (queued > 0) {
            inv.setItem(SLOT_OPEN_NEXT, TextUtil.makeItem(
                    srcTier.getSmallIaId(),
                    Material.CHEST,
                    "&6&l✦ Abrir Siguiente en Cola &8(x" + queued + ")",
                    List.of("&7Tienes Lootboxes esperando.", "", "&e▶ Click para abrir al instante"),
                    Math.max(1, Math.min(99, queued)),
                    false
            ));
        } else if (sameLeft > 0) {
            inv.setItem(SLOT_OPEN_NEXT, TextUtil.makeItem(
                    srcTier.getSmallIaId(),
                    Material.CHEST,
                    "&a&l✦ Abrir Otra " + srcTier.getDisplayName() + " &8(x" + sameLeft + ")",
                    List.of("&7Tienes &e" + sameLeft + " &7más de este tipo.", "", "&e▶ Click para abrir al instante"),
                    Math.max(1, Math.min(99, sameLeft)),
                    false
            ));
        } else if (anyLeft > 0) {
            DropTier nextAvail = findFirstAvailableTier(data);
            inv.setItem(SLOT_OPEN_NEXT, TextUtil.makeItem(
                    nextAvail != null ? nextAvail.getSmallIaId() : "thunder_drops:drop_super",
                    Material.CHEST,
                    "&a&l✦ Abrir " + (nextAvail != null ? nextAvail.getDisplayName() : "Otra Lootbox") + " &8(x" + anyLeft + ")",
                    List.of("&7Aún tienes &e" + anyLeft + " &7Lootboxes en tu Bóveda.", "", "&e▶ Click para abrir"),
                    Math.max(1, Math.min(99, anyLeft)),
                    false
            ));
        } else {
            inv.setItem(SLOT_OPEN_NEXT, TextUtil.makeItem(
                    "thunder_drops:lootbox_empty",
                    Material.MINECART,
                    "&7Sin más Lootboxes",
                    List.of("&8Gana más en Niveles, Trabajos, Jefes y Eventos."),
                    1,
                    false
            ));
        }
    }

    private DropTier findFirstAvailableTier(PlayerDropData data) {
        for (DropTier t : DropTier.values()) {
            if (data.getCount(t) > 0) return t;
        }
        return null;
    }

    private void playTapBuildupSound(Player player, int tap) {
        float pitch = 0.85f + (tap * 0.20f);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_HIT, SoundCategory.PLAYERS, 0.95f, pitch);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.65f, pitch + 0.1f);
    }

    private void playUpgradeSoundAndTitle(Player player, DropRarity next) {
        switch (next) {
            case RARA -> {
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.25f);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 0.9f, 1.2f);
            }
            case EPICA -> {
                player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 1.0f, 1.2f);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.4f);
            }
            case MITICA, BOSS_2 -> {
                player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.42f, 1.35f);
                player.playSound(player.getLocation(), Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.65f, 1.2f);
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85f, 1.1f);
            }
            case DIVINA, BOSS_3 -> {
                player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.95f, 1.0f);
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.0f, 1.0f);
            }
            default -> {}
        }

        player.showTitle(Title.title(
                Component.empty(),
                TextUtil.mm("<yellow><bold>⬆ ¡MEJORA!</bold></yellow> <dark_gray>→</dark_gray> " + next.getMiniMessageTag()),
                Title.Times.times(Duration.ofMillis(60), Duration.ofMillis(600), Duration.ofMillis(180))
        ));
    }

    private boolean isStageSlot(int slot) {
        if (slot == ORB_CENTER) return true;
        for (int s : STAGE_SURROUND) {
            if (s == slot) return true;
        }
        return false;
    }

    private void fillSlots(Inventory inv, int[] slots, ItemStack item) {
        for (int slot : slots) {
            inv.setItem(slot, item);
        }
    }

    private ItemStack paneFor(Material mat) {
        return paneCache.computeIfAbsent(mat, m -> TextUtil.makeItem(null, m, " ", List.of(), 1, false));
    }

    private void deliverOnce(Player player, CeremonyHolder holder) {
        if (holder.tryMarkCompleted()) {
            plugin.getDropManager().completeOpening(player, holder.getPending());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof CeremonyHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;

        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;

        if (holder.getPhase() == Phase.IDLE) {
            if (!isStageSlot(slot)) return;

            long now = System.currentTimeMillis();
            if (now - holder.getLastTapMs() < TAP_DEBOUNCE_MS) return;
            holder.setLastTapMs(now);

            int totalTaps = holder.getPending().totalTaps();
            DropRarity prev = holder.getVisualRarity();
            int nextTap = holder.incrementTap();
            DropRarity next = holder.getPending().tapSteps()[Math.min(totalTaps, nextTap)];
            boolean upgraded = next.getIndex() > prev.getIndex();

            holder.setPrevRarity(prev);
            holder.setVisualRarity(next);

            playTapBuildupSound(player, nextTap);
            if (nextTap < totalTaps) {
                if (upgraded) {
                    holder.setPhase(Phase.UPGRADE_FLASH);
                } else {
                    holder.setPhase(Phase.TAP_IMPACT);
                }
                tickAnimation(player, holder);
            } else {
                holder.setUpgradedOnFinalTap(upgraded);
                holder.setPhase(Phase.EXPLODING);
                tickAnimation(player, holder);
            }
        } else if (holder.getPhase() == Phase.REVEALED) {
            DropTier srcTier = holder.getPending().sourceTier();
            if (slot == SLOT_BACK) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                holder.setTransitioning(true);
                holder.cancelTask();
                activeSessions.remove(player.getUniqueId(), holder);
                plugin.getDropsGui().openVault(player, srcTier.getVaultPage());
            } else if (slot == SLOT_OPEN_NEXT) {
                int queued = plugin.getCeremonyManager().getQueuedCount(player.getUniqueId());
                PlayerDropData data = plugin.getDropManager().getPlayerData(player.getUniqueId());
                if (queued <= 0 && data.getTotalDrops() <= 0) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
                    return;
                }
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.75f, 1.25f);
                holder.setTransitioning(true);
                holder.cancelTask();
                activeSessions.remove(player.getUniqueId(), holder);
                if (queued > 0) {
                    plugin.getCeremonyManager().launchNextQueuedImmediate(player);
                } else if (data.getCount(srcTier) > 0) {
                    plugin.getCeremonyManager().startFromVault(player, srcTier);
                } else {
                    plugin.getCeremonyManager().startAnyFromVault(player);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof CeremonyHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof CeremonyHolder holder)) return;
        holder.cancelTask();
        activeSessions.remove(holder.getUuid(), holder);

        if (!(e.getPlayer() instanceof Player player)) return;
        if (!player.isOnline()) return;

        if (!holder.isCompleted()) {
            deliverOnce(player, holder);
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix()
                    + "&7Cerraste el menú antes de terminar; tu premio se entregó automáticamente."));
        }

        if (!holder.isTransitioning()) {
            plugin.getCeremonyManager().checkNextQueuedImmediate(player);
        }
    }

    public void handleQuit(Player player) {
        if (player == null) return;
        CeremonyHolder holder = activeSessions.remove(player.getUniqueId());
        if (holder != null) {
            holder.setTransitioning(true);
            holder.cancelTask();
        }
    }

    public void shutdown() {
        for (CeremonyHolder holder : activeSessions.values()) {
            holder.setTransitioning(true);
            holder.cancelTask();
        }
        activeSessions.clear();
    }

    public static final class CeremonyHolder implements InventoryHolder {
        private final UUID uuid;
        private final PendingDrop pending;
        private final boolean bedrock;

        private Inventory inv;
        private BukkitTask task;
        private Phase phase = Phase.IDLE;
        private int phaseStep = 0;
        private int globalFrame = 0;
        private int orbitPos = 0;
        private int tapCount = 0;
        private long lastTapMs = 0L;
        private DropRarity prevRarity;
        private DropRarity visualRarity;
        private boolean upgradedOnFinalTap = false;
        private boolean completed = false;
        private boolean transitioning = false;

        public CeremonyHolder(UUID uuid, PendingDrop pending, boolean bedrock) {
            this.uuid = uuid;
            this.pending = pending;
            this.bedrock = bedrock;
            this.prevRarity = pending.tapSteps()[0];
            this.visualRarity = pending.tapSteps()[0];
        }

        public UUID getUuid() { return uuid; }
        public PendingDrop getPending() { return pending; }
        public boolean isBedrock() { return bedrock; }
        public Phase getPhase() { return phase; }
        public void setPhase(Phase phase) {
            this.phase = phase;
            this.phaseStep = 0;
        }
        public int advancePhaseStep() { return phaseStep++; }
        public int getGlobalFrame() { return globalFrame; }
        public void incrementGlobalFrame() { globalFrame++; }
        public int getOrbitPos() { return orbitPos; }
        public void setOrbitPos(int orbitPos) { this.orbitPos = orbitPos; }
        public int getTapCount() { return tapCount; }
        public int incrementTap() { return ++tapCount; }
        public long getLastTapMs() { return lastTapMs; }
        public void setLastTapMs(long ms) { this.lastTapMs = ms; }
        public DropRarity getPrevRarity() { return prevRarity; }
        public void setPrevRarity(DropRarity r) { this.prevRarity = r; }
        public DropRarity getVisualRarity() { return visualRarity; }
        public void setVisualRarity(DropRarity r) { this.visualRarity = r; }
        public boolean isUpgradedOnFinalTap() { return upgradedOnFinalTap; }
        public void setUpgradedOnFinalTap(boolean v) { this.upgradedOnFinalTap = v; }
        public boolean isCompleted() { return completed; }
        public boolean tryMarkCompleted() {
            if (completed) return false;
            completed = true;
            return true;
        }
        public boolean isTransitioning() { return transitioning; }
        public void setTransitioning(boolean transitioning) { this.transitioning = transitioning; }
        public void setTask(BukkitTask task) { this.task = task; }
        public void cancelTask() {
            if (task != null) {
                task.cancel();
                task = null;
            }
        }
        public void setInventory(Inventory inv) { this.inv = inv; }

        @Override
        public @NotNull Inventory getInventory() { return inv; }
    }
}
