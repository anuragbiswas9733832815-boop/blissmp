package com.blissmp.features.gems;

/** Energy-10 cooldowns from the updated Wealth vow script. */
final class WealthVowRules {
    static final long UNFORTUNATE_COOLDOWN_MS = 70_000L;
    static final long AMPLIFICATION_COOLDOWN_MS = 180_000L;
    static final long RICH_RUSH_COOLDOWN_MS = 600_000L;
    static final int UNFORTUNATE_DURATION_TICKS = 160 * 5;
    static final int ITEM_LOCK_DURATION_TICKS = 30 * 20;
    private WealthVowRules() { }
}
