package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeedStormAttackRulesTest {
    @Test void usesAdditiveDeltasWithoutChangingBaseAndFloorsVictims() {
        assertEquals(2, SpeedStormAttackRules.delta(4, 2, true));
        assertEquals(-2, SpeedStormAttackRules.delta(4, 2, false));
        assertEquals(-.9, SpeedStormAttackRules.delta(1, 3, false), 1e-9);
        assertEquals(.05, SpeedStormAttackRules.delta(.05, 1, false), 1e-9);
        assertTrue(Double.isNaN(SpeedStormAttackRules.delta(-1, 1, false)));
        assertTrue(Double.isNaN(SpeedStormAttackRules.delta(Double.NaN, 1, false)));
        assertTrue(Double.isNaN(SpeedStormAttackRules.delta(4, 0, true)));
        assertTrue(Double.isNaN(SpeedStormAttackRules.delta(4, 4, true)));
    }
    @Test void expiresAtDeadlineNotBefore() {
        assertFalse(SpeedStormAttackRules.expired(5, 6));
        assertTrue(SpeedStormAttackRules.expired(6, 6));
        assertTrue(SpeedStormAttackRules.expired(7, 6));
    }
}
