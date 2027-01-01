package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded first-click history and one-tick pair claims, on the server thread. */
final class LifeVortexClicks<T> {
    static final int MAX_OWNERS = 512;
    record Click<T>(long time, UUID world, T event, boolean block, boolean initiallyItemDenied) { }
    record Pair<T>(Click<T> first, Object token) { }
    private final Map<UUID, Click<T>> first = new HashMap<>();
    private final Map<UUID, Object> pending = new HashMap<>();

    Pair<T> click(UUID owner, Click<T> current) {
        if (owner == null || current == null || current.world() == null || current.event() == null) return null;
        // Expire only unpaired clicks; a scheduled pair owns its slot until its task finishes.
        // The same rule also discards future timestamps after a wall-clock rollback.
        first.values().removeIf(click -> !LifeVortexRules.doubleClick(click.time(), current.time()));
        if (pending.containsKey(owner)) return null;
        Click<T> previous = first.get(owner);
        if (previous != null && previous.world().equals(current.world())
                && LifeVortexRules.doubleClick(previous.time(), current.time())) {
            first.remove(owner);
            Object token = new Object();
            pending.put(owner, token);
            return new Pair<>(previous, token);
        }
        if (previous == null && first.size() + pending.size() >= MAX_OWNERS) return null;
        first.put(owner, current);
        return null;
    }

    boolean finish(UUID owner, Object token) { return token != null && pending.remove(owner, token); }
    void remove(UUID owner) { first.remove(owner); pending.remove(owner); }
    void clear() { first.clear(); pending.clear(); }
}
