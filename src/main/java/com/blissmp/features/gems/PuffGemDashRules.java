package com.blissmp.features.gems;

final class PuffGemDashRules {
    static final double TARGET_RADIUS = 2.5;
    private PuffGemDashRules() { }
    static boolean withinRadius(double x, double y, double z) {
        return x * x + y * y + z * z <= TARGET_RADIUS * TARGET_RADIUS;
    }
    static boolean impact(boolean wasAirborne, int tick) { return wasAirborne || tick >= 8; }
    /** No gem Dash without a known positive energy and its associated cooldown. */
    static long cooldownMillis(Integer energy) {
        if (energy == null || energy <= 0) return 0;
        return switch (energy) {
            case 1 -> 65_000L;
            case 2 -> 60_000L;
            case 3 -> 55_000L;
            case 4 -> 50_000L;
            default -> 45_000L;
        };
    }
}
