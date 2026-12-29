package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemVowRulesTest {
    @Test void updatedAbilityCatalogAndGating() {
        assertEquals(7, GemVowRules.GEMS.size());
        assertEquals(31, GemVowRules.GEMS.stream().mapToInt(g -> GemVowRules.abilities(g).size()).sum());
        assertTrue(GemVowRules.ability("SPEED", "TERMINAL"));
        assertFalse(GemVowRules.ability("fire", "terminal"));
        assertTrue(GemVowRules.implemented("speed", "terminal"));
        assertFalse(GemVowRules.implemented("speed", "blur"));
        assertFalse(GemVowRules.gem("link"));
        assertTrue(GemVowRules.trigger("SHIFT_OFFHAND"));
        assertFalse(GemVowRules.trigger("invalid"));
    }
}
