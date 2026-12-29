package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WealthVowRulesTest {
    @Test void energyTenUsesUpdatedDurations() {
        assertEquals(70_000L, WealthVowRules.UNFORTUNATE_COOLDOWN_MS);
        assertEquals(180_000L, WealthVowRules.AMPLIFICATION_COOLDOWN_MS);
        assertEquals(600_000L, WealthVowRules.RICH_RUSH_COOLDOWN_MS);
        assertEquals(800, WealthVowRules.UNFORTUNATE_DURATION_TICKS);
        assertEquals(600, WealthVowRules.ITEM_LOCK_DURATION_TICKS);
    }
}
