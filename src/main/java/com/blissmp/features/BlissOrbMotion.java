package com.blissmp.features;

/** Visual bob from the updated Bliss Point: one-block amplitude over 160 ticks. */
final class BlissOrbMotion {
    static final int PERIOD_TICKS = 160;

    private BlissOrbMotion() { }

    static int nextPhase(int phase) {
        return Math.floorMod(phase + 1, PERIOD_TICKS);
    }

    static double offset(int phase) {
        return Math.sin(Math.toRadians(Math.floorMod(phase, PERIOD_TICKS) * 2.25));
    }
}
