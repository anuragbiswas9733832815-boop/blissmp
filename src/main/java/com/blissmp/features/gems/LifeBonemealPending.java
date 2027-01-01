package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded one-tick bonemeal requests, one per player. */
final class LifeBonemealPending {
    static final int MAX_PENDING = 512;
    private final Map<UUID, Object> claims = new HashMap<>();
    Object begin(UUID id) {
        if (id == null || claims.containsKey(id) || claims.size() >= MAX_PENDING) return null;
        Object token = new Object();
        claims.put(id, token);
        return token;
    }
    boolean finish(UUID id, Object token) { return token != null && claims.remove(id, token); }
    void clear() { claims.clear(); }
}
