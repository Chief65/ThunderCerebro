package com.thundermc.rtp;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class FloatingWorldManager implements Listener {

    private final ThunderRTPPlugin plugin;
    private final NamespacedKey entityTagKey;
    private final List<WorldNode> nodes = new ArrayList<>();
    private BukkitTask animTask;
    private long tickCounter = 0L;

    public FloatingWorldManager(ThunderRTPPlugin plugin) {
        this.plugin = plugin;
        this.entityTagKey = new NamespacedKey(plugin, "rtp_world_node");
    }

    public void start() {
        stop();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            purgeAllOrphans();
            spawnConfiguredNodes();
            startAnimationLoop();
        }, 15L);
    }

    public void reload() {
        start();
    }

    public void stop() {
        if (animTask != null) {
            animTask.cancel();
            animTask = null;
        }
        for (WorldNode n : nodes) {
            n.remove();
        }
        nodes.clear();
        purgeAllOrphans();
    }

    public boolean addNodeAt(Location playerLoc) {
        Location base = playerLoc.getBlock().getLocation().add(0.5, 0.0, 0.5);
        List<String> locs = new ArrayList<>(plugin.getConfig().getStringList("floating-world.locations"));
        String serialized = serializeLoc(base);
        if (!locs.contains(serialized)) {
            locs.add(serialized);
            plugin.getConfig().set("floating-world.locations", locs);
            plugin.saveConfig();
        }
        WorldNode node = new WorldNode(base);
        spawnNodeEntities(node);
        nodes.add(node);
        return true;
    }

    public int removeNearestNode(Location playerLoc, double maxRadius) {
        List<String> locs = new ArrayList<>(plugin.getConfig().getStringList("floating-world.locations"));
        int removed = 0;
        Iterator<WorldNode> it = nodes.iterator();
        while (it.hasNext()) {
            WorldNode n = it.next();
            if (n.baseLoc.getWorld() != null && n.baseLoc.getWorld().equals(playerLoc.getWorld())
                    && n.baseLoc.distance(playerLoc) <= maxRadius) {
                n.remove();
                locs.remove(serializeLoc(n.baseLoc));
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            plugin.getConfig().set("floating-world.locations", locs);
            plugin.saveConfig();
        }
        return removed;
    }

    private void spawnConfiguredNodes() {
        for (String raw : plugin.getConfig().getStringList("floating-world.locations")) {
            Location loc = deserializeLoc(raw);
            if (loc == null || loc.getWorld() == null) continue;
            WorldNode node = new WorldNode(loc);
            if (loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                spawnNodeEntities(node);
            }
            nodes.add(node);
        }
    }

    private void spawnNodeEntities(WorldNode node) {
        node.remove();
        World w = node.baseLoc.getWorld();
        if (w == null) return;

        float scale = (float) plugin.getConfig().getDouble("floating-world.scale", 2.15);
        double yOff = plugin.getConfig().getDouble("floating-world.y-offset", 1.45);
        float hbW = (float) plugin.getConfig().getDouble("floating-world.hitbox-width", 1.65);
        float hbH = (float) plugin.getConfig().getDouble("floating-world.hitbox-height", 1.85);

        Location dispLoc = node.baseLoc.clone().add(0.0, yOff, 0.0);
        ItemDisplay display = w.spawn(dispLoc, ItemDisplay.class, e -> {
            e.setItemStack(buildWorldHead());
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setBillboard(Display.Billboard.FIXED);
            e.setTransformation(buildTransform(scale, 0.0f, 0.0f));
            e.setInterpolationDelay(0);
            e.setInterpolationDuration(4);
            e.setPersistent(false);
            e.getPersistentDataContainer().set(entityTagKey, PersistentDataType.BYTE, (byte) 1);
        });
        node.display = display;

        Location hbLoc = node.baseLoc.clone().add(0.0, Math.max(0.1, yOff - hbH * 0.5), 0.0);
        Interaction interaction = w.spawn(hbLoc, Interaction.class, e -> {
            e.setInteractionWidth(hbW);
            e.setInteractionHeight(hbH);
            e.setResponsive(true);
            e.setPersistent(false);
            e.getPersistentDataContainer().set(entityTagKey, PersistentDataType.BYTE, (byte) 1);
        });
        node.interaction = interaction;

        // Holograma de 2 líneas arriba sin fondo (igual que CrateEffects)
        double holoY = plugin.getConfig().getDouble("floating-world.hologram.y-offset", 2.95);
        float holoScale = (float) plugin.getConfig().getDouble("floating-world.hologram.scale", 1.10);
        List<String> lines = plugin.getConfig().getStringList("floating-world.hologram.lines");
        if (lines.isEmpty()) {
            lines = List.of("&#1DC8FF&lᴇxᴘʟᴏʀᴀᴄɪÓɴ", "&7ᴄʟɪᴄᴋ ᴘᴀʀᴀ ᴀʙʀɪʀ ᴍᴇɴú");
        }
        String joined = String.join("\n", lines);
        Location holoLoc = node.baseLoc.clone().add(0.0, holoY, 0.0);
        TextDisplay holo = w.spawn(holoLoc, TextDisplay.class, e -> {
            e.text(TextUtil.legacy(joined));
            e.setBillboard(Display.Billboard.CENTER);
            e.setShadowed(true);
            e.setSeeThrough(false);
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.setAlignment(TextDisplay.TextAlignment.CENTER);
            e.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new AxisAngle4f(0, 0, 0, 1),
                    new Vector3f(holoScale, holoScale, holoScale),
                    new AxisAngle4f(0, 0, 0, 1)
            ));
            e.setPersistent(false);
            e.getPersistentDataContainer().set(entityTagKey, PersistentDataType.BYTE, (byte) 1);
        });
        node.hologram = holo;
    }

    private void startAnimationLoop() {
        tickCounter = 0L;
        animTask = new BukkitRunnable() {
            @Override
            public void run() {
                tickCounter += 4;
                float scale = (float) plugin.getConfig().getDouble("floating-world.scale", 2.15);
                double bobAmp = plugin.getConfig().getDouble("floating-world.bob-amplitude", 0.14);
                double bobSpd = plugin.getConfig().getDouble("floating-world.bob-speed", 0.08);
                float spinSpd = (float) plugin.getConfig().getDouble("floating-world.spin-speed", 2.2);

                for (WorldNode n : nodes) {
                    World w = n.baseLoc.getWorld();
                    if (w == null || !w.isChunkLoaded(n.baseLoc.getBlockX() >> 4, n.baseLoc.getBlockZ() >> 4)) continue;

                    boolean nearby = false;
                    for (Player p : w.getPlayers()) {
                        if (p.getLocation().distanceSquared(n.baseLoc) <= 2304.0) {
                            nearby = true;
                            break;
                        }
                    }
                    if (!nearby) continue;

                    if (n.display == null || !n.display.isValid() || n.interaction == null || !n.interaction.isValid()) {
                        spawnNodeEntities(n);
                        continue;
                    }

                    n.yaw = (n.yaw + spinSpd) % 360.0f;
                    float bobY = (float) (Math.sin(tickCounter * bobSpd) * bobAmp);
                    n.display.setInterpolationDelay(0);
                    n.display.setInterpolationDuration(4);
                    n.display.setTransformation(buildTransform(scale, n.yaw, bobY));

                    // Nubes animadas orbitando alrededor del mundo gigante
                    if (tickCounter % 8 == 0) {
                        double yOff = plugin.getConfig().getDouble("floating-world.y-offset", 2.35);
                        double centerY = n.baseLoc.getY() + yOff + bobY;
                        double cx = n.baseLoc.getX();
                        double cz = n.baseLoc.getZ();
                        double cloudR = Math.max(1.2, scale * 0.56);
                        double baseAng = (tickCounter * 0.05) % (Math.PI * 2.0);
                        for (int c = 0; c < 3; c++) {
                            double th = baseAng + (c * Math.PI * 2.0 / 3.0);
                            double cy = centerY + Math.sin(tickCounter * 0.04 + c * 2.1) * (scale * 0.16);
                            double px = cx + Math.cos(th) * cloudR;
                            double pz = cz + Math.sin(th) * cloudR;
                            w.spawnParticle(Particle.CLOUD, px, cy, pz, 2, 0.18, 0.04, 0.18, 0.002);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 4L, 4L);
    }

    private Transformation buildTransform(float scale, float yawDeg, float bobY) {
        float rad = (float) Math.toRadians(yawDeg);
        return new Transformation(
                new Vector3f(0.0f, bobY, 0.0f),
                new AxisAngle4f(rad, 0.0f, 1.0f, 0.0f),
                new Vector3f(scale, scale, scale),
                new AxisAngle4f(0.0f, 0.0f, 1.0f, 0.0f)
        );
    }

    private ItemStack buildWorldHead() {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta != null) {
            String b64 = plugin.getConfig().getString("floating-world.texture", "");
            try {
                String json = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
                int idx = json.indexOf("http");
                if (idx >= 0) {
                    int end = json.indexOf('"', idx);
                    if (end > idx) {
                        String urlStr = json.substring(idx, end);
                        PlayerProfile profile = Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(b64.getBytes(StandardCharsets.UTF_8)));
                        PlayerTextures textures = profile.getTextures();
                        textures.setSkin(new URL(urlStr));
                        profile.setTextures(textures);
                        meta.setOwnerProfile(profile);
                    }
                }
            } catch (Throwable ignored) {}
            head.setItemMeta(meta);
        }
        return head;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRightClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!(e.getRightClicked() instanceof Interaction inter)) return;
        if (!inter.getPersistentDataContainer().has(entityTagKey, PersistentDataType.BYTE)) return;
        e.setCancelled(true);
        plugin.getMenuGui().open(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onLeftClick(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Interaction inter)) return;
        if (!inter.getPersistentDataContainer().has(entityTagKey, PersistentDataType.BYTE)) return;
        e.setCancelled(true);
        if (e.getDamager() instanceof Player p) {
            plugin.getMenuGui().open(p);
        }
    }

    private void purgeAllOrphans() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getPersistentDataContainer().has(entityTagKey, PersistentDataType.BYTE)) {
                    e.remove();
                }
            }
        }
    }

    private String serializeLoc(Location loc) {
        return loc.getWorld().getName() + "," + loc.getX() + "," + loc.getY() + "," + loc.getZ();
    }

    private Location deserializeLoc(String raw) {
        if (raw == null) return null;
        String[] parts = raw.split(",");
        if (parts.length < 4) return null;
        World w = Bukkit.getWorld(parts[0].trim());
        if (w == null) return null;
        try {
            return new Location(w, Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static class WorldNode {
        final Location baseLoc;
        ItemDisplay display;
        Interaction interaction;
        TextDisplay hologram;
        float yaw = 0.0f;

        WorldNode(Location baseLoc) {
            this.baseLoc = baseLoc;
        }

        void remove() {
            if (display != null && display.isValid()) display.remove();
            if (interaction != null && interaction.isValid()) interaction.remove();
            if (hologram != null && hologram.isValid()) hologram.remove();
        }
    }
}
