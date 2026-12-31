package com.blissmp.features.gems;

/** Bounded source-inspired Gilded Wrath particle positions and timing. */
final class WrathVisualGeometry {
    record Point(double x, double z) { }
    private WrathVisualGeometry() { }

    static boolean chime(int tick) { return tick >= 4 && tick <= 12 && tick % 4 == 0; }
    static boolean spiral(int tick) { return tick >= 13 && tick <= 20; }
    static boolean aftermathPulse(int tick) { return tick >= 1 && tick <= 40 && tick % 8 == 1; }

    /** arm 1..4, step 1..10, phase 1..9; null means the source would skip it. */
    static Point spiralPoint(int phase, int arm, int step) {
        double radius = 7.5 - phase * .65 - step * .45;
        if (radius <= .4) return null;
        double angle = Math.toRadians(arm * 90.0 + phase * 28.0 + step * 20.0);
        return new Point(radius * Math.cos(angle), radius * Math.sin(angle));
    }
    /** ray 1..10, step 1..13, with deterministic jitter for bounded display. */
    static Point aftermathPoint(int ray, int step) {
        double radius = 1.2 + step * .62;
        double angle = Math.toRadians(ray * 36.0 + (ray * 17 % 13 - 6) + ((ray * 7 + step * 11) % 25 - 12));
        return new Point(radius * Math.cos(angle), radius * Math.sin(angle));
    }
}
