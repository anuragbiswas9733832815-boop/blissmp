package com.blissmp.features.gems;

/** Geometry of the updated gem shrine's six-sided outline and rotating rings. */
final class GoldShrineGeometry {
    private static final double[] X = {0, .55, .55, 0, -.55, -.55, 0};
    private static final double[] Y = {1, .45, -.45, -1, -.45, .45, 1};
    record Point(double x, double y, double z) { }
    private GoldShrineGeometry() { }

    static Point outline(float yaw, int edge, int step) {
        double fraction = step / 7.0;
        double x = X[edge] + (X[edge + 1] - X[edge]) * fraction;
        double y = Y[edge] + (Y[edge + 1] - Y[edge]) * fraction;
        double facing = Math.toRadians(-yaw + 90);
        return new Point(x * Math.cos(facing), 3 + y, x * Math.sin(facing));
    }

    static int chunk(double base, double offset) {
        return ((int) Math.floor(base + offset)) >> 4;
    }

    /** Source increments the angle before drawing each one-based point. */
    static Point ring(long tick, int point, int degreesPerPoint, double y) {
        double angle = Math.toRadians(tick * 2.0 + point * degreesPerPoint);
        return new Point(Math.cos(angle) * 3, y, Math.sin(angle) * 3);
    }
}
