package com.blissmp.features.dev;

/** Location-based spherical radius for loaded Lost Soul villagers. */
final class LostSoulScanRules {
    private LostSoulScanRules() { }

    static boolean withinRadius(double dx, double dy, double dz, double radius) {
        return Double.isFinite(dx) && Double.isFinite(dy) && Double.isFinite(dz)
                && Double.isFinite(radius) && radius >= 0
                && Math.hypot(Math.hypot(dx, dy), dz) <= radius;
    }
}
