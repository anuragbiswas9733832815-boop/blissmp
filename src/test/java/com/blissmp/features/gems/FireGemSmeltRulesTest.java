package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireGemSmeltRulesTest {
    @Test void respectsLateCancellationAndPartialPickup() {
        assertEquals(6, FireGemSmeltRules.picked(10, 4, false));
        assertEquals(0, FireGemSmeltRules.picked(10, 4, true));
        assertEquals(0, FireGemSmeltRules.picked(10, 99, false));
        assertEquals(10, FireGemSmeltRules.picked(10, -1, false));
    }
    @Test void onlyWholeNewSlotsWithinPickupAndOutputBoundsCanConvert() {
        assertTrue(FireGemSmeltRules.pickupSlot(true, true, 6, 6, 64));
        assertFalse(FireGemSmeltRules.pickupSlot(false, true, 6, 6, 64));
        assertFalse(FireGemSmeltRules.pickupSlot(true, false, 6, 6, 64));
        assertFalse(FireGemSmeltRules.pickupSlot(true, true, 7, 6, 64));
        assertFalse(FireGemSmeltRules.pickupSlot(true, true, 6, 6, 5));
        assertFalse(FireGemSmeltRules.pickupSlot(true, true, 0, 6, 64));
    }
    @Test void groundOutputMustFitInTheOriginalItemEntity() {
        assertEquals(64, FireGemSmeltRules.groundOutput(32, 2, 64));
        assertEquals(0, FireGemSmeltRules.groundOutput(33, 2, 64));
        assertEquals(0, FireGemSmeltRules.groundOutput(Integer.MAX_VALUE, Integer.MAX_VALUE, 64));
        assertEquals(0, FireGemSmeltRules.groundOutput(1, 0, 64));
    }
}
