package com.thundermc.atlas.manager;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import net.kyori.adventure.title.Title;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class TeleportEffectManager {

    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.##");

    private final ThunderAtlasPlugin plugin;
    private final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> combatUntil = new ConcurrentHashMap<>();
    private final Set<UUID> purchaseLocks = ConcurrentHashMap.newKeySet();

    private volatile boolean papiChecked = false;
    private volatile Method papiSetPlaceholders;

    public record RankTier(
            String id,
            String display,
            String permission,
            boolean bypassLevel,
            boolean bypassPurchase,
            int priceDiscountPercent,
            long cooldownSeconds,
            int chargeTicks
    ) {}

    public record DirectTpStatus(
            boolean systemEnabled,
            boolean hasAccess,
            boolean meetsLevel,
            int currentLevel,
            int requiredLevel,
            double basePrice,
            double finalPrice,
            int discountPercent,
            long cooldownRemainingSec,
            long effectiveCooldownSec,
            int effectiveChargeTicks,
            String rankDisplay,
            boolean rankBypassLevel,
            boolean rankBypassPurchase
    ) {}

    public TeleportEffectManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isTeleporting(UUID uuid) {
        return activeTeleports.containsKey(uuid);
    }

    public void markCombat(UUID uuid) {
        long lockMs = plugin.getConfig().getLong("settings.combat-lock-seconds", 5L) * 1000L;
        combatUntil.put(uuid, System.currentTimeMillis() + lockMs);
    }

    public void cancelTeleport(Player player, String reason) {
        BukkitTask task = activeTeleports.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
            if (reason != null && !reason.isEmpty() && player.isOnline()) {
                player.sendMessage(TextUtil.color("&c✖ " + reason));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            }
        }
    }

    public void cancelAll() {
        for (BukkitTask t : activeTeleports.values()) {
            t.cancel();
        }
        activeTeleports.clear();
    }

    /**
     * Evalúa el estado completo del Teletransporte Directo para un jugador:
     * nivel requerido, permiso/compra, prioridad de rango y cooldown activo.
     */
    public DirectTpStatus evaluateDirectTp(Player player) {
        boolean sysEnabled = plugin.getConfig().getBoolean("direct-teleport.enabled", true);
        int reqLevel = plugin.getConfig().getInt("direct-teleport.required-level", 10);
        double basePrice = plugin.getConfig().getDouble("direct-teleport.unlock-price", 5000.0);
        String unlockPerm = plugin.getConfig().getString("direct-teleport.unlock-permission", "thunderatlas.tp.unlocked");
        String bypassPerm = plugin.getConfig().getString("direct-teleport.bypass-requirements-permission", "thunderatlas.tp.bypass");
        long defaultCd = plugin.getConfig().getLong("direct-teleport.default-cooldown-seconds",
                plugin.getConfig().getLong("settings.teleport-cooldown-seconds", 120L));
        int defaultCharge = plugin.getConfig().getInt("direct-teleport.default-charge-ticks", 30);

        RankTier tier = resolveRankTier(player);

        boolean bypassAll = !sysEnabled
                || player.hasPermission("thunderatlas.admin")
                || (bypassPerm != null && !bypassPerm.isBlank() && player.hasPermission(bypassPerm));

        boolean bypassLevel = bypassAll || (tier != null && tier.bypassLevel());
        boolean bypassPurchase = bypassAll || (tier != null && tier.bypassPurchase());
        int discount = (tier != null) ? Math.max(0, Math.min(100, tier.priceDiscountPercent())) : 0;
        double finalPrice = Math.max(0.0, Math.round(basePrice * (100.0 - discount)) / 100.0);

        int currentLevel = getPlayerLevel(player);
        boolean meetsLevel = bypassLevel || currentLevel >= reqLevel;

        boolean hasPerm = (unlockPerm != null && !unlockPerm.isBlank() && player.hasPermission(unlockPerm));
        boolean hasPurchased = plugin.getPlayerDataManager().hasPurchasedTeleport(player.getUniqueId());
        boolean hasAccess = bypassPurchase || hasPerm || hasPurchased;

        long effectiveCd = (tier != null) ? tier.cooldownSeconds() : defaultCd;
        if (player.hasPermission("thunderatlas.admin")) {
            effectiveCd = 0L;
        }
        int effectiveCharge = (tier != null) ? Math.max(8, tier.chargeTicks()) : Math.max(10, defaultCharge);

        long now = System.currentTimeMillis();
        long cdUntil = cooldownUntil.getOrDefault(player.getUniqueId(), 0L);
        long remaining = (now < cdUntil && !player.hasPermission("thunderatlas.admin"))
                ? Math.max(1L, (cdUntil - now + 999L) / 1000L)
                : 0L;

        return new DirectTpStatus(
                sysEnabled,
                hasAccess,
                meetsLevel,
                currentLevel,
                reqLevel,
                basePrice,
                finalPrice,
                discount,
                remaining,
                effectiveCd,
                effectiveCharge,
                tier != null ? tier.display() : null,
                bypassLevel,
                bypassPurchase
        );
    }

    /**
     * Intenta comprar el permiso permanente de Teletransporte Directo usando Vault Economy.
     * Protegido contra doble clic / race condition con lock atómico por UUID.
     */
    public boolean tryPurchaseTeleport(Player player) {
        UUID uuid = player.getUniqueId();
        if (!purchaseLocks.add(uuid)) {
            return false;
        }
        try {
            DirectTpStatus st = evaluateDirectTp(player);
            if (st.hasAccess()) {
                player.sendMessage(TextUtil.color("&a✔ Ya tienes el Teletransporte Directo desbloqueado."));
                return true;
            }
            if (!st.meetsLevel()) {
                player.sendMessage(TextUtil.color("&c✖ Necesitas ser &eNivel " + st.requiredLevel()
                        + " &cpara desbloquear el Teletransporte Directo &8(Tu nivel: &f" + st.currentLevel() + "&8)."));
                player.sendMessage(TextUtil.color(" &7Usa &eCómo Llegar &7para guiarte gratis con las flechas luminosas."));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 0.95f);
                return false;
            }

            double price = st.finalPrice();
            if (price > 0.0) {
                Economy eco = getEconomy();
                if (eco == null) {
                    player.sendMessage(TextUtil.color("&c✖ La economía del servidor no está disponible en este momento."));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 0.95f);
                    return false;
                }
                if (!eco.has(player, price)) {
                    double missing = Math.max(0.0, price - eco.getBalance(player));
                    player.sendMessage(TextUtil.color("&c✖ Saldo insuficiente. Necesitas &#59E91F$" + formatMoney(price)
                            + " &8(Te faltan &f$" + formatMoney(missing) + "&8)."));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 0.95f);
                    return false;
                }
                EconomyResponse resp = eco.withdrawPlayer(player, price);
                if (!resp.transactionSuccess()) {
                    player.sendMessage(TextUtil.color("&c✖ No se pudo completar el cobro: &7" + resp.errorMessage));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 0.95f);
                    return false;
                }
            }

            plugin.getPlayerDataManager().markPurchasedTeleport(uuid);

            // Comando opcional de consola para otorgar también el nodo en LuckPerms si se configura
            String grantCmd = plugin.getConfig().getString("direct-teleport.grant-permission-command", "");
            if (grantCmd != null && !grantCmd.isBlank()) {
                String unlockPerm = plugin.getConfig().getString("direct-teleport.unlock-permission", "thunderatlas.tp.unlocked");
                String parsed = grantCmd
                        .replace("%player%", player.getName())
                        .replace("%permission%", unlockPerm);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
            }

            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.85f, 1.25f);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.35f);
            player.sendMessage(TextUtil.color("&#FEEB00&lATLAS &8| &a&l✔ ¡Teletransporte Directo desbloqueado permanentemente!"
                    + (price > 0.0 ? " &8(-$" + formatMoney(price) + ")" : "")));
            return true;
        } finally {
            purchaseLocks.remove(uuid);
        }
    }

    public void teleportToZone(Player player, AtlasZone zone) {
        if (zone == null) return;
        UUID uuid = player.getUniqueId();

        if (plugin.getCinematicTourManager().isInCinematic(uuid)) {
            player.sendMessage(TextUtil.color("&c✖ Termina o salta la cinemática antes de teletransportarte."));
            return;
        }
        if (isTeleporting(uuid)) {
            player.sendMessage(TextUtil.color("&e⚡ Ya estás en medio de un viaje rápido."));
            return;
        }

        DirectTpStatus status = evaluateDirectTp(player);
        if (!status.hasAccess()) {
            if (!status.meetsLevel()) {
                player.sendMessage(TextUtil.color("&c✖ Necesitas &eNivel " + status.requiredLevel()
                        + " &cy desbloquear el permiso para usar Teletransporte Directo &8(Nivel actual: &f" + status.currentLevel() + "&8)."));
            } else {
                player.sendMessage(TextUtil.color("&e⚡ Debes comprar el permiso de Teletransporte Directo (&a$"
                        + formatMoney(status.finalPrice()) + "&e) en el menú del warp."));
            }
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 0.95f);
            return;
        }

        long now = System.currentTimeMillis();
        long cUntil = combatUntil.getOrDefault(uuid, 0L);
        if (now < cUntil && !player.hasPermission("thunderatlas.admin")) {
            long sec = Math.max(1L, (cUntil - now + 999L) / 1000L);
            player.sendMessage(TextUtil.color("&c✖ No puedes viajar en combate. Espera &f" + sec + "s&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        if (status.cooldownRemainingSec() > 0L) {
            player.sendMessage(TextUtil.color("&c✖ Teletransporte en cooldown. Espera &f"
                    + formatDuration(status.cooldownRemainingSec()) + "&c."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        World targetWorld = Bukkit.getWorld(zone.getWorldName());
        if (targetWorld == null) {
            player.sendMessage(TextUtil.color("&c✖ El mundo &f" + zone.getWorldName() + " &cno está cargado."));
            return;
        }

        player.closeInventory();
        if (status.effectiveCooldownSec() > 0L) {
            cooldownUntil.put(uuid, now + (status.effectiveCooldownSec() * 1000L));
        }

        // Pre-carga asíncrona del chunk destino durante la canalización (cero lagazos)
        int chunkX = ((int) Math.floor(zone.getWarpX())) >> 4;
        int chunkZ = ((int) Math.floor(zone.getWarpZ())) >> 4;
        CompletableFuture<Chunk> chunkFuture = targetWorld.getChunkAtAsync(chunkX, chunkZ, true);

        final Particle.DustOptions zoneDust = new Particle.DustOptions(zone.getParticleColor(), 1.35f);
        final Location origin = player.getLocation().clone();
        final int chargeTicks = status.effectiveChargeTicks();

        player.playSound(origin, Sound.BLOCK_BEACON_ACTIVATE, 0.65f, 1.35f);
        player.showTitle(Title.title(
                TextUtil.component("&" + zone.getHexColor() + "&l⚡ " + zone.getName()),
                TextUtil.component(status.rankDisplay() != null
                        ? "&7Canalización prioritaria (" + status.rankDisplay() + "&7)..."
                        : "&7Canalizando viaje rápido..."),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(900), Duration.ofMillis(250))
        ));

        BukkitTask task = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    activeTeleports.remove(uuid);
                    cancel();
                    return;
                }

                // Cancelar si se aleja demasiado en survival
                if (player.getWorld().equals(origin.getWorld())
                        && player.getLocation().distanceSquared(origin) > 6.25
                        && !player.hasPermission("thunderatlas.admin")) {
                    cancelTeleport(player, "Viaje cancelado por movimiento.");
                    return;
                }

                Location cur = player.getLocation();
                double progress = (double) tick / chargeTicks;

                // Doble hélice ascendente alrededor del jugador
                double angle = tick * 0.65;
                double radius = 1.15 * (1.0 - progress * 0.35);
                double yOff = progress * 2.1;
                for (int arm = 0; arm < 2; arm++) {
                    double a = angle + arm * Math.PI;
                    double px = cur.getX() + Math.cos(a) * radius;
                    double pz = cur.getZ() + Math.sin(a) * radius;
                    Location pLoc = new Location(cur.getWorld(), px, cur.getY() + yOff, pz);
                    cur.getWorld().spawnParticle(Particle.DUST, pLoc, 2, 0.04, 0.04, 0.04, 0, zoneDust);
                    if (tick % 2 == 0) {
                        cur.getWorld().spawnParticle(Particle.END_ROD, pLoc, 1, 0, 0, 0, 0.01);
                    }
                }

                if (tick % 4 == 0) {
                    player.playSound(cur, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, (float) (0.85 + progress * 0.85));
                }

                if (tick == Math.max(0, chargeTicks - 3)) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 14, 0, false, false, false));
                }

                if (tick >= chargeTicks) {
                    if (!chunkFuture.isDone() && tick < chargeTicks + 20) {
                        tick++;
                        return;
                    }
                    activeTeleports.remove(uuid);
                    cancel();
                    completeArrival(player, zone, zoneDust);
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        activeTeleports.put(uuid, task);
    }

    private void completeArrival(Player player, AtlasZone zone, Particle.DustOptions zoneDust) {
        if (!player.isOnline()) return;

        Location dest = plugin.getZoneManager().resolveSafeWarpLocation(zone);
        if (dest == null) {
            player.sendMessage(TextUtil.color("&c✖ No se pudo resolver el destino de &f" + zone.getName()));
            return;
        }

        player.teleport(dest);
        player.setFallDistance(0f);

        plugin.getPlayerDataManager().markDiscovered(player.getUniqueId(), zone.getId());

        player.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.55f, 1.35f);
        player.playSound(dest, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.85f, 1.25f);
        playZoneSound(player, zone, 0.45f);

        player.showTitle(Title.title(
                TextUtil.component("&" + zone.getHexColor() + "&l✦ " + zone.getName() + " ✦"),
                TextUtil.component("&7" + zone.getSubtitle()),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1700), Duration.ofMillis(500))
        ));

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= 12 || !player.isOnline()) {
                    cancel();
                    return;
                }
                double radius = 0.5 + t * 0.28;
                int points = 18;
                for (int i = 0; i < points; i++) {
                    double a = (2.0 * Math.PI * i) / points;
                    Location ring = dest.clone().add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius);
                    dest.getWorld().spawnParticle(Particle.DUST, ring, 1, 0, 0, 0, 0, zoneDust);
                    if (t == 0 && i % 2 == 0) {
                        dest.getWorld().spawnParticle(Particle.END_ROD, dest.clone().add(0, i * 0.22, 0), 1, 0.15, 0.05, 0.15, 0.02);
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private RankTier resolveRankTier(Player player) {
        List<Map<?, ?>> rawList = plugin.getConfig().getMapList("direct-teleport.rank-tiers");
        if (rawList == null || rawList.isEmpty()) return null;
        for (Map<?, ?> map : rawList) {
            Object permObj = map.get("permission");
            if (permObj == null) continue;
            String perm = String.valueOf(permObj).trim();
            if (perm.isEmpty() || !player.hasPermission(perm)) continue;

            String id = map.get("id") != null ? String.valueOf(map.get("id")) : "rank";
            String display = map.get("display") != null ? String.valueOf(map.get("display")) : "&eRango";
            boolean bLvl = asBool(map.get("bypass-level"), false);
            boolean bBuy = asBool(map.get("bypass-purchase"), false);
            int disc = asInt(map.get("price-discount-percent"), 0);
            long cd = asLong(map.get("cooldown-seconds"), 60L);
            int charge = asInt(map.get("charge-ticks"), 20);
            return new RankTier(id, display, perm, bLvl, bBuy, disc, cd, charge);
        }
        return null;
    }

    private int getPlayerLevel(Player player) {
        String ph = plugin.getConfig().getString("direct-teleport.level-placeholder", "%thunderlevels_level%");
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            if (!papiChecked) {
                papiChecked = true;
                try {
                    Class<?> cls = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                    papiSetPlaceholders = cls.getMethod("setPlaceholders", Player.class, String.class);
                } catch (Throwable ignored) {
                    papiSetPlaceholders = null;
                }
            }
            if (papiSetPlaceholders != null) {
                try {
                    Object res = papiSetPlaceholders.invoke(null, player, ph);
                    if (res instanceof String s) {
                        String digits = s.replaceAll("[^0-9]", "");
                        if (!digits.isEmpty()) {
                            return Integer.parseInt(digits);
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }
        return 0;
    }

    private Economy getEconomy() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) return null;
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        return rsp != null ? rsp.getProvider() : null;
    }

    public static String formatMoney(double amount) {
        return MONEY_FMT.format(amount);
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0) return "Sin espera";
        long mins = seconds / 60;
        long secs = seconds % 60;
        if (mins > 0 && secs > 0) return mins + "m " + secs + "s";
        if (mins > 0) return mins + "m";
        return secs + "s";
    }

    private static boolean asBool(Object o, boolean def) {
        if (o instanceof Boolean b) return b;
        if (o != null) return Boolean.parseBoolean(String.valueOf(o));
        return def;
    }

    private static int asInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        try {
            return o != null ? Integer.parseInt(String.valueOf(o)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static long asLong(Object o, long def) {
        if (o instanceof Number n) return n.longValue();
        try {
            return o != null ? Long.parseLong(String.valueOf(o)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static void playZoneSound(Player player, AtlasZone zone, float volume) {
        if (zone == null || zone.getSoundName() == null || zone.getSoundName().isEmpty()) return;
        try {
            Sound s = Sound.valueOf(zone.getSoundName().toUpperCase());
            player.playSound(player.getLocation(), s, volume, zone.getSoundPitch());
        } catch (IllegalArgumentException ignored) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, volume, 1.15f);
        }
    }
}
