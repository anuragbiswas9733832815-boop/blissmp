package com.blissmp.features.gems;

/** Updated Life Vortex's strict under-200-millisecond click window. */
final class LifeVortexRules {
    private LifeVortexRules() { }
    static boolean doubleClick(Long previous, long now) {
        if (previous == null || now < previous) return false;
        long elapsed = now - previous;
        return elapsed >= 0 && elapsed < 200;
    }
}
