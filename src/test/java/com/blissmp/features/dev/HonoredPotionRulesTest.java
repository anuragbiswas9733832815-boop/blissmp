package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HonoredPotionRulesTest {
    @Test void updatedStationIncludesGlowingButRetainsOtherExclusions() {
        assertTrue(HonoredPotionRules.listed("glowing"));
        assertTrue(HonoredPotionRules.listed("speed"));
        assertFalse(HonoredPotionRules.listed("absorption"));
        assertFalse(HonoredPotionRules.listed("weakness"));
        assertFalse(HonoredPotionRules.listed("infested"));
        assertFalse(HonoredPotionRules.listed(null));
    }
}
