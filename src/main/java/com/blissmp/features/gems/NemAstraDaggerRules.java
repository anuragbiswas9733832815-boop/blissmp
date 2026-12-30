package com.blissmp.features.gems;

/** Updated Nemesis Astra dagger launch order and interval. */
final class NemAstraDaggerRules {
    static final long SHOT_DELAY_TICKS = 10L;
    private NemAstraDaggerRules() { }
    static int standForAmount(int amount) {
        return switch (amount) {
            case 5 -> 5;
            case 4 -> 3;
            case 3 -> 1;
            case 2 -> 2;
            case 1 -> 4;
            default -> 0;
        };
    }
}
