package com.thundermc.atlas.manager;

import com.thundermc.atlas.ThunderAtlasPlugin;
import com.thundermc.atlas.model.AtlasZone;
import com.thundermc.atlas.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;

public class HandMapManager {

    private final ThunderAtlasPlugin plugin;
    private BufferedImage mapImage;
    private MapView sharedMapView;

    private double originX = -455.0;
    private double originZ = -280.0;
    private double handScale = 0.144963;
    private int offsetX = 5;
    private int offsetZ = 14;

    public HandMapManager(ThunderAtlasPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        originX = plugin.getConfig().getDouble("settings.map-projection.origin-x", -455.0);
        originZ = plugin.getConfig().getDouble("settings.map-projection.origin-z", -280.0);
        handScale = plugin.getConfig().getDouble("settings.map-projection.hand-scale", 0.144963);
        offsetX = plugin.getConfig().getInt("settings.map-projection.hand-offset-x", 5);
        offsetZ = plugin.getConfig().getInt("settings.map-projection.hand-offset-z", 14);

        try (InputStream in = plugin.getResource("atlas_hand_map.png")) {
            if (in != null) {
                this.mapImage = ImageIO.read(in);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("No se pudo cargar atlas_hand_map.png: " + e.getMessage());
        }
        sharedMapView = null;
    }

    public void giveHandMap(Player player) {
        World w = Bukkit.getWorld(plugin.getZoneManager().getDefaultWorldName());
        if (w == null) w = player.getWorld();

        if (sharedMapView == null) {
            sharedMapView = Bukkit.createMap(w);
            sharedMapView.setScale(MapView.Scale.FARTHEST);
            sharedMapView.setTrackingPosition(false);
            sharedMapView.setUnlimitedTracking(false);
            for (MapRenderer r : List.copyOf(sharedMapView.getRenderers())) {
                sharedMapView.removeRenderer(r);
            }
            sharedMapView.addRenderer(new AtlasMapRenderer());
        }

        ItemStack item = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) item.getItemMeta();
        if (meta != null) {
            meta.setMapView(sharedMapView);
            meta.displayName(TextUtil.component("&#FEEB00&lAtlas 2D &8| &fMapa de la Ciudad"));
            meta.lore(List.of(
                    TextUtil.component("&7Vista 2D desde arriba con tu"),
                    TextUtil.component("&7posición y marcadores en vivo."),
                    TextUtil.component(""),
                    TextUtil.component("&e▶ Usa &f/mapa &epara viaje rápido")
            ));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            item.setItemMeta(meta);
        }

        player.getInventory().addItem(item);
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.15f);
        player.sendMessage(TextUtil.color("&#FEEB00&lATLAS 2D &8| &fHas recibido el &eMapa 2D en mano &fcon tu ubicación en vivo."));
    }

    private byte worldToMapByte(double worldCoord, double origin, int imgOffset) {
        double px = imgOffset + (worldCoord - origin) * handScale;
        int mapVal = (int) Math.round((px - 64.0) * 2.0);
        return (byte) Math.max(-126, Math.min(126, mapVal));
    }

    private class AtlasMapRenderer extends MapRenderer {

        private final java.util.Set<java.util.UUID> drawnPlayers = java.util.concurrent.ConcurrentHashMap.newKeySet();

        AtlasMapRenderer() {
            super(true); // contextual por jugador para flecha de ubicación individual
        }

        @Override
        public void render(MapView map, MapCanvas canvas, Player player) {
            if (mapImage != null && drawnPlayers.add(player.getUniqueId())) {
                canvas.drawImage(0, 0, mapImage);
            }

            MapCursorCollection cursors = new MapCursorCollection();

            // Pines de todas las zonas (color dinamico segun pin-ia)
            for (AtlasZone z : plugin.getZoneManager().getZones()) {
                byte cx = worldToMapByte(z.getWarpX(), originX, offsetX);
                byte cz = worldToMapByte(z.getWarpZ(), originZ, offsetZ);
                MapCursor.Type pinType = resolveCursorType(z.getPinIaId());
                cursors.addCursor(new MapCursor(cx, cz, (byte) 8, pinType, true, z.getName()));
            }

            // Flecha en vivo del jugador si está en el mundo del mapa
            Location loc = player.getLocation();
            if (loc.getWorld() != null && loc.getWorld().getName().equalsIgnoreCase(plugin.getZoneManager().getDefaultWorldName())) {
                byte px = worldToMapByte(loc.getX(), originX, offsetX);
                byte pz = worldToMapByte(loc.getZ(), originZ, offsetZ);
                float yaw = loc.getYaw();
                int dir = Math.floorMod(Math.round(yaw / 22.5f), 16);
                cursors.addCursor(new MapCursor(px, pz, (byte) dir, MapCursor.Type.PLAYER, true));
            }

            canvas.setCursors(cursors);
        }

        private MapCursor.Type resolveCursorType(String pinIaId) {
            if (pinIaId == null) return MapCursor.Type.BANNER_WHITE;
            String key = pinIaId.toLowerCase(java.util.Locale.ROOT);
            if (key.contains("gold") || key.contains("yellow")) return MapCursor.Type.BANNER_YELLOW;
            if (key.contains("red")) return MapCursor.Type.BANNER_RED;
            if (key.contains("cyan")) return MapCursor.Type.BANNER_CYAN;
            if (key.contains("blue")) return MapCursor.Type.BANNER_BLUE;
            if (key.contains("green") || key.contains("lime")) return MapCursor.Type.BANNER_LIME;
            if (key.contains("purple")) return MapCursor.Type.BANNER_PURPLE;
            if (key.contains("ice")) return MapCursor.Type.BANNER_LIGHT_BLUE;
            if (key.contains("gray")) return MapCursor.Type.BANNER_LIGHT_GRAY;
            return MapCursor.Type.BANNER_WHITE;
        }
    }
}
