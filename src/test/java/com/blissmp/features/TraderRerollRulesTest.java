package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TraderRerollRulesTest {
    @Test void alternativesExcludeCurrentAndContainSevenDistinctGems() {
        var choices = TraderRerollRules.alternatives("fire");
        assertEquals(7, choices.size());
        assertEquals(7, choices.stream().distinct().count());
        assertFalse(choices.contains("fire"));
        assertTrue(TraderRerollRules.alternatives("gold").isEmpty());
        assertTrue(TraderRerollRules.alternatives(null).isEmpty());
    }
    @Test void requiresOneRecognizedGemWithSupportedEnergy() {
        assertTrue(TraderRerollRules.eligible("life", 0, 1));
        assertTrue(TraderRerollRules.eligible("life", 10, 1));
        assertFalse(TraderRerollRules.eligible("life", null, 1));
        assertFalse(TraderRerollRules.eligible("life", 11, 1));
        assertFalse(TraderRerollRules.eligible("life", -1, 1));
        assertFalse(TraderRerollRules.eligible("life", 5, 2));
        assertFalse(TraderRerollRules.eligible("gold", 5, 1));
    }
}
