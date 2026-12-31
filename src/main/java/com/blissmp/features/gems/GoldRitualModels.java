package com.blissmp.features.gems;

/** Numeric item model formulas from the updated Gold ritual. */
final class GoldRitualModels {
    static final int RECEPTACLE = 10;
    static final int CORE = 720;
    static final int WHEEL_CORE = 721;
    // Skript's ritual_gold scoreboard team uses NamedTextColor.GOLD.
    static final int GOLD_GLOW_RGB = 0xffaa00;
    static final float WHEEL_CORE_BOUNDS = .7f;
    static final float WHEEL_FRAGMENT_BOUNDS = .45f;
    private GoldRitualModels() { }

    /** Falling spark stage is 7 - floor(age / 4), using paper model 8 - stage. */
    static int crownSpark(int age) {
        if (age < 0 || age >= 32) throw new IllegalArgumentException("spark age must be 0-31");
        return 1 + age / 4;
    }

    static int fragment(int id) {
        if (id < 1 || id > 7) throw new IllegalArgumentException("fragment ID must be 1-7");
        return 707 + id;
    }

    static int frame(int stage) {
        if (stage < 0 || stage > 7) throw new IllegalArgumentException("frame stage must be 0-7");
        return 700 + stage;
    }
}
