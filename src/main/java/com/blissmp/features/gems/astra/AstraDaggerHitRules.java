package com.blissmp.features.gems.astra;

/** Checks for a deferred dagger hit after the original collision tick. */
final class AstraDaggerHitRules {
    private AstraDaggerHitRules() { }

    static boolean mayApplyDisable(Object existing) {
        if (existing == null) return true;
        if (!(existing instanceof Number number)) return false;
        double seconds = number.doubleValue();
        return Double.isFinite(seconds) && seconds <= 10;
    }

    static boolean eligible(boolean projectileValid, boolean projectileTagged,
                            boolean shooterOnline, boolean shooterAlive, boolean targetValid,
                            boolean targetAlive, boolean sameCollisionWorld) {
        return projectileValid && projectileTagged && shooterOnline && shooterAlive
                && targetValid && targetAlive && sameCollisionWorld;
    }
}
