package com.blissmp.features.gems;

/** Rayler ending geometry and bounded 30-tick timing. */
final class RaylerAftermathGeometry {
    static final int GOLD_POINTS = 260;
    record Point(double x, double y, double z) { }
    private RaylerAftermathGeometry() { }

    static boolean burstTick(int tick) { return tick == 1 || tick == 11 || tick == 21; }
    static boolean traceTick(int tick) { return tick == 12 || tick == 24; }

    /** Returns null for the source's near-zero vector rejection. */
    static Point burst(double x, double y, double z, double fraction) {
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length <= .05) return null;
        double radius = Math.sqrt(fraction) * 3.6;
        double dy = y / length * radius;
        if (dy < 0) dy *= 1.35;
        return new Point(x / length * radius, dy, z / length * radius);
    }

}
