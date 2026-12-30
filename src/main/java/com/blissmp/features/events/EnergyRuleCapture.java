package com.blissmp.features.events;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Single-use, thread-safe handoff from async chat to the main-thread inventory check. */
final class EnergyRuleCapture {
    enum Status { NOT_ARMED, CLAIMED, ALREADY_CLAIMED }
    record Claim(Status status, UUID token) { }
    private record Session(UUID token, boolean claimed) { }
    private final ConcurrentHashMap<UUID, Session> sessions = new ConcurrentHashMap<>();

    /** Skript text equality is case-insensitive; whitespace is significant. */
    static boolean isCancellation(String message) {
        return "cancel".equalsIgnoreCase(message);
    }

    boolean arm(UUID player) {
        return sessions.putIfAbsent(player, new Session(UUID.randomUUID(), false)) == null;
    }

    Claim claim(UUID player) {
        AtomicReference<Claim> result = new AtomicReference<>(new Claim(Status.NOT_ARMED, null));
        sessions.computeIfPresent(player, (id, session) -> {
            if (session.claimed()) {
                result.set(new Claim(Status.ALREADY_CLAIMED, null));
                return session;
            }
            result.set(new Claim(Status.CLAIMED, session.token()));
            return new Session(session.token(), true);
        });
        return result.get();
    }

    boolean finish(UUID player, UUID token) {
        return token != null && sessions.remove(player, new Session(token, true));
    }

    void remove(UUID player) { sessions.remove(player); }
    void clear() { sessions.clear(); }
}
