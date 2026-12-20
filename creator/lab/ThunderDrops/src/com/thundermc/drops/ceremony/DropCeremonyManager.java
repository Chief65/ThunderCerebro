package com.thundermc.drops.ceremony;

import com.thundermc.drops.ThunderDropsPlugin;
import com.thundermc.drops.model.DropRarity;
import com.thundermc.drops.model.DropReward;
import com.thundermc.drops.model.PendingDrop;
import com.thundermc.drops.model.PlayerDropData;
import com.thundermc.drops.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class DropCeremonyManager implements Listener {

    private static final long TAP_DEBOUNCE_MS = 220L;
    private static final long SESSION_TIMEOUT_MS = 45_000L;
    private static final double ORB_DISTANCE = 2.15;

    private final ThunderDropsPlugin plugin;
    private final Map<UUID, ActiveCeremony> active = new ConcurrentHashMap<>();
    // Cola de aperturas inmediatas si un jugador recibe varios drops de rareza garantizada seguidos
    private final Map<UUID, Queue<DropRarity>> immediateQueue = new ConcurrentHashMap<>();
    private BukkitTask animTask;

    private static final class ActiveCeremony {
        final UUID uuid;
        final PendingDrop pending;
        final ItemDisplay orb;
        final TextDisplay header;
        final TextDisplay prompt;
        final long startedAtMs;
        int tapCount = 0;
        long lastTapMs = 0L;
        int animTicks = 0;
        boolean revealing = false;
        boolean completed = false;
        DropRarity currentVisualRarity;

        ActiveCeremony(UUID uuid, PendingDrop pending, ItemDisplay orb, TextDisplay header, TextDisplay prompt) {
            this.uuid = uuid;
            this.pending = pending;
            this.orb = orb;
            this.header = header;
            this.prompt = prompt;
            this.startedAtMs = System.currentTimeMillis();
            this.currentVisualRarity = pending.tapSteps()[0];
        }
    }

    public DropCeremonyManager(ThunderDropsPlugin plugin) {
        this.plugin = plugin;
        startAnimationLoop();
    }

    public boolean isInCeremony(UUID uuid) {
        return active.containsKey(uuid);
    }

    /**
     * Abre 1 ThunderDrop estándar (Super) consumido de la Bóveda del jugador.
     */
    public void startFromVault(Player player) {
        if (player == null || !player.isOnline()) return;
        UUID uuid = player.getUniqueId();
        if (active.containsKey(uuid)) {
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix() + "&eYa tienes una apertura en curso. ¡Haz click para terminarla!"));
            return;
        }

        PendingDrop pending = plugin.getDropManager().beginOpeningFromVault(player);
        if (pending == null) {
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix() + "&cNo tienes ThunderDrops en tu Bóveda."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }
        launchPending(player, pending);
    }

    /**
     * Apertura INMEDIATA de un ThunderDrop de calidad garantizada (estilo Brawl Stars:
     * no se almacena en la Bóveda, se abre en el acto al reclamarlo).
     */
    public void startImmediate(Player player, DropRarity guaranteedMinRarity) {
        if (player == null || !player.isOnline()) return;
        DropRarity minRar = guaranteedMinRarity != null ? guaranteedMinRarity : DropRarity.SUPER;
        UUID uuid = player.getUniqueId();

        if (active.containsKey(uuid)) {
            immediateQueue.computeIfAbsent(uuid, k -> new ConcurrentLinkedQueue<>()).add(minRar);
            player.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix()
                    + "&e¡ThunderDrop " + minRar.getLegacyColor() + minRar.getDisplayName()
                    + " &een cola! Se abrirá automáticamente al terminar el actual."));
            return;
        }

        PendingDrop pending = plugin.getDropManager().beginImmediateOpening(player, minRar);
        launchPending(player, pending);
    }

    private void launchPending(Player player, PendingDrop pending) {
        PlayerDropData data = plugin.getDropManager().getPlayerData(player.getUniqueId());
        if (TextUtil.isBedrockPlayer(player) || data.isFastGuiMode()) {
            plugin.getCeremonyGui().openCeremony(player, pending);
            return;
        }
        player.closeInventory();
        launch3DCeremony(player, pending);
    }

    public void checkNextQueuedImmediate(Player player) {
        if (player == null || !player.isOnline()) return;
        Queue<DropRarity> q = immediateQueue.get(player.getUniqueId());
        if (q == null || q.isEmpty()) return;
        DropRarity next = q.poll();
        if (next != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !active.containsKey(player.getUniqueId())) {
                    startImmediate(player, next);
                }
            }, 6L);
        }
    }

    private void launch3DCeremony(Player player, PendingDrop pending) {
        World world = player.getWorld();
        Location baseLoc = computeOrbLocation(player);
        DropRarity startRarity = pending.tapSteps()[0];

        ItemStack orbStack = resolveRarityOrbStack(startRarity);
        ItemDisplay orb = world.spawn(baseLoc, ItemDisplay.class, id -> {
            id.setItemStack(orbStack);
            id.setBillboard(Display.Billboard.CENTER);
            id.setPersistent(false);
            id.setVisibleByDefault(false);
            id.setGlowing(true);
            id.setGlowColorOverride(startRarity.getParticleColor());
            id.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(),
                    new Vector3f(0.15f, 0.15f, 0.15f),
                    new AxisAngle4f()
            ));
        });

        TextDisplay header = world.spawn(baseLoc.clone().add(0, 0.80, 0), TextDisplay.class, td -> {
            td.text(buildHeaderComponent(startRarity, 0));
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setBackgroundColor(Color.fromARGB(135, 16, 18, 24));
            td.setPersistent(false);
            td.setVisibleByDefault(false);
        });

        TextDisplay prompt = world.spawn(baseLoc.clone().add(0, -0.68, 0), TextDisplay.class, td -> {
            td.text(buildPromptComponent(0));
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setBackgroundColor(Color.fromARGB(120, 16, 18, 24));
            td.setPersistent(false);
            td.setVisibleByDefault(false);
        });

        player.showEntity(plugin, orb);
        player.showEntity(plugin, header);
        player.showEntity(plugin, prompt);

        ActiveCeremony session = new ActiveCeremony(player.getUniqueId(), pending, orb, header, prompt);
        active.put(player.getUniqueId(), session);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!orb.isValid() || session.revealing) return;
            float s = startRarity.getOrbScale();
            orb.setInterpolationDelay(0);
            orb.setInterpolationDuration(6);
            orb.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(),
                    new Vector3f(s, s, s),
                    new AxisAngle4f()
            ));
        }, 1L);

        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.7f, 1.35f);
        spawnRingParticles(player, baseLoc, startRarity.getParticleColor(), 18, 0.65);
    }

    private void handleTap(Player player) {
        ActiveCeremony session = active.get(player.getUniqueId());
        if (session == null || session.revealing || session.completed) return;

        long now = System.currentTimeMillis();
        if (now - session.lastTapMs < TAP_DEBOUNCE_MS) return;
        session.lastTapMs = now;

        session.tapCount++;
        int tap = session.tapCount;
        DropRarity prevRarity = session.currentVisualRarity;
        DropRarity nextRarity = session.pending.tapSteps()[Math.min(4, tap)];
        boolean upgraded = nextRarity.getIndex() > prevRarity.getIndex();
        session.currentVisualRarity = nextRarity;

        Location orbLoc = session.orb.isValid() ? session.orb.getLocation() : computeOrbLocation(player);

        if (tap < 4) {
            if (upgraded) {
                session.orb.setItemStack(resolveRarityOrbStack(nextRarity));
                session.orb.setGlowColorOverride(nextRarity.getParticleColor());
                playUpgradeJuice(player, orbLoc, nextRarity);
            } else {
                playTapBuildupJuice(player, orbLoc, nextRarity, tap);
            }

            float baseScale = nextRarity.getOrbScale();
            float squash = baseScale * 0.72f;
            float pop = baseScale * (upgraded ? 1.48f : 1.24f);

            session.orb.setInterpolationDelay(0);
            session.orb.setInterpolationDuration(2);
            session.orb.setTransformation(new Transformation(
                    new Vector3f(0f, -0.06f, 0f),
                    new AxisAngle4f((tap % 2 == 0 ? 0.18f : -0.18f), 0f, 0f, 1f),
                    new Vector3f(squash * 1.15f, squash * 0.85f, squash),
                    new AxisAngle4f()
            ));

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!session.orb.isValid() || session.revealing) return;
                session.orb.setInterpolationDelay(0);
                session.orb.setInterpolationDuration(3);
                session.orb.setTransformation(new Transformation(
                        new Vector3f(0f, 0.08f, 0f),
                        new AxisAngle4f(),
                        new Vector3f(pop, pop, pop),
                        new AxisAngle4f()
                ));
            }, 2L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!session.orb.isValid() || session.revealing) return;
                session.orb.setInterpolationDelay(0);
                session.orb.setInterpolationDuration(4);
                session.orb.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(),
                        new Vector3f(baseScale, baseScale, baseScale),
                        new AxisAngle4f()
                ));
            }, 5L);

            if (session.header.isValid()) session.header.text(buildHeaderComponent(nextRarity, tap));
            if (session.prompt.isValid()) session.prompt.text(buildPromptComponent(tap));
        } else {
            session.revealing = true;
            if (upgraded) playUpgradeJuice(player, orbLoc, nextRarity);
            triggerFinalExplosionAndReveal(player, session, orbLoc, nextRarity);
        }
    }

    private void triggerFinalExplosionAndReveal(Player player, ActiveCeremony session, Location orbLoc, DropRarity finalRarity) {
        ItemStack burstStack = TextUtil.resolveIaItem("thunder_drops:drop_burst");
        if (burstStack == null) burstStack = new ItemStack(Material.GLOWSTONE_DUST);
        if (session.orb.isValid()) {
            session.orb.setItemStack(burstStack);
            session.orb.setGlowColorOverride(finalRarity.getParticleColor());
            session.orb.setInterpolationDelay(0);
            session.orb.setInterpolationDuration(5);
            session.orb.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(0.55f, 0f, 0f, 1f),
                    new Vector3f(2.15f, 2.15f, 2.15f),
                    new AxisAngle4f()
            ));
        }

        player.playSound(orbLoc, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 0.9f, 1.15f);
        player.playSound(orbLoc, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.25f);
        spawnRingParticles(player, orbLoc, finalRarity.getParticleColor(), 36, 1.15);
        player.spawnParticle(Particle.FIREWORK, orbLoc, 28, 0.35, 0.35, 0.35, 0.16);
        if (finalRarity.getIndex() >= DropRarity.EPICA.getIndex()) {
            player.spawnParticle(Particle.TOTEM_OF_UNDYING, orbLoc, 35, 0.45, 0.55, 0.45, 0.22);
        }
        if (finalRarity == DropRarity.DIVINA) {
            player.playSound(orbLoc, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.0f, 1.0f);
            player.playSound(orbLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.85f, 1.05f);
            spawnDivinePillar(player, orbLoc);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!session.completed) {
                session.completed = true;
                plugin.getDropManager().completeOpening(player, session.pending);
            }
            if (!player.isOnline()) {
                cleanupSession(session.uuid);
                return;
            }
            DropReward reward = session.pending.reward();
            ItemStack rewardIcon = TextUtil.resolveIaItem(reward.iaIconId());
            if (rewardIcon == null) rewardIcon = new ItemStack(reward.iconMaterial());

            if (session.orb.isValid()) {
                session.orb.setItemStack(rewardIcon);
                session.orb.setInterpolationDelay(0);
                session.orb.setInterpolationDuration(5);
                session.orb.setTransformation(new Transformation(
                        new Vector3f(0f, 0.05f, 0f),
                        new AxisAngle4f(),
                        new Vector3f(1.15f, 1.15f, 1.15f),
                        new AxisAngle4f()
                ));
            }
            if (session.header.isValid()) {
                session.header.text(TextUtil.legacy(finalRarity.getCanonicalLoreLine() + "\n&a&l¡PREMIO OBTENIDO!"));
            }
            if (session.prompt.isValid()) {
                session.prompt.text(TextUtil.legacy("&f" + reward.displayName()));
            }

            player.showTitle(Title.title(
                    TextUtil.mm(finalRarity.getMiniMessageTag()),
                    TextUtil.legacy("&f" + reward.displayName()),
                    Title.Times.times(Duration.ofMillis(120), Duration.ofMillis(2100), Duration.ofMillis(350))
            ));
        }, 6L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            cleanupSession(session.uuid);
            if (player.isOnline()) {
                Queue<DropRarity> q = immediateQueue.get(player.getUniqueId());
                if (q != null && !q.isEmpty()) {
                    checkNextQueuedImmediate(player);
                } else {
                    int remaining = plugin.getDropManager().getPlayerData(player.getUniqueId()).getStandardCount();
                    if (remaining > 0) {
                        player.sendActionBar(TextUtil.legacy("&e⚡ Te quedan &f" + remaining + " ThunderDrop(s) &8— &7Usa &e/drops &7para abrir otro"));
                    }
                }
            }
        }, 58L);
    }

    private void playTapBuildupJuice(Player player, Location loc, DropRarity rarity, int tap) {
        float pitch = 0.85f + (tap * 0.20f);
        player.playSound(loc, Sound.BLOCK_AMETHYST_CLUSTER_HIT, SoundCategory.PLAYERS, 0.95f, pitch);
        player.playSound(loc, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.65f, pitch + 0.1f);
        spawnRingParticles(player, loc, rarity.getParticleColor(), 14, 0.50);
        player.spawnParticle(Particle.ELECTRIC_SPARK, loc, 8, 0.25, 0.25, 0.25, 0.08);
    }

    private void playUpgradeJuice(Player player, Location loc, DropRarity next) {
        spawnRingParticles(player, loc, next.getParticleColor(), 30, 0.90);
        player.spawnParticle(Particle.ELECTRIC_SPARK, loc, 20, 0.35, 0.35, 0.35, 0.15);
        player.spawnParticle(Particle.END_ROD, loc, 12, 0.25, 0.25, 0.25, 0.08);

        switch (next) {
            case RARA -> {
                player.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.25f);
                player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 0.9f, 1.2f);
            }
            case EPICA -> {
                player.playSound(loc, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 1.0f, 1.2f);
                player.playSound(loc, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.4f);
            }
            case MITICA -> {
                player.playSound(loc, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.42f, 1.35f);
                player.playSound(loc, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.65f, 1.2f);
                player.playSound(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85f, 1.1f);
            }
            case DIVINA -> {
                player.playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.95f, 1.0f);
                player.playSound(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.0f, 1.0f);
                spawnDivinePillar(player, loc);
            }
            default -> {}
        }

        player.showTitle(Title.title(
                Component.empty(),
                TextUtil.mm("<yellow><bold>⬆ ¡MEJORA!</bold></yellow> <dark_gray>→</dark_gray> " + next.getMiniMessageTag()),
                Title.Times.times(Duration.ofMillis(60), Duration.ofMillis(650), Duration.ofMillis(200))
        ));
    }

    private void spawnRingParticles(Player player, Location center, Color color, int count, double radius) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.25f);
        for (int i = 0; i < count; i++) {
            double angle = (2.0 * Math.PI * i) / count;
            player.spawnParticle(Particle.DUST,
                    center.getX() + Math.cos(angle) * radius, center.getY(), center.getZ() + Math.sin(angle) * radius,
                    1, 0, 0, 0, 0, dust);
        }
    }

    private void spawnDivinePillar(Player player, Location center) {
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 224, 32), 1.45f);
        for (int i = 0; i < 24; i++) {
            double y = -0.8 + (i * 0.14);
            double ang = i * 0.55;
            player.spawnParticle(Particle.DUST,
                    center.getX() + Math.cos(ang) * 0.55, center.getY() + y, center.getZ() + Math.sin(ang) * 0.55,
                    1, 0, 0, 0, 0, gold);
        }
    }

    private Component buildHeaderComponent(DropRarity rarity, int tapCount) {
        StringBuilder pips = new StringBuilder("&e⚡ ");
        for (int i = 0; i < 4; i++) {
            pips.append(i < tapCount ? rarity.getLegacyColor() + "● " : "&8○ ");
        }
        return TextUtil.legacy(rarity.getCanonicalLoreLine() + "\n" + pips.toString().trim());
    }

    private Component buildPromptComponent(int tapCount) {
        if (tapCount == 3) {
            return TextUtil.legacy("&6&l✦ ¡ÚLTIMO TOQUE PARA ABRIR! &8(3/4)");
        }
        return TextUtil.legacy("&e&lCLICK IZQ / DER PARA TOCAR &8(" + tapCount + "/4)");
    }

    private ItemStack resolveRarityOrbStack(DropRarity rarity) {
        ItemStack stack = TextUtil.resolveIaItem(rarity.getIaOrbId());
        return stack != null ? stack : new ItemStack(rarity.getFallbackMaterial());
    }

    private Location computeOrbLocation(Player player) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().clone();
        dir.setY(Math.max(-0.25, Math.min(0.25, dir.getY())));
        if (dir.lengthSquared() < 0.001) {
            dir = new Vector(0, 0, 1);
        } else {
            dir.normalize();
        }
        return eye.add(dir.multiply(ORB_DISTANCE));
    }

    private void startAnimationLoop() {
        animTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (active.isEmpty()) return;
            long now = System.currentTimeMillis();
            for (ActiveCeremony s : active.values()) {
                Player p = Bukkit.getPlayer(s.uuid);
                if (p == null || !p.isOnline()) {
                    forceFinishAndCleanup(s.uuid, null);
                    continue;
                }
                if (!s.revealing && (now - s.startedAtMs) > SESSION_TIMEOUT_MS) {
                    p.sendMessage(TextUtil.legacy(plugin.getDropManager().getPrefix() + "&eApertura completada automáticamente por inactividad."));
                    forceFinishAndCleanup(s.uuid, p);
                    continue;
                }

                s.animTicks++;
                Location target = computeOrbLocation(p);
                target.add(0, Math.sin(s.animTicks * 0.22) * 0.08, 0);

                if (s.orb.isValid() && s.orb.getWorld().equals(target.getWorld())) s.orb.teleport(target);
                if (s.header.isValid() && s.header.getWorld().equals(target.getWorld())) s.header.teleport(target.clone().add(0, 0.80, 0));
                if (s.prompt.isValid() && s.prompt.getWorld().equals(target.getWorld())) s.prompt.teleport(target.clone().add(0, -0.68, 0));

                if (!s.revealing && s.animTicks % 4 == 0) {
                    Particle.DustOptions dust = new Particle.DustOptions(s.currentVisualRarity.getParticleColor(), 0.95f);
                    double ang = s.animTicks * 0.35;
                    p.spawnParticle(Particle.DUST,
                            target.getX() + Math.cos(ang) * 0.52,
                            target.getY() + Math.sin(ang * 0.5) * 0.25,
                            target.getZ() + Math.sin(ang) * 0.52,
                            1, 0, 0, 0, 0, dust);
                }
            }
        }, 1L, 1L);
    }

    private void forceFinishAndCleanup(UUID uuid, Player player) {
        ActiveCeremony s = active.remove(uuid);
        if (s == null) return;
        removeDisplays(s);
        if (!s.completed && player != null && player.isOnline()) {
            s.completed = true;
            plugin.getDropManager().completeOpening(player, s.pending);
        }
    }

    private void cleanupSession(UUID uuid) {
        ActiveCeremony s = active.remove(uuid);
        if (s != null) removeDisplays(s);
    }

    private void removeDisplays(ActiveCeremony s) {
        if (s.orb != null && s.orb.isValid()) s.orb.remove();
        if (s.header != null && s.header.isValid()) s.header.remove();
        if (s.prompt != null && s.prompt.isValid()) s.prompt.remove();
    }

    public void shutdown() {
        if (animTask != null) animTask.cancel();
        for (ActiveCeremony s : active.values()) removeDisplays(s);
        active.clear();
        immediateQueue.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (active.containsKey(p.getUniqueId())) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND || e.getHand() == null) handleTap(p);
            return;
        }

        if (e.getHand() == EquipmentSlot.HAND
                && e.getAction().name().startsWith("RIGHT_CLICK")
                && e.getItem() != null) {
            DropRarity rarity = plugin.getDropManager().readPhysicalDropRarity(e.getItem());
            if (rarity != null) {
                e.setCancelled(true);
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getAmount() > 1) {
                    hand.setAmount(hand.getAmount() - 1);
                } else {
                    p.getInventory().setItemInMainHand(null);
                }
                startImmediate(p, rarity);
            }
        }
    }

    @EventHandler
    public void onArmSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() == PlayerAnimationType.ARM_SWING && active.containsKey(e.getPlayer().getUniqueId())) {
            handleTap(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamageEntity(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && active.containsKey(p.getUniqueId())) {
            e.setCancelled(true);
            handleTap(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        cleanupSession(uuid);
        // Si tenía drops inmediatos en cola, persistirlos como pending_drops en SQLite para entregarlos al volver!
        Queue<DropRarity> q = immediateQueue.remove(uuid);
        if (q != null) {
            for (DropRarity rar : q) {
                plugin.getDropManager().beginImmediateOpening(e.getPlayer(), rar);
            }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        forceFinishAndCleanup(e.getEntity().getUniqueId(), e.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        forceFinishAndCleanup(e.getPlayer().getUniqueId(), e.getPlayer());
    }
}
