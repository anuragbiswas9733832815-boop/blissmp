package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NemCaptureRulesTest {
    @Test void secondCaptureHasPriorityEvenIfInvalid() {
        assertEquals(0, NemCaptureRules.slot(null, null));
        assertEquals(1, NemCaptureRules.slot("ZOMBIE", null));
        assertEquals(2, NemCaptureRules.slot("ZOMBIE", "ZOMBIE"));
        assertEquals(2, NemCaptureRules.slot("ZOMBIE", 42));
    }
    @Test void placementRejectsUnloadedUnsafeOrLiquidSpace() {
        assertTrue(NemCaptureRules.location(true, true, true, true, true, true, false));
        assertFalse(NemCaptureRules.location(false, true, true, true, true, true, false));
        assertFalse(NemCaptureRules.location(true, false, true, true, true, true, false));
        assertFalse(NemCaptureRules.location(true, true, false, true, true, true, false));
        assertFalse(NemCaptureRules.location(true, true, true, false, true, true, false));
        assertFalse(NemCaptureRules.location(true, true, true, true, false, true, false));
        assertFalse(NemCaptureRules.location(true, true, true, true, true, false, false));
        assertFalse(NemCaptureRules.location(true, true, true, true, true, true, true));
    }
    @Test void spawnMustBeTheExpectedLiveEntity() {
        assertTrue(NemCaptureRules.entity(true, true, true, false, true));
        assertFalse(NemCaptureRules.entity(false, true, true, false, true));
        assertFalse(NemCaptureRules.entity(true, false, true, false, true));
        assertFalse(NemCaptureRules.entity(true, true, false, false, true));
        assertFalse(NemCaptureRules.entity(true, true, true, true, true));
        assertFalse(NemCaptureRules.entity(true, true, true, false, false));
    }
}
