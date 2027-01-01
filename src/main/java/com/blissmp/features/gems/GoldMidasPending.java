package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded one-tick item claims; accessed on the server thread. */
final class GoldMidasPending {
    static final int MAX_PENDING = 512;
    private final Map<UUID, Object> claims = new HashMap<>();

    Object begin(UUID id) {
        if (id == null || claims.size() >= MAX_PENDING || claims.containsKey(id)) return null;
        Object token = new Object();
        claims.put(id, token);
        return token;
    }
    boolean finish(UUID id, Object token) { return token != null && claims.remove(id, token); }
    void clear() { claims.clear(); }
}
