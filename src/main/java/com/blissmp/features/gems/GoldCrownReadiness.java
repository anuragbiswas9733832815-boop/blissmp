package com.blissmp.features.gems;

/** Crown is a readiness indicator, not an effect during an active ritual. */
final class GoldCrownReadiness {
    private GoldCrownReadiness() { }

    static boolean show(boolean valid, boolean dead, boolean fragments, boolean core,
                        boolean wheelActive, boolean assemblyActive) {
        return valid && !dead && fragments && core && !wheelActive && !assemblyActive;
    }
}
