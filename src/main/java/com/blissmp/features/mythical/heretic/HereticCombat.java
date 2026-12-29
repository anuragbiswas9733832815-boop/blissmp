package com.blissmp.features.mythical.heretic;

/** Pure calculations for the updated Heretic combat passives. */
final class HereticCombat {
    private HereticCombat() { }

    static double hardeningCap(int roll) {
        return roll <= 60 ? 12.0 : 14.0;
    }

    static double damageMultiplier(boolean bleeding, boolean groundCrit) {
        return (bleeding ? 2.0 : 1.0) * (groundCrit ? 1.5 : 1.0);
    }
}
