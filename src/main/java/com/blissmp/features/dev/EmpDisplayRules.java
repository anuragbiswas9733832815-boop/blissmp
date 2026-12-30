package com.blissmp.features.dev;

final class EmpDisplayRules {
    static final int GROUND_SCAN_DEPTH = 30;
    static final double CLEAR_RADIUS = 120.0;
    static final int MAX_STARTUP_CHUNKS = 4096;
    static final int STARTUP_CHUNKS_PER_TICK = 4;
    private EmpDisplayRules() { }

    static int startupBatchEnd(int cursor, int size) {
        return Math.min(size, cursor + STARTUP_CHUNKS_PER_TICK);
    }
    static boolean validSize(double size) {
        return Double.isFinite(size) && size >= 0.25 && size <= 10;
    }
    static boolean inClearRadius(double distanceSquared) {
        return distanceSquared <= CLEAR_RADIUS * CLEAR_RADIUS;
    }
}
