package com.blissmp.features.gems;

final class PuffGemDashRules {
    static final double TARGET_RADIUS = 2.5;
    private PuffGemDashRules() { }
    static boolean withinRadius(double x, double y, double z) {
        return x * x + y * y + z * z <= TARGET_RADIUS * TARGET_RADIUS;
    }
    static boolean impact(boolean wasAirborne, int tick) { return wasAirborne || tick >= 8; }
}
