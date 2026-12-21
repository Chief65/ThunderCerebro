package com.thunderstudios.halloweencore.harvest;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.concurrent.ThreadLocalRandom;

public class HarvestFieldListener implements Listener {

    private final ThunderHalloweenCorePlugin plugin;
    private final HarvestFieldManager manager;

    public HarvestFieldListener(ThunderHalloweenCorePlugin plugin, HarvestFieldManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        HarvestZone zone = manager.getZoneAt(block.getLocation());

        if (zone == null) {
            if (manager.isSoilProtected(block.getLocation())) {
                Player p = event.getPlayer();
                if (!(p.hasPermission("thunderhalloween.admin") && p.getGameMode() == GameMode.CREATIVE && p.isSneaking())) {
                    event.setCancelled(true);
                }
            }
            return;
        }

        Player player = event.getPlayer();
        if (player.hasPermission("thunderhalloween.admin") && player.getGameMode() == GameMode.CREATIVE && player.isSneaking()) {
            return;
        }

        // Bypass limpio de WorldGuard
        event.setCancelled(true);
        processHarvest(player, block, zone);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL) {
            Block clicked = event.getClickedBlock();
            if (clicked != null && clicked.getType() == Material.FARMLAND) {
                if (manager.isSoilProtected(clicked.getLocation())) {
                    event.setCancelled(true);
                }
            }
            return;
        }

        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getHand() == EquipmentSlot.HAND) {
            Block clicked = event.getClickedBlock();
            if (clicked == null) return;

            HarvestZone zone = manager.getZoneAt(clicked.getLocation());
            if (zone != null && clicked.getType() == zone.getCropMaterial()) {
                event.setCancelled(true);
                processHarvest(event.getPlayer(), clicked, zone);
            }
        }
    }

    private void processHarvest(Player player, Block block, HarvestZone zone) {
        if (block.getType() != zone.getCropMaterial()) {
            return;
        }

        Location loc = block.getLocation();
        if (manager.getGrowingBlocks().contains(loc)) {
            return;
        }

        if (block.getBlockData() instanceof Ageable ageable && ageable.getAge() < ageable.getMaximumAge()) {
            return;
        }

        // Marcar antes de entregar para evitar doble cosecha en el mismo tick
        manager.getGrowingBlocks().add(loc);

        // 1. Entregar 1-3 del objeto base (red_shrub) + rolls de fire_coral y crimson_fungus
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int minBase = plugin.getConfig().getInt("harvest-fields.drops.base-min", 1);
        int maxBase = plugin.getConfig().getInt("harvest-fields.drops.base-max", 3);
        int baseAmt = (minBase >= maxBase) ? minBase : rng.nextInt(minBase, maxBase + 1);
        if (baseAmt > 0) {
            giveOrDrop(player, loc, HarvestPlantType.RED_SHRUB.buildItem(plugin, baseAmt));
        }

        double fireChance = plugin.getConfig().getDouble("harvest-fields.drops.fire-coral-chance", 0.12);
        boolean gotFire = rng.nextDouble() < fireChance;
        if (gotFire) {
            giveOrDrop(player, loc, HarvestPlantType.FIRE_CORAL.buildItem(plugin, 1));
        }

        double fungusChance = plugin.getConfig().getDouble("harvest-fields.drops.crimson-fungus-chance", 0.03);
        boolean gotFungus = rng.nextDouble() < fungusChance;
        if (gotFungus) {
            giveOrDrop(player, loc, HarvestPlantType.CRIMSON_FUNGUS.buildItem(plugin, 1));
        }

        // 2. Sonidos compuestos + Holograma fugaz en drops especiales
        player.playSound(loc, Sound.BLOCK_CROP_BREAK, SoundCategory.BLOCKS, 0.8f, 1.0f);
        player.playSound(loc, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.45f);
        player.playSound(loc, Sound.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, SoundCategory.BLOCKS, 0.6f, 1.25f);
        if (gotFire || gotFungus) {
            player.playSound(loc, Sound.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.7f, 1.25f);
            player.playSound(loc, Sound.ITEM_BUNDLE_INSERT, SoundCategory.PLAYERS, 0.95f, 1.15f);
            double yOffset = 0.95;
            if (gotFire) {
                spawnFloatingDropHologram(loc.clone().add(0.5, yOffset, 0.5),
                        "&#FF6A00+1 &lFlor de Ámbar Ígneo\n&#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐");
                yOffset += 0.55;
            }
            if (gotFungus) {
                spawnFloatingDropHologram(loc.clone().add(0.5, yOffset, 0.5),
                        "&#FF6A00+1 &lHongo del Inframundo\n&#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐");
            }
        }

        // 3. Partículas
        try {
            player.getWorld().spawnParticle(
                    Particle.BLOCK,
                    loc.clone().add(0.5, 0.3, 0.5),
                    10,
                    0.2, 0.2, 0.2,
                    zone.getCropMaterial().createBlockData()
            );
        } catch (Throwable ignored) {}

        // 4. ActionBar
        String ab = plugin.getConfig().getString("harvest-fields.actionbar-text",
                "&#FF6A00🌿 &fEntrega tus plantas en el NPC de &e&lEntregas");
        if (ab != null && !ab.isEmpty()) {
            player.sendActionBar(ColorUtil.component(ab));
        }

        // 5. Asegurar suelo
        Block soil = block.getRelative(BlockFace.DOWN);
        if (soil.getType() != zone.getSoilMaterial()) {
            soil.setType(zone.getSoilMaterial(), false);
        }
        if (soil.getBlockData() instanceof Farmland f && f.getMoisture() < f.getMaximumMoisture()) {
            f.setMoisture(f.getMaximumMoisture());
            soil.setBlockData(f, false);
        }

        // 6. Regeneración (Ageable secuencial o no-Ageable por temporizador)
        if (block.getBlockData() instanceof Ageable) {
            block.setType(zone.getCropMaterial(), false);
            if (block.getBlockData() instanceof Ageable a) {
                a.setAge(0);
                block.setBlockData(a, false);
            }
            int maxAge = (block.getBlockData() instanceof Ageable a) ? a.getMaximumAge() : 7;
            long intervalTicks = zone.getGrowthIntervalTicks(maxAge);

            new BukkitRunnable() {
                int currentAge = 0;

                @Override
                public void run() {
                    if (block.getType() != zone.getCropMaterial()) {
                        manager.getGrowingBlocks().remove(loc);
                        cancel();
                        return;
                    }
                    currentAge++;
                    if (block.getBlockData() instanceof Ageable a) {
                        int targetAge = Math.min(currentAge, a.getMaximumAge());
                        a.setAge(targetAge);
                        block.setBlockData(a, false);
                        if (targetAge >= a.getMaximumAge()) {
                            spawnReadyParticles(loc);
                            manager.getGrowingBlocks().remove(loc);
                            cancel();
                        }
                    } else {
                        manager.getGrowingBlocks().remove(loc);
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, intervalTicks, intervalTicks);
        } else {
            block.setType(Material.AIR, false);
            long regenTicks = zone.getRegenDelaySeconds() * 20L;
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (block.getType().isAir()) {
                        block.setType(zone.getCropMaterial(), false);
                        spawnReadyParticles(loc);
                    }
                    manager.getGrowingBlocks().remove(loc);
                }
            }.runTaskLater(plugin, regenTicks);
        }
    }

    private void spawnFloatingDropHologram(Location startLoc, String text) {
        if (startLoc.getWorld() == null) return;
        try {
            TextDisplay display = startLoc.getWorld().spawn(startLoc, TextDisplay.class, td -> {
                td.text(ColorUtil.component(text));
                td.setBillboard(Display.Billboard.CENTER);
                td.setShadowed(true);
                td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                td.setPersistent(false);
            });
            new BukkitRunnable() {
                int ticks = 0;

                @Override
                public void run() {
                    if (!display.isValid() || ticks >= 24) {
                        display.remove();
                        cancel();
                        return;
                    }
                    display.teleport(display.getLocation().add(0, 0.04, 0));
                    ticks++;
                }
            }.runTaskTimer(plugin, 1L, 1L);
        } catch (Throwable ignored) {}
    }

    private void spawnReadyParticles(Location loc) {
        try {
            if (loc.getWorld() != null) {
                loc.getWorld().spawnParticle(
                        Particle.HAPPY_VILLAGER,
                        loc.clone().add(0.5, 0.45, 0.5),
                        2, 0.12, 0.12, 0.12, 0
                );
            }
        } catch (Throwable ignored) {}
    }

    private void giveOrDrop(Player player, Location loc, ItemStack item) {
        boolean giveInv = plugin.getConfig().getBoolean("harvest-fields.give-to-inventory", true);
        if (giveInv) {
            HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(item);
            for (ItemStack rem : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        } else {
            player.getWorld().dropItemNaturally(loc.clone().add(0.5, 0.3, 0.5), item);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMoistureChange(MoistureChangeEvent event) {
        if (manager.isSoilProtected(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent event) {
        Location loc = event.getBlock().getLocation();
        if (manager.isSoilProtected(loc) || manager.getZoneAt(loc) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (HarvestPlantType.isCustomPlant(plugin, event.getItemInHand())) {
            event.setCancelled(true);
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("thunderhalloween.admin") && player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        Location loc = event.getBlock().getLocation();
        if (manager.getZoneAt(loc) != null || manager.isSoilProtected(loc)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCraftItem(CraftItemEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (HarvestPlantType.isCustomPlant(plugin, item)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onWaterFlow(BlockFromToEvent event) {
        Location loc = event.getToBlock().getLocation();
        if (manager.getZoneAt(loc) != null || manager.isSoilProtected(loc)) {
            event.setCancelled(true);
        }
    }
}
