package com.blissmp.features.particles;

/** Geometry and timing of the updated end-rod circle preview. */
final class EndRodCircleGeometry {
    static final int DURATION = 300;
    static final double RADIUS = 4.3;
    static final double HEIGHT = 4;
    static final double OPENED = 1 - Math.pow(.91, 15);

    static boolean outlineTick(int tick) { return tick % 10 == 0; }
    static boolean trailTick(int tick) { return tick % 2 == 0; }
    static int ringPoints(double radius) { return (int) Math.ceil(2 * Math.PI * radius / .2); }
    static int lineSegments(double x1, double z1, double x2, double z2) {
        return Math.max(1, (int) Math.ceil(Math.hypot(x2 - x1, z2 - z1) / .2));
    }
    static double strandHeight(int strand) { return HEIGHT * strand / 3; }
    static double yaw(int tick, int strand, int side) {
        int turn = strand % 2 == 0 ? -1 : 1;
        return (tick * 3 + side * 60 + strand * 70) * turn;
    }
}
