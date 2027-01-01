package com.blissmp.features.gems;

/** Geometry for Prophet's Ladder's source shockwave and column particles. */
final class LadderGeometry {
    static final int RETRACT_TICK = 61;
    static final int CLEANUP_TICK = 69;
    record Point(double x, double y, double z) { }
    private LadderGeometry() { }
    static Point opening(int spoke, int ring) {
        if (spoke < 1 || spoke > 24 || ring < 1 || ring > 5) throw new IllegalArgumentException();
        double angle = Math.toRadians(spoke * 15.0 + ring * 8.0);
        double radius = ring * 1.2;
        return new Point(Math.cos(angle) * radius, .15, Math.sin(angle) * radius);
    }
    static Point column(double angleRadians, double height) {
        if (!Double.isFinite(angleRadians) || !Double.isFinite(height) || height < 0 || height > 6)
            throw new IllegalArgumentException();
        return new Point(Math.cos(angleRadians) * 1.8, height, Math.sin(angleRadians) * 1.8);
    }
    static boolean columnPulse(int tick) { return tick > 0 && tick <= 60 && tick % 2 == 0; }
    static boolean displaysReady(boolean outerReady, boolean playerTarget, boolean innerReady) {
        return outerReady && (!playerTarget || innerReady);
    }
    static boolean followConfirmed(boolean accepted, boolean sameWorld, double distanceSquared) {
        return accepted && sameWorld && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= .01;
    }
}
