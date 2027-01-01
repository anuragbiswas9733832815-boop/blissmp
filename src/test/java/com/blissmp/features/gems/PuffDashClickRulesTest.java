package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffDashClickRulesTest {
    @Test void blockDenialOrNewAirDenialSkipsCast() {
        assertTrue(PuffDashClickRules.clickAllowed(true, false, false, false));
        assertFalse(PuffDashClickRules.clickAllowed(true, false, true, false));
        assertFalse(PuffDashClickRules.clickAllowed(true, false, false, true));
        assertTrue(PuffDashClickRules.clickAllowed(false, false, false, true));
        assertFalse(PuffDashClickRules.clickAllowed(false, false, true, false));
        // Vanilla can pre-deny air-item use; later plugin denial is indistinguishable in that case.
        assertTrue(PuffDashClickRules.clickAllowed(false, true, true, false));
    }
    @Test void requiresSameActivePlayerSessionAndExactItem() {
        assertTrue(PuffDashClickRules.playerReady(true, true, true, true, true, true, true, false));
        assertFalse(PuffDashClickRules.playerReady(false, true, true, true, true, true, true, false));
        assertFalse(PuffDashClickRules.playerReady(true, false, true, true, true, true, true, false));
        assertFalse(PuffDashClickRules.playerReady(true, true, false, true, true, true, true, false));
        assertFalse(PuffDashClickRules.playerReady(true, true, true, false, true, true, true, false));
        assertFalse(PuffDashClickRules.playerReady(true, true, true, true, false, true, true, false));
        assertFalse(PuffDashClickRules.playerReady(true, true, true, true, true, false, true, false));
        assertFalse(PuffDashClickRules.playerReady(true, true, true, true, true, true, false, false));
        assertFalse(PuffDashClickRules.playerReady(true, true, true, true, true, true, true, true));
    }
}
