package com.blissmp.features.gems.flux;

final class VowGroundRules {
    static final long COOLDOWN_MS = 30_000L;
    private VowGroundRules() { }

    static double charge(double value) {
        return Double.isFinite(value) ? Math.max(0, Math.min(100, value)) : 0;
    }

    static boolean canReserve(double balance, double captured) {
        return Double.isFinite(balance) && Double.isFinite(captured)
                && captured > 0 && captured <= 100 && balance >= captured;
    }

    static double damage(double charge, double health) {
        if (!Double.isFinite(health) || health <= 0) return 0;
        // Source calculates charge percent of health in hearts, then halves it.
        return charge(charge) * 0.005 * health;
    }

    static int radius(double charge) { return (int) Math.floor(charge(charge) / 20); }
}
