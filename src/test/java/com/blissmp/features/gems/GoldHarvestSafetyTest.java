package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldHarvestSafetyTest {
    @Test void energyDrainOnlyReplacesOneCanonicalGemWithValidTemplate() {
        assertTrue(GoldHarvestSafety.canDrain(1, 1, true, true));
        assertTrue(GoldHarvestSafety.canDrain(1, 10, true, true));
        assertFalse(GoldHarvestSafety.canDrain(0, 5, true, true));
        assertFalse(GoldHarvestSafety.canDrain(2, 5, true, true));
        assertFalse(GoldHarvestSafety.canDrain(1, null, true, true));
        assertFalse(GoldHarvestSafety.canDrain(1, 0, true, true));
        assertFalse(GoldHarvestSafety.canDrain(1, 11, true, true));
        assertFalse(GoldHarvestSafety.canDrain(1, 5, false, true));
        assertFalse(GoldHarvestSafety.canDrain(1, 5, true, false));
    }
    @Test void existingOrUnresolvedBackupIsNeverReplaced() {
        assertFalse(GoldHarvestSafety.backupOccupied(false, false));
        assertTrue(GoldHarvestSafety.backupOccupied(true, false));
        assertTrue(GoldHarvestSafety.backupOccupied(false, true));
        assertTrue(GoldHarvestSafety.backupOccupied(true, true));
    }
}
