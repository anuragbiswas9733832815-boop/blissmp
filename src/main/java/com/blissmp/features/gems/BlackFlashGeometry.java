package com.blissmp.features.gems;

/** Pure star-outline geometry for the Awakened Gold Black Flash effect. */
final class BlackFlashGeometry {
    private BlackFlashGeometry() { }
    record Point(double x, double y) { }
    record Point3(double x, double y, double z) { }

    /** Horizontal direction sampled after the source's three-tick pause. */
    static Point forward(double x, double z) {
        double length = Math.hypot(x, z);
        return length < .05 ? new Point(0, 1) : new Point(x / length, z / length);
    }

    /** One-based six arms and three trailing samples during ticks 1 through 8. */
    static Point3 risingTrail(int tick, int arm, int sample) {
        if (tick < 1 || tick > 8 || arm < 1 || arm > 6 || sample < 1 || sample > 3)
            throw new IllegalArgumentException();
        double growth = tick / 8.0 - sample * .04;
        double angle = Math.toRadians(arm * 60.0 + 15);
        double radius = growth * 3.2;
        return new Point3(Math.cos(angle) * radius, Math.sin(Math.toRadians(growth * 140)) * 4.5 - 1,
                Math.sin(angle) * radius);
    }

    static double sideTrailDistance(int tick, boolean trailing) {
        if (tick < 1 || tick > 8) throw new IllegalArgumentException();
        return tick * 1.1 - (trailing ? .5 : 0);
    }

    static Point point(int vertex, double radius, double rotationDegrees) {
        int index = Math.floorMod(vertex, 10);
        // Skript's first vertex is at 90 + 36 degrees.
        double angle = Math.toRadians(90 + (index + 1) * 36 + rotationDegrees);
        double r = index % 2 == 1 ? radius * .42 : radius;
        return new Point(Math.cos(angle) * r, Math.sin(angle) * r);
    }

    static double radius(int tick) { return Math.min(3.4, 1 + tick * .6); }
}
