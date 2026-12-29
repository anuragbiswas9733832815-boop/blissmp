package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffGemDashRulesTest {
    @Test void impactOccursOnLandingOrGroundedEighthTick() {
        assertFalse(PuffGemDashRules.impact(false, 7));
        assertTrue(PuffGemDashRules.impact(false, 8));
        assertTrue(PuffGemDashRules.impact(true, 2));
    }
}
