package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeedStormClickRulesTest {
    @Test void requiresTheSameActiveEligiblePlayerAndItem() {
        assertTrue(SpeedStormClickRules.playerReady(true, true, true, true, true, true, true, false));
        assertFalse(SpeedStormClickRules.playerReady(false, true, true, true, true, true, true, false));
        assertFalse(SpeedStormClickRules.playerReady(true, false, true, true, true, true, true, false));
        assertFalse(SpeedStormClickRules.playerReady(true, true, false, true, true, true, true, false));
        assertFalse(SpeedStormClickRules.playerReady(true, true, true, false, true, true, true, false));
        assertFalse(SpeedStormClickRules.playerReady(true, true, true, true, false, true, true, false));
        assertFalse(SpeedStormClickRules.playerReady(true, true, true, true, true, false, true, false));
        assertFalse(SpeedStormClickRules.playerReady(true, true, true, true, true, true, false, false));
        assertFalse(SpeedStormClickRules.playerReady(true, true, true, true, true, true, true, true));
    }
    @Test void maxStormRequiresUncancelledValidTargetInSameWorld() {
        assertTrue(SpeedStormClickRules.targetReady(false, true, true));
        assertFalse(SpeedStormClickRules.targetReady(true, true, true));
        assertFalse(SpeedStormClickRules.targetReady(false, false, true));
        assertFalse(SpeedStormClickRules.targetReady(false, true, false));
    }
}
