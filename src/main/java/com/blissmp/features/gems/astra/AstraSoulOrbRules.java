package com.blissmp.features.gems.astra;

/** Bounds and source amounts for ordinary Astra soul-orb sessions. */
final class AstraSoulOrbRules {
    static final int MAX_ORBS = 128;
    static final int MAX_PULSES = 60;
    private AstraSoulOrbRules() { }
    static boolean canStart(int count, boolean loaded) { return count >= 0 && count < MAX_ORBS && loaded; }
    static boolean canCollect(boolean sameWorld, double distanceSquared) {
        return sameWorld && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 1;
    }
}
