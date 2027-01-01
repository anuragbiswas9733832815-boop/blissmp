package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AstraVoidRulesTest {
    @Test void cooldownRequiresEnergyUnlessGold() {
        assertEquals(0, AstraVoidRules.cooldownMillis(null, false));
        assertEquals(0, AstraVoidRules.cooldownMillis(-1, false));
        assertEquals(0, AstraVoidRules.cooldownMillis(0, false));
        assertEquals(180_000, AstraVoidRules.cooldownMillis(1, false));
        assertEquals(170_000, AstraVoidRules.cooldownMillis(2, false));
        assertEquals(160_000, AstraVoidRules.cooldownMillis(3, false));
        assertEquals(155_000, AstraVoidRules.cooldownMillis(4, false));
        assertEquals(150_000, AstraVoidRules.cooldownMillis(5, false));
        assertEquals(150_000, AstraVoidRules.cooldownMillis(null, true));
    }
    @Test void targetIsLiveUntrustedAndWithinSameWorldSphere() {
        assertTrue(AstraVoidRules.target(false, true, true, true, false, false, 64));
        assertFalse(AstraVoidRules.target(true, true, true, true, false, false, 0));
        assertFalse(AstraVoidRules.target(false, false, true, true, false, false, 0));
        assertFalse(AstraVoidRules.target(false, true, false, true, false, false, 0));
        assertFalse(AstraVoidRules.target(false, true, true, false, false, false, 0));
        assertFalse(AstraVoidRules.target(false, true, true, true, true, false, 0));
        assertFalse(AstraVoidRules.target(false, true, true, true, false, true, 0));
        assertFalse(AstraVoidRules.target(false, true, true, true, false, false, 64.01));
        assertFalse(AstraVoidRules.target(false, true, true, true, false, false, Double.NaN));
    }
    @Test void refreshPreservesLongerOrUnknownDisableValues() {
        assertTrue(AstraVoidRules.mayRefresh(null));
        assertTrue(AstraVoidRules.mayRefresh(2));
        assertFalse(AstraVoidRules.mayRefresh(3));
        assertFalse(AstraVoidRules.mayRefresh("2"));
        assertFalse(AstraVoidRules.mayRefresh(Double.NaN));
    }
}
