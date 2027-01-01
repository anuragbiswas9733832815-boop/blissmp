package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One-tick, owner-scoped consume claims; access on the server thread. */
final class LifeConsumePending {
    static final int MAX_PENDING = 512;
    private final Map<UUID, Object> claims = new HashMap<>();

    Object begin(UUID owner) {
        if (owner == null || claims.containsKey(owner) || claims.size() >= MAX_PENDING) return null;
        Object token = new Object();
        claims.put(owner, token);
        return token;
    }
    boolean finish(UUID owner, Object token) { return token != null && claims.remove(owner, token); }
    void clear() { claims.clear(); }
}
