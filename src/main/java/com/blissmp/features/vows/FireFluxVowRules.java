package com.blissmp.features.vows;

final class FireFluxVowRules {
    static final int FIRE_TICKS = 8 * 20;
    private FireFluxVowRules() { }
    static boolean ignites(int percentileRoll) { return percentileRoll >= 0 && percentileRoll < 15; }
}
