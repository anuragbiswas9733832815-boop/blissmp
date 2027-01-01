package com.blissmp.features.gems;

/** One-based frames of the updated Life Precinct visual. */
final class LifePrecinctTimeline {
    static final int EXPANDING_FRAMES = 12;
    static final int FINAL_FRAMES = 3;
    private LifePrecinctTimeline() { }

    static boolean expanding(int frame) { return frame >= 1 && frame <= EXPANDING_FRAMES; }
    static boolean finalRing(int frame) { return frame > EXPANDING_FRAMES && frame <= EXPANDING_FRAMES + FINAL_FRAMES; }
    static double radius(int frame) { return 3.0 * frame / EXPANDING_FRAMES; }
}
