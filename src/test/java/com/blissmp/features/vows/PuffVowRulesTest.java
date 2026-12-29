package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PuffVowRulesTest {
    @Test void doubleJumpUsesUpdatedEnergyTenValues() {
        assertEquals(6_000, PuffVowRules.DOUBLE_JUMP_COOLDOWN_MS);
        assertEquals(1.3, PuffVowRules.DOUBLE_JUMP_HORIZONTAL);
        assertEquals(1.3, PuffVowRules.DOUBLE_JUMP_VERTICAL);
        assertEquals(120, PuffVowRules.TRAIL_TICKS);
    }
}
