package com.thunderstudios.migrator;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.sign.Side;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class EventPackageIO {

    // El formato .tevent usa shorts para coordenadas relativas y un maximo
    // contractual de cuatro millones de bloques, igual que el exportador.
    private static final int MAX_BLOCKS = 40_000_000;
    private static final int MAX_PALETTE = 65_536;
    private static final int MAX_PALETTE_ENTRY_LENGTH = 512;
    private static final long MAX_BLOCK_STREAM_BYTES = 10L * MAX_BLOCKS + 64L * 1024L * 1024L;
    private static final int MAX_YAML_BYTES = 16 * 1024 * 1024;
    private static final int MAX_TILES_YAML_BYTES = 64 * 1024 * 1024;

    private final ThunderEventMigratorPlugin plugin;

    public EventPackageIO(ThunderEventMigratorPlugin plugin) {
        this.plugin = plugin;
    }

    private String msg(String s) {
        return ChatColor.translateAlternateColorCodes('&', "&8[&6EventMigrator&8] &r" + s);
    }

    // =========================================================================
    // EXPORTAR REGIÓN + NPCS + HOLOGRAMAS + CRATES + CONFIGS
    // =========================================================================
    public void exportRegion(Player player, Location pos1, Location pos2, String name) {
        World world = pos1.getWorld();
        int minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        int minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        int minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        int maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        int maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        int maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        long dx = (long) maxX - minX + 1;
        long dy = (long) maxY - minY + 1;
        long dz = (long) maxZ - minZ + 1;
        long vol = dx * dy * dz;
        if (dx > 32768 || dy > 32768 || dz > 32768) {
            player.sendMessage(msg("&cLa region supera el rango admitido por el formato .tevent."));
            return;
        }
        if (vol > MAX_BLOCKS) {
            player.sendMessage(msg("&cRegión demasiado grande (" + String.format("%,d", vol) + " bloques). Máximo " + String.format("%,d", MAX_BLOCKS) + "."));
            return;
        }

        player.sendMessage(msg("&eExportando región &f" + (maxX - minX + 1) + "x" + (maxY - minY + 1) + "x" + (maxZ - minZ + 1) + "&e..."));

        // 1. Capturar bloques, cabezas y carteles en el hilo principal
        List<String> palette = new ArrayList<>();
        Map<String, Integer> paletteIndex = new HashMap<>();
        ByteArrayOutputStream rawBlocks = new ByteArrayOutputStream();
        YamlConfiguration tileYaml = new YamlConfiguration();
        int blockCount = 0;

        try (DataOutputStream dos = new DataOutputStream(new GZIPOutputStream(rawBlocks))) {
            dos.writeInt(maxX - minX + 1);
            dos.writeInt(maxY - minY + 1);
            dos.writeInt(maxZ - minZ + 1);

            ByteArrayOutputStream entriesBuf = new ByteArrayOutputStream();
            DataOutputStream edos = new DataOutputStream(entriesBuf);

            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        Block b = world.getBlockAt(x, y, z);
                        if (b.getType().isAir()) continue;
                        String dataStr = b.getBlockData().getAsString();
                        int idx = paletteIndex.computeIfAbsent(dataStr, k -> {
                            palette.add(k);
                            return palette.size() - 1;
                        });
                        int rx = x - minX;
                        int ry = y - minY;
                        int rz = z - minZ;
                        edos.writeShort(rx);
                        edos.writeShort(ry);
                        edos.writeShort(rz);
                        edos.writeInt(idx);
                        blockCount++;

                        String tKey = rx + "," + ry + "," + rz;
                        // getState() construye un snapshot caro: no hacerlo para
                        // piedra/tierra/aire, que son la gran mayoria de bloques.
                        String materialName = b.getType().name();
                        if (materialName.contains("HEAD") || materialName.contains("SKULL")
                                || materialName.contains("SIGN")) {
                            BlockState state = b.getState();
                            if (state instanceof Skull skull && skull.getPlayerProfile() != null) {
                                for (ProfileProperty prop : skull.getPlayerProfile().getProperties()) {
                                    if ("textures".equals(prop.getName())) {
                                        tileYaml.set("skulls." + tKey, prop.getValue());
                                        break;
                                    }
                                }
                            } else if (state instanceof Sign sign) {
                                tileYaml.set("signs." + tKey + ".front", Arrays.asList(sign.getSide(Side.FRONT).getLines()));
                                tileYaml.set("signs." + tKey + ".back", Arrays.asList(sign.getSide(Side.BACK).getLines()));
                            }
                        }
                    }
                }
            }
            edos.flush();

            dos.writeInt(palette.size());
            for (String pStr : palette) {
                dos.writeUTF(pStr);
            }
            dos.writeInt(blockCount);
            entriesBuf.writeTo(dos); // Evita duplicar en RAM decenas de MB del buffer de bloques.
            dos.flush();
        } catch (IOException e) {
            player.sendMessage(msg("&cError capturando bloques: " + e.getMessage()));
            return;
        }

        // 2. Meta
        YamlConfiguration meta = new YamlConfiguration();
        meta.set("world", world.getName());
        meta.set("minX", minX);
        meta.set("minY", minY);
        meta.set("minZ", minZ);
        meta.set("maxX", maxX);
        meta.set("maxY", maxY);
        meta.set("maxZ", maxZ);
        meta.set("blockCount", blockCount);

        // 3. Exportar FancyNpcs dentro de la región
        YamlConfiguration npcsExport = exportFancyNpcs(world.getName(), minX, minY, minZ, maxX, maxY, maxZ);
        // 4. Exportar FancyHolograms dentro de la región
        YamlConfiguration holosExport = exportFancyHolograms(world.getName(), minX, minY, minZ, maxX, maxY, maxZ);
        // 5. Exportar ThunderHalloweenCore (SQLite + Config)
        YamlConfiguration coreExport = exportHalloweenCore(world.getName(), minX, minY, minZ, maxX, maxY, maxZ);
        // 6. Exportar ThunderRaidBoss
        YamlConfiguration rbExport = exportRaidBoss(world.getName(), minX, minY, minZ);
        // 7. Exportar ExcellentCrates locations
        YamlConfiguration cratesExport = exportExcellentCrates(world.getName(), minX, minY, minZ, maxX, maxY, maxZ);
        // 8. Exportar ThunderCamps
        YamlConfiguration campsExport = exportThunderCamps(world.getName(), minX, minY, minZ, maxX, maxY, maxZ);

        // 9. Escribir paquete .tevent en disco
        File outFile = new File(plugin.getExportsDir(), name + ".tevent");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outFile))) {
            writeZipBytes(zos, "blocks.dat", rawBlocks.toByteArray());
            writeZipString(zos, "meta.yml", meta.saveToString());
            writeZipString(zos, "tiles.yml", tileYaml.saveToString());
            writeZipString(zos, "fancynpcs.yml", npcsExport.saveToString());
            writeZipString(zos, "fancyholograms.yml", holosExport.saveToString());
            writeZipString(zos, "halloweencore.yml", coreExport.saveToString());
            writeZipString(zos, "raidboss.yml", rbExport.saveToString());
            writeZipString(zos, "crates.yml", cratesExport.saveToString());
            writeZipString(zos, "camps.yml", campsExport.saveToString());
        } catch (IOException e) {
            player.sendMessage(msg("&cError guardando archivo .tevent: " + e.getMessage()));
            return;
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.3f);
        player.sendMessage(msg("&aPaquete &e" + name + ".tevent &aexportado (&f" + blockCount + " bloques&a, &f" + (outFile.length() / 1024) + " KB&a)."));
        player.sendMessage(msg("&7Ruta: &fplugins/ThunderEventMigrator/exports/" + name + ".tevent"));
    }

    // =========================================================================
    // IMPORTAR PAQUETE COMPLETO EN DESTINO
    // =========================================================================
    public void importRegion(Player player, String name, boolean useOriginal) {
        File inFile = new File(plugin.getExportsDir(), name + ".tevent");
        if (!inFile.exists()) {
            player.sendMessage(msg("&cNo existe el paquete &f" + name + ".tevent &cen exports/."));
            return;
        }

        try (ZipFile zip = new ZipFile(inFile)) {
            // Evita paquetes fabricados con entradas excesivas o repetidas.
            if (zip.size() > 32) throw new IOException("Demasiadas entradas en el paquete");
            YamlConfiguration meta = readZipYaml(zip, "meta.yml");
            YamlConfiguration tiles = readZipYaml(zip, "tiles.yml");
            YamlConfiguration npcs = readZipYaml(zip, "fancynpcs.yml");
            YamlConfiguration holos = readZipYaml(zip, "fancyholograms.yml");
            YamlConfiguration core = readZipYaml(zip, "halloweencore.yml");
            YamlConfiguration rb = readZipYaml(zip, "raidboss.yml");
            YamlConfiguration crates = readZipYaml(zip, "crates.yml");
            YamlConfiguration camps = readZipYaml(zip, "camps.yml");

            World targetWorld = useOriginal
                    ? Bukkit.getWorld(meta.getString("world", player.getWorld().getName()))
                    : player.getWorld();
            if (targetWorld == null) targetWorld = player.getWorld();

            int baseX = useOriginal ? meta.getInt("minX") : player.getLocation().getBlockX();
            int baseY = useOriginal ? meta.getInt("minY") : player.getLocation().getBlockY();
            int baseZ = useOriginal ? meta.getInt("minZ") : player.getLocation().getBlockZ();

            // Los ZIP pueden incluir streams GZIP anidados: limitar tanto el ZIP
            // como los datos descomprimidos antes de reservar memoria o colocar bloques.
            List<BlockData> palette = new ArrayList<>();
            List<int[]> entries;
            ZipEntry blocksEntry = zip.getEntry("blocks.dat");
            if (blocksEntry == null || blocksEntry.isDirectory()
                    || blocksEntry.getSize() > MAX_BLOCK_STREAM_BYTES) {
                throw new IOException("El archivo blocks.dat falta o es demasiado grande");
            }
            try (DataInputStream dis = new DataInputStream(new LimitedInputStream(
                    new GZIPInputStream(zip.getInputStream(blocksEntry)), MAX_BLOCK_STREAM_BYTES))) {
                int dx = dis.readInt();
                int dy = dis.readInt();
                int dz = dis.readInt();
                if (dx < 1 || dy < 1 || dz < 1 || dx > 32768 || dy > 32768 || dz > 32768
                        || (long) dx * dy * dz > MAX_BLOCKS) {
                    throw new IOException("Dimensiones invalidas en blocks.dat");
                }
                long endY = (long) baseY + dy - 1;
                if ((long) baseX + dx - 1 > Integer.MAX_VALUE || (long) baseX + dx - 1 < Integer.MIN_VALUE
                        || (long) baseZ + dz - 1 > Integer.MAX_VALUE || (long) baseZ + dz - 1 < Integer.MIN_VALUE
                        || baseY < targetWorld.getMinHeight() || endY >= targetWorld.getMaxHeight()) {
                    throw new IOException("La region supera los limites de altura del mundo destino");
                }
                int palSize = dis.readInt();
                if (palSize < 0 || palSize > MAX_PALETTE) {
                    throw new IOException("Paleta de bloques invalida");
                }
                for (int i = 0; i < palSize; i++) {
                    String dataString = dis.readUTF();
                    if (dataString.length() > MAX_PALETTE_ENTRY_LENGTH) {
                        throw new IOException("Entrada de paleta demasiado grande");
                    }
                    palette.add(Bukkit.createBlockData(dataString));
                }
                int count = dis.readInt();
                if (count < 0 || count > MAX_BLOCKS || count > (long) dx * dy * dz) {
                    throw new IOException("Numero de bloques invalido");
                }
                entries = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    int rx = dis.readUnsignedShort();
                    int ry = dis.readUnsignedShort();
                    int rz = dis.readUnsignedShort();
                    int pIdx = dis.readInt();
                    if (rx >= dx || ry >= dy || rz >= dz || pIdx < 0 || pIdx >= palSize) {
                        throw new IOException("Bloque con coordenadas o indice fuera del formato");
                    }
                    entries.add(new int[]{rx, ry, rz, pIdx});
                }
            }

            player.sendMessage(msg("&eGuardando respaldo previo para /emig undo..."));
            saveUndoSnapshot(targetWorld, baseX, baseY, baseZ, entries);

            player.sendMessage(msg("&eImportando &f" + entries.size() + " bloques &een &f" + targetWorld.getName() + " (" + baseX + ", " + baseY + ", " + baseZ + ")&e..."));

            final World finalWorld = targetWorld;
            final int total = entries.size();
            new BukkitRunnable() {
                int cursor = 0;

                @Override
                public void run() {
                    int limit = Math.min(total, cursor + 2500);
                    for (; cursor < limit; cursor++) {
                        int[] e = entries.get(cursor);
                        Block b = finalWorld.getBlockAt(baseX + e[0], baseY + e[1], baseZ + e[2]);
                        b.setBlockData(palette.get(e[3]), false);

                        String tKey = e[0] + "," + e[1] + "," + e[2];
                        if (tiles.contains("skulls." + tKey) && b.getState() instanceof Skull skull) {
                            PlayerProfile prof = Bukkit.createProfile(UUID.randomUUID(), "MigratedHead");
                            prof.setProperty(new ProfileProperty("textures", tiles.getString("skulls." + tKey)));
                            skull.setPlayerProfile(prof);
                            skull.update(true, false);
                        } else if (tiles.contains("signs." + tKey) && b.getState() instanceof Sign sign) {
                            List<String> front = tiles.getStringList("signs." + tKey + ".front");
                            List<String> back = tiles.getStringList("signs." + tKey + ".back");
                            for (int l = 0; l < Math.min(4, front.size()); l++) sign.getSide(Side.FRONT).setLine(l, front.get(l));
                            for (int l = 0; l < Math.min(4, back.size()); l++) sign.getSide(Side.BACK).setLine(l, back.get(l));
                            sign.update(true, false);
                        }
                    }

                    if (cursor >= total) {
                        cancel();
                        importFancyNpcs(npcs, finalWorld.getName(), baseX, baseY, baseZ);
                        importFancyHolograms(holos, finalWorld.getName(), baseX, baseY, baseZ);
                        importHalloweenCore(core, finalWorld.getName(), baseX, baseY, baseZ);
                        importRaidBoss(rb, finalWorld.getName(), baseX, baseY, baseZ);
                        importExcellentCrates(crates, finalWorld.getName(), baseX, baseY, baseZ);
                        importThunderCamps(camps, finalWorld.getName(), baseX, baseY, baseZ);

                        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.2f);
                        player.sendMessage(msg("&aImportación completa finalizada! Construccion, NPCs, hologramas, crates y configs aplicados."));
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);

        } catch (Throwable t) {
            player.sendMessage(msg("&cError importando paquete: " + t.getMessage()));
            t.printStackTrace();
        }
    }

    // =========================================================================
    // UNDO AUTOMÁTICO Y CLEAR DE REGIÓN IMPORTADA
    // =========================================================================
    private void saveUndoSnapshot(World world, int baseX, int baseY, int baseZ, List<int[]> targetEntries) {
        try {
            File undoDir = new File(plugin.getDataFolder(), "undo");
            if (!undoDir.exists()) undoDir.mkdirs();

            List<String> prevPalette = new ArrayList<>();
            Map<String, Integer> prevPalIdx = new HashMap<>();
            ByteArrayOutputStream prevBlocksBuf = new ByteArrayOutputStream();
            try (DataOutputStream dos = new DataOutputStream(new GZIPOutputStream(prevBlocksBuf))) {
                ByteArrayOutputStream eb = new ByteArrayOutputStream();
                DataOutputStream edos = new DataOutputStream(eb);
                for (int[] e : targetEntries) {
                    int ax = baseX + e[0], ay = baseY + e[1], az = baseZ + e[2];
                    String bd = world.getBlockAt(ax, ay, az).getBlockData().getAsString();
                    int idx = prevPalIdx.computeIfAbsent(bd, k -> {
                        prevPalette.add(k);
                        return prevPalette.size() - 1;
                    });
                    edos.writeInt(ax);
                    edos.writeInt(ay);
                    edos.writeInt(az);
                    edos.writeInt(idx);
                }
                edos.flush();
                dos.writeUTF(world.getName());
                dos.writeInt(prevPalette.size());
                for (String s : prevPalette) dos.writeUTF(s);
                dos.writeInt(targetEntries.size());
                eb.writeTo(dos);
                dos.flush();
            }

            File undoFile = new File(undoDir, "last_undo.dat");
            Files.write(undoFile.toPath(), prevBlocksBuf.toByteArray());

            backupIfExists("plugins/FancyNpcs/npcs.yml", new File(undoDir, "npcs.yml"));
            backupIfExists("plugins/FancyHolograms/holograms.yml", new File(undoDir, "holograms.yml"));
            backupIfExists("plugins/ThunderHalloweenCore/config.yml", new File(undoDir, "core_config.yml"));
            backupIfExists("plugins/ThunderHalloweenCore/halloween_event.db", new File(undoDir, "halloween_event.db"));
            backupIfExists("plugins/ThunderRaidBoss/config.yml", new File(undoDir, "raidboss_config.yml"));
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo guardar snapshot de undo: " + t.getMessage());
        }
    }

    private void backupIfExists(String srcRel, File dst) throws IOException {
        File src = new File(srcRel);
        if (src.exists()) {
            Files.copy(src.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } else if (dst.exists()) {
            dst.delete();
        }
    }

    private void restoreIfExists(File src, String dstRel) throws IOException {
        if (src.exists()) {
            File dst = new File(dstRel);
            if (dst.getParentFile() != null) dst.getParentFile().mkdirs();
            Files.copy(src.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public void undoLastImport(CommandSender sender) {
        File undoDir = new File(plugin.getDataFolder(), "undo");
        File undoFile = new File(undoDir, "last_undo.dat");
        if (!undoFile.exists()) {
            sender.sendMessage(msg("&cNo hay ninguna importación reciente guardada para /emig undo. Usa &e/emig clear <nombre> <mundo> <x> <y> <z>&c."));
            return;
        }
        try (DataInputStream dis = new DataInputStream(new GZIPInputStream(new FileInputStream(undoFile)))) {
            String worldName = dis.readUTF();
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                sender.sendMessage(msg("&cMundo no encontrado: " + worldName));
                return;
            }
            int palSize = dis.readInt();
            List<BlockData> palette = new ArrayList<>(palSize);
            for (int i = 0; i < palSize; i++) palette.add(Bukkit.createBlockData(dis.readUTF()));
            int count = dis.readInt();
            List<int[]> blocks = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                blocks.add(new int[]{dis.readInt(), dis.readInt(), dis.readInt(), dis.readInt()});
            }

            sender.sendMessage(msg("&eDeshaciendo última importación (&f" + count + " bloques&e)..."));
            new BukkitRunnable() {
                int cursor = 0;
                @Override
                public void run() {
                    int limit = Math.min(count, cursor + 2500);
                    for (; cursor < limit; cursor++) {
                        int[] b = blocks.get(cursor);
                        world.getBlockAt(b[0], b[1], b[2]).setBlockData(palette.get(b[3]), false);
                    }
                    if (cursor >= count) {
                        cancel();
                        try {
                            restoreIfExists(new File(undoDir, "npcs.yml"), "plugins/FancyNpcs/npcs.yml");
                            restoreIfExists(new File(undoDir, "holograms.yml"), "plugins/FancyHolograms/holograms.yml");
                            restoreIfExists(new File(undoDir, "core_config.yml"), "plugins/ThunderHalloweenCore/config.yml");
                            restoreIfExists(new File(undoDir, "halloween_event.db"), "plugins/ThunderHalloweenCore/halloween_event.db");
                            restoreIfExists(new File(undoDir, "raidboss_config.yml"), "plugins/ThunderRaidBoss/config.yml");
                        } catch (IOException ignored) {}
                        reloadAllEventPlugins();
                        sender.sendMessage(msg("&aUndo completado! Terreno y configuraciones restauradas."));
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        } catch (Throwable t) {
            sender.sendMessage(msg("&cError ejecutando undo: " + t.getMessage()));
        }
    }

    public void clearImportedRegion(CommandSender sender, String name, String worldName, int baseX, int baseY, int baseZ) {
        File inFile = new File(plugin.getExportsDir(), name + ".tevent");
        if (!inFile.exists()) {
            sender.sendMessage(msg("&cNo existe el paquete &f" + name + ".tevent&c."));
            return;
        }
        World targetWorld = Bukkit.getWorld(worldName);
        if (targetWorld == null) {
            sender.sendMessage(msg("&cMundo no encontrado: " + worldName));
            return;
        }

        try (ZipFile zip = new ZipFile(inFile)) {
            YamlConfiguration npcs = readZipYaml(zip, "fancynpcs.yml");
            YamlConfiguration holos = readZipYaml(zip, "fancyholograms.yml");
            YamlConfiguration core = readZipYaml(zip, "halloweencore.yml");

            ZipEntry blocksEntry = zip.getEntry("blocks.dat");
            if (blocksEntry == null) {
                sender.sendMessage(msg("&cEl paquete no contiene blocks.dat."));
                return;
            }
            List<int[]> entries;
            try (DataInputStream dis = new DataInputStream(new GZIPInputStream(zip.getInputStream(blocksEntry)))) {
                dis.readInt(); dis.readInt(); dis.readInt();
                int palSize = dis.readInt();
                for (int i = 0; i < palSize; i++) dis.readUTF();
                int count = dis.readInt();
                entries = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    entries.add(new int[]{dis.readUnsignedShort(), dis.readUnsignedShort(), dis.readUnsignedShort()});
                    dis.readInt();
                }
            }

            sender.sendMessage(msg("&eLimpiando &f" + entries.size() + " bloques &ede &f" + name + " &een &f" + worldName + " (" + baseX + ", " + baseY + ", " + baseZ + ")&e..."));
            final BlockData air = Material.AIR.createBlockData();
            final int total = entries.size();
            new BukkitRunnable() {
                int cursor = 0;
                @Override
                public void run() {
                    int limit = Math.min(total, cursor + 2500);
                    for (; cursor < limit; cursor++) {
                        int[] e = entries.get(cursor);
                        targetWorld.getBlockAt(baseX + e[0], baseY + e[1], baseZ + e[2]).setBlockData(air, false);
                    }
                    if (cursor >= total) {
                        cancel();
                        removePackageNpcsAndHolos(npcs, holos, core);
                        reloadAllEventPlugins();
                        sender.sendMessage(msg("&aLimpieza completada! Bloques, NPCs, hologramas y nodos del paquete eliminados."));
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        } catch (Throwable t) {
            sender.sendMessage(msg("&cError limpiando región: " + t.getMessage()));
        }
    }

    private void removePackageNpcsAndHolos(YamlConfiguration npcs, YamlConfiguration holos, YamlConfiguration core) {
        ConfigurationSection nSec = npcs.getConfigurationSection("npcs");
        if (nSec != null) {
            File f = new File("plugins/FancyNpcs/npcs.yml");
            if (f.exists()) {
                YamlConfiguration dst = YamlConfiguration.loadConfiguration(f);
                for (String id : nSec.getKeys(false)) dst.set("npcs." + id, null);
                try { dst.save(f); } catch (IOException ignored) {}
            }
        }
        ConfigurationSection hSec = holos.getConfigurationSection("holograms");
        if (hSec != null) {
            File f = new File("plugins/FancyHolograms/holograms.yml");
            if (f.exists()) {
                YamlConfiguration dst = YamlConfiguration.loadConfiguration(f);
                for (String id : hSec.getKeys(false)) dst.set("holograms." + id, null);
                try { dst.save(f); } catch (IOException ignored) {}
            }
        }
        File dbFile = new File("plugins/ThunderHalloweenCore/halloween_event.db");
        if (dbFile.exists()) {
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
                 Statement st = conn.createStatement()) {
                ConfigurationSection chests = core.getConfigurationSection("chests");
                if (chests != null) for (String id : chests.getKeys(false)) st.executeUpdate("DELETE FROM halloween_chests WHERE id='" + id.replace("'", "") + "'");
                ConfigurationSection candies = core.getConfigurationSection("candies");
                if (candies != null) for (String id : candies.getKeys(false)) st.executeUpdate("DELETE FROM candy_nodes WHERE id='" + id.replace("'", "") + "'");
                ConfigurationSection zones = core.getConfigurationSection("zones");
                if (zones != null) for (String id : zones.getKeys(false)) st.executeUpdate("DELETE FROM mob_zones WHERE id='" + id.replace("'", "") + "'");
            } catch (SQLException ignored) {}
        }
    }

    private void reloadAllEventPlugins() {
        if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fancynpcs reload");
        if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fancyholograms reload");
        if (Bukkit.getPluginManager().isPluginEnabled("ThunderHalloweenCore")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "halloween reload");
        if (Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates reload");
    }

    // =========================================================================
    // HELPERS POR PLUGIN
    // =========================================================================
    private boolean inBox(String worldName, double x, double y, double z, String w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return w.equals(worldName) && x >= minX - 1 && x <= maxX + 1 && y >= minY - 1 && y <= maxY + 1 && z >= minZ - 1 && z <= maxZ + 1;
    }

    private YamlConfiguration exportFancyNpcs(String w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        YamlConfiguration out = new YamlConfiguration();
        File f = new File("plugins/FancyNpcs/npcs.yml");
        if (!f.exists()) return out;
        YamlConfiguration src = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection npcs = src.getConfigurationSection("npcs");
        if (npcs == null) return out;
        for (String id : npcs.getKeys(false)) {
            ConfigurationSection sec = npcs.getConfigurationSection(id);
            if (sec == null) continue;
            String nw = sec.getString("location.world", "");
            double nx = sec.getDouble("location.x");
            double ny = sec.getDouble("location.y");
            double nz = sec.getDouble("location.z");
            if (inBox(nw, nx, ny, nz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                out.set("npcs." + id, sec);
                out.set("npcs." + id + ".location.x", nx - minX);
                out.set("npcs." + id + ".location.y", ny - minY);
                out.set("npcs." + id + ".location.z", nz - minZ);
            }
        }
        return out;
    }

    private void importFancyNpcs(YamlConfiguration data, String world, int bx, int by, int bz) {
        ConfigurationSection npcs = data.getConfigurationSection("npcs");
        if (npcs == null || npcs.getKeys(false).isEmpty()) return;
        File f = new File("plugins/FancyNpcs/npcs.yml");
        YamlConfiguration dst = f.exists() ? YamlConfiguration.loadConfiguration(f) : new YamlConfiguration();
        for (String id : npcs.getKeys(false)) {
            ConfigurationSection sec = npcs.getConfigurationSection(id);
            if (sec == null) continue;
            dst.set("npcs." + id, sec);
            dst.set("npcs." + id + ".location.world", world);
            dst.set("npcs." + id + ".location.x", sec.getDouble("location.x") + bx);
            dst.set("npcs." + id + ".location.y", sec.getDouble("location.y") + by);
            dst.set("npcs." + id + ".location.z", sec.getDouble("location.z") + bz);
        }
        try {
            dst.save(f);
            if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fancynpcs reload");
            }
        } catch (IOException ignored) {}
    }

    private YamlConfiguration exportFancyHolograms(String w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        YamlConfiguration out = new YamlConfiguration();
        File f = new File("plugins/FancyHolograms/holograms.yml");
        if (!f.exists()) return out;
        YamlConfiguration src = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection holos = src.getConfigurationSection("holograms");
        if (holos == null) return out;
        for (String id : holos.getKeys(false)) {
            ConfigurationSection sec = holos.getConfigurationSection(id);
            if (sec == null) continue;
            String hw = sec.getString("location.world", "");
            double hx = sec.getDouble("location.x");
            double hy = sec.getDouble("location.y");
            double hz = sec.getDouble("location.z");
            if (inBox(hw, hx, hy, hz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                out.set("holograms." + id, sec);
                out.set("holograms." + id + ".location.x", hx - minX);
                out.set("holograms." + id + ".location.y", hy - minY);
                out.set("holograms." + id + ".location.z", hz - minZ);
            }
        }
        return out;
    }

    private void importFancyHolograms(YamlConfiguration data, String world, int bx, int by, int bz) {
        ConfigurationSection holos = data.getConfigurationSection("holograms");
        if (holos == null || holos.getKeys(false).isEmpty()) return;
        File f = new File("plugins/FancyHolograms/holograms.yml");
        YamlConfiguration dst = f.exists() ? YamlConfiguration.loadConfiguration(f) : new YamlConfiguration();
        for (String id : holos.getKeys(false)) {
            ConfigurationSection sec = holos.getConfigurationSection(id);
            if (sec == null) continue;
            dst.set("holograms." + id, sec);
            dst.set("holograms." + id + ".location.world", world);
            dst.set("holograms." + id + ".location.x", sec.getDouble("location.x") + bx);
            dst.set("holograms." + id + ".location.y", sec.getDouble("location.y") + by);
            dst.set("holograms." + id + ".location.z", sec.getDouble("location.z") + bz);
        }
        try {
            dst.save(f);
            if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fancyholograms reload");
            }
        } catch (IOException ignored) {}
    }

    private YamlConfiguration exportHalloweenCore(String w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        YamlConfiguration out = new YamlConfiguration();
        File cfgFile = new File("plugins/ThunderHalloweenCore/config.yml");
        if (cfgFile.exists()) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(cfgFile);
            saveRelPoint(cfg, "valeria.cinematic.npc-view", out, "cinematic.npc-view", w, minX, minY, minZ);
            saveRelPoint(cfg, "valeria.cinematic.return-location", out, "cinematic.return-location", w, minX, minY, minZ);
            saveRelPoint(cfg, "hourly-boss.sky-hologram", out, "sky-hologram", w, minX, minY, minZ);
            ConfigurationSection shots = cfg.getConfigurationSection("valeria.cinematic.shots");
            if (shots != null) {
                for (String key : shots.getKeys(false)) {
                    ConfigurationSection s = shots.getConfigurationSection(key);
                    if (s == null || !w.equals(s.getString("world", w))) continue;
                    out.set("shots." + key + ".duration-ticks", s.getInt("duration-ticks", 70));
                    out.set("shots." + key + ".title", s.getString("title", ""));
                    out.set("shots." + key + ".subtitle", s.getString("subtitle", ""));
                    out.set("shots." + key + ".actionbar", s.getString("actionbar", ""));
                    out.set("shots." + key + ".start.x", s.getDouble("start.x") - minX);
                    out.set("shots." + key + ".start.y", s.getDouble("start.y") - minY);
                    out.set("shots." + key + ".start.z", s.getDouble("start.z") - minZ);
                    out.set("shots." + key + ".start.yaw", s.getDouble("start.yaw"));
                    out.set("shots." + key + ".start.pitch", s.getDouble("start.pitch"));
                    out.set("shots." + key + ".end.x", s.getDouble("end.x") - minX);
                    out.set("shots." + key + ".end.y", s.getDouble("end.y") - minY);
                    out.set("shots." + key + ".end.z", s.getDouble("end.z") - minZ);
                    out.set("shots." + key + ".end.yaw", s.getDouble("end.yaw"));
                    out.set("shots." + key + ".end.pitch", s.getDouble("end.pitch"));
                }
            }
        }

        File dbFile = new File("plugins/ThunderHalloweenCore/halloween_event.db");
        if (dbFile.exists()) {
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
                 Statement st = conn.createStatement()) {
                try (ResultSet rs = st.executeQuery("SELECT * FROM halloween_chests")) {
                    while (rs.next()) {
                        String cw = rs.getString("world");
                        int cx = rs.getInt("x"), cy = rs.getInt("y"), cz = rs.getInt("z");
                        if (inBox(cw, cx, cy, cz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                            String id = rs.getString("id");
                            out.set("chests." + id + ".x", cx - minX);
                            out.set("chests." + id + ".y", cy - minY);
                            out.set("chests." + id + ".z", cz - minZ);
                        }
                    }
                }
                try (ResultSet rs = st.executeQuery("SELECT * FROM candy_nodes")) {
                    while (rs.next()) {
                        String cw = rs.getString("world");
                        int cx = rs.getInt("x"), cy = rs.getInt("y"), cz = rs.getInt("z");
                        if (inBox(cw, cx, cy, cz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                            String id = rs.getString("id");
                            out.set("candies." + id + ".x", cx - minX);
                            out.set("candies." + id + ".y", cy - minY);
                            out.set("candies." + id + ".z", cz - minZ);
                        }
                    }
                }
                try (ResultSet rs = st.executeQuery("SELECT * FROM mob_zones")) {
                    while (rs.next()) {
                        String zw = rs.getString("world");
                        double zx = rs.getDouble("x"), zy = rs.getDouble("y"), zz = rs.getDouble("z");
                        if (inBox(zw, zx, zy, zz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                            String id = rs.getString("id");
                            out.set("zones." + id + ".x", zx - minX);
                            out.set("zones." + id + ".y", zy - minY);
                            out.set("zones." + id + ".z", zz - minZ);
                            out.set("zones." + id + ".radius", rs.getDouble("radius"));
                            out.set("zones." + id + ".mythicmob_id", rs.getString("mythicmob_id"));
                            out.set("zones." + id + ".max_mobs", rs.getInt("max_mobs"));
                            out.set("zones." + id + ".interval_seconds", rs.getInt("interval_seconds"));
                        }
                    }
                }
            } catch (SQLException ignored) {}
        }
        return out;
    }

    private void importHalloweenCore(YamlConfiguration data, String world, int bx, int by, int bz) {
        File cfgFile = new File("plugins/ThunderHalloweenCore/config.yml");
        if (cfgFile.exists()) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(cfgFile);
            applyRelPoint(data, "cinematic.npc-view", cfg, "valeria.cinematic.npc-view", world, bx, by, bz);
            applyRelPoint(data, "cinematic.return-location", cfg, "valeria.cinematic.return-location", world, bx, by, bz);
            applyRelPoint(data, "sky-hologram", cfg, "hourly-boss.sky-hologram", world, bx, by, bz);
            ConfigurationSection shots = data.getConfigurationSection("shots");
            if (shots != null) {
                for (String key : shots.getKeys(false)) {
                    ConfigurationSection s = shots.getConfigurationSection(key);
                    if (s == null) continue;
                    String p = "valeria.cinematic.shots." + key;
                    cfg.set(p + ".world", world);
                    cfg.set(p + ".start.x", s.getDouble("start.x") + bx);
                    cfg.set(p + ".start.y", s.getDouble("start.y") + by);
                    cfg.set(p + ".start.z", s.getDouble("start.z") + bz);
                    cfg.set(p + ".start.yaw", s.getDouble("start.yaw"));
                    cfg.set(p + ".start.pitch", s.getDouble("start.pitch"));
                    cfg.set(p + ".end.x", s.getDouble("end.x") + bx);
                    cfg.set(p + ".end.y", s.getDouble("end.y") + by);
                    cfg.set(p + ".end.z", s.getDouble("end.z") + bz);
                    cfg.set(p + ".end.yaw", s.getDouble("end.yaw"));
                    cfg.set(p + ".end.pitch", s.getDouble("end.pitch"));
                }
            }
            try { cfg.save(cfgFile); } catch (IOException ignored) {}
        }

        File dbFile = new File("plugins/ThunderHalloweenCore/halloween_event.db");
        if (dbFile.exists()) {
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath())) {
                ConfigurationSection chests = data.getConfigurationSection("chests");
                if (chests != null) {
                    try (PreparedStatement pst = conn.prepareStatement("INSERT OR REPLACE INTO halloween_chests (id, world, x, y, z, last_opened) VALUES (?, ?, ?, ?, ?, 0)")) {
                        for (String id : chests.getKeys(false)) {
                            pst.setString(1, id);
                            pst.setString(2, world);
                            pst.setInt(3, chests.getInt(id + ".x") + bx);
                            pst.setInt(4, chests.getInt(id + ".y") + by);
                            pst.setInt(5, chests.getInt(id + ".z") + bz);
                            pst.executeUpdate();
                        }
                    }
                }
                ConfigurationSection candies = data.getConfigurationSection("candies");
                if (candies != null) {
                    try (PreparedStatement pst = conn.prepareStatement("INSERT OR REPLACE INTO candy_nodes (id, world, x, y, z) VALUES (?, ?, ?, ?, ?)")) {
                        for (String id : candies.getKeys(false)) {
                            pst.setString(1, id);
                            pst.setString(2, world);
                            pst.setInt(3, candies.getInt(id + ".x") + bx);
                            pst.setInt(4, candies.getInt(id + ".y") + by);
                            pst.setInt(5, candies.getInt(id + ".z") + bz);
                            pst.executeUpdate();
                        }
                    }
                }
                ConfigurationSection zones = data.getConfigurationSection("zones");
                if (zones != null) {
                    try (PreparedStatement pst = conn.prepareStatement("INSERT OR REPLACE INTO mob_zones (id, world, x, y, z, radius, mythicmob_id, max_mobs, interval_seconds) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                        for (String id : zones.getKeys(false)) {
                            pst.setString(1, id);
                            pst.setString(2, world);
                            pst.setDouble(3, zones.getDouble(id + ".x") + bx);
                            pst.setDouble(4, zones.getDouble(id + ".y") + by);
                            pst.setDouble(5, zones.getDouble(id + ".z") + bz);
                            pst.setDouble(6, zones.getDouble(id + ".radius"));
                            pst.setString(7, zones.getString(id + ".mythicmob_id"));
                            pst.setInt(8, zones.getInt(id + ".max_mobs"));
                            pst.setInt(9, zones.getInt(id + ".interval_seconds"));
                            pst.executeUpdate();
                        }
                    }
                }
            } catch (SQLException ignored) {}
        }

        if (Bukkit.getPluginManager().isPluginEnabled("ThunderHalloweenCore")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "halloween reload");
        }
    }

    private YamlConfiguration exportRaidBoss(String w, int minX, int minY, int minZ) {
        YamlConfiguration out = new YamlConfiguration();
        File f = new File("plugins/ThunderRaidBoss/config.yml");
        if (!f.exists()) return out;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        if (!w.equals(cfg.getString("arena.world", w))) return out;
        if (cfg.isConfigurationSection("arena.spawn")) {
            out.set("spawn.x", cfg.getDouble("arena.spawn.x") - minX);
            out.set("spawn.y", cfg.getDouble("arena.spawn.y") - minY);
            out.set("spawn.z", cfg.getDouble("arena.spawn.z") - minZ);
            out.set("spawn.yaw", cfg.getDouble("arena.spawn.yaw"));
            out.set("spawn.pitch", cfg.getDouble("arena.spawn.pitch"));
        }
        List<Map<?, ?>> crystals = cfg.getMapList("arena.crystal-spawns");
        List<Map<String, Object>> relCrystals = new ArrayList<>();
        for (Map<?, ?> c : crystals) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("x", ((Number) c.get("x")).doubleValue() - minX);
            m.put("y", ((Number) c.get("y")).doubleValue() - minY);
            m.put("z", ((Number) c.get("z")).doubleValue() - minZ);
            relCrystals.add(m);
        }
        out.set("crystal-spawns", relCrystals);
        return out;
    }

    private void importRaidBoss(YamlConfiguration data, String world, int bx, int by, int bz) {
        if (!data.contains("spawn")) return;
        File f = new File("plugins/ThunderRaidBoss/config.yml");
        if (!f.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        cfg.set("arena.world", world);
        cfg.set("arena.spawn.x", data.getDouble("spawn.x") + bx);
        cfg.set("arena.spawn.y", data.getDouble("spawn.y") + by);
        cfg.set("arena.spawn.z", data.getDouble("spawn.z") + bz);
        cfg.set("arena.spawn.yaw", data.getDouble("spawn.yaw"));
        cfg.set("arena.spawn.pitch", data.getDouble("spawn.pitch"));

        List<Map<?, ?>> crystals = data.getMapList("crystal-spawns");
        if (!crystals.isEmpty()) {
            List<Map<String, Object>> absCrystals = new ArrayList<>();
            for (Map<?, ?> c : crystals) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("x", ((Number) c.get("x")).doubleValue() + bx);
                m.put("y", ((Number) c.get("y")).doubleValue() + by);
                m.put("z", ((Number) c.get("z")).doubleValue() + bz);
                absCrystals.add(m);
            }
            cfg.set("arena.crystal-spawns", absCrystals);
        }
        try {
            cfg.save(f);
            if (Bukkit.getPluginManager().isPluginEnabled("ThunderRaidBoss")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "raidboss reload");
            }
        } catch (IOException ignored) {}
    }

    private YamlConfiguration exportExcellentCrates(String w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        YamlConfiguration out = new YamlConfiguration();
        File dir = new File("plugins/ExcellentCrates/crates");
        File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) return out;
        for (File f : files) {
            YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
            List<String> locs = c.getStringList("Block.Locations");
            List<String> relLocs = new ArrayList<>();
            for (String s : locs) {
                String[] p = s.split(",");
                if (p.length >= 4 && p[3].equals(w)) {
                    double lx = Double.parseDouble(p[0]);
                    double ly = Double.parseDouble(p[1]);
                    double lz = Double.parseDouble(p[2]);
                    if (inBox(w, lx, ly, lz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                        relLocs.add((int) (lx - minX) + "," + (int) (ly - minY) + "," + (int) (lz - minZ));
                    }
                }
            }
            if (!relLocs.isEmpty()) {
                out.set("crates." + f.getName(), relLocs);
            }
        }
        return out;
    }

    private void importExcellentCrates(YamlConfiguration data, String world, int bx, int by, int bz) {
        ConfigurationSection sec = data.getConfigurationSection("crates");
        if (sec == null) return;
        for (String fileName : sec.getKeys(false)) {
            File f = new File("plugins/ExcellentCrates/crates/" + fileName);
            if (!f.exists()) continue;
            YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
            List<String> locs = new ArrayList<>(c.getStringList("Block.Locations"));
            for (String rel : sec.getStringList(fileName)) {
                String[] p = rel.split(",");
                if (p.length >= 3) {
                    String abs = (Integer.parseInt(p[0]) + bx) + "," + (Integer.parseInt(p[1]) + by) + "," + (Integer.parseInt(p[2]) + bz) + "," + world;
                    if (!locs.contains(abs)) locs.add(abs);
                }
            }
            c.set("Block.Locations", locs);
            try { c.save(f); } catch (IOException ignored) {}
        }
        if (Bukkit.getPluginManager().isPluginEnabled("ExcellentCrates")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "excellentcrates reload");
        }
    }

    private YamlConfiguration exportThunderCamps(String w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        YamlConfiguration out = new YamlConfiguration();
        File f = new File("plugins/ThunderCamps/camps.yml");
        if (!f.exists()) return out;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection camps = cfg.getConfigurationSection("camps");
        if (camps == null) return out;
        for (String id : camps.getKeys(false)) {
            ConfigurationSection s = camps.getConfigurationSection(id);
            if (s == null || !w.equals(s.getString("world", ""))) continue;
            double cx = s.getDouble("center.x"), cy = s.getDouble("center.y"), cz = s.getDouble("center.z");
            if (inBox(w, cx, cy, cz, w, minX, minY, minZ, maxX, maxY, maxZ)) {
                out.set("camps." + id, s);
                out.set("camps." + id + ".center.x", cx - minX);
                out.set("camps." + id + ".center.y", cy - minY);
                out.set("camps." + id + ".center.z", cz - minZ);
                if (s.isConfigurationSection("chest")) {
                    out.set("camps." + id + ".chest.x", s.getDouble("chest.x") - minX);
                    out.set("camps." + id + ".chest.y", s.getDouble("chest.y") - minY);
                    out.set("camps." + id + ".chest.z", s.getDouble("chest.z") - minZ);
                }
            }
        }
        return out;
    }

    private void importThunderCamps(YamlConfiguration data, String world, int bx, int by, int bz) {
        ConfigurationSection camps = data.getConfigurationSection("camps");
        if (camps == null || camps.getKeys(false).isEmpty()) return;
        File f = new File("plugins/ThunderCamps/camps.yml");
        YamlConfiguration dst = f.exists() ? YamlConfiguration.loadConfiguration(f) : new YamlConfiguration();
        for (String id : camps.getKeys(false)) {
            ConfigurationSection s = camps.getConfigurationSection(id);
            if (s == null) continue;
            dst.set("camps." + id, s);
            dst.set("camps." + id + ".world", world);
            dst.set("camps." + id + ".center.x", s.getDouble("center.x") + bx);
            dst.set("camps." + id + ".center.y", s.getDouble("center.y") + by);
            dst.set("camps." + id + ".center.z", s.getDouble("center.z") + bz);
            if (s.isConfigurationSection("chest")) {
                dst.set("camps." + id + ".chest.x", s.getDouble("chest.x") + bx);
                dst.set("camps." + id + ".chest.y", s.getDouble("chest.y") + by);
                dst.set("camps." + id + ".chest.z", s.getDouble("chest.z") + bz);
            }
        }
        try {
            dst.save(f);
            if (Bukkit.getPluginManager().isPluginEnabled("ThunderCamps")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "camp reload");
            }
        } catch (IOException ignored) {}
    }

    private void saveRelPoint(YamlConfiguration src, String srcPath, YamlConfiguration dst, String dstPath, String w, int minX, int minY, int minZ) {
        ConfigurationSection s = src.getConfigurationSection(srcPath);
        if (s == null || !w.equals(s.getString("world", w))) return;
        dst.set(dstPath + ".x", s.getDouble("x") - minX);
        dst.set(dstPath + ".y", s.getDouble("y") - minY);
        dst.set(dstPath + ".z", s.getDouble("z") - minZ);
        if (s.contains("yaw")) dst.set(dstPath + ".yaw", s.getDouble("yaw"));
        if (s.contains("pitch")) dst.set(dstPath + ".pitch", s.getDouble("pitch"));
    }

    private void applyRelPoint(YamlConfiguration src, String srcPath, YamlConfiguration dst, String dstPath, String world, int bx, int by, int bz) {
        ConfigurationSection s = src.getConfigurationSection(srcPath);
        if (s == null) return;
        dst.set(dstPath + ".world", world);
        dst.set(dstPath + ".x", s.getDouble("x") + bx);
        dst.set(dstPath + ".y", s.getDouble("y") + by);
        dst.set(dstPath + ".z", s.getDouble("z") + bz);
        if (s.contains("yaw")) dst.set(dstPath + ".yaw", s.getDouble("yaw"));
        if (s.contains("pitch")) dst.set(dstPath + ".pitch", s.getDouble("pitch"));
    }

    private void writeZipBytes(ZipOutputStream zos, String entry, byte[] bytes) throws IOException {
        zos.putNextEntry(new ZipEntry(entry));
        zos.write(bytes);
        zos.closeEntry();
    }

    private void writeZipString(ZipOutputStream zos, String entry, String content) throws IOException {
        writeZipBytes(zos, entry, content.getBytes(StandardCharsets.UTF_8));
    }

    private YamlConfiguration readZipYaml(ZipFile zip, String entryName) throws IOException {
        ZipEntry e = zip.getEntry(entryName);
        if (e == null) {
            if ("meta.yml".equals(entryName)) throw new IOException("Falta meta.yml");
            return new YamlConfiguration();
        }
        int limit = "tiles.yml".equals(entryName) ? MAX_TILES_YAML_BYTES : MAX_YAML_BYTES;
        if (e.isDirectory() || e.getSize() > limit) {
            throw new IOException("Entrada YAML demasiado grande: " + entryName);
        }
        try (InputStream in = zip.getInputStream(e)) {
            byte[] content = in.readNBytes(limit + 1);
            if (content.length > limit) throw new IOException("YAML excede el limite: " + entryName);
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(new String(content, StandardCharsets.UTF_8));
            } catch (org.bukkit.configuration.InvalidConfigurationException ex) {
                throw new IOException("YAML invalido en " + entryName, ex);
            }
            return yaml;
        }
    }

    private static final class LimitedInputStream extends FilterInputStream {
        private long remaining;
        private LimitedInputStream(InputStream input, long maxBytes) {
            super(input);
            remaining = maxBytes;
        }
        @Override public int read() throws IOException {
            if (remaining == 0) throw new IOException("Stream GZIP demasiado grande");
            int c = in.read();
            if (c >= 0) remaining--;
            return c;
        }
        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            if (remaining == 0) throw new IOException("Stream GZIP demasiado grande");
            int n = in.read(buffer, offset, (int) Math.min(remaining, length));
            if (n > 0) remaining -= n;
            return n;
        }
    }
}
