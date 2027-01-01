package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireCrispPulseRulesTest {
    @Test void burnRequiresValidEligibleVictimWithinFiveBlocks() {
        assertTrue(FireCrispPulseRules.canBurn(true, false, false, false, true, false, true, 25));
        assertFalse(FireCrispPulseRules.canBurn(true, false, false, false, true, false, true, 25.01));
        assertFalse(FireCrispPulseRules.canBurn(true, true, false, false, true, false, true, 1));
        assertFalse(FireCrispPulseRules.canBurn(true, false, true, false, true, false, true, 1));
        assertFalse(FireCrispPulseRules.canBurn(true, false, false, true, true, false, true, 1));
        assertFalse(FireCrispPulseRules.canBurn(true, false, false, false, false, false, true, 1));
        assertFalse(FireCrispPulseRules.canBurn(true, false, false, false, true, true, true, 1));
        assertFalse(FireCrispPulseRules.canBurn(true, false, false, false, true, false, false, 1));
        assertFalse(FireCrispPulseRules.canBurn(false, false, false, false, true, false, true, 1));
        assertFalse(FireCrispPulseRules.canBurn(true, false, false, false, true, false, true, Double.NaN));
    }
    @Test void hungerIsBoundedToActiveCenterAndCannotGoNegative() {
        assertTrue(FireCrispPulseRules.canDrain(true, true, true, 16));
        assertFalse(FireCrispPulseRules.canDrain(true, true, true, 16.01));
        assertFalse(FireCrispPulseRules.canDrain(false, true, true, 0));
        assertFalse(FireCrispPulseRules.canDrain(true, false, true, 0));
        assertFalse(FireCrispPulseRules.canDrain(true, true, false, 0));
        assertEquals(19, FireCrispPulseRules.drainedFood(20));
        assertEquals(0, FireCrispPulseRules.drainedFood(0));
    }
}
