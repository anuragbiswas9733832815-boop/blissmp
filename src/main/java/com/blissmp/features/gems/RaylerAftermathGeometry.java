package com.blissmp.features.gems;

/** Reduced deterministic approximation of the source's 30-tick Rayler ending. */
final class RaylerAftermathGeometry {
    static final int GOLD_POINTS = 48;
    static final int TRACE_POINTS = 24;
    record Point(double x, double y, double z) { }
    private RaylerAftermathGeometry() { }

    static boolean burstTick(int tick) { return tick == 1 || tick == 11 || tick == 21; }
    static boolean traceTick(int tick) { return tick == 12 || tick == 24; }

    static Point burst(int index) {
        if (index < 0 || index >= GOLD_POINTS) throw new IllegalArgumentException();
        double fraction = (index + .5) / GOLD_POINTS;
        double y = 1 - 2 * fraction;
        double horizontal = Math.sqrt(Math.max(0, 1 - y * y));
        double angle = index * Math.PI * (3 - Math.sqrt(5));
        double radius = 3.6 * Math.sqrt(fraction);
        double dy = y * radius;
        if (dy < 0) dy *= 1.35;
        return new Point(Math.cos(angle) * horizontal * radius, dy,
                Math.sin(angle) * horizontal * radius);
    }

    static double traceDistance(int index, double head) {
        if (index < 0 || index >= TRACE_POINTS || !Double.isFinite(head) || head < 1 || head > 36)
            throw new IllegalArgumentException();
        return 1 + (head - 1) * index / (TRACE_POINTS - 1);
    }
}
