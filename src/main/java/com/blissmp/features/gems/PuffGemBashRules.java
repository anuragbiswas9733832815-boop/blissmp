package com.blissmp.features.gems;

final class PuffGemBashRules {
    private PuffGemBashRules() { }
    static long cooldownMillis(int energy) {
        if (energy > 4) return 75_000L;
        return switch (energy) {
            case 4 -> 80_000L;
            case 3 -> 85_000L;
            case 2 -> 90_000L;
            case 1 -> 95_000L;
            default -> 0L;
        };
    }
}
