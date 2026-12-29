package com.blissmp.features.mythical.heretic;

/** Pure calculations for the updated Heretic combat passives. */
final class HereticCombat {
    private HereticCombat() { }

    static double puddleProgress(int age) {
        int cycle = Math.floorMod(age, 64);
        if (cycle <= 16) return cycle / 16.0;
        if (cycle <= 32) return (32 - cycle) / 16.0;
        if (cycle <= 48) return (cycle - 32) / 16.0;
        return (64 - cycle) / 16.0;
    }

    static boolean launchThrowAt(int age) {
        return age >= 0 && age < 300 && age % 20 == 0;
    }

    static double throwProgress(int frame) {
        return Math.max(0.0, Math.min(1.0, (frame - 1.0) / 5.0));
    }

    static double hardeningCap(int roll) {
        return roll <= 60 ? 12.0 : 14.0;
    }

    static double damageMultiplier(boolean bleeding, boolean groundCrit) {
        return (bleeding ? 2.0 : 1.0) * (groundCrit ? 1.5 : 1.0);
    }
}
