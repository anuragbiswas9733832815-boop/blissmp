package com.blissmp.features.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RitualCreatorRulesTest {
    @Test void durationAndStorageBounds() {
        assertEquals(1, RitualCreatorRules.durationSeconds(0));
        assertEquals(120, RitualCreatorRules.durationSeconds(120));
        assertEquals(3600, RitualCreatorRules.durationSeconds(5000));
        assertTrue(RitualCreatorRules.storageSlot(0));
        assertTrue(RitualCreatorRules.storageSlot(35));
        assertFalse(RitualCreatorRules.storageSlot(-1));
        assertFalse(RitualCreatorRules.storageSlot(36));
    }
    @Test void countdownRoundsUpAndFormats() {
        assertEquals(120, RitualCreatorRules.remainingSeconds(120, 0));
        assertEquals(120, RitualCreatorRules.remainingSeconds(120, 2));
        assertEquals(119, RitualCreatorRules.remainingSeconds(120, 20));
        assertEquals(0, RitualCreatorRules.remainingSeconds(120, 2400));
        assertEquals("2:00", RitualCreatorRules.time(120));
        assertEquals("0:09", RitualCreatorRules.time(9));
    }
}
