package com.blissmp.features.gems;

/** Bounded source-inspired Gilded Wrath particle positions and timing. */
final class WrathVisualGeometry {
    record Point(double x, double z) { }
    private WrathVisualGeometry() { }

    static boolean chime(int tick) { return tick >= 4 && tick <= 12 && tick % 4 == 0; }
    static boolean spiral(int tick) { return tick >= 13 && tick <= 21; }
    static boolean scatter(int tick) { return tick >= 1 && tick <= 12; }
    static Point disk(double angle, double fraction, double radius) {
        double r = Math.sqrt(fraction) * radius;
        return new Point(Math.cos(angle) * r, Math.sin(angle) * r);
    }
    record Point3(double x, double y, double z) { }
    static Point3 burstPoint(double x, double y, double z, double radius) {
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length < 1.0e-9) return new Point3(0, 0, 0);
        return new Point3(x * radius / length, y * radius / length, z * radius / length);
    }
    static boolean aftermathPulse(int tick) { return tick >= 1 && tick <= 40 && tick % 8 == 1; }

    /** arm 1..4, step 1..10, phase 1..9; null means the source would skip it. */
    static Point spiralPoint(int phase, int arm, int step) {
        double radius = 7.5 - phase * .65 - step * .45;
        if (radius <= .4) return null;
        double angle = Math.toRadians(arm * 90.0 + phase * 28.0 + step * 20.0);
        return new Point(radius * Math.cos(angle), radius * Math.sin(angle));
    }
    /** ray 1..10, step 1..13; jitterDegrees is sampled from -12..12. */
    static Point aftermathPoint(int ray, int step, double jitterDegrees, double radialOffset) {
        double radius = 1.2 + step * .62 + radialOffset;
        double angle = Math.toRadians(ray * 36.0 + (ray * 17 % 13 - 6) + jitterDegrees);
        return new Point(radius * Math.cos(angle), radius * Math.sin(angle));
    }
}
