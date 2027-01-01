package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded, server-thread claims for deferred Bounty owner tagging. */
final class StrengthBountyDropPending {
    static final int MAX_PENDING = 512;
    private final Map<UUID, Object> pending = new HashMap<>();

    Object begin(UUID drop) {
        if (drop == null || pending.size() >= MAX_PENDING || pending.containsKey(drop)) return null;
        Object token = new Object();
        pending.put(drop, token);
        return token;
    }
    boolean finish(UUID drop, Object token) { return token != null && pending.remove(drop, token); }
    void clear() { pending.clear(); }

    static boolean ready(boolean active, boolean cancelled, boolean online, boolean alive,
                         boolean sameSession, boolean sameWorld, boolean dropValid, boolean exactItem) {
        return active && !cancelled && online && alive && sameSession && sameWorld && dropValid && exactItem;
    }
}
