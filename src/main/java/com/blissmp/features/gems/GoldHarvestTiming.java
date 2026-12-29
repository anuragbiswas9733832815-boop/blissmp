package com.blissmp.features.gems;

/** Script tick boundaries for the harvest display; never controls combat outcomes. */
final class GoldHarvestTiming {
    static final int DURATION = 334;
    private GoldHarvestTiming() { }
    static double rise(int tick) { return 3.0 * Math.max(0, Math.min(79, tick)) / 80; }
    static double descent(int tick) { return Math.max(0, Math.min(1, (tick - 320) / 14.0)); }
    static boolean ringDue(int tick, int ringCount) {
        return tick >= 0 && tick < 80 && ringCount >= 0 && ringCount < 4
                && (rise(tick) >= (ringCount + 1) * .75 || tick == 79 && ringCount == 3);
    }
}
