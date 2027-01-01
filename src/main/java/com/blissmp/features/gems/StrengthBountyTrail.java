package com.blissmp.features.gems;

/** Updated Bounty Hunter trail geometry with bounded work. */
final class StrengthBountyTrail {
    static final int MAX_STEPS = 16;
    static final int MAX_TRUSTED_ENTRIES = 128;
    private static final double STEP = .4;
    private StrengthBountyTrail() { }

    static int steps(double distance) {
        if (!Double.isFinite(distance) || distance <= 0) return 0;
        return (int) Math.min(MAX_STEPS, Math.floor(distance / STEP));
    }

    static double[] step(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
        double length = Math.hypot(x, Math.hypot(y, z));
        if (!Double.isFinite(length) || length <= 1e-9) return null;
        return new double[] {x / length * STEP, y / length * STEP, z / length * STEP};
    }

    static double distance(double x, double y, double z) {
        return Math.hypot(x, Math.hypot(y, z));
    }
}
