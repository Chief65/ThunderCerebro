package com.thundermc.itemdrop;

import com.google.common.collect.Multimap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Gestiona el almacenamiento de items en formato compatible con ItemEdit (server-database.yml)
 * junto con un indice JSON y resumen de texto para deteccion instantanea.
 */
public final class ItemDatabaseManager {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private final ThunderItemDrop plugin;
    private final File databaseFile;
    private final File batchesDir;
    private final File latestFile;
    private final File indexJsonFile;
    private final File latestSummaryFile;
    private final Object ioLock = new Object();
    // La cola FIFO evita que un guardado antiguo sobrescriba una eliminacion reciente.
    private final java.util.concurrent.ExecutorService diskWriter = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread worker = new Thread(r, "ThunderItemDrop-disk");
        worker.setDaemon(true);
        return worker;
    });

    private YamlConfiguration databaseYaml;
    private final Map<String, ItemEntryMeta> indexEntries = new LinkedHashMap<>();
    private final Map<UUID, List<SavedItemRecord>> lastBatchByPlayer = new ConcurrentHashMap<>();

    public ItemDatabaseManager(ThunderItemDrop plugin) {
        this.plugin = plugin;
        File dataFolder = plugin.getDataFolder();
        this.databaseFile = new File(dataFolder, "database.yml");
        this.batchesDir = new File(dataFolder, "batches");
        this.latestFile = new File(dataFolder, "latest.yml");
        this.indexJsonFile = new File(dataFolder, "index.json");
        this.latestSummaryFile = new File(dataFolder, "latest_summary.txt");
    }

    public void load() {
        // Durante /reload hay que esperar a todos los snapshots anteriores.
        if (databaseYaml != null) waitForPendingWrites();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        if (!batchesDir.exists()) {
            batchesDir.mkdirs();
        }
        // Un YAML corrupto NO debe cargarse como vacio y sobrescribir toda la BD.
        YamlConfiguration loaded = new YamlConfiguration();
        if (databaseFile.exists()) {
            try {
                loaded.load(databaseFile);
            } catch (IOException | org.bukkit.configuration.InvalidConfigurationException ex) {
                throw new IllegalStateException("database.yml invalida: se conserva el archivo original", ex);
            }
        }
        this.databaseYaml = loaded;

        rebuildIndexFromDatabase();
        writeIndexFilesAsync(buildIndexJson(), buildLatestSummary(Collections.emptyList(), "load"));
    }

    private void rebuildIndexFromDatabase() {
        indexEntries.clear();
        for (String id : databaseYaml.getKeys(false)) {
            ItemStack item = databaseYaml.getItemStack(id + ".item");
            if (item == null) {
                continue;
            }
            String batch = databaseYaml.getString(id + ".meta.batch", "imported");
            int slot = databaseYaml.getInt(id + ".meta.slot", -1);
            String ts = databaseYaml.getString(id + ".meta.timestamp", "");
            indexEntries.put(id, extractMeta(id, batch, slot, ts, item));
        }
    }

    public int getItemCount() {
        return indexEntries.size();
    }

    public Set<String> getAllIds() {
        return Collections.unmodifiableSet(indexEntries.keySet());
    }

    public ItemEntryMeta getMeta(String id) {
        return indexEntries.get(id);
    }

    public ItemStack getItem(String id) {
        ItemStack item = databaseYaml.getItemStack(id + ".item");
        return item != null ? item.clone() : null;
    }

    public List<ItemEntryMeta> listEntries(String batchFilter) {
        List<ItemEntryMeta> result = new ArrayList<>();
        for (ItemEntryMeta meta : indexEntries.values()) {
            if (batchFilter == null || batchFilter.isEmpty() || meta.batch.equalsIgnoreCase(batchFilter)) {
                result.add(meta);
            }
        }
        return result;
    }

    /**
     * Guarda un lote completo de items capturados desde el cofre en el hilo principal
     * y persiste a disco de forma asincrona.
     */
    public List<SavedItemRecord> saveBatch(UUID playerId, String batchName, boolean manualBatch, Map<Integer, ItemStack> slotItems) {
        boolean prefixWithBatch = manualBatch && plugin.getConfig().getBoolean("prefix-id-with-manual-batch", true);
        String nowStr = TS_FMT.format(Instant.now());

        YamlConfiguration batchYaml = new YamlConfiguration();
        YamlConfiguration latestYaml = new YamlConfiguration();
        List<SavedItemRecord> savedRecords = new ArrayList<>(slotItems.size());

        for (Map.Entry<Integer, ItemStack> entry : slotItems.entrySet()) {
            int slot = entry.getKey();
            ItemStack original = entry.getValue().clone();
            String baseId = generateBaseId(original, prefixWithBatch ? batchName : null);
            String uniqueId = ensureUniqueId(baseId);

            // Formato identico a ItemEdit server-database.yml: <id>.item: ItemStack
            databaseYaml.set(uniqueId + ".item", original);
            batchYaml.set(uniqueId + ".item", original);
            latestYaml.set(uniqueId + ".item", original);

            ItemEntryMeta meta = extractMeta(uniqueId, batchName, slot, nowStr, original);
            indexEntries.put(uniqueId, meta);
            savedRecords.add(new SavedItemRecord(uniqueId, batchName, slot, original, meta));
        }

        lastBatchByPlayer.put(playerId, savedRecords);

        String dbString = databaseYaml.saveToString();
        String batchString = batchYaml.saveToString();
        String latestString = latestYaml.saveToString();
        String jsonString = buildIndexJson();
        String summaryString = buildLatestSummary(savedRecords, batchName);

        File batchFile = new File(batchesDir, sanitizeId(batchName) + ".yml");
        writeAsync(() ->
                writeAllFiles(dbString, batchFile, batchString, latestString, jsonString, summaryString));

        return savedRecords;
    }

    public List<SavedItemRecord> undoLastBatch(UUID playerId) {
        List<SavedItemRecord> last = lastBatchByPlayer.remove(playerId);
        if (last == null || last.isEmpty()) {
            return Collections.emptyList();
        }
        for (SavedItemRecord rec : last) {
            databaseYaml.set(rec.id, null);
            indexEntries.remove(rec.id);
        }
        String dbString = databaseYaml.saveToString();
        String jsonString = buildIndexJson();
        String summaryString = buildLatestSummary(Collections.emptyList(), "undo");

        writeAsync(() ->
                writeAllFiles(dbString, null, null, "", jsonString, summaryString));
        return last;
    }

    public boolean deleteItem(String id) {
        if (!databaseYaml.contains(id)) {
            return false;
        }
        databaseYaml.set(id, null);
        indexEntries.remove(id);

        String dbString = databaseYaml.saveToString();
        String jsonString = buildIndexJson();
        writeAsync(() ->
                writeAllFiles(dbString, null, null, null, jsonString, null));
        return true;
    }

    public void clearAll() {
        this.databaseYaml = new YamlConfiguration();
        this.indexEntries.clear();
        this.lastBatchByPlayer.clear();

        String jsonString = buildIndexJson();
        String summaryString = buildLatestSummary(Collections.emptyList(), "cleared");
        writeAsync(() ->
                writeAllFiles("", null, null, "", jsonString, summaryString));
    }

    public void flushSync() {
        diskWriter.shutdown();
        try {
            if (!diskWriter.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS)) {
                diskWriter.shutdownNow();
                diskWriter.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
                plugin.getLogger().warning("Guardados de items pendientes al detener el plugin.");
            }
        } catch (InterruptedException ex) {
            diskWriter.shutdownNow();
            Thread.currentThread().interrupt();
        }
        if (databaseYaml == null) return;
        writeAllFiles(databaseYaml.saveToString(), null, null, null, buildIndexJson(), null);
    }

    private void writeAsync(Runnable task) {
        try {
            diskWriter.execute(task);
        } catch (java.util.concurrent.RejectedExecutionException ex) {
            plugin.getLogger().warning("Guardado rechazado: ThunderItemDrop se esta apagando.");
        }
    }

    private void waitForPendingWrites() {
        try {
            diskWriter.submit(() -> {}).get(20, java.util.concurrent.TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
            throw new IllegalStateException("No se pudieron completar los guardados previos", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Recarga interrumpida mientras se guardaban los items", ex);
        }
    }

    private void writeIndexFilesAsync(String jsonString, String summaryString) {
        writeAsync(() ->
                writeAllFiles(null, null, null, null, jsonString, summaryString));
    }

    private void writeAllFiles(String dbString, File batchFile, String batchString,
                               String latestString, String jsonString, String summaryString) {
        synchronized (ioLock) {
            try {
                if (dbString != null) {
                    atomicWrite(databaseFile, dbString);
                }
                if (batchFile != null && batchString != null) {
                    if (!batchesDir.exists()) {
                        batchesDir.mkdirs();
                    }
                    atomicWrite(batchFile, batchString);
                }
                if (latestString != null) {
                    atomicWrite(latestFile, latestString);
                }
                if (jsonString != null) {
                    atomicWrite(indexJsonFile, jsonString);
                }
                if (summaryString != null) {
                    atomicWrite(latestSummaryFile, summaryString);
                }
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Error escribiendo archivos de ThunderItemDrop", ex);
            }
        }
    }

    private static void atomicWrite(File destination, String content) throws IOException {
        java.nio.file.Path target = destination.toPath();
        java.nio.file.Path temp = Files.createTempFile(target.getParent(), ".thunderitemdrop-", ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private String generateBaseId(ItemStack item, String prefix) {
        String rawName = null;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            Component comp = meta.displayName();
            if (comp != null) {
                rawName = toPlainText(comp);
            }
        }
        String cleanName = sanitizeId(rawName);
        if (cleanName.isEmpty()) {
            cleanName = item.getType().name().toLowerCase(Locale.ROOT);
        }
        if (cleanName.length() > 40) {
            cleanName = cleanName.substring(0, 40).replaceAll("_+$", "");
        }
        if (prefix != null && !prefix.isEmpty()) {
            String cleanPrefix = sanitizeId(prefix);
            if (!cleanPrefix.isEmpty()) {
                return cleanPrefix + "_" + cleanName;
            }
        }
        return cleanName;
    }

    private static String toPlainText(Component component) {
        if (component == null) {
            return "";
        }
        String legacy = LEGACY.serialize(component);
        return legacy.replaceAll("(?i)§x(§[0-9a-f]){6}|§[0-9a-fk-or]", "");
    }

    public static String sanitizeId(String input) {
        if (input == null) {
            return "";
        }
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "");
        String lower = normalized.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return lower;
    }

    private String ensureUniqueId(String baseId) {
        if (!databaseYaml.contains(baseId)) {
            return baseId;
        }
        int counter = 2;
        while (databaseYaml.contains(baseId + "_" + counter)) {
            counter++;
        }
        return baseId + "_" + counter;
    }

    private ItemEntryMeta extractMeta(String id, String batch, int slot, String timestamp, ItemStack item) {
        String material = item.getType().getKey().toString();
        int amount = item.getAmount();
        String displayName = "";
        List<String> loreLines = new ArrayList<>();
        Map<String, Integer> enchants = new LinkedHashMap<>();
        List<String> attributes = new ArrayList<>();
        Integer customModelData = null;
        List<String> pdcKeys = new ArrayList<>();

        for (Map.Entry<Enchantment, Integer> e : item.getEnchantments().entrySet()) {
            enchants.put(e.getKey().getKey().toString(), e.getValue());
        }

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (meta.hasDisplayName() && meta.displayName() != null) {
                displayName = toPlainText(meta.displayName());
            }
            if (meta.hasLore() && meta.lore() != null) {
                for (Component line : meta.lore()) {
                    loreLines.add(toPlainText(line));
                }
            }
            if (meta.hasCustomModelData()) {
                customModelData = meta.getCustomModelData();
            }
            Multimap<Attribute, AttributeModifier> attrMap = meta.getAttributeModifiers();
            if (attrMap != null) {
                for (Map.Entry<Attribute, AttributeModifier> ae : attrMap.entries()) {
                    AttributeModifier mod = ae.getValue();
                    attributes.add(ae.getKey().getKey() + " " + mod.getOperation().name()
                            + " " + mod.getAmount() + " [" + mod.getSlotGroup() + "]");
                }
            }
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            for (NamespacedKey key : pdc.getKeys()) {
                pdcKeys.add(key.toString());
            }
        }

        return new ItemEntryMeta(id, batch, slot, material, amount, displayName, loreLines,
                enchants, attributes, customModelData, pdcKeys, timestamp);
    }

    private String buildLatestSummary(List<SavedItemRecord> records, String batchName) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ThunderItemDrop - Ultima Tanda\n");
        sb.append("Lote: ").append(batchName).append('\n');
        sb.append("Items en tanda: ").append(records.size()).append('\n');
        sb.append("Total en database.yml: ").append(indexEntries.size()).append("\n\n");

        for (SavedItemRecord rec : records) {
            ItemEntryMeta m = rec.meta;
            sb.append("- ID: ").append(m.id)
                    .append(" | Slot: ").append(m.slot)
                    .append(" | Mat: ").append(m.material)
                    .append(" x").append(m.amount);
            if (!m.displayName.isEmpty()) {
                sb.append(" | Nombre: \"").append(m.displayName).append("\"");
            }
            if (!m.enchants.isEmpty()) {
                sb.append(" | Enchants: ").append(m.enchants);
            }
            if (!m.attributes.isEmpty()) {
                sb.append(" | Attrs: ").append(m.attributes);
            }
            if (m.customModelData != null) {
                sb.append(" | CMD: ").append(m.customModelData);
            }
            if (!m.pdcKeys.isEmpty()) {
                sb.append(" | PDC: ").append(m.pdcKeys);
            }
            sb.append('\n');
            for (String line : m.lore) {
                sb.append("    lore: ").append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private String buildIndexJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"total\": ").append(indexEntries.size()).append(",\n");
        sb.append("  \"items\": [\n");
        int i = 0;
        int total = indexEntries.size();
        for (ItemEntryMeta m : indexEntries.values()) {
            sb.append("    {\n");
            sb.append("      \"id\": ").append(jsonStr(m.id)).append(",\n");
            sb.append("      \"batch\": ").append(jsonStr(m.batch)).append(",\n");
            sb.append("      \"slot\": ").append(m.slot).append(",\n");
            sb.append("      \"material\": ").append(jsonStr(m.material)).append(",\n");
            sb.append("      \"amount\": ").append(m.amount).append(",\n");
            sb.append("      \"displayName\": ").append(jsonStr(m.displayName)).append(",\n");
            sb.append("      \"lore\": ").append(jsonStrList(m.lore)).append(",\n");
            sb.append("      \"enchantments\": ").append(jsonIntMap(m.enchants)).append(",\n");
            sb.append("      \"attributes\": ").append(jsonStrList(m.attributes)).append(",\n");
            sb.append("      \"customModelData\": ").append(m.customModelData == null ? "null" : m.customModelData).append(",\n");
            sb.append("      \"pdcKeys\": ").append(jsonStrList(m.pdcKeys)).append(",\n");
            sb.append("      \"timestamp\": ").append(jsonStr(m.timestamp)).append("\n");
            sb.append("    }");
            if (++i < total) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("  ]\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String jsonStr(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder(s.length() + 4);
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
        return out.toString();
    }

    private static String jsonStrList(List<String> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(jsonStr(list.get(i)));
        }
        sb.append(']');
        return sb.toString();
    }

    private static String jsonIntMap(Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder("{");
        int i = 0;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (i++ > 0) sb.append(", ");
            sb.append(jsonStr(e.getKey())).append(": ").append(e.getValue());
        }
        sb.append('}');
        return sb.toString();
    }

    public static final class SavedItemRecord {
        public final String id;
        public final String batch;
        public final int slot;
        public final ItemStack item;
        public final ItemEntryMeta meta;

        public SavedItemRecord(String id, String batch, int slot, ItemStack item, ItemEntryMeta meta) {
            this.id = id;
            this.batch = batch;
            this.slot = slot;
            this.item = item;
            this.meta = meta;
        }
    }

    public static final class ItemEntryMeta {
        public final String id;
        public final String batch;
        public final int slot;
        public final String material;
        public final int amount;
        public final String displayName;
        public final List<String> lore;
        public final Map<String, Integer> enchants;
        public final List<String> attributes;
        public final Integer customModelData;
        public final List<String> pdcKeys;
        public final String timestamp;

        public ItemEntryMeta(String id, String batch, int slot, String material, int amount,
                             String displayName, List<String> lore, Map<String, Integer> enchants,
                             List<String> attributes, Integer customModelData, List<String> pdcKeys,
                             String timestamp) {
            this.id = id;
            this.batch = batch;
            this.slot = slot;
            this.material = material;
            this.amount = amount;
            this.displayName = displayName;
            this.lore = lore;
            this.enchants = enchants;
            this.attributes = attributes;
            this.customModelData = customModelData;
            this.pdcKeys = pdcKeys;
            this.timestamp = timestamp;
        }
    }
}
