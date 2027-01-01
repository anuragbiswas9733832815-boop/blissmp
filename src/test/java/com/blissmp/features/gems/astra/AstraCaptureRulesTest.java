package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AstraCaptureRulesTest {
    @Test void prefersSecondSlotEvenWhenBothCapturesAreIdentical() {
        assertEquals(0, AstraCaptureRules.slot(null, null));
        assertEquals(1, AstraCaptureRules.slot("ZOMBIE", null));
        assertEquals(2, AstraCaptureRules.slot(null, "ZOMBIE"));
        assertEquals(2, AstraCaptureRules.slot("ZOMBIE", "ZOMBIE"));
    }

    @Test void deferredCheckRequiresBothSlotsUnchanged() {
        assertTrue(AstraCaptureRules.sameCaptures("ZOMBIE", "ZOMBIE", "ZOMBIE", "ZOMBIE"));
        assertFalse(AstraCaptureRules.sameCaptures("ZOMBIE", "ZOMBIE", null, "ZOMBIE"));
        assertFalse(AstraCaptureRules.sameCaptures("ZOMBIE", null, "ZOMBIE", "SKELETON"));
    }

    @Test void spawnMustBeAliveSpawnableValidAndMatching() {
        assertTrue(AstraCaptureRules.confirmed(true, true, true, false, true));
        assertFalse(AstraCaptureRules.confirmed(false, true, true, false, true));
        assertFalse(AstraCaptureRules.confirmed(true, false, true, false, true));
        assertFalse(AstraCaptureRules.confirmed(true, true, false, false, true));
        assertFalse(AstraCaptureRules.confirmed(true, true, true, true, true));
        assertFalse(AstraCaptureRules.confirmed(true, true, true, false, false));
    }
}
