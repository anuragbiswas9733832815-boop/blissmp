package com.blissmp.features.gems;

/** Pure star-outline geometry for the Awakened Gold Black Flash effect. */
final class BlackFlashGeometry {
    private BlackFlashGeometry() { }
    record Point(double x, double y) { }

    static Point point(int vertex, double radius, double rotationDegrees) {
        int index = Math.floorMod(vertex, 10);
        // Skript's first vertex is at 90 + 36 degrees.
        double angle = Math.toRadians(90 + (index + 1) * 36 + rotationDegrees);
        double r = index % 2 == 1 ? radius * .42 : radius;
        return new Point(Math.cos(angle) * r, Math.sin(angle) * r);
    }

    static double radius(int tick) { return Math.min(3.4, 1 + tick * .6); }
}
