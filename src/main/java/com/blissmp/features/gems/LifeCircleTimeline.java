package com.blissmp.features.gems;

/** Tick schedule of the twelve Life Circle pulses in the updated script. */
final class LifeCircleTimeline {
    static final int CYCLES = 12;
    static final int TICKS_PER_CYCLE = 50;
    static final int DURATION = CYCLES * TICKS_PER_CYCLE;
    private LifeCircleTimeline() { }

    static boolean finished(int tick) { return tick >= DURATION; }
    static boolean repair(int tick) { return tick >= 0 && tick < DURATION && tick % TICKS_PER_CYCLE == 0; }
    static int rings(int tick) {
        if (tick < 0 || finished(tick)) return 0;
        int phase = tick % TICKS_PER_CYCLE;
        if (phase == 0) return 2;
        return phase % 5 == 0 ? 1 : 0;
    }
}
