package com.blissmp.features.events;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Coalesces equipment events into one refresh per player in the next tick. */
final class EnergySetRefreshBatch {
    private final Set<UUID> pending = new LinkedHashSet<>();
    void mark(UUID id) { pending.add(id); }
    void remove(UUID id) { pending.remove(id); }
    Set<UUID> drain() {
        Set<UUID> result = Set.copyOf(pending);
        pending.clear();
        return result;
    }
    void clear() { pending.clear(); }
}
