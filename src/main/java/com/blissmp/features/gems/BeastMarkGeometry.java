package com.blissmp.features.gems;

/** Source geometry for the three moving arcs and two inner rings of Mark of the Beast. */
final class BeastMarkGeometry {
    private BeastMarkGeometry() { }
    record Point(double x, double y, double z) { }

    private static Point polar(double angleDegrees, double radius, double height) {
        double angle = Math.toRadians(angleDegrees);
        return new Point(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    // Both indices are one-based, matching Skript's loops.
    static Point arc(int tick, int arc, int particle) {
        double radius = 2.2 + arc * 1.1 + Math.sin(Math.toRadians(tick * 9 + arc * 60)) * .35;
        return polar(tick * (9 - arc * 2) + particle * 6 + arc * 120, radius, .15 + arc * .12);
    }

    static Point whiteRing(int tick, int particle) {
        return polar(particle * 15 - tick * 4, 1.7, .2);
    }

    static Point goldRing(int tick, int particle) {
        return polar(particle * 26 + tick * 6, .9, .12);
    }
}
