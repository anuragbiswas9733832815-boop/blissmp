package com.blissmp.storage;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * SQLite-backed persistent variable store mirroring Skript's global variables.
 *
 * <ul>
 *   <li>Lock-free main-thread reads from an in-memory cache.</li>
 *   <li>Writes update the cache immediately and flush asynchronously (batched write-behind)
 *       so the main thread never blocks on database I/O.</li>
 *   <li>Values are encoded to a portable YAML form that round-trips Strings, numbers,
 *       booleans, lists, {@link Location} and {@link ItemStack} — the value types Skript
 *       variables could contain.</li>
 *   <li>Temporary {@code {-name}} variables are session-only and never persisted here.</li>
 * </ul>
 */
public final class VariableDatabase {

    private final BlissMP plugin;
    private final File dbFile;
    private Connection connection;
    private final Map<String, Object> cache = new ConcurrentHashMap<>();
    /** O(1) parent-prefix index: {@code "ns::list::" -> {"ns::list::1", ...}}. */
    private final Map<String, Set<String>> childrenByPrefix = new ConcurrentHashMap<>();
    private final Set<String> dirty = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Yaml yaml;
    private BukkitTask autoFlushTask;

    public VariableDatabase(BlissMP plugin) {
        this.plugin = plugin;
        this.dbFile = new File(plugin.getDataFolder(), "variables.db");
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(true);
        this.yaml = new Yaml(options);
    }

    /** Opens the database and loads every persistent variable into memory. */
    public void load() throws SQLException {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            throw new SQLException("Cannot create plugin data folder");
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA journal_mode=WAL");
            stmt.execute("PRAGMA synchronous=NORMAL");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS variables (
                        key TEXT PRIMARY KEY,
                        value TEXT NOT NULL
                    )""");
        }
        long start = System.currentTimeMillis();
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT key, value FROM variables")) {
            while (rs.next()) {
                String key = rs.getString(1);
                String raw = rs.getString(2);
                try {
                    Object value = yaml.load(raw);
                    Object rehydrated = fromPortable(value);
                    if (rehydrated != null) {
                        putCache(key, rehydrated);
                    }
                } catch (Exception ex) {
                    plugin.getLogger().warning("Corrupted variable '" + key + "' skipped: "
                            + ex.getMessage());
                }
            }
        }
        plugin.getLogger().info("Loaded " + cache.size() + " variables in "
                + (System.currentTimeMillis() - start) + "ms");
    }

    public Object get(String key) {
        if (isListKey(key)) {
            return listChildren(listPrefix(key));
        }
        return cache.get(key);
    }

    /** Returns the direct parent list prefix (ending in {@code "::"}) of {@code key}, or null. */
    public static String parentPrefix(String key) {
        if (key == null) {
            return null;
        }
        int idx = key.lastIndexOf("::");
        if (idx < 0 || idx + 2 >= key.length()) {
            return null;
        }
        return key.substring(0, idx + 2);
    }

    private void putCache(String key, Object value) {
        cache.put(key, value);
        String parent = parentPrefix(key);
        if (parent != null) {
            childrenByPrefix.computeIfAbsent(parent, k -> ConcurrentHashMap.newKeySet()).add(key);
        }
    }

    private boolean removeCache(String key) {
        boolean existed = cache.remove(key) != null;
        String parent = parentPrefix(key);
        if (parent != null) {
            Set<String> siblings = childrenByPrefix.get(parent);
            if (siblings != null) {
                siblings.remove(key);
                if (siblings.isEmpty()) {
                    childrenByPrefix.remove(parent, siblings);
                }
            }
        }
        return existed;
    }

    /** O(1) check whether any direct child exists under {@code prefix} (e.g. {@code "ns::list::"}). */
    public boolean hasChildren(String prefix) {
        if (prefix == null) {
            return false;
        }
        String norm = prefix.endsWith("::*")
                ? prefix.substring(0, prefix.length() - 1)
                : prefix;
        Set<String> children = childrenByPrefix.get(norm);
        return children != null && !children.isEmpty();
    }

    /** Returns direct child key suffixes under {@code prefix} in Skript order (O(K)). */
    public List<String> childKeys(String prefix) {
        if (prefix == null) {
            return List.of();
        }
        String norm = prefix.endsWith("::*")
                ? prefix.substring(0, prefix.length() - 1)
                : prefix;
        Set<String> children = childrenByPrefix.get(norm);
        if (children == null || children.isEmpty()) {
            return List.of();
        }
        List<String> fullKeys = new ArrayList<>(children);
        sortChildren(fullKeys, norm);
        List<String> suffixes = new ArrayList<>(fullKeys.size());
        for (String full : fullKeys) {
            suffixes.add(full.substring(norm.length()));
        }
        return suffixes;
    }

    /** Recursively removes every key starting with {@code prefix} (including nested children). */
    public int deletePrefix(String prefix) {
        if (prefix == null || prefix.isEmpty()) {
            return 0;
        }
        List<String> toRemove = new ArrayList<>();
        for (String key : cache.keySet()) {
            if (key.startsWith(prefix)) {
                toRemove.add(key);
            }
        }
        for (String key : toRemove) {
            removeCache(key);
            dirty.add(key);
        }
        return toRemove.size();
    }

    public boolean isSet(String key) {
        if (isListKey(key)) {
            return hasChildren(listPrefix(key));
        }
        return cache.containsKey(key);
    }

    /** Applies a value to the cache and marks it for asynchronous persistence. */
    public void set(String key, Object value) {
        if (isListKey(key)) {
            String prefix = listPrefix(key);
            deleteChildren(prefix);
            if (value == null) {
                return;
            }
            if (value instanceof List<?> list) {
                for (int i = 0; i < list.size(); i++) {
                    Object entry = list.get(i);
                    if (entry != null) {
                        String child = prefix + (i + 1);
                        putCache(child, entry);
                        dirty.add(child);
                    }
                }
                return;
            }
            String child = prefix + 1;
            putCache(child, value);
            dirty.add(child);
            return;
        }
        if (value == null) {
            delete(key);
            return;
        }
        putCache(key, value);
        dirty.add(key);
    }

    public void delete(String key) {
        if (isListKey(key)) {
            deleteChildren(listPrefix(key));
            return;
        }
        if (removeCache(key)) {
            dirty.add(key);
        }
    }

    /** {@code ns::list::*} style keys select the direct children of a list. */
    private static boolean isListKey(String key) {
        return key.endsWith("::*");
    }

    /** {@code ns::list::*} → {@code ns::list::} */
    private static String listPrefix(String listKey) {
        return listKey.substring(0, listKey.length() - 1); // keep trailing ':'
    }

    private List<Object> listChildren(String prefix) {
        Set<String> indexed = childrenByPrefix.get(prefix);
        if (indexed == null || indexed.isEmpty()) {
            return new ArrayList<>(0);
        }
        List<String> childKeys = new ArrayList<>(indexed);
        sortChildren(childKeys, prefix);
        List<Object> values = new ArrayList<>(childKeys.size());
        for (String childKey : childKeys) {
            Object val = cache.get(childKey);
            if (val != null) {
                values.add(val);
            }
        }
        return values;
    }

    private void deleteChildren(String prefix) {
        if (removeCache(prefix)) {
            dirty.add(prefix);
        }
        Set<String> indexed = childrenByPrefix.remove(prefix);
        if (indexed == null || indexed.isEmpty()) {
            return;
        }
        for (String key : indexed) {
            cache.remove(key);
            dirty.add(key);
        }
    }

    /** Numeric child keys sort numerically (1, 2, 10), others lexicographically. */
    private static void sortChildren(List<String> childKeys, String prefix) {
        boolean allNumeric = true;
        for (String key : childKeys) {
            if (!isDigits(key.substring(prefix.length()))) {
                allNumeric = false;
                break;
            }
        }
        if (allNumeric) {
            childKeys.sort((a, b) -> compareNumericStrings(
                    a.substring(prefix.length()),
                    b.substring(prefix.length())));
        } else {
            childKeys.sort((a, b) -> a.substring(prefix.length())
                    .compareTo(b.substring(prefix.length())));
        }
    }

    /** Overflow-safe numeric string comparator (handles arbitrary digit lengths). */
    public static int compareNumericStrings(String a, String b) {
        if (a == null && b == null) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        int ia = 0;
        while (ia < a.length() - 1 && a.charAt(ia) == '0') {
            ia++;
        }
        int ib = 0;
        while (ib < b.length() - 1 && b.charAt(ib) == '0') {
            ib++;
        }
        int lenA = a.length() - ia;
        int lenB = b.length() - ib;
        if (lenA != lenB) {
            return Integer.compare(lenA, lenB);
        }
        for (int i = 0; i < lenA; i++) {
            int cmp = Character.compare(a.charAt(ia + i), b.charAt(ib + i));
            if (cmp != 0) {
                return cmp;
            }
        }
        return Integer.compare(a.length(), b.length());
    }

    private static boolean isDigits(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public Set<String> keys() {
        return Set.copyOf(cache.keySet());
    }

    public Map<String, Object> snapshot() {
        return new LinkedHashMap<>(cache);
    }

    /** Persists all pending changes. Must be called from an async thread (or on shutdown). */
    public synchronized void flush() {
        if (closed.get()) {
            return;
        }
        flushInternal();
    }

    /** Unconditional flush used by both {@link #flush()} and {@link #close()}. */
    private synchronized void flushInternal() {
        if (dirty.isEmpty() || connection == null) {
            return;
        }
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = dirty.iterator(); it.hasNext(); ) {
            String key = it.next();
            it.remove();
            keys.add(key);
        }
        if (keys.isEmpty()) {
            return;
        }
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement del = connection.prepareStatement(
                    "DELETE FROM variables WHERE key = ?");
                 PreparedStatement ins = connection.prepareStatement(
                         "INSERT OR REPLACE INTO variables (key, value) VALUES (?, ?)")) {
                for (String key : keys) {
                    Object value = cache.get(key);
                    if (value == null) {
                        del.setString(1, key);
                        del.addBatch();
                    } else {
                        String dumped;
                        try {
                            dumped = yaml.dump(toPortable(value));
                        } catch (Exception ex) {
                            plugin.getLogger().warning("Skipping unserializable variable '"
                                    + key + "': " + ex.getMessage());
                            continue;
                        }
                        ins.setString(1, key);
                        ins.setString(2, dumped);
                        ins.addBatch();
                    }
                }
                del.executeBatch();
                ins.executeBatch();
            }
            connection.commit();
            connection.setAutoCommit(true);
        } catch (Exception ex) {
            try {
                connection.rollback();
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
                // best effort; the original error is logged below
            }
            plugin.getLogger().severe("Failed to flush variables: " + ex.getMessage());
            dirty.addAll(keys);
        }
    }

    /** Starts a repeating asynchronous flush task. */
    public void startAutoFlush() {
        autoFlushTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin, this::flush, 20L * 30, 20L * 30);
    }

    /** Flushes remaining changes and closes the connection (plugin shutdown). */
    public void close() {
        if (autoFlushTask != null) {
            autoFlushTask.cancel();
            autoFlushTask = null;
        }
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        synchronized (this) {
            flushInternal();
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException ex) {
                    plugin.getLogger().severe("Failed to close variable database: "
                            + ex.getMessage());
                } finally {
                    connection = null;
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Value codec
    // ------------------------------------------------------------------

    /**
     * A {@link Location} whose target world was not yet loaded when the
     * variable database booted (e.g. {@code bliss_controlroom} or custom
     * plugin worlds). Resolves the {@link World} lazily on first access once
     * the world is loaded and preserves the world name across serialization
     * so restarts never wipe saved locations to {@code world: null}.
     */
    public static final class LazyLocation extends Location {
        private final String worldName;

        public LazyLocation(String worldName, double x, double y, double z,
                            float yaw, float pitch) {
            super(null, x, y, z, yaw, pitch);
            this.worldName = worldName;
        }

        public String getWorldName() {
            World w = super.getWorld();
            return w != null ? w.getName() : worldName;
        }

        @Override
        public World getWorld() {
            World w = super.getWorld();
            if (w == null && worldName != null && Bukkit.getServer() != null) {
                w = Bukkit.getWorld(worldName);
                if (w != null) {
                    super.setWorld(w);
                }
            }
            return w;
        }

        @Override
        public Location clone() {
            World w = getWorld();
            if (w != null) {
                return new Location(w, getX(), getY(), getZ(), getYaw(), getPitch());
            }
            return new LazyLocation(worldName, getX(), getY(), getZ(), getYaw(), getPitch());
        }
    }

    private Object toPortable(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Location loc) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("==", "location");
            World world = loc.getWorld();
            String worldName = world != null
                    ? world.getName()
                    : (loc instanceof LazyLocation lazy ? lazy.getWorldName() : null);
            map.put("world", worldName);
            map.put("x", loc.getX());
            map.put("y", loc.getY());
            map.put("z", loc.getZ());
            map.put("yaw", loc.getYaw());
            map.put("pitch", loc.getPitch());
            return map;
        }
        if (value instanceof ItemStack item) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("==", "itemstack");
            map.putAll(item.serialize());
            return map;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object entry : list) {
                out.add(toPortable(entry));
            }
            return out;
        }
        if (value instanceof ConfigurationSerializable serializable) {
            // Generic ConfigurationSerializable (potions, firework, etc.)
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("==", serializable.getClass().getName());
            map.putAll(serializable.serialize());
            return map;
        }
        // Entities and other non-persistable references are kept in memory only;
        // persisting their string form would silently corrupt data on restart.
        return String.valueOf(value);
    }

    @SuppressWarnings("unchecked")
    private Object fromPortable(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object entry : list) {
                out.add(fromPortable(entry));
            }
            return out;
        }
        if (value instanceof Map<?, ?> raw) {
            Map<String, Object> map = new LinkedHashMap<>();
            raw.forEach((k, v) -> map.put(String.valueOf(k), v));
            String type = map.get("==") instanceof String s ? s : "";
            switch (type) {
                case "location" -> {
                    String name = map.get("world") instanceof String s && !s.isEmpty()
                            ? s : null;
                    World world = (name != null && Bukkit.getServer() != null)
                            ? Bukkit.getWorld(name) : null;
                    double x = ((Number) map.getOrDefault("x", 0)).doubleValue();
                    double y = ((Number) map.getOrDefault("y", 0)).doubleValue();
                    double z = ((Number) map.getOrDefault("z", 0)).doubleValue();
                    float yaw = ((Number) map.getOrDefault("yaw", 0)).floatValue();
                    float pitch = ((Number) map.getOrDefault("pitch", 0)).floatValue();
                    if (world != null) {
                        return new Location(world, x, y, z, yaw, pitch);
                    }
                    return name != null
                            ? new LazyLocation(name, x, y, z, yaw, pitch)
                            : new Location(null, x, y, z, yaw, pitch);
                }
                case "itemstack" -> {
                    Map<String, Object> data = new LinkedHashMap<>(map);
                    data.remove("==");
                    try {
                        return ItemStack.deserialize(data);
                    } catch (RuntimeException ex) {
                        plugin.getLogger().warning("Could not rehydrate itemstack variable: "
                                + ex.getMessage());
                        return null;
                    }
                }
                default -> {
                    if (!type.isEmpty()) {
                        try {
                            Class<?> cls = Class.forName(type);
                            if (ConfigurationSerializable.class.isAssignableFrom(cls)) {
                                Map<String, Object> data = new LinkedHashMap<>(map);
                                data.remove("==");
                                return cls.getMethod("deserialize", Map.class)
                                        .invoke(null, data);
                            }
                        } catch (ReflectiveOperationException | RuntimeException ex) {
                            plugin.getLogger().warning("Could not rehydrate variable of type "
                                    + type + ": " + ex.getMessage());
                        }
                    }
                    return map;
                }
            }
        }
        return value;
    }

    // ------------------------------------------------------------------
    // Skript variables.csv import
    // ------------------------------------------------------------------

    /**
     * Imports a classic Skript {@code variables.csv} export. Existing keys are never
     * overwritten so a re-import cannot destroy newer data. Returns the number of
     * newly imported rows.
     */
    public int importSkriptCsv(File csv) throws Exception {
        if (!csv.exists()) {
            return 0;
        }
        int imported = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(csv), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] row = parseCsvLine(line);
                if (row.length < 3) {
                    continue;
                }
                String type = row[0].trim();
                String name = row[1].trim();
                String value = row[2].trim();
                if (name.isEmpty() || cache.containsKey(name)) {
                    continue;
                }
                Object decoded;
                try {
                    decoded = switch (type) {
                        case "INTEGER" -> Long.parseLong(value);
                        case "FLOAT" -> Double.parseDouble(value);
                        case "BOOLEAN" -> Boolean.parseBoolean(value);
                        default -> unescape(value);
                    };
                } catch (NumberFormatException ex) {
                    decoded = unescape(value);
                }
                putCache(name, decoded);
                dirty.add(name);
                imported++;
            }
        }
        flushAsync();
        return imported;
    }

    /** Queues an asynchronous flush of dirty variables. */
    public void flushAsync() {
        if (dirty.isEmpty() || closed.get()) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::flush);
    }

    private static String unescape(String value) {
        String v = value;
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            v = v.substring(1, v.length() - 1);
        }
        return v.replace("\\\"", "\"").replace("\\n", "\n").replace("\\\\", "\\");
    }

    private static String[] parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (c == ',' && !quoted) {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString());
        return fields.toArray(new String[0]);
    }
}
