package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded one-tick, identity-checked arrow claims; access only on the server thread. */
final class GoldArrowPending {
    static final int MAX_PENDING = 512;
    private final Map<UUID, Object> entries = new HashMap<>();

    Object begin(UUID id) {
        if (id == null || entries.size() >= MAX_PENDING || entries.containsKey(id)) return null;
        Object token = new Object();
        entries.put(id, token);
        return token;
    }
    boolean finish(UUID id, Object token) { return token != null && entries.remove(id, token); }
    void discard(UUID id) { entries.remove(id); }
    void clear() { entries.clear(); }
}
