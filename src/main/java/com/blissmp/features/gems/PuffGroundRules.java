package com.blissmp.features.gems;

final class PuffGroundRules {
    private PuffGroundRules() { }
    static boolean inRadius(int x, int z, int radius) { return x * x + z * z <= radius * radius; }
    /** 1 raises the display, 2 resets it, 0 leaves it unchanged. */
    static int changeAt(int tick, int start, int reset) {
        if (tick == start) return 1;
        if (tick == reset) return 2;
        return 0;
    }
}
