package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PuffGemBashRulesTest {
    @Test void cooldownFollowsEnergy() {
        assertEquals(0L, PuffGemBashRules.cooldownMillis(0));
        assertEquals(95_000L, PuffGemBashRules.cooldownMillis(1));
        assertEquals(90_000L, PuffGemBashRules.cooldownMillis(2));
        assertEquals(85_000L, PuffGemBashRules.cooldownMillis(3));
        assertEquals(80_000L, PuffGemBashRules.cooldownMillis(4));
        assertEquals(75_000L, PuffGemBashRules.cooldownMillis(10));
    }
}
