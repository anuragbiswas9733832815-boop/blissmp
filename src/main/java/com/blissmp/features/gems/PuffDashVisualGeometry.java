package com.blissmp.features.gems;

/** Source landing-burst directions; index is zero-based. */
final class PuffDashVisualGeometry {
    record Direction(double x, double z) { }
    private PuffDashVisualGeometry() { }

    static Direction landingDirection(int index) {
        if (index < 0 || index >= 20) throw new IllegalArgumentException();
        double angle = Math.toRadians(360.0 * index / 20 + (index % 2) * 9);
        return new Direction(Math.cos(angle), Math.sin(angle));
    }
    static boolean cloudDirection(int index) { return index >= 0 && index < 20 && index % 2 == 0; }
}
