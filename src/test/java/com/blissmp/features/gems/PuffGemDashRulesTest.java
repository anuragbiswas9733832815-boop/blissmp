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
    @Test void dashRequiresPositiveEnergyAndUsesUpdatedCooldowns() {
        assertEquals(0L, PuffGemDashRules.cooldownMillis(null));
        assertEquals(0L, PuffGemDashRules.cooldownMillis(0));
        assertEquals(0L, PuffGemDashRules.cooldownMillis(-1));
        assertEquals(65_000L, PuffGemDashRules.cooldownMillis(1));
        assertEquals(60_000L, PuffGemDashRules.cooldownMillis(2));
        assertEquals(55_000L, PuffGemDashRules.cooldownMillis(3));
        assertEquals(50_000L, PuffGemDashRules.cooldownMillis(4));
        assertEquals(45_000L, PuffGemDashRules.cooldownMillis(5));
        assertEquals(45_000L, PuffGemDashRules.cooldownMillis(Integer.MAX_VALUE));
    }
}
