package com.blissmp.features.gems;

/** Two-dimensional cross-section of Rayler's spiral and gem-shaped rings. */
final class RaylerGeometry {
    private static final double[] X = {0, .55, .55, 0, -.55, -.55, 0};
    private static final double[] Y = {1, .45, -.45, -1, -.45, .45, 1};
    private RaylerGeometry() { }
    record Point(double x, double y) { }

    record Arc(double forward, double horizontal, double vertical) { }

    static Arc castArc(int tick, int strand) {
        if (tick < 1 || tick > 14 || strand < 1 || strand > 7) throw new IllegalArgumentException();
        double fraction = tick / 14.0;
        double angle = Math.toRadians(strand * 51.0 + 20);
        double radius = .6 + Math.sin(fraction * Math.PI) * 3.4;
        return new Arc(2.5 + fraction * 12, Math.cos(angle) * radius, Math.sin(angle) * radius);
    }

    static int firstRing(double previous) {
        return Math.max(0, (int) Math.ceil((previous - 6) / 5));
    }

    static Point helix(double distance, int strand) {
        double angle = Math.toRadians(distance * 40 + strand * 180);
        return new Point(Math.cos(angle) * 2.8, Math.sin(angle) * 2.8);
    }

    /** Layer 1..3, edge 0..5, step 0..5. */
    static Point ring(int layer, int edge, int step) {
        double scale = 1.6 * (.5 + layer * .17);
        double fraction = step / 6.0;
        return new Point((X[edge] + (X[edge + 1] - X[edge]) * fraction) * scale,
                (Y[edge] + (Y[edge + 1] - Y[edge]) * fraction) * scale);
    }
}
