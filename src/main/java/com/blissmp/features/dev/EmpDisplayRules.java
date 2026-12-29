package com.blissmp.features.dev;

final class EmpDisplayRules {
    static final int GROUND_SCAN_DEPTH = 30;
    static final double CLEAR_RADIUS = 120.0;
    private EmpDisplayRules() { }

    static boolean validSize(double size) {
        return Double.isFinite(size) && size >= 0.25 && size <= 10;
    }
    static boolean inClearRadius(double distanceSquared) {
        return distanceSquared <= CLEAR_RADIUS * CLEAR_RADIUS;
    }
}
