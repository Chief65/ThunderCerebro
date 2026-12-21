package com.thunderstudios.halloweencore.manager;

import com.thunderstudios.halloweencore.ThunderHalloweenCorePlugin;
import com.thunderstudios.halloweencore.database.HalloweenDatabase;
import com.thunderstudios.halloweencore.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TopHologramManager {

    private final ThunderHalloweenCorePlugin plugin;
    private final File file;

    private String holoWorld;
    private double holoX, holoY, holoZ;
    private float holoYaw = 0f;
    private boolean hasHolo = false;
    private final Map<UUID, UUID[]> playerDisplayUuids = new ConcurrentHashMap<>();

    // Rank (1, 2, 3) -> FancyNpcs NPC name
    private final Map<Integer, String> topNpcNames = new ConcurrentHashMap<>();
    private final Map<Integer, String> lastAppliedConfigState = new HashMap<>();
    private final Map<Integer, String> lastAppliedSkinState = new HashMap<>();
    private final Map<String, Long> failedSkinRetryAt = new ConcurrentHashMap<>();
    private final Map<String, String[]> cachedSkins = new ConcurrentHashMap<>();
    private final Map<Integer, UUID[]> npcHoloUuids = new ConcurrentHashMap<>();

    private BukkitTask task;

    public TopHologramManager(ThunderHalloweenCorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "topholograms.yml");
        load();
    }

    public void startTasks() {
        stopTasks();
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickUpdate, 20L, 100L);
    }

    public void stopTasks() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        cleanupEntities();
    }

    public void cleanupEntities() {
        for (UUID[] pair : playerDisplayUuids.values()) {
            for (UUID entityUuid : pair) {
                if (entityUuid == null) continue;
                Entity e = Bukkit.getEntity(entityUuid);
                if (e != null) e.remove();
            }
        }
        playerDisplayUuids.clear();
        for (UUID[] pair : npcHoloUuids.values()) {
            for (UUID holoUuid : pair) {
                if (holoUuid == null) continue;
                Entity e = Bukkit.getEntity(holoUuid);
                if (e != null) e.remove();
            }
        }
        npcHoloUuids.clear();
    }

    public void setHologram(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        cleanupEntities();
        this.holoWorld = loc.getWorld().getName();
        this.holoX = loc.getX();
        this.holoY = loc.getY();
        this.holoZ = loc.getZ();
        this.holoYaw = loc.getYaw() + 180f;
        this.hasHolo = true;
        save();
        tickUpdate();
    }

    public boolean removeHologram() {
        if (!hasHolo) return false;
        this.hasHolo = false;
        this.holoWorld = null;
        cleanupEntities();
        save();
        return true;
    }

    public void setTopNpc(int rank, String npcName) {
        if (rank < 1 || rank > 3 || npcName == null || npcName.isBlank()) return;
        topNpcNames.put(rank, npcName.trim());
        lastAppliedConfigState.remove(rank);
        lastAppliedSkinState.remove(rank);
        save();
        updateTopNpcs();
    }

    public boolean removeTopNpc(int rank) {
        String removed = topNpcNames.remove(rank);
        lastAppliedConfigState.remove(rank);
        lastAppliedSkinState.remove(rank);
        UUID[] pair = npcHoloUuids.remove(rank);
        if (pair != null) {
            for (UUID holoUuid : pair) {
                if (holoUuid == null) continue;
                Entity e = Bukkit.getEntity(holoUuid);
                if (e != null) e.remove();
            }
        }
        if (removed != null) {
            save();
            return true;
        }
        return false;
    }

    private void tickUpdate() {
        updateTopHologramPerPlayer();
        updateTopNpcs();
    }

    private void updateTopHologramPerPlayer() {
        if (!hasHolo || holoWorld == null) return;
        World w = Bukkit.getWorld(holoWorld);
        if (w == null) return;
        double yOffset = plugin.getConfig().getDouble("holograms.top-points.y-offset", 0.0);
        float defScale = (float) plugin.getConfig().getDouble("holograms.top-points.scale", 1.0);
        int defAlpha = plugin.getConfig().getInt("holograms.top-points.background-alpha", 0);
        boolean defShadow = plugin.getConfig().getBoolean("holograms.top-points.shadow", true);

        Location loc = new Location(w, holoX, holoY + yOffset, holoZ, holoYaw, 0f);
        if (!loc.getChunk().isLoaded()) return;

        HalloweenDatabase db = plugin.getDatabase();
        List<HalloweenDatabase.PlayerStats> top = db.getTopContributors(10);

        List<String> header = plugin.getConfig().getStringList("holograms.top-points.header");
        if (header.isEmpty()) {
            header = List.of("&#FF6A00🏆 &6&lᴛᴏᴘ 10 ʜᴀʟʟᴏᴡᴇᴇɴ &8(&#FF8C00ᴘᴜɴᴛᴏꜱ&8)", "&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
        }
        String entryFmt = plugin.getConfig().getString("holograms.top-points.entry-format", "%rank_color% &f%player% &8» &#FF8C00%points% pts");
        List<String> footer = plugin.getConfig().getStringList("holograms.top-points.footer");
        if (footer.isEmpty()) {
            footer = List.of("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬", "&#FEEB00ᴛᴜ ᴘᴏꜱɪᴄɪᴏɴ: &f%my_rank% &8(&#FF8C00%my_points% pts&8)");
        }

        List<String> bodyLines = new ArrayList<>(header);
        if (top.isEmpty()) {
            bodyLines.add("&7Sin registros todavía.");
        } else {
            for (int i = 0; i < top.size(); i++) {
                HalloweenDatabase.PlayerStats ps = top.get(i);
                String rankColor = switch (i) {
                    case 0 -> "&#FFD700&l#1";
                    case 1 -> "&f&l#2";
                    case 2 -> "&#CD7F32&l#3";
                    default -> "&7#" + (i + 1);
                };
                bodyLines.add(entryFmt
                        .replace("%rank%", String.valueOf(i + 1))
                        .replace("%rank_color%", rankColor)
                        .replace("%player%", ps.name)
                        .replace("%points%", String.format(Locale.US, "%,d", ps.points)));
            }
        }

        Set<UUID> activeViewers = new HashSet<>();
        for (Player p : w.getPlayers()) {
            activeViewers.add(p.getUniqueId());

            int myRank = db.getPlayerRank(p.getUniqueId());
            HalloweenDatabase.PlayerStats myStats = db.getOrCreateStats(p.getUniqueId(), p.getName());
            String myRankStr = myRank > 0 ? "#" + myRank : "Sin rango";
            String myPtsStr = String.format(Locale.US, "%,d", myStats.points);

            List<String> fullLines = new ArrayList<>(bodyLines);
            for (String fl : footer) {
                fullLines.add(fl.replace("%my_rank%", myRankStr).replace("%my_points%", myPtsStr));
            }

            ColorUtil.HoloStyle style = ColorUtil.parseHoloTags(fullLines, defScale, defAlpha, defShadow);
            UUID[] pair = playerDisplayUuids.get(p.getUniqueId());
            UUID frontUuid = upsertPlayerDisplay(w, loc, pair != null ? pair[0] : null, p, style);
            Location backLoc = new Location(w, holoX, holoY + yOffset, holoZ, holoYaw + 180f, 0f);
            UUID backUuid = upsertPlayerDisplay(w, backLoc, pair != null ? pair[1] : null, p, style);
            playerDisplayUuids.put(p.getUniqueId(), new UUID[]{frontUuid, backUuid});
        }

        // Limpiar displays de jugadores que salieron del mundo o del rango
        var it = playerDisplayUuids.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (!activeViewers.contains(entry.getKey())) {
                for (UUID u : entry.getValue()) {
                    if (u == null) continue;
                    Entity e = Bukkit.getEntity(u);
                    if (e != null) e.remove();
                }
                it.remove();
            }
        }
    }

    private UUID upsertPlayerDisplay(World w, Location loc, UUID cachedUuid, Player p, ColorUtil.HoloStyle style) {
        TextDisplay td = null;
        if (cachedUuid != null) {
            Entity e = Bukkit.getEntity(cachedUuid);
            if (e instanceof TextDisplay found && found.isValid()) {
                td = found;
            }
        }
        if (td == null) {
            TextDisplay spawned = w.spawn(loc, TextDisplay.class, d -> {
                d.setVisibleByDefault(false);
                d.setBillboard(Display.Billboard.FIXED);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setShadowed(style.shadow());
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(style.backgroundAlpha(), 15, 10, 20));
                d.setSeeThrough(false);
                d.setViewRange(10.0f);
                d.setPersistent(false);
                Transformation tr = d.getTransformation();
                d.setTransformation(new Transformation(
                        tr.getTranslation(),
                        tr.getLeftRotation(),
                        new Vector3f(style.scale(), style.scale(), style.scale()),
                        tr.getRightRotation()
                ));
                d.text(ColorUtil.component(style.text()));
                d.addScoreboardTag("thc_top_holo");
            });
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && spawned.isValid()) {
                    p.showEntity(plugin, spawned);
                }
            });
            return spawned.getUniqueId();
        }
        td.teleport(loc);
        td.setShadowed(style.shadow());
        td.setBackgroundColor(Color.fromARGB(style.backgroundAlpha(), 15, 10, 20));
        Transformation tr = td.getTransformation();
        td.setTransformation(new Transformation(
                tr.getTranslation(),
                tr.getLeftRotation(),
                new Vector3f(style.scale(), style.scale(), style.scale()),
                tr.getRightRotation()
        ));
        td.text(ColorUtil.component(style.text()));
        p.showEntity(plugin, td);
        return td.getUniqueId();
    }

    public void cachePlayerSkin(Player player) {
        if (player == null) return;
        for (var prop : player.getPlayerProfile().getProperties()) {
            if ("textures".equals(prop.getName()) && prop.getValue() != null && !prop.getValue().isEmpty()) {
                String key = player.getName().toLowerCase(Locale.ROOT);
                cachedSkins.put(key, new String[]{prop.getValue(), prop.getSignature() != null ? prop.getSignature() : ""});
                failedSkinRetryAt.remove(key);
                save();
                // Si este jugador está en el Top 1-3, forzar reaplicación de skin inmediatamente
                lastAppliedSkinState.clear();
                break;
            }
        }
    }

    private void updateTopNpcs() {
        if (topNpcNames.isEmpty()) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) return;

        List<HalloweenDatabase.PlayerStats> top = plugin.getDatabase().getTopContributors(3);
        for (Map.Entry<Integer, String> entry : topNpcNames.entrySet()) {
            int rank = entry.getKey();
            String npcName = entry.getValue();
            int idx = rank - 1;
            if (idx < 0 || idx >= top.size()) continue;

            HalloweenDatabase.PlayerStats ps = top.get(idx);
            try {
                var npc = de.oliver.fancynpcs.api.FancyNpcsPlugin.get().getNpcManager().getNpc(npcName);
                if (npc == null) continue;

                String stateKey = ps.name + ":" + ps.points;
                int visDist = plugin.getConfig().getInt("holograms.top-npcs.visibility-distance", 300);
                if (npc.getData().getVisibilityDistance() != visDist) {
                    npc.getData().setVisibilityDistance(visDist);
                }

                // 1. Configuración estática del NPC (solo una vez por cambio o inicio)
                if (!stateKey.equals(lastAppliedConfigState.get(rank))) {
                    lastAppliedConfigState.put(rank, stateKey);
                    npc.getData().setDisplayName("<empty>");
                    npc.getData().setTurnToPlayer(false);
                    npc.getData().setGlowing(false);
                    npc.getData().setVisibilityDistance(visDist);
                    npc.getData().getActions().clear();
                    npc.updateForAll();
                    if (Bukkit.getPluginManager().isPluginEnabled("FancyAnimations")) {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fanim preset " + npcName + " none");
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fanim desc clear " + npcName);
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fanim hidetag " + npcName + " on");
                    }
                }

                // 2. Skin del jugador (solo reintenta si no se ha aplicado este jugador o si no tiene textura)
                boolean hasSkin = npc.getData().getSkinData() != null && npc.getData().getSkinData().hasTexture();
                if (!ps.name.equalsIgnoreCase(lastAppliedSkinState.get(rank)) || !hasSkin) {
                    if (applyNpcSkinAsync(npc, ps)) {
                        lastAppliedSkinState.put(rank, ps.name);
                    }
                }

                Location npcLoc = npc.getData().getLocation();
                if (npcLoc != null && npcLoc.getWorld() != null && npcLoc.getChunk().isLoaded()) {
                    float npcScale = Math.max(1.0f, npc.getData().getScale());
                    double yMult = plugin.getConfig().getDouble("holograms.top-npcs.y-multiplier", 2.0);
                    double yExtra = plugin.getConfig().getDouble("holograms.top-npcs.y-extra", 1.05);
                    double gapMult = plugin.getConfig().getDouble("holograms.top-npcs.line-gap-multiplier", 0.38);
                    float scaleMult = (float) plugin.getConfig().getDouble("holograms.top-npcs.scale-multiplier", 0.55);
                    float minScale = (float) plugin.getConfig().getDouble("holograms.top-npcs.min-scale", 1.60);
                    boolean npcShadow = plugin.getConfig().getBoolean("holograms.top-npcs.shadow", true);
                    int topAlpha = plugin.getConfig().getInt("holograms.top-npcs.top-line-background-alpha", 0);
                    int nameAlpha = plugin.getConfig().getInt("holograms.top-npcs.name-line-background-alpha", 160);

                    float baseHoloScale = Math.max(minScale, npcScale * scaleMult);
                    String rankColor = switch (rank) {
                        case 1 -> "&#FFD700&l";
                        case 2 -> "&#E0E0E0&l";
                        default -> "&#CD7F32&l";
                    };
                    String rawTop = plugin.getConfig().getString("holograms.top-npcs.top-line-format", "%rank_color%Top %rank%")
                            .replace("%rank%", String.valueOf(rank))
                            .replace("%rank_color%", rankColor)
                            .replace("%player%", ps.name);
                    String rawName = plugin.getConfig().getString("holograms.top-npcs.name-line-format", "&f%player%")
                            .replace("%rank%", String.valueOf(rank))
                            .replace("%rank_color%", rankColor)
                            .replace("%player%", ps.name);

                    ColorUtil.HoloStyle topStyle = ColorUtil.parseHoloTags(List.of(rawTop), baseHoloScale, topAlpha, npcShadow);
                    ColorUtil.HoloStyle nameStyle = ColorUtil.parseHoloTags(List.of(rawName), baseHoloScale, nameAlpha, npcShadow);

                    double nameY = (yMult * npcScale) + yExtra;
                    double topY = nameY + (gapMult * Math.max(topStyle.scale(), nameStyle.scale()));
                    Location topLoc = npcLoc.clone().add(0, topY, 0);
                    Location nameLoc = npcLoc.clone().add(0, nameY, 0);
                    upsertTopNpcHolograms(rank, topLoc, nameLoc, topStyle, nameStyle);
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("[TopNpc] Error actualizando NPC " + npcName + ": " + t.getMessage());
            }
        }
    }

    private boolean applyNpcSkinAsync(de.oliver.fancynpcs.api.Npc npc, HalloweenDatabase.PlayerStats ps) {
        String lowerName = ps.name.toLowerCase(Locale.ROOT);
        de.oliver.fancynpcs.api.skins.SkinData liveSkin = null;
        Player online = Bukkit.getPlayerExact(ps.name);
        if (online != null) {
            for (var prop : online.getPlayerProfile().getProperties()) {
                if ("textures".equals(prop.getName())) {
                    String val = prop.getValue();
                    String sig = prop.getSignature() != null ? prop.getSignature() : "";
                    cachedSkins.put(lowerName, new String[]{val, sig});
                    liveSkin = new de.oliver.fancynpcs.api.skins.SkinData(
                            ps.name,
                            de.oliver.fancynpcs.api.skins.SkinData.SkinVariant.AUTO,
                            val,
                            sig
                    );
                    break;
                }
            }
        }
        if (liveSkin == null) {
            String[] cached = cachedSkins.get(lowerName);
            if (cached != null && cached[0] != null && !cached[0].isEmpty()) {
                liveSkin = new de.oliver.fancynpcs.api.skins.SkinData(
                        ps.name,
                        de.oliver.fancynpcs.api.skins.SkinData.SkinVariant.AUTO,
                        cached[0],
                        cached[1]
                );
            }
        }
        if (liveSkin != null && liveSkin.hasTexture()) {
            npc.getData().setSkinData(liveSkin);
            npc.removeForAll();
            npc.spawnForAll();
            return true;
        }

        long now = System.currentTimeMillis();
        Long nextRetry = failedSkinRetryAt.get(lowerName);
        if (nextRetry != null && now < nextRetry) {
            return false;
        }
        failedSkinRetryAt.put(lowerName, now + 300_000L); // Reintentar máximo cada 5 minutos si es no-premium

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                var fetched = fetchMojangSkin(ps.name);
                if (fetched != null && fetched.hasTexture()) {
                    cachedSkins.put(lowerName, new String[]{
                            fetched.getTextureValue(),
                            fetched.getTextureSignature() != null ? fetched.getTextureSignature() : ""
                    });
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        save();
                        npc.getData().setSkinData(fetched);
                        npc.removeForAll();
                        npc.spawnForAll();
                    });
                }
            } catch (Throwable ignored) {}
        });
        return false;
    }

    private de.oliver.fancynpcs.api.skins.SkinData fetchMojangSkin(String username) {
        try {
            var client = java.net.http.HttpClient.newHttpClient();
            var req1 = java.net.http.HttpRequest.newBuilder(
                    java.net.URI.create("https://api.mojang.com/users/profiles/minecraft/" + username))
                    .timeout(java.time.Duration.ofSeconds(5)).GET().build();
            var res1 = client.send(req1, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (res1.statusCode() != 200) return null;
            var obj1 = com.google.gson.JsonParser.parseString(res1.body()).getAsJsonObject();
            String uuid = obj1.get("id").getAsString();

            var req2 = java.net.http.HttpRequest.newBuilder(
                    java.net.URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid + "?unsigned=false"))
                    .timeout(java.time.Duration.ofSeconds(5)).GET().build();
            var res2 = client.send(req2, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (res2.statusCode() != 200) return null;
            var obj2 = com.google.gson.JsonParser.parseString(res2.body()).getAsJsonObject();
            var props = obj2.getAsJsonArray("properties");
            for (var el : props) {
                var p = el.getAsJsonObject();
                if ("textures".equals(p.get("name").getAsString())) {
                    String val = p.get("value").getAsString();
                    String sig = p.has("signature") ? p.get("signature").getAsString() : "";
                    return new de.oliver.fancynpcs.api.skins.SkinData(
                            username,
                            de.oliver.fancynpcs.api.skins.SkinData.SkinVariant.AUTO,
                            val,
                            sig
                    );
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void upsertTopNpcHolograms(int rank, Location topLoc, Location nameLoc, ColorUtil.HoloStyle topStyle, ColorUtil.HoloStyle nameStyle) {
        UUID[] pair = npcHoloUuids.get(rank);
        UUID topUuid = upsertSingleNpcDisplay(rank, "top", topLoc, pair != null ? pair[0] : null, topStyle);
        UUID nameUuid = upsertSingleNpcDisplay(rank, "name", nameLoc, pair != null ? pair[1] : null, nameStyle);
        npcHoloUuids.put(rank, new UUID[]{topUuid, nameUuid});
    }

    private UUID upsertSingleNpcDisplay(int rank, String part, Location loc, UUID cached, ColorUtil.HoloStyle style) {
        World w = loc.getWorld();
        if (w == null) return cached;
        String tag = "thc_top_npc_holo_" + rank + "_" + part;
        TextDisplay td = null;
        if (cached != null) {
            Entity e = Bukkit.getEntity(cached);
            if (e instanceof TextDisplay found && found.isValid()) {
                td = found;
            }
        }
        if (td == null) {
            for (Entity near : w.getNearbyEntities(loc, 2.5, 4.0, 2.5)) {
                if (near instanceof TextDisplay old && old.getScoreboardTags().contains(tag)) {
                    old.remove();
                }
            }
            td = w.spawn(loc, TextDisplay.class, d -> {
                d.setBillboard(Display.Billboard.CENTER);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setShadowed(style.shadow());
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(style.backgroundAlpha(), 15, 10, 20));
                d.setSeeThrough(false);
                d.setViewRange(10.0f);
                d.setPersistent(false);
                Transformation tr = d.getTransformation();
                d.setTransformation(new Transformation(
                        tr.getTranslation(),
                        tr.getLeftRotation(),
                        new Vector3f(style.scale(), style.scale(), style.scale()),
                        tr.getRightRotation()
                ));
                d.text(ColorUtil.component(style.text()));
                d.addScoreboardTag(tag);
            });
            return td.getUniqueId();
        }
        td.teleport(loc);
        td.setShadowed(style.shadow());
        td.setBackgroundColor(Color.fromARGB(style.backgroundAlpha(), 15, 10, 20));
        Transformation tr = td.getTransformation();
        td.setTransformation(new Transformation(
                tr.getTranslation(),
                tr.getLeftRotation(),
                new Vector3f(style.scale(), style.scale(), style.scale()),
                tr.getRightRotation()
        ));
        td.text(ColorUtil.component(style.text()));
        return td.getUniqueId();
    }

    private void load() {
        topNpcNames.clear();
        hasHolo = false;
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        if (yaml.contains("hologram.world")) {
            this.holoWorld = yaml.getString("hologram.world");
            this.holoX = yaml.getDouble("hologram.x");
            this.holoY = yaml.getDouble("hologram.y");
            this.holoZ = yaml.getDouble("hologram.z");
            this.holoYaw = (float) yaml.getDouble("hologram.yaw", 0.0);
            this.hasHolo = (this.holoWorld != null && !this.holoWorld.isEmpty());
        }
        ConfigurationSection npcsSec = yaml.getConfigurationSection("npcs");
        if (npcsSec != null) {
            for (String key : npcsSec.getKeys(false)) {
                try {
                    int rank = Integer.parseInt(key);
                    String name = npcsSec.getString(key);
                    if (rank >= 1 && rank <= 3 && name != null && !name.isBlank()) {
                        topNpcNames.put(rank, name.trim());
                    }
                } catch (NumberFormatException ignored) {}
            }
        }
        ConfigurationSection skinsSec = yaml.getConfigurationSection("skins");
        if (skinsSec != null) {
            for (String key : skinsSec.getKeys(false)) {
                String val = skinsSec.getString(key + ".value", "");
                String sig = skinsSec.getString(key + ".signature", "");
                if (!val.isEmpty()) {
                    cachedSkins.put(key.toLowerCase(Locale.ROOT), new String[]{val, sig});
                }
            }
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        if (hasHolo && holoWorld != null) {
            yaml.set("hologram.world", holoWorld);
            yaml.set("hologram.x", holoX);
            yaml.set("hologram.y", holoY);
            yaml.set("hologram.z", holoZ);
            yaml.set("hologram.yaw", holoYaw);
        }
        for (Map.Entry<Integer, String> e : topNpcNames.entrySet()) {
            yaml.set("npcs." + e.getKey(), e.getValue());
        }
        for (Map.Entry<String, String[]> e : cachedSkins.entrySet()) {
            yaml.set("skins." + e.getKey() + ".value", e.getValue()[0]);
            yaml.set("skins." + e.getKey() + ".signature", e.getValue()[1]);
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("[TopHologram] Error guardando topholograms.yml: " + ex.getMessage());
        }
    }
}
