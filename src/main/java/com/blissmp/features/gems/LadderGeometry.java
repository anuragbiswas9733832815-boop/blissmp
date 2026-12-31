package com.blissmp.features.gems;

/** Source opening shockwave: 24 angles and five expanding rings. */
final class LadderGeometry {
    record Point(double x, double y, double z) { }
    private LadderGeometry() { }
    static Point opening(int spoke, int ring) {
        if (spoke < 1 || spoke > 24 || ring < 1 || ring > 5) throw new IllegalArgumentException();
        double angle = Math.toRadians(spoke * 15.0 + ring * 8.0);
        double radius = ring * 1.2;
        return new Point(Math.cos(angle) * radius, .15, Math.sin(angle) * radius);
    }
    static boolean followConfirmed(boolean accepted, boolean sameWorld, double distanceSquared) {
        return accepted && sameWorld && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= .01;
    }
}
