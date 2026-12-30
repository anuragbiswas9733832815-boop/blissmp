package com.blissmp.features.dev;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded FIFO of orb IDs, not entity or chunk references. */
final class EmpRingWaitlist {
    static final int LIMIT = 128;
    static final int CHECKS_PER_TICK = 8;
    record Candidate(UUID id, double size) { }
    private final Map<UUID, Double> pending = new LinkedHashMap<>();

    boolean offer(UUID id, double size) {
        if (pending.containsKey(id)) return true;
        if (pending.size() >= LIMIT) return false;
        pending.put(id, size);
        return true;
    }
    Candidate poll() {
        var iterator = pending.entrySet().iterator();
        if (!iterator.hasNext()) return null;
        var entry = iterator.next();
        Candidate candidate = new Candidate(entry.getKey(), entry.getValue());
        iterator.remove();
        return candidate;
    }
    void remove(UUID id) { pending.remove(id); }
    void clear() { pending.clear(); }
}
