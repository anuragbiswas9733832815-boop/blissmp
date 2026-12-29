package com.blissmp.features.gems;

/** Two-dimensional cross-section of Rayler's spiral and gem-shaped rings. */
final class RaylerGeometry {
    private static final double[] X = {0, .55, .55, 0, -.55, -.55, 0};
    private static final double[] Y = {1, .45, -.45, -1, -.45, .45, 1};
    private RaylerGeometry() { }
    record Point(double x, double y) { }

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
