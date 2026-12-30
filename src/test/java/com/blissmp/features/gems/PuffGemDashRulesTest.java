package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffGemDashRulesTest {
    @Test void impactOccursOnLandingOrGroundedEighthTick() {
        assertFalse(PuffGemDashRules.impact(false, 7));
        assertTrue(PuffGemDashRules.impact(false, 8));
        assertTrue(PuffGemDashRules.impact(true, 2));
    }
    @Test void targetRadiusIsSphericalAndIncludesBoundary() {
        assertTrue(PuffGemDashRules.withinRadius(0, 0, 0));
        assertTrue(PuffGemDashRules.withinRadius(1.5, 2, 0));
        assertTrue(PuffGemDashRules.withinRadius(-2.5, 0, 0));
        assertFalse(PuffGemDashRules.withinRadius(2.5, 2.5, 0));
        assertFalse(PuffGemDashRules.withinRadius(0, 2.50001, 0));
    }
}
