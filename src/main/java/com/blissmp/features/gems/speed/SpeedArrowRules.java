package com.blissmp.features.gems.speed;

/** Safe decisions for accelerating the original Terminal arrow. */
final class SpeedArrowRules {
    record Motion(double x, double y, double z) { }
    private SpeedArrowRules() { }

    static boolean mayAccelerate(boolean active, boolean cancelled, boolean original, boolean valid,
                                 boolean grounded, boolean shooterAvailable, boolean sameWorld) {
        return active && !cancelled && original && valid && !grounded && shooterAvailable && sameWorld;
    }

    static Motion accelerate(double x, double y, double z) {
        double length = Math.hypot(Math.hypot(x, y), z);
        if (!Double.isFinite(length) || length < 1e-6) return null;
        return new Motion(x / length * 7, y / length * 7, z / length * 7);
    }
}
