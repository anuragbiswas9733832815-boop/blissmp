package com.blissmp.features.dev;

/** Timing and loop geometry for the Lost Souls beginning sequence. */
final class LostSoulBeginningRules {
    static final int FRAMES = 240;
    private LostSoulBeginningRules() { }

    static boolean renderFrame(int tick) { return tick >= 1 && tick <= FRAMES; }
    static boolean showCircle(int tick) { return renderFrame(tick) && tick > 120; }
    static double soulAngle(int tick, int soul) { return soul * 120.0 + tick * 2.0; }
    static double spiralAngle(int tick, int line, int point) {
        return tick * 8.0 + line * 90.0 + point * 18.0;
    }
}
