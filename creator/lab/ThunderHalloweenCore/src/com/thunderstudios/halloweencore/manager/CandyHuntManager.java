package com.thunderstudios.halloweencore.manager;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.BedrockCompat;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Skull;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CandyHuntManager {

    // 57607 - Candy Bowl Pumpkin (sin descubrir)
    private static final String UNCLAIMED_B64 =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYzY4ZjFjMzM2MjViNGI0NGMzNjdiNTRjNTRhYmQxY2VhMDg4MzQ1MWYxN2Q0ZjcwM2JhM2E4N2JiOWI4MDM3In19fQ==";

    // 129065 - Balloon Black (ya reclamada)
    private static final String CLAIMED_B64 =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZmJhODU4MzZiNzAwNWMzYmRlYzliYjI4NjQ0MjE3OTY5ZDMxNTRkZDAwNmM0YmRiMzI1NDY4ZjJlOWFkMTcyYSJ9fX0=";

    private static final Particle.DustOptions PURPLE_DUST =
            new Particle.DustOptions(Color.fromRGB(170, 70, 235), 0.75f);

    private final ThunderHalloweenCorePlugin plugin;
    private final NamespacedKey wandKey;
    private final Set<String> animatingKeys = ConcurrentHashMap.newKeySet();
    private final File guideFile;
    private final Map<String, String> customHints = new HashMap<>();
    private String guideWorld;
    private int guideX, guideY, guideZ;
    private float guideHoloYaw = 0f;
    private boolean hasGuideBlock = false;
    private UUID guideHoloUuid;
    private UUID guideHoloBackUuid;
    private BukkitTask ambientTask;
    private int tickCounter = 0;

    public CandyHuntManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.wandKey = new NamespacedKey(plugin, "thc_candy_wand");
        this.guideFile = new File(plugin.getDataFolder(), "candyguide.yml");
        loadGuideConfig();
    }

    public void startTasks() {
        stopTasks();
        this.ambientTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAmbient, 20L, 20L);
        updateGuideHologram();
    }

    public void stopTasks() {
        if (ambientTask != null) {
            ambientTask.cancel();
            ambientTask = null;
        }
        cleanupGuideHologram();
    }

    private void tickAmbient() {
        tickCounter++;
        boolean playAudioAndSync = (tickCounter % 3 == 0);
        if (tickCounter % 5 == 0) {
            updateGuideHologram();
        }
        HalloweenDatabase db = plugin.getDatabase();
        if (db.getAllCandies().isEmpty()) return;

        for (HalloweenDatabase.ChestNode node : db.getAllCandies()) {
            World w = Bukkit.getWorld(node.world);
            if (w == null) continue;
            Location center = new Location(w, node.x + 0.5, node.y + 0.45, node.z + 0.5);

            for (Player p : w.getPlayers()) {
                double distSq = p.getLocation().distanceSquared(center);
                if (distSq > 48.0 * 48.0) continue;

                HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(p.getUniqueId(), p.getName());
                if (stats.claimedCandies.contains(node.id)) {
                    if (playAudioAndSync) {
                        sendClaimedHeadToPlayer(p, w.getBlockAt(node.x, node.y, node.z));
                    }
                } else if (distSq <= 18.0 * 18.0) {
                    p.spawnParticle(Particle.DUST, center, 2, 0.22, 0.22, 0.22, 0.0, PURPLE_DUST);
                    if (BedrockCompat.isBedrock(p)) {
                        p.spawnParticle(Particle.WITCH, center, 2, 0.25, 0.25, 0.25, 0.01);
                    }
                    if (playAudioAndSync) {
                        p.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.35f, 1.35f);
                    }
                }
            }
        }
    }

    public ItemStack createWand() {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD, 1);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color("&#FF6A00🍬 &6&lVarita de Caramelos &8(&7Admin&8)"));
            meta.setLore(List.of(
                    ColorUtil.color("&8ʜᴀɴꜱᴇʟ ʏ ɢʀᴇᴛᴇʟʟ • ᴀᴅᴍɪɴ"),
                    "",
                    ColorUtil.color(" &7ᴄᴏɴᴛʀᴏʟᴇꜱ"),
                    ColorUtil.color("  &8● &eClick Derecho &7en un bloque: Colocar caramelo"),
                    ColorUtil.color("  &8● &cShift + Click Izquierdo&7: Eliminar caramelo"),
                    "",
                    ColorUtil.color(" &7Máximo recomendado: &e10 caramelos")
            ));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
            wand.setItemMeta(meta);
        }
        return wand;
    }

    public boolean isWand(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public void handleWandClick(Player player, Block block, boolean isLeftClick) {
        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
        HalloweenDatabase db = plugin.getDatabase();

        if (isLeftClick) {
            if (!player.isSneaking()) return;
            if (db.removeCandyAt(block.getWorld().getName(), block.getX(), block.getY(), block.getZ())) {
                block.setType(Material.AIR);
                player.playSound(block.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.8f, 1.2f);
                player.sendMessage(ColorUtil.color(prefix + "&eCaramelo eliminado. &7Total actual: &f"
                        + db.getAllCandies().size()));
            } else {
                player.sendMessage(ColorUtil.color(prefix + "&cEste bloque no era un caramelo registrado."));
            }
            return;
        }

        // Click derecho: transformar en cabeza 57607 y registrar
        if (db.getCandyAt(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()) != null) {
            applyHeadTextureToBlock(block, UNCLAIMED_B64);
            player.sendMessage(ColorUtil.color(prefix + "&eCaramelo actualizado en esta posición. &7Total: &f"
                    + db.getAllCandies().size()));
            return;
        }

        String id = "candy_" + System.currentTimeMillis() + "_" + (db.getAllCandies().size() + 1);
        applyHeadTextureToBlock(block, UNCLAIMED_B64);
        db.addCandy(id, block.getWorld().getName(), block.getX(), block.getY(), block.getZ());

        player.playSound(block.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
        player.sendMessage(ColorUtil.color(prefix + "&a¡Caramelo #&e" + db.getAllCandies().size()
                + " &acolocado y registrado!"));
    }

    public boolean handleCandyInteract(Player player, Block block) {
        HalloweenDatabase db = plugin.getDatabase();
        HalloweenDatabase.ChestNode node = db.getCandyAt(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        if (node == null) return false;

        String prefix = plugin.getConfig().getString("settings.prefix", "&#FF6A00🎃 &8┃ &r");
        HalloweenDatabase.PlayerStats stats = db.getOrCreateStats(player.getUniqueId(), player.getName());
        int totalCandies = db.getAllCandies().size();

        if (stats.claimedCandies.contains(node.id)) {
            sendClaimedHeadToPlayer(player, block);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.9f);
            player.sendActionBar(ColorUtil.component("&#FF6A00🍬 &7Ya recogiste este caramelo &8(&e"
                    + stats.claimedCandies.size() + "&7/&e" + totalCandies + "&8)"));
            return true;
        }

        String lockKey = player.getUniqueId() + ":" + node.id;
        if (!animatingKeys.add(lockKey)) {
            return true;
        }

        db.markCandyClaimed(player.getUniqueId(), player.getName(), node.id);
        int foundNow = stats.claimedCandies.size();

        // Entregar recompensas por caramelo: 1 Super, 1 Rara, 1 Esencia
        String essenceId = plugin.getConfig().getString("items.essence-serveritem-id", "esenciadeboss");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " super 1");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates key give " + player.getName() + " rara 1");
        plugin.getBridge().giveServerItem(player, essenceId, 1);

        BedrockCompat.sendMessage(player, prefix + "&a¡Caramelo encontrado! &8(&e" + foundNow + "/" + totalCandies
                + "&8) &7▶ &a1x Super &7+ &b1x Rara &7+ &61x Esencia");

        // Animación sencilla al descubrirlo y luego cambio a cabeza reclamada (129065)
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    animatingKeys.remove(lockKey);
                    cancel();
                    return;
                }
                if (step < 10) {
                    double angle = step * 0.7;
                    double rx = Math.cos(angle) * 0.45;
                    double rz = Math.sin(angle) * 0.45;
                    Location pLoc = center.clone().add(rx, step * 0.08, rz);
                    player.spawnParticle(Particle.DUST, pLoc, 3, 0.05, 0.05, 0.05, 0.0, PURPLE_DUST);
                    player.spawnParticle(Particle.HAPPY_VILLAGER, center, 2, 0.25, 0.25, 0.25, 0.0);
                    if (step == 0) {
                        player.playSound(center, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.9f, 1.3f);
                    }
                    step++;
                } else {
                    animatingKeys.remove(lockKey);
                    sendClaimedHeadToPlayer(player, block);
                    player.playSound(center, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.45f);

                    if (totalCandies > 0 && foundNow >= totalCandies && !stats.candiesCompleted) {
                        stats.candiesCompleted = true;
                        db.savePlayerAsync(stats);
                        plugin.getBridge().giveServerItem(player, essenceId, 16);
                        BedrockCompat.playRewardSound(player, player.getLocation(), 1.0f, 1.15f);
                        BedrockCompat.sendMessage(player, prefix + "&6&l¡HAS ENCONTRADO TODOS LOS CARAMELOS! &a+16x Esencia de Boss");
                        plugin.getDragonNpcManager().playCompletionDialogue(player);
                    }
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);

        return true;
    }

    private void applyHeadTextureToBlock(Block block, String base64) {
        block.setType(Material.PLAYER_HEAD, false);
        if (block.getState() instanceof Skull skull) {
            PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), "CandyHead");
            profile.setProperty(new ProfileProperty("textures", base64));
            skull.setPlayerProfile(profile);
            skull.update(true, false);
        }
    }

    private void sendClaimedHeadToPlayer(Player player, Block block) {
        if (block.getType() != Material.PLAYER_HEAD) return;
        if (block.getState() instanceof Skull skull) {
            PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), "CandyClaimed");
            profile.setProperty(new ProfileProperty("textures", CLAIMED_B64));
            skull.setPlayerProfile(profile);
            player.sendBlockUpdate(block.getLocation(), skull);
        }
    }

    // ==================== BLOQUE GUIA DE CARAMELOS ====================

    public void setGuideBlock(Block block, float playerYaw) {
        if (block == null) return;
        cleanupGuideHologram();
        this.guideWorld = block.getWorld().getName();
        this.guideX = block.getX();
        this.guideY = block.getY();
        this.guideZ = block.getZ();
        this.guideHoloYaw = playerYaw + 180f;
        this.hasGuideBlock = true;
        saveGuideConfig();
        updateGuideHologram();
    }

    public boolean removeGuideBlock() {
        if (!hasGuideBlock) return false;
        this.hasGuideBlock = false;
        this.guideWorld = null;
        cleanupGuideHologram();
        saveGuideConfig();
        return true;
    }

    public boolean isGuideBlock(Block block) {
        if (!hasGuideBlock || block == null || guideWorld == null) return false;
        return block.getWorld().getName().equals(guideWorld)
                && block.getX() == guideX
                && block.getY() == guideY
                && block.getZ() == guideZ;
    }

    public ItemStack createCandyHeadItem(boolean claimed) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD, 1);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), claimed ? "CandyFound" : "CandyUnknown");
            profile.setProperty(new ProfileProperty("textures", claimed ? CLAIMED_B64 : UNCLAIMED_B64));
            meta.setPlayerProfile(profile);
            head.setItemMeta(meta);
        }
        return head;
    }

    public String getHintForCandy(HalloweenDatabase.ChestNode node) {
        if (node == null) return "&7Explora el mapa del evento.";
        String custom = customHints.get(node.id);
        if (custom != null && !custom.isBlank()) {
            return custom;
        }
        if (!hasGuideBlock || guideWorld == null || !guideWorld.equals(node.world)) {
            return "&7Altura aproximada: &eY ~ " + node.y;
        }
        int dx = node.x - guideX;
        int dz = node.z - guideZ;
        double dist = Math.hypot(dx, dz);
        String dir = cardinalDirection(dx, dz);
        String distBand = dist < 25 ? "Muy cerca (&a<" + Math.max(5, (int) dist + 5) + "m&7)"
                : dist < 60 ? "Cerca (&e~" + ((int) Math.round(dist / 5.0) * 5) + "m&7)"
                : dist < 120 ? "Media distancia (&6~" + ((int) Math.round(dist / 10.0) * 10) + "m&7)"
                : "Lejos (&c~" + ((int) Math.round(dist / 10.0) * 10) + "m&7)";
        int dy = node.y - guideY;
        String alt = dy > 6 ? "&bMás arriba &8(Y~" + node.y + ")"
                : dy < -6 ? "&3Más abajo &8(Y~" + node.y + ")"
                : "&aAltura similar &8(Y~" + node.y + ")";
        return "&7Dirección: &e" + dir + " &8• &7" + distBand + " &8• " + alt;
    }

    private String cardinalDirection(int dx, int dz) {
        if (dx == 0 && dz == 0) return "Aquí mismo";
        double angle = Math.toDegrees(Math.atan2(dz, dx));
        // 0 = Este (+X), 90 = Sur (+Z), -90 = Norte (-Z), +-180 = Oeste (-X)
        if (angle >= -22.5 && angle < 22.5) return "Este";
        if (angle >= 22.5 && angle < 67.5) return "Sureste";
        if (angle >= 67.5 && angle < 112.5) return "Sur";
        if (angle >= 112.5 && angle < 157.5) return "Suroeste";
        if (angle >= -67.5 && angle < -22.5) return "Noreste";
        if (angle >= -112.5 && angle < -67.5) return "Norte";
        if (angle >= -157.5 && angle < -112.5) return "Noroeste";
        return "Oeste";
    }

    private void updateGuideHologram() {
        if (!hasGuideBlock || guideWorld == null) return;
        World w = Bukkit.getWorld(guideWorld);
        if (w == null) return;
        double yOffset = plugin.getConfig().getDouble("holograms.candy-guide.y-offset", 1.65);
        float defScale = (float) plugin.getConfig().getDouble("holograms.candy-guide.scale", 1.0);
        int defAlpha = plugin.getConfig().getInt("holograms.candy-guide.background-alpha", 0);
        boolean defShadow = plugin.getConfig().getBoolean("holograms.candy-guide.shadow", true);

        Location loc = new Location(w, guideX + 0.5, guideY + yOffset, guideZ + 0.5, guideHoloYaw, 0f);
        Location backLoc = new Location(w, guideX + 0.5, guideY + yOffset, guideZ + 0.5, guideHoloYaw + 180f, 0f);
        if (!loc.getChunk().isLoaded()) return;

        int total = plugin.getDatabase().getAllCandies().size();
        List<String> rawLines = plugin.getConfig().getStringList("holograms.candy-guide.lines");
        if (rawLines.isEmpty()) {
            rawLines = List.of(
                    "&#FF6A00🍬 &6&lʙᴜꜱǫᴜᴇᴅᴀ ᴅᴇ ᴄᴀʀᴀᴍᴇʟᴏꜱ 🍬",
                    "&8ʜᴀɴꜱᴇʟ ʏ ɢʀᴇᴛᴇʟ • ʜᴀʟʟᴏᴡᴇᴇɴ 2026",
                    "",
                    "&f¡Encuentra las &#FF8C00%total% cabezas ocultas &fpor el mapa!",
                    "&7Cada caramelo te da &aLlaves &7y &#FF6A00Esencias de Boss&7.",
                    "",
                    "&#FEEB00▶ &eᴄʟɪᴄ ᴅᴇʀᴇᴄʜᴏ ᴘᴀʀᴀ ᴠᴇʀ ᴘɪꜱᴛᴀꜱ"
            );
        }
        List<String> replaced = new java.util.ArrayList<>(rawLines.size());
        for (String line : rawLines) {
            replaced.add(line.replace("%total%", String.valueOf(total)));
        }
        ColorUtil.HoloStyle style = ColorUtil.parseHoloTags(replaced, defScale, defAlpha, defShadow);

        guideHoloUuid = upsertStaticGuideDisplay(w, loc, guideHoloUuid, style);
        guideHoloBackUuid = upsertStaticGuideDisplay(w, backLoc, guideHoloBackUuid, style);
    }

    private UUID upsertStaticGuideDisplay(World w, Location loc, UUID cachedUuid, ColorUtil.HoloStyle style) {
        TextDisplay td = null;
        if (cachedUuid != null) {
            Entity existing = Bukkit.getEntity(cachedUuid);
            if (existing instanceof TextDisplay found && found.isValid()) {
                td = found;
            }
        }
        if (td == null) {
            for (Entity near : w.getNearbyEntities(loc, 1.5, 1.5, 1.5)) {
                if (near instanceof TextDisplay old && old.getScoreboardTags().contains("thc_candy_guide_holo")
                        && Math.abs(old.getLocation().getYaw() - loc.getYaw()) < 5.0f) {
                    old.remove();
                }
            }
            td = w.spawn(loc, TextDisplay.class, d -> {
                d.setBillboard(Display.Billboard.FIXED);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setShadowed(style.shadow());
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(style.backgroundAlpha(), 20, 10, 30));
                d.setSeeThrough(false);
                d.setViewRange(10.0f);
                d.setPersistent(false);
                org.bukkit.util.Transformation tr = d.getTransformation();
                d.setTransformation(new org.bukkit.util.Transformation(
                        tr.getTranslation(),
                        tr.getLeftRotation(),
                        new org.joml.Vector3f(style.scale(), style.scale(), style.scale()),
                        tr.getRightRotation()
                ));
                d.text(ColorUtil.component(style.text()));
                d.addScoreboardTag("thc_candy_guide_holo");
            });
            return td.getUniqueId();
        }
        td.teleport(loc);
        td.setShadowed(style.shadow());
        td.setBackgroundColor(Color.fromARGB(style.backgroundAlpha(), 20, 10, 30));
        org.bukkit.util.Transformation tr = td.getTransformation();
        td.setTransformation(new org.bukkit.util.Transformation(
                tr.getTranslation(),
                tr.getLeftRotation(),
                new org.joml.Vector3f(style.scale(), style.scale(), style.scale()),
                tr.getRightRotation()
        ));
        td.text(ColorUtil.component(style.text()));
        return td.getUniqueId();
    }

    private void cleanupGuideHologram() {
        if (guideHoloUuid != null) {
            Entity e = Bukkit.getEntity(guideHoloUuid);
            if (e != null) e.remove();
            guideHoloUuid = null;
        }
        if (guideHoloBackUuid != null) {
            Entity e = Bukkit.getEntity(guideHoloBackUuid);
            if (e != null) e.remove();
            guideHoloBackUuid = null;
        }
    }

    private void loadGuideConfig() {
        customHints.clear();
        if (!guideFile.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(guideFile);
        if (yaml.contains("guide.world")) {
            this.guideWorld = yaml.getString("guide.world");
            this.guideX = yaml.getInt("guide.x");
            this.guideY = yaml.getInt("guide.y");
            this.guideZ = yaml.getInt("guide.z");
            this.guideHoloYaw = (float) yaml.getDouble("guide.yaw", 0.0);
            this.hasGuideBlock = (this.guideWorld != null && !this.guideWorld.isEmpty());
        }
        ConfigurationSection hintsSec = yaml.getConfigurationSection("hints");
        if (hintsSec != null) {
            for (String key : hintsSec.getKeys(false)) {
                customHints.put(key, hintsSec.getString(key, ""));
            }
        }
    }

    private void saveGuideConfig() {
        YamlConfiguration yaml = new YamlConfiguration();
        if (hasGuideBlock && guideWorld != null) {
            yaml.set("guide.world", guideWorld);
            yaml.set("guide.x", guideX);
            yaml.set("guide.y", guideY);
            yaml.set("guide.z", guideZ);
            yaml.set("guide.yaw", guideHoloYaw);
        }
        for (Map.Entry<String, String> e : customHints.entrySet()) {
            yaml.set("hints." + e.getKey(), e.getValue());
        }
        try {
            yaml.save(guideFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("[CandyHunt] Error guardando candyguide.yml: " + ex.getMessage());
        }
    }
}
