package com.thunderstudios.probe.bot;

import com.thunderstudios.probe.bot.nms.NmsBotAdapter;
import com.thunderstudios.probe.bot.nms.Paper12111BotAdapter;
import com.thunderstudios.probe.bot.nms.SyntheticBot;
import com.thunderstudios.probe.config.ProbeConfig;
import com.thunderstudios.probe.db.TelemetryDatabase;
import com.thunderstudios.probe.diagnostics.ActionProfiler;
import com.thunderstudios.probe.diagnostics.EconomyInvariantAuditor;
import com.thunderstudios.probe.diagnostics.PluginResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

/**
 * Manages synthetic player lifecycle, stress scenarios, GUI item-leak auditing,
 * concurrency bursts, and the Low-RAM / MSPT Circuit Breaker.
 */
public final class BotManager {

    private final Plugin plugin;
    private final ProbeConfig config;
    private final TelemetryDatabase db;
    private final NmsBotAdapter adapter;
    private final ActionProfiler profiler;
    private final EconomyInvariantAuditor ecoAuditor;
    private final PluginResolver resolver;
    private final LongSupplier runIdSupplier;
    private final Logger logger;

    private final Map<UUID, SyntheticBot> botsByUuid = new ConcurrentHashMap<>();
    private final Map<String, SyntheticBot> botsByName = new ConcurrentHashMap<>();
    private final AtomicInteger pendingSpawns = new AtomicInteger(0);
    private final AtomicInteger botCounter = new AtomicInteger(0);

    private volatile ScenarioType activeScenario = null;
    private volatile boolean throttled = false;
    private volatile int consecutiveMsptBreaches = 0;
    private volatile int consecutiveHeapCritical = 0;
    private volatile int peakBotsThisRun = 0;
    private volatile long scenarioEndTimeMs = 0L;
    private volatile int targetBotCount = 0;
    private volatile Location scenarioAnchor = null;

    private BukkitTask coreTickTask;
    private BukkitTask aiTask;
    private BukkitTask circuitBreakerTask;

    private Consumer<String> onCircuitBreakerAbort;
    private Runnable onScenarioNaturalComplete;

    public BotManager(Plugin plugin, ProbeConfig config, TelemetryDatabase db, NmsBotAdapter adapter,
                      ActionProfiler profiler, EconomyInvariantAuditor ecoAuditor, PluginResolver resolver,
                      LongSupplier runIdSupplier) {
        this.plugin = plugin;
        this.config = config;
        this.db = db;
        this.adapter = adapter;
        this.profiler = profiler;
        this.ecoAuditor = ecoAuditor;
        this.resolver = resolver;
        this.runIdSupplier = runIdSupplier;
        this.logger = plugin.getLogger();
    }

    public void setCallbacks(Consumer<String> onCircuitBreakerAbort, Runnable onScenarioNaturalComplete) {
        this.onCircuitBreakerAbort = onCircuitBreakerAbort;
        this.onScenarioNaturalComplete = onScenarioNaturalComplete;
    }

    public void startLoops() {
        // 1-tick NMS player keep-alive / physics tick
        coreTickTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (botsByUuid.isEmpty()) return;
            for (SyntheticBot bot : new ArrayList<>(botsByUuid.values())) {
                if (!bot.getBukkitPlayer().isOnline()) {
                    botsByUuid.remove(bot.getUuid());
                    botsByName.remove(bot.getName().toLowerCase(Locale.ROOT));
                    continue;
                }
                adapter.tickBot(bot);
            }
        }, 1L, 1L);

        // AI & Scenario driver
        int aiPeriod = config.getAiTickInterval();
        aiTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickScenarioAi, aiPeriod, aiPeriod);

        // 10-tick Low-RAM & MSPT Circuit Breaker
        circuitBreakerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::checkCircuitBreaker, 10L, 10L);
    }

    public void shutdown() {
        if (coreTickTask != null) coreTickTask.cancel();
        if (aiTask != null) aiTask.cancel();
        if (circuitBreakerTask != null) circuitBreakerTask.cancel();
        despawnAll();
    }

    public int spawnBots(int requestedCount, Location anchor) {
        if (!config.isActiveSandbox()) {
            throw new IllegalStateException("ThunderProbe esta en modo PASSIVE. Requiere ACTIVE_SANDBOX + SANDBOX_UNLOCK.flag.");
        }
        int currentAndPending = botsByUuid.size() + pendingSpawns.get();
        int allowed = Math.max(0, Math.min(requestedCount, config.getMaxBots() - currentAndPending));
        int queued = 0;

        for (int i = 0; i < allowed; i++) {
            if (isHeapCritical()) {
                logger.warning("[ThunderProbe] Spawn detenido por proteccion de Heap critico.");
                break;
            }
            int idx = botCounter.incrementAndGet();
            if (idx > 999) {
                botCounter.set(1);
                idx = 1;
            }
            String name = config.getBotNamePrefix() + String.format("%02d", idx);
            while (botsByName.containsKey(name.toLowerCase(Locale.ROOT))) {
                idx = botCounter.incrementAndGet();
                name = config.getBotNamePrefix() + String.format("%02d", idx);
            }

            UUID uuid = Paper12111BotAdapter.deterministicBotUuid(name);
            Location jittered = anchor.clone().add(
                    ThreadLocalRandom.current().nextDouble(-2.5, 2.5),
                    0.0,
                    ThreadLocalRandom.current().nextDouble(-2.5, 2.5)
            );

            pendingSpawns.incrementAndGet();
            queued++;

            // Authentic Paper lifecycle: fire AsyncPlayerPreLoginEvent asynchronously so LuckPerms / DB plugins preload user data
            final String finalName = name;
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    AsyncPlayerPreLoginEvent preLogin = new AsyncPlayerPreLoginEvent(finalName, InetAddress.getLoopbackAddress(), uuid);
                    Bukkit.getPluginManager().callEvent(preLogin);
                } catch (Throwable ignored) {}

                Bukkit.getScheduler().runTask(plugin, () -> {
                    pendingSpawns.decrementAndGet();
                    if (!plugin.isEnabled() || isHeapCritical()) return;
                    if (botsByUuid.size() >= config.getMaxBots()) return;

                    long t0 = System.nanoTime();
                    boolean err = false;
                    try {
                        // Pre-register UUID so BotProtectionListener recognizes this bot during PlayerJoinEvent
                        SyntheticBot bot = adapter.spawnBot(finalName, uuid, jittered, config.getBotViewDistance());
                        botsByUuid.put(uuid, bot);
                        botsByName.put(finalName.toLowerCase(Locale.ROOT), bot);
                        peakBotsThisRun = Math.max(peakBotsThisRun, botsByUuid.size());
                        ecoAuditor.recordBaseline(bot.getBukkitPlayer());
                    } catch (Throwable t) {
                        err = true;
                        logger.warning("[ThunderProbe] Fallo al spawnear bot " + finalName + ": " + t.getMessage());
                        long runId = runIdSupplier.getAsLong();
                        if (runId > 0) {
                            db.insertFinding(runId, "BOT_LIFECYCLE", "HIGH",
                                    resolver.resolveFromStack(t.getStackTrace(), "ThunderProbe").plugin(),
                                    "Excepcion durante PlayerJoin/spawn de " + finalName,
                                    "{\"error\":\"" + escape(t.getClass().getSimpleName() + ": " + t.getMessage()) + "\"}");
                        }
                    } finally {
                        double ms = (System.nanoTime() - t0) / 1_000_000.0;
                        profiler.record("BOT_SPAWN", "placeNewPlayer", ms, err);
                    }
                });
            });
        }
        return queued;
    }

    public int despawnAll() {
        this.activeScenario = null;
        this.targetBotCount = 0;
        this.scenarioEndTimeMs = 0L;
        this.throttled = false;
        this.consecutiveMsptBreaches = 0;
        this.consecutiveHeapCritical = 0;

        List<SyntheticBot> list = new ArrayList<>(botsByUuid.values());
        botsByUuid.clear();
        botsByName.clear();

        int count = 0;
        for (SyntheticBot bot : list) {
            long t0 = System.nanoTime();
            boolean err = false;
            try {
                adapter.despawnBot(bot, config.isCleanupPlayerdataOnDespawn());
                ecoAuditor.clearBot(bot.getUuid());
                count++;
            } catch (Throwable t) {
                err = true;
                logger.warning("[ThunderProbe] Error al despawnear " + bot.getName() + ": " + t.getMessage());
            } finally {
                double ms = (System.nanoTime() - t0) / 1_000_000.0;
                profiler.record("BOT_DESPAWN", "playerRemove", ms, err);
            }
        }
        return count;
    }

    public void startScenario(ScenarioType scenario, int botCount, int durationSeconds, Location anchor) {
        if (!config.isActiveSandbox()) {
            throw new IllegalStateException("Modo ACTIVE_SANDBOX requerido.");
        }
        this.activeScenario = scenario;
        this.targetBotCount = Math.min(botCount, config.getMaxBots());
        this.scenarioAnchor = anchor.clone();
        this.scenarioEndTimeMs = durationSeconds > 0 ? (System.currentTimeMillis() + durationSeconds * 1000L) : 0L;
        this.throttled = false;
        this.consecutiveMsptBreaches = 0;
        this.consecutiveHeapCritical = 0;
        this.peakBotsThisRun = botsByUuid.size();

        // Ramp-up spawning smoothly in batches of 3 every 10 ticks to avoid instant chunk/login spike bias
        scheduleRampUp(this.targetBotCount, anchor.clone());
    }

    private void scheduleRampUp(int desiredTotal, Location anchor) {
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (activeScenario == null || throttled || isHeapCritical()) {
                task.cancel();
                return;
            }
            int current = botsByUuid.size() + pendingSpawns.get();
            if (current >= desiredTotal) {
                task.cancel();
                return;
            }
            int batch = Math.min(2, desiredTotal - current);
            spawnBots(batch, anchor);
        }, 2L, 10L);
    }

    public int executeBotCommand(String selector, String command) {
        String cleanCmd = command.startsWith("/") ? command.substring(1) : command;
        int executed = 0;
        List<SyntheticBot> targets = new ArrayList<>();
        if ("all".equalsIgnoreCase(selector)) {
            targets.addAll(botsByUuid.values());
        } else {
            SyntheticBot single = botsByName.get(selector.toLowerCase(Locale.ROOT));
            if (single != null) targets.add(single);
        }

        for (SyntheticBot bot : targets) {
            runProfiledCommand(bot, cleanCmd);
            executed++;
        }
        return executed;
    }

    private void tickScenarioAi() {
        ScenarioType scenario = this.activeScenario;
        if (scenario == null) return;

        // Check natural timer completion
        if (scenarioEndTimeMs > 0 && System.currentTimeMillis() >= scenarioEndTimeMs) {
            this.activeScenario = null;
            if (onScenarioNaturalComplete != null) {
                onScenarioNaturalComplete.run();
            }
            return;
        }

        List<SyntheticBot> snapshot = new ArrayList<>(botsByUuid.values());
        if (snapshot.isEmpty()) return;

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        if (throttled && rnd.nextBoolean()) {
            return; // 50% action throttling under heap pressure
        }

        switch (scenario) {
            case IDLE_JOIN -> tickIdleJoinChurn(snapshot, rnd);
            case MOVEMENT_ARENA -> tickMovement(snapshot, rnd);
            case GUI_STRESS -> tickGuiStress(snapshot, rnd);
            case COMMAND_BURST -> tickCommandBurst(snapshot, rnd);
            case COMBAT_PVE -> tickCombatPve(snapshot, rnd);
            case FULL_RPG -> tickFullRpg(snapshot, rnd);
        }
    }

    private void tickIdleJoinChurn(List<SyntheticBot> bots, ThreadLocalRandom rnd) {
        // Every ~12 AI ticks, disconnect 1-2 bots and respawn them to test login/logout leaks & DB contention
        if (rnd.nextInt(10) == 0 && !bots.isEmpty() && scenarioAnchor != null) {
            SyntheticBot victim = bots.get(rnd.nextInt(bots.size()));
            botsByUuid.remove(victim.getUuid());
            botsByName.remove(victim.getName().toLowerCase(Locale.ROOT));
            adapter.despawnBot(victim, config.isCleanupPlayerdataOnDespawn());
            ecoAuditor.clearBot(victim.getUuid());

            if (!throttled && botsByUuid.size() < targetBotCount) {
                spawnBots(1, scenarioAnchor);
            }
        }
    }

    private void tickMovement(List<SyntheticBot> bots, ThreadLocalRandom rnd) {
        int radius = config.getArenaRadiusBlocks();
        for (SyntheticBot bot : bots) {
            if (rnd.nextInt(6) == 0) {
                bot.setHeadingRad(bot.getHeadingRad() + rnd.nextDouble(-0.9, 0.9));
            }
            if (rnd.nextInt(12) == 0) {
                bot.setSprinting(!bot.isSprinting());
            }
            double speed = bot.isSprinting() ? 0.34 : 0.22;
            double dx = Math.cos(bot.getHeadingRad()) * speed;
            double dz = Math.sin(bot.getHeadingRad()) * speed;
            double dy = (rnd.nextInt(18) == 0) ? 0.42 : 0.0;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) rnd.nextDouble(-15.0, 15.0);
            adapter.moveBotStep(bot, dx, dy, dz, yaw, pitch, bot.isSprinting(), radius);
        }
    }

    private void tickGuiStress(List<SyntheticBot> bots, ThreadLocalRandom rnd) {
        List<String> guiCmds = config.getGuiCommands();
        if (guiCmds.isEmpty()) return;

        for (SyntheticBot bot : bots) {
            bot.decrementCooldown();
            if (bot.getActionCooldownTicks() > 0) continue;
            bot.setActionCooldownTicks(rnd.nextInt(5, 12));

            String cmd = guiCmds.get(rnd.nextInt(guiCmds.size()));
            runGuiLeakStressProbe(bot, cmd);
        }
    }

    private void tickCommandBurst(List<SyntheticBot> bots, ThreadLocalRandom rnd) {
        List<String> cmds = config.getConcurrencyCommands().isEmpty() ? config.getTestCommands() : config.getConcurrencyCommands();
        if (cmds.isEmpty()) return;

        // Every ~5 AI ticks, fire a synchronized burst where ALL bots execute the SAME command in the SAME tick
        if (rnd.nextInt(5) == 0) {
            String cmd = cmds.get(rnd.nextInt(cmds.size()));
            long runId = runIdSupplier.getAsLong();
            for (SyntheticBot bot : bots) {
                runProfiledCommand(bot, cmd);
                ecoAuditor.verifyInvariant(runId, bot.getBukkitPlayer(), "burst:/" + cmd);
            }
        }
    }

    private void tickCombatPve(List<SyntheticBot> bots, ThreadLocalRandom rnd) {
        tickMovement(bots, rnd);
        if (!config.isEnablePveCombat()) return;

        for (SyntheticBot bot : bots) {
            bot.decrementCooldown();
            if (bot.getActionCooldownTicks() > 0) continue;
            bot.setActionCooldownTicks(rnd.nextInt(3, 7));

            Player p = bot.getBukkitPlayer();
            List<Entity> nearby = p.getNearbyEntities(4.0, 3.0, 4.0);
            LivingEntity target = null;
            for (Entity e : nearby) {
                if (!(e instanceof LivingEntity le) || !le.isValid() || le.isDead()) continue;
                if (le instanceof Player other) {
                    boolean otherIsBot = botsByUuid.containsKey(other.getUniqueId());
                    if (!otherIsBot && !config.isEnablePvpRealPlayers()) continue;
                }
                target = le;
                break;
            }
            if (target != null) {
                long t0 = System.nanoTime();
                boolean err = false;
                try {
                    adapter.swingAndAttack(bot, target);
                } catch (Throwable t) {
                    err = true;
                } finally {
                    profiler.record("COMBAT_ATTACK", target.getType().name(), (System.nanoTime() - t0) / 1_000_000.0, err);
                }
            }
        }
    }

    private void tickFullRpg(List<SyntheticBot> bots, ThreadLocalRandom rnd) {
        tickMovement(bots, rnd);

        int roll = rnd.nextInt(20);
        if (roll < 4) {
            // Command sample on subset of bots
            List<String> cmds = config.getTestCommands();
            if (!cmds.isEmpty()) {
                SyntheticBot bot = bots.get(rnd.nextInt(bots.size()));
                String cmd = cmds.get(rnd.nextInt(cmds.size()));
                runProfiledCommand(bot, cmd);
                ecoAuditor.verifyInvariant(runIdSupplier.getAsLong(), bot.getBukkitPlayer(), "rpg:/" + cmd);
            }
        } else if (roll < 7) {
            // GUI probe on a random bot
            List<String> guiCmds = config.getGuiCommands();
            if (!guiCmds.isEmpty()) {
                SyntheticBot bot = bots.get(rnd.nextInt(bots.size()));
                runGuiLeakStressProbe(bot, guiCmds.get(rnd.nextInt(guiCmds.size())));
            }
        } else if (roll == 8 && config.isEnablePveCombat()) {
            SyntheticBot bot = bots.get(rnd.nextInt(bots.size()));
            List<Entity> nearby = bot.getBukkitPlayer().getNearbyEntities(4.0, 3.0, 4.0);
            for (Entity e : nearby) {
                if (e instanceof LivingEntity le && !(le instanceof Player)) {
                    adapter.swingAndAttack(bot, le);
                    break;
                }
            }
        } else if (roll == 9 && config.isEnableChatStress() && !config.getChatMessages().isEmpty()) {
            SyntheticBot bot = bots.get(rnd.nextInt(bots.size()));
            String line = config.getChatMessages().get(rnd.nextInt(config.getChatMessages().size()));
            try {
                bot.getBukkitPlayer().chat(line);
            } catch (Throwable ignored) {}
        } else if (roll == 19) {
            // Occasional join/quit churn (5% chance)
            tickIdleJoinChurn(bots, rnd);
        }
    }

    private void runProfiledCommand(SyntheticBot bot, String cmd) {
        long t0 = System.nanoTime();
        boolean err = false;
        try {
            bot.getBukkitPlayer().performCommand(cmd);
        } catch (Throwable t) {
            err = true;
            long runId = runIdSupplier.getAsLong();
            if (runId > 0) {
                db.insertFinding(runId, "CONCURRENCY", "HIGH",
                        resolver.resolveFromStack(t.getStackTrace(), "Command").plugin(),
                        "Excepcion no controlada al ejecutar /" + cmd + " (" + bot.getName() + ")",
                        "{\"command\":\"/" + escape(cmd) + "\",\"error\":\"" + escape(t.getClass().getSimpleName() + ": " + t.getMessage()) + "\"}");
            }
        } finally {
            double ms = (System.nanoTime() - t0) / 1_000_000.0;
            profiler.record("COMMAND", "/" + cmd.split("\\s+")[0], ms, err);
        }
    }

    /**
     * Opens a plugin GUI, performs rapid click + shift-click probes, closes the menu,
     * and checks whether any menu icon leaked into the player's personal inventory (dupe/steal bug).
     */
    private void runGuiLeakStressProbe(SyntheticBot bot, String guiCmd) {
        Player p = bot.getBukkitPlayer();
        Map<Material, Integer> beforeCounts = snapshotInventoryMaterials(p.getInventory());

        runProfiledCommand(bot, guiCmd);

        InventoryView view = p.getOpenInventory();
        Inventory top = view.getTopInventory();
        if (top == null || top.getType() == InventoryType.CRAFTING || top.getSize() <= 5) {
            return;
        }

        // Collect occupied GUI slots
        List<Integer> occupied = new ArrayList<>();
        Map<Material, Integer> guiItemMaterials = new HashMap<>();
        for (int s = 0; s < top.getSize(); s++) {
            ItemStack item = top.getItem(s);
            if (item != null && item.getType() != Material.AIR) {
                occupied.add(s);
                guiItemMaterials.merge(item.getType(), item.getAmount(), Integer::sum);
            }
        }

        if (!occupied.isEmpty()) {
            int slot = occupied.get(ThreadLocalRandom.current().nextInt(occupied.size()));
            // Fire two back-to-back clicks (normal + shift-left) to test anti-dupe & animation race locks
            fireSyntheticClick(p, view, slot, ClickType.LEFT, InventoryAction.PICKUP_ALL, guiCmd);
            if (p.getOpenInventory().getTopInventory() == top) {
                fireSyntheticClick(p, view, slot, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY, guiCmd);
            }
        }

        // Drop cursor if any leaked onto cursor
        ItemStack cursor = p.getItemOnCursor();
        boolean cursorLeak = (cursor != null && cursor.getType() != Material.AIR);
        if (cursorLeak) {
            p.setItemOnCursor(null);
        }

        try {
            p.closeInventory();
        } catch (Throwable ignored) {}

        // Audit post-inventory vs pre-inventory for leaked GUI items
        Map<Material, Integer> afterCounts = snapshotInventoryMaterials(p.getInventory());
        List<String> leaked = new ArrayList<>();
        for (Map.Entry<Material, Integer> e : afterCounts.entrySet()) {
            int prev = beforeCounts.getOrDefault(e.getKey(), 0);
            if (e.getValue() > prev && guiItemMaterials.containsKey(e.getKey())) {
                leaked.add(e.getKey().name() + "(+" + (e.getValue() - prev) + ")");
            }
        }

        if (cursorLeak || !leaked.isEmpty()) {
            long runId = runIdSupplier.getAsLong();
            if (runId > 0) {
                db.insertFinding(runId, "GUI_INTEGRITY", "CRITICAL", "GUI:/" + guiCmd,
                        "Posible fuga/robo de items desde GUI /" + guiCmd + " (" + bot.getName() + ")",
                        "{\"command\":\"/" + escape(guiCmd) + "\",\"cursor_leak\":" + cursorLeak + ",\"leaked_items\":\"" + escape(String.join(", ", leaked)) + "\"}");
            }
            // Clear bot inventory so leak does not skew subsequent probes
            p.getInventory().clear();
        }
    }

    private void fireSyntheticClick(Player p, InventoryView view, int rawSlot, ClickType clickType, InventoryAction action, String guiCmd) {
        long t0 = System.nanoTime();
        boolean err = false;
        try {
            InventoryClickEvent evt = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, rawSlot, clickType, action);
            Bukkit.getPluginManager().callEvent(evt);
        } catch (Throwable t) {
            err = true;
            long runId = runIdSupplier.getAsLong();
            if (runId > 0) {
                db.insertFinding(runId, "GUI_INTEGRITY", "HIGH",
                        resolver.resolveFromStack(t.getStackTrace(), "GUI").plugin(),
                        "Excepcion en InventoryClickEvent al clickear GUI /" + guiCmd,
                        "{\"slot\":" + rawSlot + ",\"click\":\"" + clickType.name() + "\",\"error\":\"" + escape(t.getMessage()) + "\"}");
            }
        } finally {
            profiler.record("GUI_CLICK", "/" + guiCmd, (System.nanoTime() - t0) / 1_000_000.0, err);
        }
    }

    private static Map<Material, Integer> snapshotInventoryMaterials(Inventory inv) {
        Map<Material, Integer> map = new HashMap<>();
        for (ItemStack is : inv.getContents()) {
            if (is != null && is.getType() != Material.AIR) {
                map.merge(is.getType(), is.getAmount(), Integer::sum);
            }
        }
        return map;
    }

    private void checkCircuitBreaker() {
        if (botsByUuid.isEmpty() && activeScenario == null) {
            throttled = false;
            consecutiveMsptBreaches = 0;
            return;
        }

        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        long max = Math.max(1L, rt.maxMemory());
        double heapPct = (used * 100.0) / max;
        double avgMspt = Bukkit.getServer().getAverageTickTime();

        if (heapPct >= config.getCriticalHeapPercent()) {
            consecutiveHeapCritical++;
            // Require 3 consecutive checks (~1.5s) so normal G1GC young-gen peaks don't cause false aborts
            if (consecutiveHeapCritical >= 3) {
                triggerCircuitBreaker(String.format(Locale.US, "HEAP_CRITICAL (%.1f%% >= %d%% sostenido)", heapPct, config.getCriticalHeapPercent()));
                return;
            }
        } else {
            consecutiveHeapCritical = 0;
        }

        if (avgMspt >= config.getMaxMsptAbort()) {
            consecutiveMsptBreaches++;
            if (consecutiveMsptBreaches >= config.getMaxMsptConsecutiveBreaches()) {
                triggerCircuitBreaker(String.format(Locale.US, "MSPT_SUSTAINED_BREACH (%.1fms >= %.1fms x%d)", avgMspt, config.getMaxMsptAbort(), consecutiveMsptBreaches));
                return;
            }
        } else {
            consecutiveMsptBreaches = 0;
        }

        boolean shouldThrottle = heapPct >= config.getThrottleHeapPercent();
        if (shouldThrottle && !throttled) {
            throttled = true;
            logger.warning(String.format(Locale.US, "[ThunderProbe] Throttle activado: Heap=%.1f%% (umbral %d%%). Ritmo reducido al 50%%.", heapPct, config.getThrottleHeapPercent()));
            long runId = runIdSupplier.getAsLong();
            if (runId > 0) {
                db.insertFinding(runId, "CIRCUIT_BREAKER", "WARN", "ThunderProbe",
                        "Throttle automatico activado por presion de Heap (" + String.format(Locale.US, "%.1f%%", heapPct) + ")",
                        String.format(Locale.US, "{\"heap_pct\":%.1f,\"active_bots\":%d}", heapPct, botsByUuid.size()));
            }
        } else if (!shouldThrottle && throttled && heapPct < config.getThrottleHeapPercent() - 5) {
            throttled = false;
        }
    }

    private void triggerCircuitBreaker(String reason) {
        logger.severe("[ThunderProbe] CIRCUIT BREAKER DISPARADO: " + reason + " — desconectando todos los bots inmediatamente.");
        long runId = runIdSupplier.getAsLong();
        if (runId > 0) {
            db.insertFinding(runId, "CIRCUIT_BREAKER", "CRITICAL", "ThunderProbe",
                    "Circuit Breaker aborto el estres para evitar crash/OOM: " + reason,
                    "{\"reason\":\"" + escape(reason) + "\",\"bots_despawned\":" + botsByUuid.size() + "}");
        }
        despawnAll();
        if (onCircuitBreakerAbort != null) {
            onCircuitBreakerAbort.accept(reason);
        }
    }

    private boolean isHeapCritical() {
        Runtime rt = Runtime.getRuntime();
        double heapPct = ((rt.totalMemory() - rt.freeMemory()) * 100.0) / Math.max(1L, rt.maxMemory());
        return heapPct >= config.getCriticalHeapPercent();
    }

    public int getActiveBotCount() { return botsByUuid.size(); }
    public int getPeakBotsThisRun() { return peakBotsThisRun; }
    public boolean isBot(UUID uuid) {
        return botsByUuid.containsKey(uuid);
    }

    public boolean isBotName(String name) {
        return name != null && name.startsWith(config.getBotNamePrefix());
    }
    public Collection<SyntheticBot> getActiveBots() { return Collections.unmodifiableCollection(botsByUuid.values()); }
    public Player getAnyNonOpBot() {
        for (SyntheticBot b : botsByUuid.values()) {
            if (b.getBukkitPlayer().isOnline() && !b.getBukkitPlayer().isOp()) {
                return b.getBukkitPlayer();
            }
        }
        return null;
    }
    public String getActiveScenarioName() { return activeScenario != null ? activeScenario.name() : "IDLE"; }
    public boolean isThrottled() { return throttled; }
    public long getTotalPacketsSuppressed() { return adapter.getTotalPacketsSuppressed(); }
    public int purgeOrphanedPlayerdata() { return adapter.purgeOrphanedPlayerdata(config.getBotNamePrefix()); }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "'").replace("\n", " ");
    }
}
