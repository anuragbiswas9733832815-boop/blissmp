package com.blissmp.features.events;

/** Policy for short-lived Energy Set bonuses. */
final class EnergySetRules {
    static final int EFFECT_TICKS = 30;
    private EnergySetRules() { }

    static boolean shouldApply(String expectedPiece, String actualPiece, boolean hasEffect) {
        return !hasEffect && expectedPiece.equals(actualPiece);
    }
}
