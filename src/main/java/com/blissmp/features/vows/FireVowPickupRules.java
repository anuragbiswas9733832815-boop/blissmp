package com.blissmp.features.vows;

final class FireVowPickupRules {
    private FireVowPickupRules() { }

    static int picked(int stackAmount, int remaining, boolean cancelled) {
        if (cancelled || stackAmount <= 0) return 0;
        return Math.max(0, stackAmount - Math.max(0, Math.min(stackAmount, remaining)));
    }

    /** Never convert more than both the observed inventory gain and allowed pickups. */
    static int convertible(int before, int after, int picked) {
        return Math.min(Math.max(0, picked), Math.max(0, after - before));
    }
}
