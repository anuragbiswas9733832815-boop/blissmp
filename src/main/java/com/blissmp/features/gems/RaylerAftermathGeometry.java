package com.blissmp.features.gems;

/** Rayler ending geometry and bounded 30-tick timing. */
final class RaylerAftermathGeometry {
    static final int GOLD_POINTS = 260;
    static final int TRACE_POINTS = 24;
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

    static double traceDistance(int index, double head) {
        if (index < 0 || index >= TRACE_POINTS || !Double.isFinite(head) || head < 1 || head > 36)
            throw new IllegalArgumentException();
        return 1 + (head - 1) * index / (TRACE_POINTS - 1);
    }
}
