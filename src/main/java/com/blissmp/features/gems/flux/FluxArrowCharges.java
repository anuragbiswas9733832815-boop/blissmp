package com.blissmp.features.gems.flux;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Session-only normal/Gold Flux charges, keyed by arrow instead of by shooter. */
public final class FluxArrowCharges {
    private static final Ledger CHARGES = new Ledger(4096, 120_000);
    private FluxArrowCharges() { }
    private static long now() { return System.nanoTime() / 1_000_000L; }

    public static void mark(UUID arrow) { CHARGES.mark(arrow, now()); }
    public static boolean marked(UUID arrow) { return CHARGES.marked(arrow, now()); }
    public static boolean consume(UUID arrow) { return CHARGES.consume(arrow, now()); }
    public static void forget(UUID arrow) { CHARGES.forget(arrow); }
    static void clear() { CHARGES.clear(); }

    /** Accessed on the server thread. Oldest charges are evicted at capacity. */
    static final class Ledger {
        private final int capacity;
        private final long ttlMillis;
        private final LinkedHashMap<UUID, Long> expiry = new LinkedHashMap<>();
        Ledger(int capacity, long ttlMillis) {
            if (capacity < 1 || ttlMillis < 1) throw new IllegalArgumentException();
            this.capacity = capacity; this.ttlMillis = ttlMillis;
        }
        void mark(UUID arrow, long now) {
            if (arrow == null) return;
            expiry.entrySet().removeIf(entry -> entry.getValue() <= now);
            expiry.remove(arrow);
            while (expiry.size() >= capacity) {
                Iterator<Map.Entry<UUID, Long>> iterator = expiry.entrySet().iterator();
                iterator.next(); iterator.remove();
            }
            expiry.put(arrow, now > Long.MAX_VALUE - ttlMillis ? Long.MAX_VALUE : now + ttlMillis);
        }
        boolean marked(UUID arrow, long now) {
            Long deadline = expiry.get(arrow);
            if (deadline == null) return false;
            if (deadline <= now) { expiry.remove(arrow); return false; }
            return true;
        }
        boolean consume(UUID arrow, long now) {
            boolean active = marked(arrow, now);
            expiry.remove(arrow);
            return active;
        }
        void forget(UUID arrow) { expiry.remove(arrow); }
        void clear() { expiry.clear(); }
    }
}
