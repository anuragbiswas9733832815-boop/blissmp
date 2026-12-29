package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemVowRulesTest {
    @Test void strengthPassiveUsesHeartsAndSourceBoundaryPrecedence() {
        assertEquals(0, GemVowRules.bloodthornsDamage(14.2));
        assertEquals(1, GemVowRules.bloodthornsDamage(14));
        assertEquals(2, GemVowRules.bloodthornsDamage(12));
        assertEquals(3, GemVowRules.bloodthornsDamage(10));
        assertEquals(4, GemVowRules.bloodthornsDamage(8));
        assertEquals(4, GemVowRules.bloodthornsDamage(6));
        assertEquals(5, GemVowRules.bloodthornsDamage(5.9));
    }
    @Test void updatedAbilityCatalogAndGating() {
        assertEquals(7, GemVowRules.GEMS.size());
        assertEquals(31, GemVowRules.GEMS.stream().mapToInt(g -> GemVowRules.abilities(g).size()).sum());
        assertTrue(GemVowRules.ability("SPEED", "TERMINAL"));
        assertFalse(GemVowRules.ability("fire", "terminal"));
        assertTrue(GemVowRules.implemented("speed", "terminal"));
        assertTrue(GemVowRules.implemented("puff", "dash"));
        assertTrue(GemVowRules.implemented("puff", "bash"));
        assertTrue(GemVowRules.implemented("puff", "groupbash"));
        assertTrue(GemVowRules.implemented("speed", "blur"));
        assertTrue(GemVowRules.implemented("speed", "storm"));
        assertTrue(GemVowRules.implemented("speed", "maxstorm"));
        assertTrue(GemVowRules.implemented("fire", "fireball"));
        assertFalse(GemVowRules.implemented("fire", "meteor"));
        assertTrue(GemVowRules.implemented("flux", "burst"));
        assertTrue(GemVowRules.implemented("flux", "overdrive"));
        assertTrue(GemVowRules.implemented("flux", "ground"));
        assertTrue(GemVowRules.implemented("flux", "charge"));
        assertTrue(GemVowRules.implemented("flux", "watts"));
        assertFalse(GemVowRules.implemented("flux", "beam"));
        assertTrue(GemVowRules.implemented("strength", "bounty"));
        assertTrue(GemVowRules.implemented("strength", "nullify"));
        assertTrue(GemVowRules.implemented("strength", "chad"));
        assertTrue(GemVowRules.implemented("wealth", "pockets"));
        assertTrue(GemVowRules.implemented("wealth", "itemlock"));
        assertTrue(GemVowRules.implemented("wealth", "unfortunate"));
        assertTrue(GemVowRules.implemented("wealth", "amplify"));
        assertTrue(GemVowRules.implemented("wealth", "richrush"));
        assertTrue(GemVowRules.implemented("strength", "frailer"));
        assertFalse(GemVowRules.gem("link"));
        assertTrue(GemVowRules.trigger("SHIFT_OFFHAND"));
        assertFalse(GemVowRules.trigger("invalid"));
    }
}
