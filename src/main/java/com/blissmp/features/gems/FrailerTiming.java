package com.blissmp.features.gems;

/** Tick-based duration of the Strength gem's temporary Frailer effect. */
final class FrailerTiming {
    static final int DURATION_TICKS = 400;
    static final int LINE_TICKS = 60;

    private FrailerTiming() { }

    static float progress(int elapsedTicks) {
        return Math.max(0f, Math.min(1f, 1f - elapsedTicks / (float) DURATION_TICKS));
    }
}
