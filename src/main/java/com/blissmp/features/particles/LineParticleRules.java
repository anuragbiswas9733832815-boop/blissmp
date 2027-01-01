package com.blissmp.features.particles;

/** Bounds for the shared gem line visuals. */
final class LineParticleRules {
    static final int MAX_TASKS = 32;
    static final int MAX_POINTS = 500;
    private LineParticleRules() { }

    static boolean canStart(int activeTasks) { return activeTasks >= 0 && activeTasks < MAX_TASKS; }

    static int points(double distance, double step) {
        if (!Double.isFinite(distance) || distance < 0 || !Double.isFinite(step) || step < .1) return 0;
        return (int) Math.min(Math.round(distance / step), MAX_POINTS);
    }

    static float dustSize(boolean defaultLevel, float defaultSize) {
        return defaultLevel ? defaultSize : 1f;
    }
}
