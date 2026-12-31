package com.blissmp.features.gems.speed;

/** Updated Speed's swimming and depth-strider restrictions. */
final class SpeedDolphinRules {
    private SpeedDolphinRules() { }
    static boolean eligible(boolean swimming, boolean depthStrider) {
        return swimming && !depthStrider;
    }
    static boolean refreshIndex(int tick) { return tick % 10 == 0; }
}
