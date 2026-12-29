package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldRulesTest {
    @Test void parsesExactHarvestNamesAndHandlesMissingOrDuplicateFields() {
        assertEquals(Set.of(), AwakenedGoldRules.harvests(null));
        assertEquals(Set.of(), AwakenedGoldRules.harvests(""));
        assertEquals(Set.of("fire", "flux"), AwakenedGoldRules.harvests("fire,flux,fire,fires"));
        assertFalse(AwakenedGoldRules.harvests("wildfire").contains("fire"));
    }
    @Test void ichorUsesDistinctAcquireAndReleaseRadii() {
        assertTrue(AwakenedGoldRules.ichorAcquire("ENDER_PEARL", false, 16));
        assertTrue(AwakenedGoldRules.ichorAcquire("WIND_CHARGE", false, 0));
        assertFalse(AwakenedGoldRules.ichorAcquire("WIND_CHARGE", true, 0));
        assertFalse(AwakenedGoldRules.ichorAcquire("ARROW", false, 1));
        assertFalse(AwakenedGoldRules.ichorAcquire("ENDER_PEARL", false, 16.01));
        assertTrue(AwakenedGoldRules.ichorKeep(true, true, 20.25));
        assertFalse(AwakenedGoldRules.ichorKeep(true, true, 20.26));
        assertFalse(AwakenedGoldRules.ichorKeep(false, true, 0));
        assertFalse(AwakenedGoldRules.ichorKeep(true, false, 0));
        assertFalse(AwakenedGoldRules.ichorKeep(true, true, Double.NaN));
    }
    @Test void conductionAccumulatesCapsAndResetsOnTargetChange() {
        assertEquals(.5, AwakenedGoldRules.conduction(3, false, .5, 4), 1e-9);
        assertEquals(1, AwakenedGoldRules.conduction(.5, true, .5, 4), 1e-9);
        assertEquals(4, AwakenedGoldRules.conduction(3.8, true, .5, 4), 1e-9);
        assertEquals(.5, AwakenedGoldRules.conduction(0, false, Double.NaN, Double.NaN), 1e-9);
        assertEquals(0, AwakenedGoldRules.conduction(-1, true, 0, 4), 1e-9);
    }
    @Test void midasNeverErasesCustomItemMetadata() {
        assertEquals("GOLDEN_APPLE", AwakenedGoldRules.midas("APPLE", false));
        assertEquals("ENCHANTED_GOLDEN_APPLE", AwakenedGoldRules.midas("GOLDEN_APPLE", false));
        assertEquals("GOLDEN_CARROT", AwakenedGoldRules.midas("CARROT", false));
        assertNull(AwakenedGoldRules.midas("APPLE", true));
        assertNull(AwakenedGoldRules.midas("DIAMOND", false));
    }
}
