package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireVowRulesTest {
    @Test void deduplicatesOnlyCastsInTheSameTick() {
        assertFalse(FireVowRules.duplicateTick(null, 10));
        assertTrue(FireVowRules.duplicateTick(10, 10));
        assertFalse(FireVowRules.duplicateTick(10, 11));
    }
    @Test void chargeLifetimeFollowsItsStartingSource() {
        assertTrue(FireVowRules.canContinue(true, false, true));
        assertFalse(FireVowRules.canContinue(true, true, false));
        assertTrue(FireVowRules.canContinue(false, true, false));
        assertFalse(FireVowRules.canContinue(false, false, true));
    }
}
