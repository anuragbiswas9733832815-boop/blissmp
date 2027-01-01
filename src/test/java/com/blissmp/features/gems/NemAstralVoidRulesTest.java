package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NemAstralVoidRulesTest {
    @Test void targetsOnlyLiveUntrustedPlayersWithinTheOriginalWorldAndEightBlockSphere() {
        assertTrue(NemAstralVoidRules.target(false, true, true, true, false, false, 64));
        assertFalse(NemAstralVoidRules.target(true, true, true, true, false, false, 0));
        assertFalse(NemAstralVoidRules.target(false, false, true, true, false, false, 0));
        assertFalse(NemAstralVoidRules.target(false, true, false, true, false, false, 0));
        assertFalse(NemAstralVoidRules.target(false, true, true, false, false, false, 0));
        assertFalse(NemAstralVoidRules.target(false, true, true, true, true, false, 0));
        assertFalse(NemAstralVoidRules.target(false, true, true, true, false, true, 0));
        assertFalse(NemAstralVoidRules.target(false, true, true, true, false, false, 64.01));
        assertFalse(NemAstralVoidRules.target(false, true, true, true, false, false, Double.NaN));
    }
    @Test void sessionsAreBoundedAndOnlyStartInLoadedChunks() {
        assertTrue(NemAstralVoidRules.canStart(false, 63, true));
        assertFalse(NemAstralVoidRules.canStart(false, 64, true));
        assertFalse(NemAstralVoidRules.canStart(true, 0, true));
        assertFalse(NemAstralVoidRules.canStart(false, 0, false));
        assertFalse(NemAstralVoidRules.canStart(false, -1, true));
        assertEquals(60, NemAstralVoidRules.PULSES);
    }
    @Test void refreshDoesNotShortenLongerOrAmbiguousDisableState() {
        assertTrue(NemAstralVoidRules.mayRefresh(null));
        assertTrue(NemAstralVoidRules.mayRefresh(0));
        assertTrue(NemAstralVoidRules.mayRefresh(2));
        assertFalse(NemAstralVoidRules.mayRefresh(3));
        assertFalse(NemAstralVoidRules.mayRefresh(Double.NaN));
        assertFalse(NemAstralVoidRules.mayRefresh("2"));
    }
}
