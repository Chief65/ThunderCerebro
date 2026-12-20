package com.thundermc.mounts.manager;

import com.thundermc.mounts.ThunderMounts;
import com.thundermc.mounts.model.ActiveMount;
import com.thundermc.mounts.model.MountData;
import com.thundermc.mounts.model.MountSkin;
import com.thundermc.mounts.model.MountTier;
import com.thundermc.mounts.util.MountAnimationPlayer;
import com.thundermc.mounts.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.entity.SkeletonHorse;
import org.bukkit.entity.ZombieHorse;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class MountManager {

    private final ThunderMounts plugin;
    private final Map<UUID, MountData> playerData = new ConcurrentHashMap<>();
    private final Map<UUID, ActiveMount> activeMounts = new ConcurrentHashMap<>();
    private final Map<UUID, ActiveMount> entityIndex = new ConcurrentHashMap<>();

    private final File dataFile;
    private FileConfiguration dataConfig;
    private BukkitTask staminaTask;
    private BukkitTask traceTask;
    private BukkitTask autoSaveTask;

    public MountManager(ThunderMounts plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "mounts_data.yml");
        loadData();
        startTasks();
    }

    public int getMaxStaminaSeconds() {
        return plugin.getConfig().getInt("settings.max-stamina-seconds", 3600);
    }

    public int getCooldownSeconds() {
        return plugin.getConfig().getInt("settings.cooldown-seconds", 1800);
    }

    public double getUpgradeCost(int currentLevel) {
        double base = plugin.getConfig().getDouble("progression.upgrade-cost-base", 1000.0);
        double step = plugin.getConfig().getDouble("progression.upgrade-cost-step", 650.0);
        double quad = plugin.getConfig().getDouble("progression.upgrade-cost-quad", 85.0);
        return MountTier.upgradeCost(currentLevel, base, step, quad);
    }

    public void loadData() {
        if (!dataFile.exists()) {
            try {
                dataFile.getParentFile().mkdirs();
                dataFile.createNewFile();
            } catch (IOException ignored) {}
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    public synchronized void saveDataSync() {
        if (dataConfig == null) return;
        int maxStamina = getMaxStaminaSeconds();
        for (Map.Entry<UUID, MountData> entry : playerData.entrySet()) {
            String pUuid = entry.getKey().toString();
            MountData md = entry.getValue();
            dataConfig.set("players." + pUuid + ".level", md.getLevel());
            dataConfig.set("players." + pUuid + ".stamina", md.getRemainingStaminaSeconds(maxStamina));
            dataConfig.set("players." + pUuid + ".cooldown-end", md.getCooldownEndTimestamp());
            dataConfig.set("players." + pUuid + ".skin", md.getSelectedSkin().getId());
            dataConfig.set("players." + pUuid + ".unlocked-skins", new ArrayList<>(md.getUnlockedSkins()));
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Error guardando mounts_data.yml: " + e.getMessage());
        }
    }

    public void saveDataAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::saveDataSync);
    }

    public MountData getMountData(Player player) {
        return getMountData(player.getUniqueId());
    }

    public MountData getMountData(UUID uuid) {
        return playerData.computeIfAbsent(uuid, id -> {
            String path = "players." + id.toString();
            int maxStamina = getMaxStaminaSeconds();
            int level = dataConfig.getInt(path + ".level", 1);
            int stamina = dataConfig.getInt(path + ".stamina", maxStamina);
            long cooldownEnd = dataConfig.getLong(path + ".cooldown-end", 0L);
            String skinId = dataConfig.getString(path + ".skin",
                    dataConfig.getString(path + ".style", MountSkin.WHITE_PURE.getId()));
            List<String> unlockedList = dataConfig.getStringList(path + ".unlocked-skins");
            Set<String> unlocked = new HashSet<>(unlockedList);
            return new MountData(level, stamina, cooldownEnd, MountSkin.fromId(skinId), unlocked);
        });
    }

    public ActiveMount getActiveMount(Player player) {
        return activeMounts.get(player.getUniqueId());
    }

    public ActiveMount getMountByEntity(Entity entity) {
        if (entity == null) return null;
        return entityIndex.get(entity.getUniqueId());
    }

    public boolean hasActiveMount(Player player) {
        ActiveMount am = activeMounts.get(player.getUniqueId());
        return am != null && am.getEntity().isValid();
    }

    public void despawnMount(Player player, boolean notify) {
        ActiveMount am = activeMounts.remove(player.getUniqueId());
        if (am != null) {
            entityIndex.remove(am.getEntity().getUniqueId());
            am.despawn();
            if (notify) {
                player.sendMessage(plugin.getMessage("despawned"));
            }
        }
    }

    public void handleMountDeath(ActiveMount am) {
        if (am == null) return;
        activeMounts.remove(am.getPlayerUuid());
        entityIndex.remove(am.getEntity().getUniqueId());
        int deathCd = plugin.getConfig().getInt("settings.death-cooldown-seconds", 30);
        MountData data = getMountData(am.getPlayerUuid());
        data.startCooldown(deathCd);
        Player owner = Bukkit.getPlayer(am.getPlayerUuid());
        if (owner != null && owner.isOnline()) {
            owner.sendMessage(TextUtil.color("&#FEEB00&lMONTURAS &8| &cTu corcel cayó en combate. Podrás invocarlo de nuevo en &e" + deathCd + "s&c."));
            owner.playSound(owner.getLocation(), Sound.ENTITY_HORSE_DEATH, 0.8f, 1.0f);
        }
    }

    public boolean spawnMount(Player player) {
        MountData data = getMountData(player);
        return spawnMount(player, data.getSelectedSkin());
    }

    public boolean spawnMount(Player player, MountSkin skin) {
        if (plugin.getShowroomManager().isInShowroom(player.getUniqueId())) {
            player.sendMessage(TextUtil.color("&c✖ Sal primero del Showroom 3D para invocar tu montura."));
            return false;
        }
        MountData data = getMountData(player);
        if (!data.hasUnlockedSkin(skin)) {
            player.sendMessage(TextUtil.color("&c✖ Aún no tienes desbloqueada la skin &f" + skin.getDisplayName() + "&c. Visita el Showroom 3D para adquirirla."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return false;
        }

        if (hasActiveMount(player)) {
            despawnMount(player, false);
        }

        int maxStamina = getMaxStaminaSeconds();
        if (data.isInCooldown(maxStamina)) {
            long remaining = data.getRemainingCooldownSeconds(maxStamina);
            player.sendMessage(plugin.getMessage("in-cooldown").replace("%time%", formatTime(remaining)));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return false;
        }

        Location loc = player.getLocation();
        if (loc.getWorld() == null) return false;

        AbstractHorse horseEntity = spawnConfiguredHorse(loc, skin, data.getLevel(), player);
        if (horseEntity == null) return false;

        horseEntity.addPassenger(player);
        ActiveMount am = new ActiveMount(player.getUniqueId(), horseEntity, skin, data.getLevel());
        activeMounts.put(player.getUniqueId(), am);
        entityIndex.put(horseEntity.getUniqueId(), am);
        data.setSelectedSkin(skin);

        MountAnimationPlayer.playEnter(plugin, loc, skin, null);
        player.sendMessage(plugin.getMessage("spawned")
                .replace("%mount%", skin.getDisplayName())
                .replace("%level%", String.valueOf(data.getLevel())));
        return true;
    }

    private AbstractHorse spawnConfiguredHorse(Location loc, MountSkin skin, int level, Player owner) {
        MountTier tier = MountTier.forLevel(level);
        AbstractHorse entity;

        if (skin.getEntityType() == EntityType.SKELETON_HORSE) {
            SkeletonHorse sk = (SkeletonHorse) loc.getWorld().spawnEntity(loc, EntityType.SKELETON_HORSE);
            sk.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            entity = sk;
        } else if (skin.getEntityType() == EntityType.ZOMBIE_HORSE) {
            ZombieHorse zb = (ZombieHorse) loc.getWorld().spawnEntity(loc, EntityType.ZOMBIE_HORSE);
            zb.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            entity = zb;
        } else {
            Horse horse = (Horse) loc.getWorld().spawnEntity(loc, EntityType.HORSE);
            if (skin.getColor() != null) horse.setColor(skin.getColor());
            if (skin.getStyle() != null) horse.setStyle(skin.getStyle());
            horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            horse.getInventory().setArmor(tier.createArmorStack());
            entity = horse;
        }

        entity.setTamed(true);
        entity.setOwner(owner);
        entity.setAdult();
        entity.setPersistent(false);
        entity.setRemoveWhenFarAway(false);
        entity.setInvulnerable(false); // Vida real escalable 20 -> 60 HP y armadura real (protegido contra robo y dupes)

        applyLevelStats(entity, level);
        entity.customName(TextUtil.component("&" + tier.getHexColor() + "&lNv." + level + " &f" + skin.getDisplayName() + " &8| &7" + owner.getName()));
        entity.setCustomNameVisible(true);
        return entity;
    }

    public void applyLevelStats(AbstractHorse entity, int level) {
        double speed = MountTier.speedForLevel(level);
        double maxHp = MountTier.healthForLevel(level);
        double jump = MountTier.jumpForLevel(level);

        AttributeInstance speedAttr = getAttr(entity, "movement_speed", Attribute.GENERIC_MOVEMENT_SPEED);
        if (speedAttr != null) speedAttr.setBaseValue(speed);

        AttributeInstance hpAttr = getAttr(entity, "max_health", Attribute.GENERIC_MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(maxHp);
            entity.setHealth(maxHp);
        }

        AttributeInstance jumpAttr = getAttr(entity, "jump_strength", Attribute.GENERIC_JUMP_STRENGTH);
        if (jumpAttr != null) jumpAttr.setBaseValue(jump);

        if (entity instanceof Horse horse) {
            horse.getInventory().setArmor(MountTier.forLevel(level).createArmorStack());
        }
    }

    private AttributeInstance getAttr(AbstractHorse entity, String key, Attribute fallback) {
        Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(key));
        if (a == null) a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic." + key));
        if (a == null) a = fallback;
        return a != null ? entity.getAttribute(a) : null;
    }

    public boolean upgradeLevel(Player player) {
        MountData data = getMountData(player);
        int cur = data.getLevel();
        if (cur >= MountTier.MAX_LEVEL) {
            player.sendMessage(TextUtil.color("&#FEEB00&lMONTURAS &8| &aTu corcel ya está al nivel máximo (&eNv." + MountTier.MAX_LEVEL + "&a)."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
            return false;
        }

        double cost = getUpgradeCost(cur);
        if (!plugin.getEconomyBridge().withdrawVault(player, cost)) {
            double bal = plugin.getEconomyBridge().getVaultBalance(player);
            player.sendMessage(TextUtil.color("&c✖ Necesitas &e$" + TextUtil.formatMoney(cost) + " &cpara subir a Nivel " + (cur + 1)
                    + " &8(Tienes: &f$" + TextUtil.formatMoney(bal) + "&8)."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 0.9f);
            return false;
        }

        MountTier oldTier = data.getTier();
        int nextLvl = cur + 1;
        data.setLevel(nextLvl);
        MountTier newTier = data.getTier();
        saveDataAsync();

        // Actualizar montura activa en vivo si esta montado
        ActiveMount am = activeMounts.get(player.getUniqueId());
        if (am != null && am.getEntity().isValid()) {
            am.setLevel(nextLvl);
            applyLevelStats(am.getEntity(), nextLvl);
            am.getEntity().customName(TextUtil.component("&" + newTier.getHexColor() + "&lNv." + nextLvl + " &f" + am.getSkin().getDisplayName() + " &8| &7" + player.getName()));
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.25f);
        if (newTier != oldTier) {
            player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, 1.0f, 1.15f);
            player.sendMessage(TextUtil.color("&#FEEB00&l⚡ ¡NUEVA ARMADURA DESBLOQUEADA! &fTu corcel ascendió a &eNv." + nextLvl
                    + " &8(" + newTier.getArmorLabel() + "&8)."));
        } else {
            player.sendMessage(TextUtil.color("&#FEEB00&lMONTURAS &8| &aCorcel mejorado a &eNv." + nextLvl + "&a! &7Vel: &f"
                    + MountTier.formatBlocksPerSecond(MountTier.speedForLevel(nextLvl))
                    + " &8| &7Vida: &c" + (int) MountTier.healthForLevel(nextLvl) + " HP"));
        }
        return true;
    }

    public boolean purchaseSkin(Player player, MountSkin skin) {
        MountData data = getMountData(player);
        if (data.hasUnlockedSkin(skin)) {
            data.setSelectedSkin(skin);
            saveDataAsync();
            return true;
        }

        int price = skin.getZafiroPrice();
        if (!plugin.getEconomyBridge().withdrawZafiros(player.getUniqueId(), price)) {
            int bal = plugin.getEconomyBridge().getZafiros(player.getUniqueId());
            player.sendMessage(TextUtil.color("&c✖ Necesitas &b💎 " + price + " Zafiros &cpara comprar &f" + skin.getDisplayName()
                    + " &8(Tienes: &b" + bal + "&8)."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 0.9f);
            return false;
        }

        data.unlockSkin(skin);
        data.setSelectedSkin(skin);
        saveDataAsync();

        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.95f, 1.2f);
        player.sendMessage(TextUtil.color("&#FEEB00&lSHOWROOM &8| &a✔ Has comprado y equipado &" + skin.getRarity().getHex()
                + "&l" + skin.getDisplayName() + " &apor &b💎 " + price + " Zafiros&a."));
        return true;
    }

    private void startTasks() {
        // Estamina cada 20 ticks (1s)
        staminaTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int maxStamina = getMaxStaminaSeconds();
            int cdSec = getCooldownSeconds();

            for (Map.Entry<UUID, ActiveMount> entry : activeMounts.entrySet()) {
                Player player = Bukkit.getPlayer(entry.getKey());
                ActiveMount am = entry.getValue();
                if (player == null || !player.isOnline() || !am.getEntity().isValid()
                        || !am.getEntity().getPassengers().contains(player)) {
                    activeMounts.remove(entry.getKey());
                    entityIndex.remove(am.getEntity().getUniqueId());
                    am.despawn();
                    continue;
                }

                MountData md = getMountData(player);
                md.consumeStamina(1, cdSec);

                if (plugin.getConfig().getBoolean("settings.stamina-actionbar", true)) {
                    sendStaminaActionBar(player, md, maxStamina);
                }

                if (md.isInCooldown(maxStamina)) {
                    activeMounts.remove(entry.getKey());
                    entityIndex.remove(am.getEntity().getUniqueId());
                    am.despawn();
                    player.sendMessage(plugin.getMessage("exhausted"));
                    player.playSound(player.getLocation(), Sound.ENTITY_HORSE_BREATHE, 1.0f, 0.8f);
                }
            }
        }, 20L, 20L);

        // Estelas (trace) cada 3 ticks, solo cuando el corcel se mueve (culling 28 bloques)
        traceTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (activeMounts.isEmpty()) return;
            for (ActiveMount am : activeMounts.values()) {
                if (!am.getEntity().isValid()) continue;
                if (!am.consumeMovedCheck()) continue;
                Location loc = am.getEntity().getLocation();
                MountAnimationPlayer.playTraceStep(loc, am.getSkin(), null);
                // Particulas doradas extra en nivel 30 Leyenda
                if (am.getLevel() >= MountTier.MAX_LEVEL) {
                    loc.getWorld().spawnParticle(Particle.DUST, loc.clone().add(0, 0.9, 0), 1, 0.3, 0.2, 0.3, 0,
                            new Particle.DustOptions(Color.fromRGB(254, 235, 0), 1.1f));
                }
            }
        }, 3L, 3L);

        // Auto-guardado periodico cada 5 min
        autoSaveTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::saveDataSync, 6000L, 6000L);
    }

    private void sendStaminaActionBar(Player player, MountData md, int maxStamina) {
        int current = md.getRemainingStaminaSeconds(maxStamina);
        int totalUnits = 12;
        float percent = maxStamina > 0 ? Math.min(1.0f, Math.max(0.0f, (float) current / (float) maxStamina)) : 0f;
        int filled = (int) (totalUnits * percent);
        int empty = totalUnits - filled;

        String bar = "&a" + "■".repeat(filled) + "&7" + "■".repeat(empty);
        player.sendActionBar(TextUtil.component(
                "&#FEEB00⚡ Nv." + md.getLevel() + " &8| &f" + formatTime(current) + " &8[" + bar + "&8]"
        ));
    }

    public static String formatTime(long totalSeconds) {
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) return String.format("%02dh %02dm", hours, minutes);
        return String.format("%02dm %02ds", minutes, seconds);
    }

    public void cleanup() {
        if (staminaTask != null) staminaTask.cancel();
        if (traceTask != null) traceTask.cancel();
        if (autoSaveTask != null) autoSaveTask.cancel();
        for (ActiveMount am : activeMounts.values()) {
            am.despawn();
        }
        activeMounts.clear();
        entityIndex.clear();
        saveDataSync();
    }
}
