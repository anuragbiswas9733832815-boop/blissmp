package com.blissmp.features.particles;

/** Bounded horizontal hourglass geometry, expressed in local X/Z coordinates. */
final class HourglassGeometry {
    static boolean validSize(double value) {
        return Double.isFinite(value) && value >= 0.25 && value <= 8.0;
    }

    static double[] rotate(double x, double z, double yawDegrees) {
        double angle = Math.toRadians(yawDegrees);
        return new double[] {x * Math.cos(angle) - z * Math.sin(angle),
                x * Math.sin(angle) + z * Math.cos(angle)};
    }

    static int lineSegments(double x1, double z1, double x2, double z2, double spacing) {
        return Math.max(1, (int) Math.floor(Math.hypot(x2 - x1, z2 - z1) / spacing));
    }

    static int ringPoints(double width, double height, double spacing) {
        return Math.max(1, (int) Math.floor(Math.PI * Math.hypot(width, height) / spacing));
    }
}
