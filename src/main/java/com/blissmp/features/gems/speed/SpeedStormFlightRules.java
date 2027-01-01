package com.blissmp.features.gems.speed;

/** Decisions for a tracked storm projectile; uncertain removals never create a cloud. */
final class SpeedStormFlightRules {
    enum Step { CONTINUE, LAND, ABORT }
    private SpeedStormFlightRules() { }

    static Step step(boolean ownerReady, boolean sameWorld, boolean chunkLoaded, boolean hitObserved,
                     boolean hitCancelled, boolean valid, int age) {
        if (!ownerReady || !sameWorld || !chunkLoaded) return Step.ABORT;
        if (hitObserved && !hitCancelled) return Step.LAND;
        if (!valid) return Step.ABORT;
        if (age >= 200) return Step.LAND;
        return Step.CONTINUE;
    }
}
