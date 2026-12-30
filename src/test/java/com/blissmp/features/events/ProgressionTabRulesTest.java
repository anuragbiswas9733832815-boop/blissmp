package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProgressionTabRulesTest {
    @Test void eventAndPhasePrecedence() {
        assertNull(ProgressionTabRules.color(true, true, true, true, true, true, "fire", null));
        assertEquals(0x7CDFFF, ProgressionTabRules.color(false, true, true, true, true, true, "fire", null));
        assertEquals(0xFF6B6B, ProgressionTabRules.color(false, true, false, true, true, true, "fire", null));
        assertEquals(0xFFE55C, ProgressionTabRules.color(false, false, false, true, true, true, "fire", null));
        assertNull(ProgressionTabRules.color(false, false, false, true, false, true, "fire", null));
        assertNull(ProgressionTabRules.color(false, false, false, false, false, false, "fire", null));
    }

    @Test void gemNamesUseLeadingValidHexOrFallback() {
        assertEquals(0xFE8120, ProgressionTabRules.color(false, false, false, false, false, true, "fire", "<##FE8120>&lFire"));
        assertEquals(0x112233, ProgressionTabRules.color(false, false, false, false, false, true, "FIRE", "<#112233>Fire"));
        assertEquals(0xFF8126, ProgressionTabRules.color(false, false, false, false, false, true, "fire", "<##invalid>Fire"));
        assertNull(ProgressionTabRules.color(false, false, false, false, false, true, "unknown", "<#123456>"));
    }
}
