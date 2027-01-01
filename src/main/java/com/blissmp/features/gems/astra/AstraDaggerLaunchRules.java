package com.blissmp.features.gems.astra;

/** Limit concurrently tracked shared Astra and Nem dagger projectiles. */
final class AstraDaggerLaunchRules {
    static final int MAX_PROJECTILES = 128;
    private AstraDaggerLaunchRules() { }

    static boolean hasCapacity(int tracked) {
        return tracked >= 0 && tracked < MAX_PROJECTILES;
    }
}
