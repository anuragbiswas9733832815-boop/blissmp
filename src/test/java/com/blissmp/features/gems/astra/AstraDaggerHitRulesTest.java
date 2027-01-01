package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AstraDaggerHitRulesTest {
    @Test void deferredHitRequiresEveryOriginalSessionCondition() {
        assertTrue(AstraDaggerHitRules.eligible(true, true, true, true, true, true, true));
        assertFalse(AstraDaggerHitRules.eligible(false, true, true, true, true, true, true));
        assertFalse(AstraDaggerHitRules.eligible(true, false, true, true, true, true, true));
        assertFalse(AstraDaggerHitRules.eligible(true, true, false, true, true, true, true));
        assertFalse(AstraDaggerHitRules.eligible(true, true, true, false, true, true, true));
        assertFalse(AstraDaggerHitRules.eligible(true, true, true, true, false, true, true));
        assertFalse(AstraDaggerHitRules.eligible(true, true, true, true, true, false, true));
        assertFalse(AstraDaggerHitRules.eligible(true, true, true, true, true, true, false));
    }
}
