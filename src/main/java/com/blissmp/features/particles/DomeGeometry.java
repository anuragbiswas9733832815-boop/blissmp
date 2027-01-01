package com.blissmp.features.particles;

/** Bounded geometry for the source's per-viewer Astra dust sphere and ring. */
final class DomeGeometry {
    static final double MAX_RADIUS = 16;
    private DomeGeometry() { }
    static boolean validRadius(double radius) { return Double.isFinite(radius) && radius >= 0 && radius <= MAX_RADIUS; }
    static int layers(double radius, double layerStep) {
        return Math.max(2, (int) Math.floor(2 * radius / layerStep));
    }
    static double layerY(double radius, int layers, int layerIndex) {
        return layerIndex * (2 * radius / layers) - radius;
    }
    static double ringRadius(double radius, double y) { return Math.sqrt(Math.max(0, radius * radius - y * y)); }
    static int points(double ringRadius, double spacing) {
        return Math.max(1, (int) Math.floor(2 * Math.PI * ringRadius / spacing));
    }
}
