package com.blissmp.features.dev;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Main-thread coalescing with identity tokens to reject callbacks from old sessions. */
final class LostSoulRefreshQueue {
    private final Map<UUID, Object> pending = new HashMap<>();

    Object claim(UUID player) {
        if (pending.containsKey(player)) return null;
        Object token = new Object();
        pending.put(player, token);
        return token;
    }

    boolean finish(UUID player, Object token) { return pending.remove(player, token); }
    void cancel(UUID player) { pending.remove(player); }
    void clear() { pending.clear(); }
}
