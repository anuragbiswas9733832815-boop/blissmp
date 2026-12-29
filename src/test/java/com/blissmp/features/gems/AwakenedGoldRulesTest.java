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
    @Test void midasNeverErasesCustomItemMetadata() {
        assertEquals("GOLDEN_APPLE", AwakenedGoldRules.midas("APPLE", false));
        assertEquals("ENCHANTED_GOLDEN_APPLE", AwakenedGoldRules.midas("GOLDEN_APPLE", false));
        assertEquals("GOLDEN_CARROT", AwakenedGoldRules.midas("CARROT", false));
        assertNull(AwakenedGoldRules.midas("APPLE", true));
        assertNull(AwakenedGoldRules.midas("DIAMOND", false));
    }
}
