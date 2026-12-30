package com.blissmp.features.events;

import java.util.HashMap;
import java.util.Map;

/** Invalidates deferred placement checks when the same block is changed again. */
final class EnchantedObsidianPlacements {
    private final Map<String, Object> pending = new HashMap<>();

    Object begin(String key) {
        Object token = new Object();
        pending.put(key, token);
        return token;
    }
    boolean take(String key, Object token) {
        if (pending.get(key) != token) return false;
        pending.remove(key);
        return true;
    }
    void invalidate(String key) { pending.remove(key); }
    void clear() { pending.clear(); }
}
