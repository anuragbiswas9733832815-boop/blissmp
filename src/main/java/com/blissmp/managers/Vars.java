package com.blissmp.managers;

import com.blissmp.BlissMP;
import com.blissmp.storage.VariableDatabase;
import com.blissmp.utils.Text;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skript-compatible variable API.
 *
 * <p>Persistent variables ({@code {name}}, {@code {ns::key}}) live in the SQLite-backed
 * {@link com.blissmp.storage.VariableDatabase}. Temporary variables ({@code {-name}}) are
 * session-only, exactly as in Skript. Local variables ({@code {_x}}) were converted to
 * plain Java locals in each handler.</p>
 */
public final class Vars {

    private static BlissMP plugin;
    private static final Map<String, Object> temporary = new ConcurrentHashMap<>();
    /** O(1) parent-prefix index for temporary list keys. */
    private static final Map<String, Set<String>> tempChildrenByPrefix = new ConcurrentHashMap<>();

    private Vars() {
    }

    public static void init(BlissMP instance) {
        plugin = instance;
    }

    // ------------------------------------------------------------------
    // Persistent variables
    // ------------------------------------------------------------------

    public static Object get(String path) {
        if (plugin == null || plugin.getVariables() == null) {
            return null;
        }
        return plugin.getVariables().get(path);
    }

    public static boolean isSet(String path) {
        if (plugin == null || plugin.getVariables() == null) {
            return false;
        }
        return plugin.getVariables().isSet(path);
    }

    public static void set(String path, Object value) {
        if (plugin == null || plugin.getVariables() == null) {
            return;
        }
        plugin.getVariables().set(path, value);
    }

    public static void delete(String path) {
        if (plugin == null || plugin.getVariables() == null) {
            return;
        }
        plugin.getVariables().delete(path);
    }

    /** Recursively removes every persistent variable starting with {@code prefix}. */
    public static int deletePrefix(String prefix) {
        if (plugin == null || plugin.getVariables() == null) {
            return 0;
        }
        return plugin.getVariables().deletePrefix(prefix);
    }

    /** O(1) check whether any persistent direct child exists under {@code prefix}. */
    public static boolean hasChildren(String prefix) {
        if (plugin == null || plugin.getVariables() == null) {
            return false;
        }
        return plugin.getVariables().hasChildren(prefix);
    }

    public static String getString(String path) {
        return string(get(path));
    }

    public static String getString(String path, String def) {
        Object v = get(path);
        return v == null ? def : string(v);
    }

    public static double getDouble(String path, double def) {
        Object v = get(path);
        return v instanceof Number n ? n.doubleValue() : def;
    }

    public static int getInt(String path, int def) {
        Object v = get(path);
        return v instanceof Number n ? n.intValue() : def;
    }

    public static long getLong(String path, long def) {
        Object v = get(path);
        return v instanceof Number n ? n.longValue() : def;
    }

    public static boolean getBool(String path, boolean def) {
        Object v = get(path);
        return v instanceof Boolean b ? b : def;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> getList(String path) {
        Object v = get(path);
        if (v instanceof List<?> list) {
            return (List<Object>) list;
        }
        return null;
    }

    /**
     * Child keys of a persistent list path ({@code ns::key::*}) in Skript
     * loop-index order (numeric-aware) — the ids behind {@code loop {x::*}}.
     */
    public static List<String> childKeys(String listPath) {
        if (plugin == null || plugin.getVariables() == null) {
            return List.of();
        }
        return plugin.getVariables().childKeys(listPath);
    }

    public static List<Object> getList(String path, List<Object> def) {
        List<Object> list = getList(path);
        return list != null ? list : def;
    }

    public static Location getLocation(String path) {
        Object v = get(path);
        return v instanceof Location loc ? loc : null;
    }

    public static ItemStack getItem(String path) {
        Object v = get(path);
        return v instanceof ItemStack item ? item.clone() : null;
    }

    // ------------------------------------------------------------------
    // Temporary variables {-name}
    // ------------------------------------------------------------------

    /**
     * Canonical temporary variable key: Skript variable names are case-insensitive
     * and the {@code -} prefix only marks temporary scope, so {@code "-Disabled::x"},
     * {@code "-disabled::x"}, and {@code "Disabled::x"} all address the same slot.
     */
    private static String normTemp(String path) {
        if (path == null) {
            return "";
        }
        String stripped = path.startsWith("-") ? path.substring(1) : path;
        return stripped.toLowerCase(Locale.ROOT);
    }

    public static Object getTemp(String path) {
        String key = normTemp(path);
        if (isListKey(key)) {
            return tempListChildren(listPrefix(key));
        }
        return temporary.get(key);
    }

    private static void putTemp(String key, Object value) {
        temporary.put(key, value);
        String parent = VariableDatabase.parentPrefix(key);
        if (parent != null) {
            tempChildrenByPrefix.computeIfAbsent(parent, k -> ConcurrentHashMap.newKeySet())
                    .add(key);
        }
    }

    private static void removeTemp(String key) {
        temporary.remove(key);
        String parent = VariableDatabase.parentPrefix(key);
        if (parent != null) {
            Set<String> siblings = tempChildrenByPrefix.get(parent);
            if (siblings != null) {
                siblings.remove(key);
                if (siblings.isEmpty()) {
                    tempChildrenByPrefix.remove(parent, siblings);
                }
            }
        }
    }

    /** O(1) check whether any temporary direct child exists under {@code prefix}. */
    public static boolean hasTempChildren(String prefix) {
        String norm = normTemp(prefix);
        String p = norm.endsWith("::*") ? norm.substring(0, norm.length() - 1) : norm;
        Set<String> children = tempChildrenByPrefix.get(p);
        return children != null && !children.isEmpty();
    }

    /** Rare administrative scan for a value under a temporary subtree. */
    public static boolean hasTempDescendantValue(String prefix, Object value) {
        String normalized = normTemp(prefix);
        if (normalized.isEmpty() || value == null) return false;
        for (Map.Entry<String, Object> entry : temporary.entrySet()) {
            if (entry.getKey().startsWith(normalized) && value.equals(entry.getValue())) return true;
        }
        return false;
    }

    public static boolean isTempSet(String path) {
        String key = normTemp(path);
        if (isListKey(key)) {
            return hasTempChildren(listPrefix(key));
        }
        return temporary.containsKey(key);
    }

    public static void setTemp(String path, Object value) {
        String key = normTemp(path);
        if (isListKey(key)) {
            String prefix = listPrefix(key);
            deleteTempChildren(prefix);
            if (value == null) {
                return;
            }
            if (value instanceof List<?> list) {
                for (int i = 0; i < list.size(); i++) {
                    Object entry = list.get(i);
                    if (entry != null) {
                        putTemp(prefix + (i + 1), entry);
                    }
                }
                return;
            }
            putTemp(prefix + 1, value);
            return;
        }
        if (value == null) {
            removeTemp(key);
        } else {
            putTemp(key, value);
        }
    }

    public static void deleteTemp(String path) {
        String key = normTemp(path);
        if (isListKey(key)) {
            deleteTempChildren(listPrefix(key));
            return;
        }
        removeTemp(key);
    }

    /** Deletes every temporary key whose normalized name starts with {@code prefix} (including nested subtrees). */
    public static void deleteTempPrefix(String prefix) {
        String norm = normTemp(prefix);
        if (norm.isEmpty()) {
            return;
        }
        List<String> matches = new ArrayList<>();
        for (String key : temporary.keySet()) {
            if (key.startsWith(norm)) {
                matches.add(key);
            }
        }
        for (String key : matches) {
            removeTemp(key);
        }
    }

    /** {@code ns::list::*} style keys select the direct children of a list. */
    private static boolean isListKey(String path) {
        return path.endsWith("::*");
    }

    private static String listPrefix(String listKey) {
        return listKey.substring(0, listKey.length() - 1);
    }

    private static List<Object> tempListChildren(String prefix) {
        Set<String> indexed = tempChildrenByPrefix.get(prefix);
        if (indexed == null || indexed.isEmpty()) {
            return new ArrayList<>(0);
        }
        List<String> childKeys = new ArrayList<>(indexed);
        childKeys.sort((a, b) -> {
            String sa = a.substring(prefix.length());
            String sb = b.substring(prefix.length());
            boolean numeric = !sa.isEmpty() && !sb.isEmpty()
                    && sa.chars().allMatch(Character::isDigit)
                    && sb.chars().allMatch(Character::isDigit);
            if (numeric) {
                return VariableDatabase.compareNumericStrings(sa, sb);
            }
            return sa.compareTo(sb);
        });
        List<Object> values = new ArrayList<>(childKeys.size());
        for (String childKey : childKeys) {
            Object val = temporary.get(childKey);
            if (val != null) {
                values.add(val);
            }
        }
        return values;
    }

    private static void deleteTempChildren(String prefix) {
        removeTemp(prefix);
        Set<String> indexed = tempChildrenByPrefix.remove(prefix);
        if (indexed == null || indexed.isEmpty()) {
            return;
        }
        for (String key : indexed) {
            temporary.remove(key);
        }
    }

    /**
     * Child keys of a temporary list path ({@code -ns::key::*}) in Skript
     * loop-index order (numeric-aware) — the ids behind {@code loop {-x::*}}.
     */
    public static List<String> tempChildKeys(String listPath) {
        String norm = normTemp(listPath);
        String prefix = norm.endsWith("::*")
                ? norm.substring(0, norm.length() - 1)
                : norm;
        Set<String> indexed = tempChildrenByPrefix.get(prefix);
        if (indexed == null || indexed.isEmpty()) {
            return List.of();
        }
        List<String> keys = new ArrayList<>(indexed.size());
        for (String key : indexed) {
            keys.add(key.substring(prefix.length()));
        }
        keys.sort((a, b) -> {
            boolean numeric = !a.isEmpty() && !b.isEmpty()
                    && a.chars().allMatch(Character::isDigit)
                    && b.chars().allMatch(Character::isDigit);
            if (numeric) {
                return VariableDatabase.compareNumericStrings(a, b);
            }
            return a.compareTo(b);
        });
        return keys;
    }

    public static String getTempString(String path, String def) {
        Object v = temporary.get(normTemp(path));
        return v == null ? def : string(v);
    }

    public static boolean getTempBool(String path, boolean def) {
        Object v = temporary.get(normTemp(path));
        return v instanceof Boolean b ? b : def;
    }

    public static double getTempDouble(String path, double def) {
        Object v = temporary.get(normTemp(path));
        return v instanceof Number n ? n.doubleValue() : def;
    }

    public static int getTempInt(String path, int def) {
        Object v = temporary.get(normTemp(path));
        return v instanceof Number n ? n.intValue() : def;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> getTempList(String path) {
        String key = normTemp(path);
        if (isListKey(key)) {
            return tempListChildren(listPrefix(key));
        }
        Object v = temporary.get(key);
        return v instanceof List<?> list ? (List<Object>) list : null;
    }

    public static void clearTemporary() {
        temporary.clear();
        tempChildrenByPrefix.clear();
    }

    // ------------------------------------------------------------------
    // Composite key helpers (Skript "{namespace::key}" style)
    // ------------------------------------------------------------------

    /** Player-scoped persistent key: {@code uuid::rest}. */
    public static String playerKey(UUID uuid, String rest) {
        return uuid + "::" + rest;
    }

    public static String playerKey(Player player, String rest) {
        return playerKey(player.getUniqueId(), rest);
    }

    public static Object getP(UUID uuid, String rest) {
        return get(playerKey(uuid, rest));
    }

    public static void setP(UUID uuid, String rest, Object value) {
        set(playerKey(uuid, rest), value);
    }

    public static boolean isPSet(UUID uuid, String rest) {
        return isSet(playerKey(uuid, rest));
    }

    public static void deleteP(UUID uuid, String rest) {
        delete(playerKey(uuid, rest));
    }

    public static String getPString(UUID uuid, String rest, String def) {
        Object v = getP(uuid, rest);
        return v == null ? def : string(v);
    }

    public static double getPDouble(UUID uuid, String rest, double def) {
        Object v = getP(uuid, rest);
        return v instanceof Number n ? n.doubleValue() : def;
    }

    public static int getPInt(UUID uuid, String rest, int def) {
        Object v = getP(uuid, rest);
        return v instanceof Number n ? n.intValue() : def;
    }

    public static boolean getPBool(UUID uuid, String rest, boolean def) {
        Object v = getP(uuid, rest);
        return v instanceof Boolean b ? b : def;
    }

    // ------------------------------------------------------------------
    // String coercion (mirrors Skript's "%value%")
    // ------------------------------------------------------------------

    public static String string(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Player player) {
            return player.getName();
        }
        if (value instanceof Entity entity) {
            return entity.getUniqueId().toString();
        }
        if (value instanceof org.bukkit.OfflinePlayer offline) {
            return offline.getName() != null ? offline.getName()
                    : offline.getUniqueId().toString();
        }
        if (value instanceof World world) {
            return world.getName();
        }
        if (value instanceof Location loc) {
            World w = loc.getWorld();
            String worldName = w != null ? w.getName() : "world";
            return "(" + worldName + ", " + round(loc.getX()) + ", " + round(loc.getY())
                    + ", " + round(loc.getZ()) + ")";
        }
        if (value instanceof Double d && d == Math.floor(d)
                && !Double.isInfinite(d)) {
            return String.valueOf(d.longValue());
        }
        return String.valueOf(value);
    }

    private static long round(double v) {
        return Math.round(v);
    }

    /** Builds a new modifiable list (Skript lists were copied on read for loops). */
    public static List<Object> mutableList(List<?> source) {
        return source == null ? new ArrayList<>() : new ArrayList<>(source);
    }

    /** Sends a debug line to the console when debug logging is enabled. */
    public static void debug(String message) {
        if (plugin != null && plugin.getConfig().getBoolean("debug", false)) {
            plugin.getLogger().info("[var] " + message);
        }
    }

    /** Unused sender hook kept for API symmetry with future expansions. */
    public static void notify(CommandSender sender, String message) {
        if (sender != null) {
            Text.send(sender, message);
        }
    }
}
