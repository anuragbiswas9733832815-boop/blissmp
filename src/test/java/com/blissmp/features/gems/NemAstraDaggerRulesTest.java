package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NemAstraDaggerRulesTest {
    @Test void delayedResetOnlyAppliesToOriginalLiveSession() {
        java.util.UUID original = java.util.UUID.randomUUID();
        assertTrue(NemAstraDaggerRules.sameSession(original, original));
        assertFalse(NemAstraDaggerRules.sameSession(original, java.util.UUID.randomUUID()));
        assertFalse(NemAstraDaggerRules.sameSession(original, null));
        assertFalse(NemAstraDaggerRules.sameSession(null, null));
    }

    @Test void shotOrderAndIntervalMatchUpdatedCommand() {
        assertEquals(5, NemAstraDaggerRules.standForAmount(5));
        assertEquals(3, NemAstraDaggerRules.standForAmount(4));
        assertEquals(1, NemAstraDaggerRules.standForAmount(3));
        assertEquals(2, NemAstraDaggerRules.standForAmount(2));
        assertEquals(4, NemAstraDaggerRules.standForAmount(1));
        assertEquals(0, NemAstraDaggerRules.standForAmount(0));
        assertEquals(0, NemAstraDaggerRules.standForAmount(6));
        assertEquals(10L, NemAstraDaggerRules.SHOT_DELAY_TICKS);
    }
}
