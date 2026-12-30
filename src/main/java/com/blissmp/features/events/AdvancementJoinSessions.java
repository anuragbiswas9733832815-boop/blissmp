package com.blissmp.features.events;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Main-thread session tokens for delayed advancement initialization. */
final class AdvancementJoinSessions {
    private final Map<UUID, Object> sessions = new HashMap<>();

    Object begin(UUID player) {
        Object token = new Object();
        sessions.put(player, token);
        return token;
    }

    boolean finish(UUID player, Object token) {
        if (token == null || sessions.get(player) != token) return false;
        sessions.remove(player);
        return true;
    }

    void remove(UUID player) { sessions.remove(player); }
    void clear() { sessions.clear(); }
}
