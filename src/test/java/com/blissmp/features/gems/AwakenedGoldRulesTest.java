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
