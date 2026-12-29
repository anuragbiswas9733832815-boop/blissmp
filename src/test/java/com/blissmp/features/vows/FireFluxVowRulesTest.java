package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireFluxVowRulesTest {
    @Test void ignitionProbabilityAndDuration() {
        assertFalse(FireFluxVowRules.ignites(-1));
        assertTrue(FireFluxVowRules.ignites(0));
        assertTrue(FireFluxVowRules.ignites(14));
        assertFalse(FireFluxVowRules.ignites(15));
        assertFalse(FireFluxVowRules.ignites(99));
        assertEquals(160, FireFluxVowRules.FIRE_TICKS);
    }
}
