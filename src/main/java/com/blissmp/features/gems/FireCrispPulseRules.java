package com.blissmp.features.gems;

/** Pure bounds and eligibility for the single active Crisp zone. */
final class FireCrispPulseRules {
    private FireCrispPulseRules() { }

    static boolean within(double distanceSquared, double radius) {
        return Double.isFinite(distanceSquared) && distanceSquared >= 0
                && distanceSquared <= radius * radius;
    }

    static boolean canBurn(boolean living, boolean armorStand, boolean owner,
                           boolean trustedPlayer, boolean valid, boolean dead, boolean sameWorld,
                           double distanceSquared) {
        return living && !armorStand && !owner && !trustedPlayer && valid && !dead && sameWorld
                && within(distanceSquared, 5);
    }

    static boolean canDrain(boolean crisped, boolean activeOwner, boolean sameWorld, double distanceSquared) {
        return crisped && activeOwner && sameWorld && within(distanceSquared, 4);
    }

    static int drainedFood(int food) { return Math.max(0, food - 1); }
}
