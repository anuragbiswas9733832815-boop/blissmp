package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlissOrbLaunchRulesTest {
    @Test void requiresRealFiniteUpwardMovement() {
        assertTrue(BlissOrbLaunchRules.attemptedLift(64, 314));
        assertFalse(BlissOrbLaunchRules.attemptedLift(400, 400));
        assertFalse(BlissOrbLaunchRules.attemptedLift(401, 400));
        assertFalse(BlissOrbLaunchRules.attemptedLift(64, Double.NaN));
    }
    @Test void flightOnlyStartsForAcceptedTeleportAtExpectedDestination() {
        assertTrue(BlissOrbLaunchRules.accepted(true, true, true, true, 0.25));
        assertFalse(BlissOrbLaunchRules.accepted(false, true, true, true, 0));
        assertFalse(BlissOrbLaunchRules.accepted(true, false, true, true, 0));
        assertFalse(BlissOrbLaunchRules.accepted(true, true, false, true, 0));
        assertFalse(BlissOrbLaunchRules.accepted(true, true, true, false, 0));
        assertFalse(BlissOrbLaunchRules.accepted(true, true, true, true, 0.251));
        assertFalse(BlissOrbLaunchRules.accepted(true, true, true, true, Double.NaN));
    }
}
