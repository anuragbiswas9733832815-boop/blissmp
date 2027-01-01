package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffGemBashRulesTest {
    @Test void cooldownFollowsEnergy() {
        assertEquals(0L, PuffGemBashRules.cooldownMillis(0));
        assertEquals(95_000L, PuffGemBashRules.cooldownMillis(1));
        assertEquals(90_000L, PuffGemBashRules.cooldownMillis(2));
        assertEquals(85_000L, PuffGemBashRules.cooldownMillis(3));
        assertEquals(80_000L, PuffGemBashRules.cooldownMillis(4));
        assertEquals(75_000L, PuffGemBashRules.cooldownMillis(10));
    }
    @Test void groupRadiusAndSphericalBoundary() {
        assertEquals(0.0, PuffGemBashRules.groupRadius(0));
        assertEquals(1.5, PuffGemBashRules.groupRadius(1));
        assertEquals(2.5, PuffGemBashRules.groupRadius(2));
        assertEquals(2.5, PuffGemBashRules.groupRadius(3));
        assertEquals(3.5, PuffGemBashRules.groupRadius(4));
        assertEquals(4.0, PuffGemBashRules.groupRadius(5));
        assertTrue(PuffGemBashRules.withinRadius(3, 4, 0, 5));
        assertFalse(PuffGemBashRules.withinRadius(4, 4, 0, 5));
        assertFalse(PuffGemBashRules.withinRadius(0, 0, 0, 0));
    }
    @Test void deferredStartRequiresAllowedHitSameItemAndValidParticipants() {
        assertTrue(PuffGemBashRules.canStart(false, true, false, true, true));
        assertFalse(PuffGemBashRules.canStart(true, true, false, true, true));
        assertFalse(PuffGemBashRules.canStart(false, false, false, true, true));
        assertFalse(PuffGemBashRules.canStart(false, true, true, true, true));
        assertFalse(PuffGemBashRules.canStart(false, true, false, false, true));
        assertFalse(PuffGemBashRules.canStart(false, true, false, true, false));
    }
    @Test void groupTargetsMustBeLiveDistinctAndInsideSphere() {
        assertTrue(PuffGemBashRules.groupTarget(false, true, false, true, 3, 0, 0, 3));
        assertFalse(PuffGemBashRules.groupTarget(true, true, false, true, 0, 0, 0, 3));
        assertFalse(PuffGemBashRules.groupTarget(false, false, false, true, 0, 0, 0, 3));
        assertFalse(PuffGemBashRules.groupTarget(false, true, true, true, 0, 0, 0, 3));
        assertFalse(PuffGemBashRules.groupTarget(false, true, false, false, 0, 0, 0, 3));
        assertFalse(PuffGemBashRules.groupTarget(false, true, false, true, 3, 3, 0, 3));
    }
}
